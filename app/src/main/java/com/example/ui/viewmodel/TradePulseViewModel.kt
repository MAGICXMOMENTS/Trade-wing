package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.AiForecastRepository
import com.example.data.firebase.PortfolioRepository
import com.example.data.model.AiForecastResult
import com.example.data.model.AlertType
import com.example.data.model.AssetClass
import com.example.data.model.ChartTimeframe
import com.example.data.model.IntradayScanSetup
import com.example.data.model.OscillatorType
import com.example.data.model.Position
import com.example.data.model.PositionStatus
import com.example.data.model.RiskAlertRule
import com.example.data.model.RiskProfile
import com.example.data.model.RiskTolerance
import com.example.data.model.SymbolSearchResult
import com.example.data.model.TradingViewQuote
import com.example.data.model.TriggeredRiskAlert
import com.example.data.model.UiState
import com.example.data.model.WatchlistStock
import com.example.data.model.findMatchingQuote
import com.example.data.model.normalizeBaseTicker
import com.example.data.model.symbolsMatchLoose
import com.example.data.model.watchlistSymbolsMatch
import com.example.data.remote.MarketDataRepository
import com.example.data.remote.RealtimeMarketStreamService
import com.example.data.remote.StockIntelligenceBundle
import com.example.quant.RiskAlertEvaluator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TradePulseViewModel(
    private val portfolioRepo: PortfolioRepository,
    private val marketRepo: MarketDataRepository,
    private val aiRepo: AiForecastRepository,
    private val currentUserId: String
) : ViewModel() {

    val positionsState: StateFlow<UiState<List<Position>>> =
        portfolioRepo.observePositions(currentUserId)
            .map<List<Position>, UiState<List<Position>>> { UiState.Success(it) }
            .catch { error -> emit(handleStreamError("positions", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val watchlistState: StateFlow<UiState<List<WatchlistStock>>> =
        portfolioRepo.observeWatchlist(currentUserId)
            .map<List<WatchlistStock>, UiState<List<WatchlistStock>>> { UiState.Success(it) }
            .catch { error -> emit(handleStreamError("watchlist", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val riskAlertsState: StateFlow<UiState<List<RiskAlertRule>>> =
        portfolioRepo.observeRiskAlerts(currentUserId)
            .map<List<RiskAlertRule>, UiState<List<RiskAlertRule>>> { UiState.Success(it) }
            .catch { error -> emit(handleStreamError("riskAlerts", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val riskProfileState: StateFlow<RiskProfile> =
        portfolioRepo.observeRiskProfile(currentUserId)
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing risk profile", fsErr ?: error)
                emit(RiskProfile(userId = currentUserId))
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                RiskProfile(userId = currentUserId)
            )

    private val _marketQuotesState = MutableStateFlow<UiState<List<TradingViewQuote>>>(UiState.Loading)
    val marketQuotesState: StateFlow<UiState<List<TradingViewQuote>>> = _marketQuotesState.asStateFlow()

    private val _liveQuoteMap = MutableStateFlow<Map<String, TradingViewQuote>>(emptyMap())
    val liveQuoteMap: StateFlow<Map<String, TradingViewQuote>> = _liveQuoteMap.asStateFlow()

    val triggeredRiskAlerts: StateFlow<List<TriggeredRiskAlert>> =
        combine(positionsState, riskAlertsState, _liveQuoteMap, riskProfileState) { posUi, ruleUi, quotes, profile ->
            val posList = (posUi as? UiState.Success)?.data.orEmpty()
            val ruleList = (ruleUi as? UiState.Success)?.data.orEmpty()
            RiskAlertEvaluator.evaluate(posList, ruleList, quotes, profile)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchAssetFilter = MutableStateFlow<AssetClass?>(null)
    val searchAssetFilter: StateFlow<AssetClass?> = _searchAssetFilter.asStateFlow()

    private val _searchResultsState = MutableStateFlow<UiState<List<SymbolSearchResult>>>(UiState.Idle)
    val searchResultsState: StateFlow<UiState<List<SymbolSearchResult>>> = _searchResultsState.asStateFlow()

    private val _aiLabSearchQuery = MutableStateFlow("")
    val aiLabSearchQuery: StateFlow<String> = _aiLabSearchQuery.asStateFlow()

    private val _aiLabSearchAssetFilter = MutableStateFlow<AssetClass?>(null)
    val aiLabSearchAssetFilter: StateFlow<AssetClass?> = _aiLabSearchAssetFilter.asStateFlow()

    private val _aiLabSearchResultsState = MutableStateFlow<UiState<List<SymbolSearchResult>>>(UiState.Idle)
    val aiLabSearchResultsState: StateFlow<UiState<List<SymbolSearchResult>>> = _aiLabSearchResultsState.asStateFlow()

    private val _selectedSymbol = MutableStateFlow("NVDA")
    val selectedSymbol: StateFlow<String> = _selectedSymbol.asStateFlow()

    private val _selectedExchange = MutableStateFlow("NASDAQ")
    val selectedExchange: StateFlow<String> = _selectedExchange.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow(ChartTimeframe.M3)
    val selectedTimeframe: StateFlow<ChartTimeframe> = _selectedTimeframe.asStateFlow()

    private val _stockIntelligenceState = MutableStateFlow<UiState<StockIntelligenceBundle>>(UiState.Loading)
    val stockIntelligenceState: StateFlow<UiState<StockIntelligenceBundle>> = _stockIntelligenceState.asStateFlow()

    private val _aiForecastState = MutableStateFlow<UiState<AiForecastResult>>(UiState.Idle)
    val aiForecastState: StateFlow<UiState<AiForecastResult>> = _aiForecastState.asStateFlow()

    private val _portfolioAuditState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val portfolioAuditState: StateFlow<UiState<String>> = _portfolioAuditState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _isLiveChartEnabled = MutableStateFlow(true)
    val isLiveChartEnabled: StateFlow<Boolean> = _isLiveChartEnabled.asStateFlow()

    private val _lastChartUpdatedMs = MutableStateFlow(0L)
    val lastChartUpdatedMs: StateFlow<Long> = _lastChartUpdatedMs.asStateFlow()

    private val _isChartLoading = MutableStateFlow(false)
    val isChartLoading: StateFlow<Boolean> = _isChartLoading.asStateFlow()

    private val _isFullScreenChartOpen = MutableStateFlow(false)
    val isFullScreenChartOpen: StateFlow<Boolean> = _isFullScreenChartOpen.asStateFlow()

    private val _chartPrefs = MutableStateFlow(ChartDisplayPrefs())
    val chartPrefs: StateFlow<ChartDisplayPrefs> = _chartPrefs.asStateFlow()

    private val _selectedChartBarIdx = MutableStateFlow<Int?>(null)
    val selectedChartBarIdx: StateFlow<Int?> = _selectedChartBarIdx.asStateFlow()

    private val _chartVisibleStart = MutableStateFlow(0)
    val chartVisibleStart: StateFlow<Int> = _chartVisibleStart.asStateFlow()

    private val _chartVisibleCount = MutableStateFlow<Int?>(null)
    val chartVisibleCount: StateFlow<Int?> = _chartVisibleCount.asStateFlow()

    private val _scannerTimeframe = MutableStateFlow(ChartTimeframe.MIN5)
    val scannerTimeframe: StateFlow<ChartTimeframe> = _scannerTimeframe.asStateFlow()

    private val _intradayScanState = MutableStateFlow<UiState<List<IntradayScanSetup>>>(UiState.Idle)
    val intradayScanState: StateFlow<UiState<List<IntradayScanSetup>>> = _intradayScanState.asStateFlow()

    private val _isLiveScannerEnabled = MutableStateFlow(true)
    val isLiveScannerEnabled: StateFlow<Boolean> = _isLiveScannerEnabled.asStateFlow()

    private val _lastScannerUpdatedMs = MutableStateFlow(0L)
    val lastScannerUpdatedMs: StateFlow<Long> = _lastScannerUpdatedMs.asStateFlow()

    private val _isMarketsRefreshing = MutableStateFlow(false)
    val isMarketsRefreshing: StateFlow<Boolean> = _isMarketsRefreshing.asStateFlow()

    private val _isScannerRefreshing = MutableStateFlow(false)
    val isScannerRefreshing: StateFlow<Boolean> = _isScannerRefreshing.asStateFlow()

    private val _isDetailRefreshing = MutableStateFlow(false)
    val isDetailRefreshing: StateFlow<Boolean> = _isDetailRefreshing.asStateFlow()

    private var searchJob: Job? = null
    private var aiLabSearchJob: Job? = null
    private var intelligenceJob: Job? = null
    private var liveStreamJob: Job? = null
    private var analyticsRecomputeJob: Job? = null
    private var liveStreamDesired = false
    private var detailChartActive = false
    private var fullScreenChartActive = false
    private var activeStreamKey = ""
    private var intradayScanJob: Job? = null
    private var liveScannerJob: Job? = null
    private var liveScannerDesired = false
    private var forecastJob: Job? = null
    private var auditJob: Job? = null
    private var marketRefreshJob: Job? = null
    private var detailRefreshJob: Job? = null
    private var marketsRefreshSeq = 0L
    private var scannerRefreshSeq = 0L
    private var detailRefreshSeq = 0L
    private var intelRequestSeq = 0L
    private var userManuallyChangedTimeframe = false
    private var appliedSavedTimeframe = false

    init {
        refreshMarketData()
        loadStockIntelligence("NVDA", "NASDAQ", _selectedTimeframe.value)
        observeSavedTimeframePreference()
        observeUserSymbolQuotes()
    }

    private fun observeSavedTimeframePreference() {
        viewModelScope.launch {
            portfolioRepo.observeRiskProfile(currentUserId)
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { profile ->
                    if (!appliedSavedTimeframe && !userManuallyChangedTimeframe) {
                        appliedSavedTimeframe = true
                        val label = profile.preferredTimeframe
                        if (label.isNotBlank() && label in ChartTimeframe.ALL_LABELS) {
                            val prefTf = ChartTimeframe.fromLabel(label)
                            if (prefTf != _selectedTimeframe.value) {
                                _selectedTimeframe.value = prefTf
                                liveStreamJob?.cancel()
                                liveStreamJob = null
                                activeStreamKey = ""
                                analyticsRecomputeJob?.cancel()
                                loadStockIntelligence(_selectedSymbol.value, _selectedExchange.value, prefTf)
                            }
                        }
                    }
                }
        }
    }

    private fun observeUserSymbolQuotes() {
        viewModelScope.launch {
            combine(positionsState, watchlistState, riskAlertsState) { posUi, wlUi, ruleUi ->
                val anyLoaded = posUi is UiState.Success || wlUi is UiState.Success || ruleUi is UiState.Success
                if (!anyLoaded) return@combine emptyList<Pair<String, String>>()
                val posPairs = (posUi as? UiState.Success)?.data.orEmpty().map { it.symbol to it.exchange }
                val wlPairs = (wlUi as? UiState.Success)?.data.orEmpty().map { it.symbol to it.exchange }
                val rulePairs = (ruleUi as? UiState.Success)?.data.orEmpty().map { it.symbol to "" }
                (posPairs + wlPairs + rulePairs)
                    .map { it.first.trim().uppercase() to it.second.trim().uppercase() }
                    .filter { it.first.isNotBlank() }
                    .distinctBy { "${normalizeBaseTicker(it.first)}_${it.second}" }
            }.collectLatest { pairs ->
                if (pairs.isEmpty()) return@collectLatest
                marketRefreshJob?.join()
                val currentQuotes = _liveQuoteMap.value
                val missingPairs = pairs.filter { (sym, ex) ->
                    findMatchingQuote(currentQuotes, sym, ex) == null
                }
                if (missingPairs.isNotEmpty()) {
                    try {
                        val prefEx = missingPairs.filter { it.second.isNotBlank() }.toMap()
                        val fetched = marketRepo.getQuotesForSymbols(
                            missingPairs.map { it.first }.distinct(),
                            prefEx
                        )
                        if (fetched.isNotEmpty()) {
                            _liveQuoteMap.value = _liveQuoteMap.value.toMutableMap().apply {
                                fetched.values.forEach { putQuoteWithExchangeKeys(this, it, prefEx) }
                            }
                            val currentMarket = (_marketQuotesState.value as? UiState.Success)?.data
                            if (currentMarket != null) {
                                val mergedMarket = (currentMarket + fetched.values)
                                    .distinctBy { "${it.exchange.uppercase()}:${it.symbol.uppercase()}" }
                                _marketQuotesState.value = UiState.Success(mergedMarket)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Reactive custom symbol quote sync skipped: ${e.message}")
                    }
                }
            }
        }
    }

    fun selectScannerTimeframe(timeframe: ChartTimeframe) {
        val valid = if (timeframe.isIntraday) timeframe else ChartTimeframe.MIN5
        _scannerTimeframe.value = valid
        refreshIntradayScanner(forceRefresh = true)
    }

    fun toggleLiveScanner() {
        val next = !_isLiveScannerEnabled.value
        _isLiveScannerEnabled.value = next
        if (next && liveScannerDesired) {
            startLiveIntradayScanner()
        } else {
            liveScannerJob?.cancel()
        }
    }

    fun startLiveIntradayScanner() {
        liveScannerDesired = true
        if (_intradayScanState.value is UiState.Idle) {
            refreshIntradayScanner(forceRefresh = true)
        }
        if (!_isLiveScannerEnabled.value) return
        liveScannerJob?.cancel()
        liveScannerJob = viewModelScope.launch {
            while (isActive && liveScannerDesired && _isLiveScannerEnabled.value) {
                delay(12_000L)
                if (!isActive || !liveScannerDesired || !_isLiveScannerEnabled.value) break
                refreshIntradayScanner(forceRefresh = true, silent = true)
            }
        }
    }

    fun stopLiveIntradayScanner() {
        liveScannerDesired = false
        liveScannerJob?.cancel()
        liveScannerJob = null
    }

    fun refreshIntradayScanner(
        forceRefresh: Boolean = true,
        silent: Boolean = false,
        userTriggered: Boolean = false
    ) {
        val reqSeq = ++scannerRefreshSeq
        if (userTriggered) {
            _isScannerRefreshing.value = true
        }
        intradayScanJob?.cancel()
        intradayScanJob = viewModelScope.launch {
            if (!silent || _intradayScanState.value !is UiState.Success) {
                if (_intradayScanState.value !is UiState.Success) {
                    _intradayScanState.value = UiState.Loading
                }
            }
            try {
                val watchList = (watchlistState.value as? UiState.Success)?.data.orEmpty()
                val watchPairs = watchList.map { it.symbol to it.exchange }
                val setups = marketRepo.scanIntradaySetups(
                    symbols = watchPairs,
                    timeframe = _scannerTimeframe.value,
                    quotesMap = _liveQuoteMap.value,
                    forceRefresh = forceRefresh
                )
                if (setups.isNotEmpty()) {
                    _intradayScanState.value = UiState.Success(setups)
                    _lastScannerUpdatedMs.value = System.currentTimeMillis()
                } else if (!silent || _intradayScanState.value !is UiState.Success) {
                    _intradayScanState.value = UiState.Error("No live intraday bars available right now.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Intraday scanner error: ${e.message}")
                if (!silent && _intradayScanState.value !is UiState.Success) {
                    _intradayScanState.value = UiState.Error(e.localizedMessage ?: "Intraday scanner failed.")
                } else if (userTriggered) {
                    _feedbackMessage.value = e.localizedMessage ?: "Scanner refresh failed"
                }
            } finally {
                if (reqSeq == scannerRefreshSeq) {
                    _isScannerRefreshing.value = false
                }
            }
        }
    }

    fun pullRefreshMarkets(isScannerTab: Boolean, activeSearchQuery: String) {
        if (activeSearchQuery.isNotBlank()) {
            refreshSearchResults()
            refreshMarketData(userTriggered = true)
        } else if (isScannerTab) {
            refreshIntradayScanner(forceRefresh = true, silent = false, userTriggered = true)
            refreshMarketData(userTriggered = false)
        } else {
            refreshMarketData(userTriggered = true)
        }
    }

    fun pullRefreshStockTelemetry() {
        val reqSeq = ++detailRefreshSeq
        _isDetailRefreshing.value = true
        detailRefreshJob?.cancel()
        detailRefreshJob = viewModelScope.launch {
            try {
                loadStockIntelligence(
                    symbol = _selectedSymbol.value,
                    exchange = _selectedExchange.value,
                    timeframe = _selectedTimeframe.value,
                    forceRefresh = true
                )
                refreshMarketData(userTriggered = false)
                intelligenceJob?.join()
            } finally {
                if (reqSeq == detailRefreshSeq) {
                    _isDetailRefreshing.value = false
                }
            }
        }
    }

    fun refreshMarketData(userTriggered: Boolean = false) {
        val reqSeq = ++marketsRefreshSeq
        if (userTriggered) {
            _isMarketsRefreshing.value = true
        }
        marketRefreshJob?.cancel()
        marketRefreshJob = viewModelScope.launch {
            if (_marketQuotesState.value !is UiState.Success) {
                _marketQuotesState.value = UiState.Loading
            }
            try {
                val posList = (positionsState.value as? UiState.Success)?.data.orEmpty()
                val watchList = (watchlistState.value as? UiState.Success)?.data.orEmpty()
                val posSymbols = posList.map { it.symbol }
                val watchSymbols = watchList.map { it.symbol }
                val ruleSymbols = (riskAlertsState.value as? UiState.Success)?.data?.map { it.symbol }.orEmpty()
                val extra = (posSymbols + watchSymbols + ruleSymbols).distinct()
                val preferredExchanges = buildMap {
                    watchList.forEach { if (it.exchange.isNotBlank()) put(it.symbol.uppercase(), it.exchange) }
                    posList.forEach { if (it.exchange.isNotBlank()) put(it.symbol.uppercase(), it.exchange) }
                }

                val overview = marketRepo.getMarketOverviewQuotes(extra, preferredExchanges)
                val map = mutableMapOf<String, TradingViewQuote>()
                for (q in overview) {
                    putQuoteWithExchangeKeys(map, q, preferredExchanges)
                }

                val missing = extra.filter { sym ->
                    val bare = normalizeBaseTicker(sym)
                    val prefEx = preferredExchanges[sym.uppercase()] ?: preferredExchanges[bare] ?: ""
                    val existing = findMatchingQuote(map, sym, prefEx)
                    existing == null || (prefEx.isNotBlank() && !existing.exchange.equals(prefEx, ignoreCase = true))
                }
                val fetchedExtraQuotes = if (missing.isNotEmpty()) {
                    val fetched = marketRepo.getQuotesForSymbols(missing, preferredExchanges)
                    fetched.values.forEach { putQuoteWithExchangeKeys(map, it, preferredExchanges) }
                    fetched.values.toList()
                } else emptyList()

                val mergedOverview = if (fetchedExtraQuotes.isNotEmpty()) {
                    (overview + fetchedExtraQuotes)
                        .distinctBy { "${it.exchange.uppercase()}:${it.symbol.uppercase()}" }
                } else {
                    overview
                }

                _liveQuoteMap.value = map
                _marketQuotesState.value = UiState.Success(mergedOverview)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load TradingView market data", e)
                if (_marketQuotesState.value !is UiState.Success) {
                    _marketQuotesState.value = UiState.Error(
                        e.localizedMessage ?: "Failed to load live TradingView market quotes."
                    )
                } else {
                    _feedbackMessage.value = e.localizedMessage ?: "Refresh failed"
                }
            } finally {
                if (reqSeq == marketsRefreshSeq) {
                    _isMarketsRefreshing.value = false
                }
            }
        }
    }

    fun selectSearchAssetFilter(filter: AssetClass?) {
        _searchAssetFilter.value = filter
        if (_searchQuery.value.trim().isNotEmpty()) {
            onSearchQueryChanged(_searchQuery.value)
        }
    }

    fun refreshSearchResults() {
        val q = _searchQuery.value
        if (q.trim().isEmpty()) return
        searchJob?.cancel()
        val activeFilter = _searchAssetFilter.value
        searchJob = viewModelScope.launch {
            if (_searchResultsState.value !is UiState.Success) {
                _searchResultsState.value = UiState.Loading
            }
            try {
                val results = marketRepo.searchStocks(q, activeFilter)
                _searchResultsState.value = UiState.Success(results)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TradingView symbol search refresh error", e)
                if (_searchResultsState.value !is UiState.Success) {
                    _searchResultsState.value = UiState.Error(e.localizedMessage ?: "Search failed")
                } else {
                    _feedbackMessage.value = e.localizedMessage ?: "Search refresh failed"
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.trim().isEmpty()) {
            _searchResultsState.value = UiState.Idle
            return
        }
        val activeFilter = _searchAssetFilter.value
        searchJob = viewModelScope.launch {
            delay(240L)
            _searchResultsState.value = UiState.Loading
            try {
                val results = marketRepo.searchStocks(query, activeFilter)
                _searchResultsState.value = UiState.Success(results)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TradingView symbol search error", e)
                _searchResultsState.value = UiState.Error(e.localizedMessage ?: "Search failed")
            }
        }
    }

    fun selectAiLabSearchAssetFilter(filter: AssetClass?) {
        _aiLabSearchAssetFilter.value = filter
        if (_aiLabSearchQuery.value.trim().isNotEmpty()) {
            onAiLabSearchQueryChanged(_aiLabSearchQuery.value)
        }
    }

    fun refreshAiLabSearchResults() {
        val q = _aiLabSearchQuery.value
        if (q.trim().isEmpty()) return
        aiLabSearchJob?.cancel()
        val activeFilter = _aiLabSearchAssetFilter.value
        aiLabSearchJob = viewModelScope.launch {
            if (_aiLabSearchResultsState.value !is UiState.Success) {
                _aiLabSearchResultsState.value = UiState.Loading
            }
            try {
                val results = marketRepo.searchStocks(q, activeFilter)
                _aiLabSearchResultsState.value = UiState.Success(results)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Lab symbol search refresh error", e)
                if (_aiLabSearchResultsState.value !is UiState.Success) {
                    _aiLabSearchResultsState.value = UiState.Error(e.localizedMessage ?: "Search failed")
                } else {
                    _feedbackMessage.value = e.localizedMessage ?: "Search refresh failed"
                }
            }
        }
    }

    fun onAiLabSearchQueryChanged(query: String) {
        _aiLabSearchQuery.value = query
        aiLabSearchJob?.cancel()
        if (query.trim().isEmpty()) {
            _aiLabSearchResultsState.value = UiState.Idle
            return
        }
        val activeFilter = _aiLabSearchAssetFilter.value
        aiLabSearchJob = viewModelScope.launch {
            delay(240L)
            _aiLabSearchResultsState.value = UiState.Loading
            try {
                val results = marketRepo.searchStocks(query, activeFilter)
                _aiLabSearchResultsState.value = UiState.Success(results)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Lab symbol search error", e)
                _aiLabSearchResultsState.value = UiState.Error(e.localizedMessage ?: "Search failed")
            }
        }
    }

    fun selectStock(symbol: String, exchange: String = "", timeframe: ChartTimeframe = _selectedTimeframe.value) {
        val raw = symbol.trim().uppercase()
        if (raw.isBlank()) return
        val parsedEx = if (raw.contains(':') && exchange.isBlank()) raw.substringBefore(':') else exchange.trim().uppercase()
        val clean = raw.substringAfter(':')
        val resolvedExchange = parsedEx.ifBlank {
            findMatchingQuote(_liveQuoteMap.value, clean, parsedEx)?.exchange
                ?: (_marketQuotesState.value as? UiState.Success)?.data
                    ?.firstOrNull { symbolsMatchLoose(it.symbol, it.exchange, clean, parsedEx) }
                    ?.exchange
                ?: ""
        }
        val changedSymbol = !symbolsMatchLoose(clean, resolvedExchange, _selectedSymbol.value, _selectedExchange.value)
        val changedTimeframe = timeframe != _selectedTimeframe.value
        userManuallyChangedTimeframe = true
        _selectedSymbol.value = clean
        _selectedExchange.value = resolvedExchange
        _selectedTimeframe.value = timeframe
        _selectedChartBarIdx.value = null
        _chartVisibleStart.value = 0
        _chartVisibleCount.value = null
        if (changedSymbol) {
            forecastJob?.cancel()
            forecastJob = null
            _aiForecastState.value = UiState.Idle
        }
        if (changedSymbol || changedTimeframe) {
            liveStreamJob?.cancel()
            liveStreamJob = null
            activeStreamKey = ""
            analyticsRecomputeJob?.cancel()
        }
        loadStockIntelligence(clean, resolvedExchange, timeframe)
    }

    fun selectTimeframe(timeframe: ChartTimeframe) {
        userManuallyChangedTimeframe = true
        val changed = timeframe != _selectedTimeframe.value
        _selectedTimeframe.value = timeframe
        _selectedChartBarIdx.value = null
        _chartVisibleStart.value = 0
        _chartVisibleCount.value = null
        if (changed) {
            liveStreamJob?.cancel()
            liveStreamJob = null
            activeStreamKey = ""
            analyticsRecomputeJob?.cancel()
        }
        loadStockIntelligence(_selectedSymbol.value, _selectedExchange.value, timeframe)
    }

    fun setDetailChartActive(active: Boolean) {
        detailChartActive = active
        if (active) {
            startLiveChartStream()
        } else if (!fullScreenChartActive) {
            stopLiveChartStream()
        }
    }

    fun setFullScreenChartActive(active: Boolean) {
        fullScreenChartActive = active
        if (active) {
            startLiveChartStream()
        } else if (!detailChartActive) {
            stopLiveChartStream()
        }
    }

    fun onAppResumedForLiveChart() {
        if (!_isLiveChartEnabled.value || (!detailChartActive && !fullScreenChartActive && !liveStreamDesired)) return
        val staleMs = System.currentTimeMillis() - _lastChartUpdatedMs.value
        if (staleMs >= 4_500L) {
            loadStockIntelligence(_selectedSymbol.value, _selectedExchange.value, _selectedTimeframe.value, forceRefresh = true)
        }
        startLiveChartStream(forceRestart = true)
    }

    fun openFullScreenChart(
        symbol: String? = null,
        exchange: String = "",
        timeframe: ChartTimeframe? = null
    ) {
        if (!symbol.isNullOrBlank()) {
            selectStock(symbol, exchange, timeframe ?: _selectedTimeframe.value)
        }
        fullScreenChartActive = true
        _isFullScreenChartOpen.value = true
        if (_isLiveChartEnabled.value) {
            startLiveChartStream()
        }
    }

    fun closeFullScreenChart() {
        fullScreenChartActive = false
        _isFullScreenChartOpen.value = false
        if (!detailChartActive) {
            stopLiveChartStream()
        }
    }

    fun updateChartPrefs(transform: (ChartDisplayPrefs) -> ChartDisplayPrefs) {
        _chartPrefs.value = transform(_chartPrefs.value)
    }

    fun setSelectedChartBarIdx(index: Int?) {
        _selectedChartBarIdx.value = index
    }

    fun setChartViewport(startIndex: Int, visibleCount: Int) {
        _chartVisibleStart.value = startIndex
        _chartVisibleCount.value = visibleCount
    }

    fun toggleLiveChart() {
        val next = !_isLiveChartEnabled.value
        _isLiveChartEnabled.value = next
        if (next && (liveStreamDesired || detailChartActive || fullScreenChartActive)) {
            startLiveChartStream(forceRestart = true)
        } else {
            liveStreamJob?.cancel()
            liveStreamJob = null
            activeStreamKey = ""
            analyticsRecomputeJob?.cancel()
        }
    }

    fun startLiveChartStream(forceRestart: Boolean = false) {
        liveStreamDesired = true
        if (!_isLiveChartEnabled.value) return

        val sym = _selectedSymbol.value
        val ex = _selectedExchange.value
        val tf = _selectedTimeframe.value
        val initialBundle = (_stockIntelligenceState.value as? UiState.Success)?.data
            ?.takeIf { symbolsMatchLoose(it.quote.symbol, it.quote.exchange, sym, ex) && it.timeframe == tf }
        val resolvedEx = ex.ifBlank { initialBundle?.quote?.exchange.orEmpty() }
        val matchedMapQuote = findMatchingQuote(_liveQuoteMap.value, sym, resolvedEx)
        val tvTicker = initialBundle?.quote?.tvTicker
            ?: matchedMapQuote?.tvTicker
            ?: ""
        val desiredStreamKey = "${sym.uppercase()}_${resolvedEx.uppercase()}_${tf.name}_${tvTicker.uppercase()}"

        if (!forceRestart && liveStreamJob?.isActive == true && activeStreamKey == desiredStreamKey) {
            return
        }

        liveStreamJob?.cancel()
        analyticsRecomputeJob?.cancel()
        activeStreamKey = desiredStreamKey

        val baselineQuote = initialBundle?.quote ?: matchedMapQuote
        val baselinePrice = baselineQuote?.price ?: 0.0
        val baselineChgPct = baselineQuote?.changePct ?: 0.0
        val initialPrevClose = if (baselinePrice > 0.0 && (1.0 + baselineChgPct / 100.0) > 0.05) {
            baselinePrice / (1.0 + baselineChgPct / 100.0)
        } else 0.0

        liveStreamJob = viewModelScope.launch {
            var resolvedPrevClose = initialPrevClose
            var lastAnalyticsRecomputeMs = System.currentTimeMillis()
            while (isActive && liveStreamDesired && _isLiveChartEnabled.value) {
                marketRepo.observeRealtimeTicks(
                    symbol = sym,
                    exchange = resolvedEx,
                    tvTicker = tvTicker,
                    timeframe = tf
                ).catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "Realtime tick stream error for $sym: ${err.message}")
                }.collect { tick ->
                    if (!isActive || !liveStreamDesired || !_isLiveChartEnabled.value) return@collect
                    if (sym != _selectedSymbol.value || tf != _selectedTimeframe.value) return@collect

                    val currentBundle = (_stockIntelligenceState.value as? UiState.Success)?.data ?: return@collect
                    if (!symbolsMatchLoose(currentBundle.quote.symbol, currentBundle.quote.exchange, sym, resolvedEx) ||
                        currentBundle.timeframe != tf
                    ) {
                        return@collect
                    }

                    if (resolvedPrevClose <= 0.0) {
                        val qp = currentBundle.quote.price
                        val qc = currentBundle.quote.changePct
                        if (qp > 0.0 && (1.0 + qc / 100.0) > 0.05) {
                            resolvedPrevClose = qp / (1.0 + qc / 100.0)
                        }
                    }

                    // Hot path: O(1) candle patch + price update with zero UI thread stall
                    val (patchedBars, barOpened) = RealtimeMarketStreamService.patchBarsWithRealtimeTick(
                        bars = currentBundle.bars,
                        tick = tick,
                        timeframe = tf
                    )
                    val livePrice = tick.price.takeIf { it.isFinite() && it > 0.0 } ?: currentBundle.quote.price
                    val liveChgPct = tick.changePct ?: if (resolvedPrevClose > 0.0) {
                        ((livePrice - resolvedPrevClose) / resolvedPrevClose) * 100.0
                    } else {
                        currentBundle.quote.changePct
                    }
                    val updatedQuote = currentBundle.quote.copy(
                        price = livePrice,
                        changePct = liveChgPct,
                        volume = tick.volume ?: currentBundle.quote.volume,
                        fetchedAtMs = tick.timestampMs
                    )
                    val patchedBundle = currentBundle.copy(
                        quote = updatedQuote,
                        bars = patchedBars,
                        technicals = currentBundle.technicals.copy(currentPrice = livePrice)
                    )

                    _stockIntelligenceState.value = UiState.Success(patchedBundle)
                    _lastChartUpdatedMs.value = tick.timestampMs
                    _liveQuoteMap.value = _liveQuoteMap.value.toMutableMap().apply {
                        putQuoteWithExchangeKeys(this, updatedQuote)
                    }

                    // Cold path: throttle heavy quant/ML/RL recalculation cleanly off the tick path
                    val now = System.currentTimeMillis()
                    val shouldRecompute = (barOpened && now - lastAnalyticsRecomputeMs >= 3_000L) ||
                        (now - lastAnalyticsRecomputeMs >= 15_000L)
                    if (shouldRecompute && analyticsRecomputeJob?.isActive != true) {
                        lastAnalyticsRecomputeMs = now
                        val snapshot = patchedBundle
                        analyticsRecomputeJob = viewModelScope.launch {
                            try {
                                val recomputed = marketRepo.recomputeAnalyticsForBars(snapshot)
                                val latest = (_stockIntelligenceState.value as? UiState.Success)?.data
                                if (sym == _selectedSymbol.value &&
                                    tf == _selectedTimeframe.value &&
                                    latest != null &&
                                    symbolsMatchLoose(latest.quote.symbol, latest.quote.exchange, sym, resolvedEx)
                                ) {
                                    val preservedBars = if (latest.bars.size >= recomputed.bars.size) latest.bars else recomputed.bars
                                    val latestPrice = latest.quote.price
                                    _stockIntelligenceState.value = UiState.Success(
                                        recomputed.copy(
                                            bars = preservedBars,
                                            quote = recomputed.quote.copy(
                                                price = latestPrice,
                                                changePct = latest.quote.changePct,
                                                volume = latest.quote.volume,
                                                fetchedAtMs = latest.quote.fetchedAtMs
                                            ),
                                            technicals = recomputed.technicals.copy(currentPrice = latestPrice)
                                        )
                                    )
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w(TAG, "Analytics background recompute skipped: ${e.message}")
                            }
                        }
                    }
                }
                if (isActive && liveStreamDesired && _isLiveChartEnabled.value) {
                    delay(1_200L)
                }
            }
        }
    }

    fun stopLiveChartStream() {
        liveStreamDesired = false
        activeStreamKey = ""
        liveStreamJob?.cancel()
        liveStreamJob = null
        analyticsRecomputeJob?.cancel()
        analyticsRecomputeJob = null
    }

    fun loadStockIntelligence(
        symbol: String = _selectedSymbol.value,
        exchange: String = _selectedExchange.value,
        timeframe: ChartTimeframe = _selectedTimeframe.value,
        forceRefresh: Boolean = false
    ) {
        val requestSeq = ++intelRequestSeq
        intelligenceJob?.cancel()
        intelligenceJob = viewModelScope.launch {
            val currentLoaded = (_stockIntelligenceState.value as? UiState.Success)?.data
            val isSameTarget = currentLoaded != null &&
                symbolsMatchLoose(currentLoaded.quote.symbol, currentLoaded.quote.exchange, symbol, exchange) &&
                currentLoaded.timeframe == timeframe
            if (!isSameTarget) {
                analyticsRecomputeJob?.cancel()
                _stockIntelligenceState.value = UiState.Loading
            }
            _isChartLoading.value = true
            val fetchStartedMs = System.currentTimeMillis()
            try {
                val bundle = marketRepo.loadStockIntelligence(symbol, exchange, timeframe, forceRefresh)
                if (requestSeq != intelRequestSeq) return@launch
                if (_selectedExchange.value.isBlank() && bundle.quote.exchange.isNotBlank()) {
                    _selectedExchange.value = bundle.quote.exchange
                }
                val existingLive = (_stockIntelligenceState.value as? UiState.Success)?.data
                val mergedBundle = if (
                    existingLive != null &&
                    !forceRefresh &&
                    symbolsMatchLoose(
                        existingLive.quote.symbol,
                        existingLive.quote.exchange,
                        bundle.quote.symbol,
                        bundle.quote.exchange
                    ) &&
                    existingLive.timeframe == bundle.timeframe &&
                    existingLive.quote.fetchedAtMs > fetchStartedMs &&
                    (existingLive.bars.lastOrNull()?.timestampSec ?: 0L) >= (bundle.bars.lastOrNull()?.timestampSec ?: 0L)
                ) {
                    bundle.copy(
                        quote = bundle.quote.copy(
                            price = existingLive.quote.price,
                            fetchedAtMs = existingLive.quote.fetchedAtMs
                        ),
                        bars = if (existingLive.bars.size >= bundle.bars.size) existingLive.bars else bundle.bars,
                        technicals = bundle.technicals.copy(currentPrice = existingLive.quote.price)
                    )
                } else {
                    bundle
                }
                _stockIntelligenceState.value = UiState.Success(mergedBundle)
                _lastChartUpdatedMs.value = System.currentTimeMillis()
                _liveQuoteMap.value = _liveQuoteMap.value.toMutableMap().apply {
                    putQuoteWithExchangeKeys(this, mergedBundle.quote)
                    val requestedClean = symbol.trim().uppercase().substringAfter(':')
                    if (requestedClean.isNotBlank()) {
                        put(requestedClean, mergedBundle.quote)
                    }
                }
                if (liveStreamDesired && _isLiveChartEnabled.value &&
                    symbolsMatchLoose(symbol, exchange, _selectedSymbol.value, _selectedExchange.value) &&
                    timeframe == _selectedTimeframe.value
                ) {
                    startLiveChartStream()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestSeq != intelRequestSeq) return@launch
                Log.e(TAG, "Failed to load intelligence for $symbol (${timeframe.label})", e)
                if (!isSameTarget) {
                    _stockIntelligenceState.value = UiState.Error(
                        e.localizedMessage ?: "Unable to fetch ${timeframe.label} historical data for $symbol."
                    )
                } else {
                    _feedbackMessage.value = e.localizedMessage ?: "Live chart refresh failed"
                }
            } finally {
                if (requestSeq == intelRequestSeq) {
                    _isChartLoading.value = false
                }
            }
        }
    }

    fun runAiForecast() {
        val intel = (_stockIntelligenceState.value as? UiState.Success)?.data
        if (intel == null) {
            _aiForecastState.value = UiState.Error("Load a stock's historical market telemetry first.")
            return
        }
        val targetSym = intel.quote.symbol
        val targetEx = intel.quote.exchange
        forecastJob?.cancel()
        forecastJob = viewModelScope.launch {
            _aiForecastState.value = UiState.Loading
            try {
                val forecast = aiRepo.generatePredictiveForecast(
                    quote = intel.quote,
                    technicals = intel.technicals,
                    rlPolicy = intel.rlPolicy,
                    riskProfile = riskProfileState.value,
                    quantPrediction = intel.prediction
                )
                if (symbolsMatchLoose(targetSym, targetEx, _selectedSymbol.value, _selectedExchange.value)) {
                    _aiForecastState.value = UiState.Success(forecast)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI forecast timed out", e)
                if (symbolsMatchLoose(targetSym, targetEx, _selectedSymbol.value, _selectedExchange.value)) {
                    _aiForecastState.value = UiState.Error("AI forecast timed out after 60s. Please retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI forecast failed", e)
                if (symbolsMatchLoose(targetSym, targetEx, _selectedSymbol.value, _selectedExchange.value)) {
                    _aiForecastState.value = UiState.Error(e.localizedMessage ?: "AI forecast generation failed.")
                }
            }
        }
    }

    private fun putQuoteWithExchangeKeys(
        map: MutableMap<String, TradingViewQuote>,
        quote: TradingViewQuote,
        preferredExchanges: Map<String, String> = emptyMap()
    ) {
        val symKey = quote.symbol.trim().uppercase().substringAfter(':')
        if (symKey.isBlank()) return
        val baseKey = normalizeBaseTicker(symKey)
        val ex = quote.exchange.trim().uppercase()
        if (ex.isNotBlank()) {
            map["${symKey}_$ex"] = quote
            if (baseKey.isNotBlank()) map["${baseKey}_$ex"] = quote
        }
        val prefEx = preferredExchanges[symKey]
            ?: preferredExchanges["$symKey.NS"]
            ?: preferredExchanges["$symKey.BO"]
            ?: preferredExchanges[baseKey]
        val existing = map[symKey]
        val newMatchesPref = !prefEx.isNullOrBlank() && ex.equals(prefEx, ignoreCase = true)
        val existingMatchesPref = !prefEx.isNullOrBlank() && existing?.exchange.equals(prefEx, ignoreCase = true)
        if (existing == null || newMatchesPref || !existingMatchesPref) {
            map[symKey] = quote
            if (baseKey.isNotBlank()) map[baseKey] = quote
        }
    }

    fun runPortfolioRiskAudit() {
        val positions = (positionsState.value as? UiState.Success)?.data
            ?.filter { it.statusEnum() == PositionStatus.ACTIVE }.orEmpty()
        auditJob?.cancel()
        auditJob = viewModelScope.launch {
            _portfolioAuditState.value = UiState.Loading
            try {
                var finalText = ""
                aiRepo.streamPortfolioRiskAudit(positions, _liveQuoteMap.value, riskProfileState.value)
                    .collect { partial ->
                        finalText = partial
                        _portfolioAuditState.value = UiState.Streaming(partial)
                    }
                if (finalText.isNotBlank()) {
                    _portfolioAuditState.value = UiState.Success(finalText)
                } else {
                    _portfolioAuditState.value = UiState.Error("AI risk audit returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                _portfolioAuditState.value = UiState.Error("Portfolio risk audit timed out after 60s.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Portfolio audit failed", e)
                _portfolioAuditState.value = UiState.Error(e.localizedMessage ?: "Portfolio audit failed.")
            }
        }
    }

    fun clearPortfolioAudit() {
        auditJob?.cancel()
        _portfolioAuditState.value = UiState.Idle
    }

    fun addPosition(
        symbol: String,
        exchange: String,
        companyName: String,
        shares: Double,
        avgEntryPrice: Double,
        stopLossPrice: Double,
        takeProfitPrice: Double,
        maxRiskPercent: Double,
        notes: String
    ) {
        viewModelScope.launch {
            val res = portfolioRepo.addPosition(
                userId = currentUserId,
                symbol = symbol,
                exchange = exchange,
                companyName = companyName,
                shares = shares,
                avgEntryPrice = avgEntryPrice,
                stopLossPrice = stopLossPrice,
                takeProfitPrice = takeProfitPrice,
                maxRiskPercent = maxRiskPercent,
                notes = notes
            )
            _feedbackMessage.value = res.fold(
                onSuccess = {
                    refreshMarketData()
                    "Added $symbol position"
                },
                onFailure = { it.localizedMessage ?: "Failed to add position" }
            )
        }
    }

    fun updatePosition(
        positionId: String,
        shares: Double,
        avgEntryPrice: Double,
        stopLossPrice: Double,
        takeProfitPrice: Double,
        maxRiskPercent: Double,
        notes: String,
        status: PositionStatus = PositionStatus.ACTIVE
    ) {
        viewModelScope.launch {
            val res = portfolioRepo.updatePosition(
                userId = currentUserId,
                positionId = positionId,
                shares = shares,
                avgEntryPrice = avgEntryPrice,
                stopLossPrice = stopLossPrice,
                takeProfitPrice = takeProfitPrice,
                maxRiskPercent = maxRiskPercent,
                notes = notes,
                status = status
            )
            _feedbackMessage.value = res.fold(
                onSuccess = { if (status == PositionStatus.CLOSED) "Position closed" else "Position updated" },
                onFailure = { it.localizedMessage ?: "Failed to update position" }
            )
        }
    }

    fun deletePosition(positionId: String) {
        viewModelScope.launch {
            val res = portfolioRepo.deletePosition(currentUserId, positionId)
            _feedbackMessage.value = res.fold(
                onSuccess = { "Position removed" },
                onFailure = { it.localizedMessage ?: "Failed to delete position" }
            )
        }
    }

    fun toggleWatchlist(symbol: String, exchange: String, companyName: String, sector: String) {
        viewModelScope.launch {
            val currentList = (watchlistState.value as? UiState.Success)?.data.orEmpty()
            val matched = currentList.firstOrNull {
                watchlistSymbolsMatch(it.symbol, it.exchange, symbol, exchange)
            }
            val res = if (matched != null) {
                portfolioRepo.removeFromWatchlist(currentUserId, matched.symbol)
            } else {
                portfolioRepo.addToWatchlist(currentUserId, symbol, exchange, companyName, sector)
            }
            _feedbackMessage.value = res.fold(
                onSuccess = {
                    refreshMarketData()
                    if (matched != null) "Removed ${matched.symbol} from watchlist" else "Added $symbol to watchlist"
                },
                onFailure = { it.localizedMessage ?: "Watchlist update failed" }
            )
        }
    }

    fun addRiskAlert(symbol: String, alertType: AlertType, thresholdValue: Double, notes: String) {
        viewModelScope.launch {
            val res = portfolioRepo.addRiskAlert(currentUserId, symbol, alertType, thresholdValue, notes)
            _feedbackMessage.value = res.fold(
                onSuccess = {
                    refreshMarketData()
                    "Risk alert created for $symbol"
                },
                onFailure = { it.localizedMessage ?: "Failed to create risk alert" }
            )
        }
    }

    fun toggleRiskAlert(alertId: String, active: Boolean) {
        viewModelScope.launch {
            val res = portfolioRepo.toggleRiskAlert(currentUserId, alertId, active)
            res.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Failed to toggle alert"
            }
        }
    }

    fun deleteRiskAlert(alertId: String) {
        viewModelScope.launch {
            val res = portfolioRepo.deleteRiskAlert(currentUserId, alertId)
            _feedbackMessage.value = res.fold(
                onSuccess = { "Alert deleted" },
                onFailure = { it.localizedMessage ?: "Failed to delete alert" }
            )
        }
    }

    fun saveRiskProfile(
        tolerance: RiskTolerance,
        accountCapital: Double,
        defaultRiskPerTradePct: Double,
        maxPortfolioDrawdownPct: Double,
        preferredTimeframe: String
    ) {
        viewModelScope.launch {
            val res = portfolioRepo.saveRiskProfile(
                userId = currentUserId,
                riskTolerance = tolerance,
                accountCapital = accountCapital,
                defaultRiskPerTradePct = defaultRiskPerTradePct,
                maxPortfolioDrawdownPct = maxPortfolioDrawdownPct,
                preferredTimeframe = preferredTimeframe
            )
            _feedbackMessage.value = res.fold(
                onSuccess = { "Risk profile saved" },
                onFailure = { it.localizedMessage ?: "Failed to save risk profile" }
            )
        }
    }

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun <T> handleStreamError(streamName: String, error: Throwable): UiState<T> {
        val fsError = unwrapFirestoreError(error)
        if (fsError == null && error is CancellationException) throw error
        val root = fsError ?: error
        Log.w(TAG, "Error observing $streamName", root)
        return UiState.Error(root.message ?: "Failed to observe $streamName")
    }

    companion object {
        private const val TAG = "TradePulseVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }
}

data class ChartDisplayPrefs(
    val selectedOscillator: OscillatorType = OscillatorType.RSI,
    val showBollinger: Boolean = true,
    val showVwap: Boolean = true,
    val showSupertrend: Boolean = true,
    val showFibonacci: Boolean = false,
    val showTrendlines: Boolean = true,
    val showAutoPatterns: Boolean = true,
    val showVolumeProfile: Boolean = true,
    val showIchimoku: Boolean = false,
    val showSmartMoney: Boolean = false,
    val showBuySellMarkers: Boolean = true
)
