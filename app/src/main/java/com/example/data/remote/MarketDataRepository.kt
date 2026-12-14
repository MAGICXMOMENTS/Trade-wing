package com.example.data.remote

import android.util.Log
import com.example.data.model.AssetClass
import com.example.data.model.ChartTimeframe
import com.example.data.model.IntradayScanSetup
import com.example.data.model.OhlcvBar
import com.example.data.model.RealtimeTickUpdate
import com.example.data.model.RlPolicyResult
import com.example.data.model.SymbolSearchResult
import com.example.data.model.TechnicalAnalysisResult
import com.example.data.model.TradingViewQuote
import com.example.data.model.detectAssetClass
import com.example.data.model.findMatchingQuote
import com.example.data.model.isExchangeMarketOpen
import com.example.data.model.isIndianSymbol
import com.example.data.model.normalizeBaseTicker
import com.example.data.model.resolveCurrencySymbol
import com.example.data.model.symbolsMatchLoose
import com.example.data.model.toCanonicalTvTicker
import com.example.quant.BenchmarkSnapshot
import com.example.quant.IntradayScannerEngine
import com.example.quant.PredictionEngine
import com.example.quant.RlTradingAgent
import com.example.quant.StrongPredictionResult
import com.example.quant.TechnicalIndicatorEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class StockIntelligenceBundle(
    val quote: TradingViewQuote,
    val bars: List<OhlcvBar>,
    val technicals: TechnicalAnalysisResult,
    val rlPolicy: RlPolicyResult,
    val prediction: StrongPredictionResult,
    val timeframe: ChartTimeframe
)

fun isIndianStock(exchange: String, symbol: String = ""): Boolean =
    isIndianSymbol(exchange, symbol)

fun currencyFor(exchange: String, symbol: String = ""): String =
    resolveCurrencySymbol(exchange, symbol)

class MarketDataRepository {

    private val httpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 48
                maxRequestsPerHost = 16
            }
        )
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val tradingViewApi = TradingViewApiService(httpClient)
    private val yahooApi = YahooFinanceApiService(httpClient)
    private val realtimeStream = RealtimeMarketStreamService(httpClient)

    private val quoteCache = ConcurrentHashMap<String, TradingViewQuote>()
    private val chartCache = ConcurrentHashMap<String, Pair<Long, HistoricalChartPayload>>()
    private val benchmarkCache = ConcurrentHashMap<String, Pair<Long, BenchmarkSnapshot>>()

    suspend fun getMarketOverviewQuotes(
        extraSymbols: List<String> = emptyList(),
        preferredExchanges: Map<String, String> = emptyMap()
    ): List<TradingViewQuote> =
        withContext(Dispatchers.IO) {
            val usDeferred = async {
                runCatching { tradingViewApi.fetchTopMarketLeaders(14) }
                    .onFailure { Log.w(TAG, "US leaders scan fallback: ${it.message}") }
                    .getOrDefault(emptyList())
            }
            val indiaDeferred = async {
                runCatching { tradingViewApi.fetchIndiaMarketLeaders(14) }
                    .onFailure { Log.w(TAG, "India NSE leaders scan fallback: ${it.message}") }
                    .getOrDefault(emptyList())
            }
            val cryptoDeferred = async {
                runCatching { tradingViewApi.fetchCryptoLeaders() }
                    .onFailure { Log.w(TAG, "Crypto scan fallback: ${it.message}") }
                    .getOrDefault(emptyList())
            }
            val forexDeferred = async {
                runCatching { tradingViewApi.fetchForexLeaders() }
                    .onFailure { Log.w(TAG, "Forex scan fallback: ${it.message}") }
                    .getOrDefault(emptyList())
            }
            val commodityDeferred = async {
                runCatching { tradingViewApi.fetchCommodityLeaders() }
                    .onFailure { Log.w(TAG, "Commodities scan fallback: ${it.message}") }
                    .getOrDefault(emptyList())
            }
            val futuresDeferred = async {
                runCatching { tradingViewApi.fetchFuturesLeaders() }
                    .onFailure { Log.w(TAG, "Futures scan fallback: ${it.message}") }
                    .getOrDefault(emptyList())
            }
            val indicesDeferred = async {
                runCatching { tradingViewApi.fetchIndicesLeaders() }
                    .onFailure { Log.w(TAG, "Indices scan fallback: ${it.message}") }
                    .getOrDefault(emptyList())
            }

            val usLeaders = usDeferred.await()
            val indiaLeaders = indiaDeferred.await()
            val cryptoLeaders = cryptoDeferred.await()
            val forexLeaders = forexDeferred.await()
            val commodityLeaders = commodityDeferred.await()
            val futuresLeaders = futuresDeferred.await()
            val indicesLeaders = indicesDeferred.await()

            val allLeaders = indiaLeaders + usLeaders + cryptoLeaders + forexLeaders +
                commodityLeaders + futuresLeaders + indicesLeaders

            val defaultCore = listOf(
                "NVDA", "AAPL", "MSFT", "TSLA", "SPY",
                "RELIANCE", "TCS", "HDFCBANK", "INFY", "ICICIBANK",
                "BINANCE:BTCUSDT", "BINANCE:ETHUSDT", "FX:EURUSD", "FX_IDC:USDINR",
                "OANDA:XAUUSD", "TVC:USOIL", "CME_MINI:ES1!", "COMEX:GC1!", "NSE:NIFTY"
            )
            val existingLeaders = allLeaders.map { "${it.symbol.uppercase()}_${it.exchange.uppercase()}" }.toSet()
            val existingBare = allLeaders.map { it.symbol.uppercase() }.toSet()
            val requested = (defaultCore + extraSymbols).map { it.trim().uppercase() }.distinct()
            val missingSymbols = requested.filter { sym ->
                val bare = sym.substringAfter(':').removeSuffix(".NS").removeSuffix(".BO")
                val prefEx = (if (sym.contains(':')) sym.substringBefore(':') else "")
                    .ifBlank { preferredExchanges[sym].orEmpty() }
                    .ifBlank { preferredExchanges[bare].orEmpty() }
                    .uppercase()
                if (prefEx.isNotBlank()) "${bare}_$prefEx" !in existingLeaders else bare !in existingBare
            }

            val extraQuotes = if (missingSymbols.isNotEmpty()) {
                try {
                    tradingViewApi.fetchQuotes(missingSymbols, preferredExchanges)
                } catch (e: Exception) {
                    Log.w(TAG, "Extra symbol scan failed: ${e.message}")
                    emptyList()
                }
            } else emptyList()

            val extraSet = extraSymbols.map { it.uppercase().substringAfter(':') }.toSet()
            val combined = (extraQuotes + allLeaders)
                .distinctBy { "${it.exchange.uppercase()}:${it.symbol.uppercase()}" }
                .sortedWith(
                    compareByDescending<TradingViewQuote> { it.symbol.uppercase() in extraSet }
                        .thenBy { it.assetClass.ordinal }
                        .thenByDescending { kotlin.math.abs(it.tvRecommendAll) }
                        .thenByDescending { it.volume }
                )

            combined.forEach {
                val symKey = it.symbol.uppercase()
                quoteCache[symKey] = it
                if (it.exchange.isNotBlank()) {
                    quoteCache["${symKey}_${it.exchange.uppercase()}"] = it
                }
            }

            if (combined.isEmpty()) {
                throw IllegalStateException("Unable to reach TradingView market scanner. Check internet connectivity and retry.")
            }
            combined
        }

    suspend fun getQuotesForSymbols(
        symbols: List<String>,
        preferredExchanges: Map<String, String> = emptyMap()
    ): Map<String, TradingViewQuote> =
        withContext(Dispatchers.IO) {
            val clean = symbols.map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
            if (clean.isEmpty()) return@withContext emptyMap()

            val tvQuotes = try {
                tradingViewApi.fetchQuotes(clean, preferredExchanges)
            } catch (e: Exception) {
                Log.w(TAG, "TradingView batch quote error: ${e.message}")
                emptyList()
            }

            val resultMap = linkedMapOf<String, TradingViewQuote>()
            tvQuotes.forEach {
                val symKey = it.symbol.uppercase()
                resultMap[symKey] = it
                quoteCache[symKey] = it
                if (it.exchange.isNotBlank()) {
                    quoteCache["${symKey}_${it.exchange.uppercase()}"] = it
                }
            }

            for (sym in clean) {
                val baseKey = normalizeBaseTicker(sym)
                val prefEx = preferredExchanges[sym].orEmpty()
                    .ifBlank { preferredExchanges[baseKey].orEmpty() }
                    .ifBlank { if (sym.contains(':')) sym.substringBefore(':') else "" }
                    .uppercase()
                val alreadyMatched = findMatchingQuote(resultMap, sym, prefEx)
                if (alreadyMatched == null) {
                    val cached = findMatchingQuote(quoteCache, sym, prefEx)
                    if (cached != null &&
                        System.currentTimeMillis() - cached.fetchedAtMs < 60_000L &&
                        (prefEx.isBlank() || cached.exchange.equals(prefEx, ignoreCase = true))
                    ) {
                        resultMap[sym] = cached
                    } else {
                        try {
                            val chart = fetchBestChartPayload(sym, prefEx, ChartTimeframe.M1)
                            val q = yahooApi.fallbackQuoteFromChart(chart)
                            resultMap[sym] = q
                            quoteCache[sym] = q
                            quoteCache[baseKey] = q
                            if (q.exchange.isNotBlank()) {
                                quoteCache["${baseKey}_${q.exchange.uppercase()}"] = q
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Chart quote fallback failed for $sym: ${e.message}")
                        }
                    }
                } else if (sym !in resultMap) {
                    resultMap[sym] = alreadyMatched
                }
            }
            resultMap
        }

    suspend fun searchStocks(
        query: String,
        assetFilter: AssetClass? = null
    ): List<SymbolSearchResult> {
        if (query.trim().isEmpty()) return emptyList()
        return tradingViewApi.searchSymbols(query, assetFilter)
    }

    private suspend fun resolveCanonicalTvTickerForChart(
        symbol: String,
        exchange: String,
        assetClass: AssetClass
    ): String {
        val direct = toCanonicalTvTicker(symbol, exchange, assetClass)
        if (direct.contains(':')) return direct

        val cached = findMatchingQuote(quoteCache, symbol, exchange)
        if (cached != null) {
            val cachedTv = cached.tvTicker.ifBlank { toCanonicalTvTicker(cached.symbol, cached.exchange, cached.assetClass) }
            if (cachedTv.contains(':')) return cachedTv
        }

        val bare = normalizeBaseTicker(symbol)
        val fetched = runCatching {
            val pref = if (exchange.isNotBlank()) mapOf(bare to exchange.trim().uppercase()) else emptyMap()
            tradingViewApi.fetchQuotes(listOf(bare), pref)
        }.getOrDefault(emptyList())
        val match = fetched.firstOrNull { symbolsMatchLoose(it.symbol, it.exchange, symbol, exchange) }
            ?: fetched.firstOrNull()
        if (match != null) {
            val resolvedTv = match.tvTicker.ifBlank {
                toCanonicalTvTicker(match.symbol, match.exchange, match.assetClass)
            }
            quoteCache[match.symbol.uppercase()] = match
            quoteCache[bare] = match
            if (match.exchange.isNotBlank()) {
                quoteCache["${bare}_${match.exchange.uppercase()}"] = match
            }
            if (resolvedTv.contains(':')) return resolvedTv
        }
        return direct
    }

    private suspend fun fetchBestChartPayload(
        symbol: String,
        exchange: String,
        timeframe: ChartTimeframe
    ): HistoricalChartPayload {
        val assetClass = detectAssetClass(symbol, exchange)
        val canonicalTv = resolveCanonicalTvTickerForChart(symbol, exchange, assetClass)
        val resolvedExchange = exchange.ifBlank {
            if (canonicalTv.contains(':')) canonicalTv.substringBefore(':') else ""
        }

        val tvPayload = runCatching {
            realtimeStream.fetchTradingViewHistorical(
                tvTicker = canonicalTv,
                displaySymbol = symbol,
                exchange = resolvedExchange,
                timeframe = timeframe,
                timeoutMs = 4_200L
            )
        }.getOrNull()?.takeIf { it.bars.isNotEmpty() }

        if (tvPayload != null) {
            return tvPayload
        }

        if (assetClass == AssetClass.CRYPTO) {
            runCatching {
                realtimeStream.fetchBinanceHistorical(symbol, resolvedExchange, timeframe)
            }.getOrNull()?.takeIf { it.bars.isNotEmpty() }?.let { return it }
        }

        return yahooApi.fetchHistoricalChart(symbol, resolvedExchange, timeframe)
    }

    suspend fun loadStockIntelligence(
        symbol: String,
        exchange: String = "",
        timeframe: ChartTimeframe = ChartTimeframe.M3,
        forceRefresh: Boolean = false
    ): StockIntelligenceBundle = withContext(Dispatchers.Default) {
        val rawSym = symbol.trim().uppercase()
        val parsedEx = if (rawSym.contains(':') && exchange.isBlank()) rawSym.substringBefore(':') else exchange.trim().uppercase()
        val cleanSymbol = rawSym.substringAfter(':')
        val lookupSym = cleanSymbol.removeSuffix(".NS").removeSuffix(".BO")
        val initialEx = when {
            parsedEx.isNotBlank() -> parsedEx
            cleanSymbol.endsWith(".NS") -> "NSE"
            cleanSymbol.endsWith(".BO") -> "BSE"
            else -> (quoteCache[cleanSymbol] ?: quoteCache[lookupSym])?.exchange?.trim()?.uppercase().orEmpty()
        }
        val effectiveExKey = parsedEx.ifBlank { initialEx }
        val cacheKey = "${cleanSymbol}_${effectiveExKey}_${timeframe.label}"
        val now = System.currentTimeMillis()
        val initialClass = detectAssetClass(cleanSymbol, initialEx)

        val chartTtlMs = if (timeframe.isIntraday) 2_500L else 45_000L
        val cachedChart = if (!forceRefresh) {
            chartCache[cacheKey]?.takeIf { now - it.first < chartTtlMs }?.second
        } else null

        val dailyKey = "${cleanSymbol}_${effectiveExKey}_1Y_AUX"
        val cachedAux = if (timeframe.isIntraday) {
            chartCache[dailyKey]?.takeIf { now - it.first < 180_000L }?.second
        } else null

        val scopedCached = if (!forceRefresh) {
            if (initialEx.isNotBlank()) {
                quoteCache["${lookupSym}_$initialEx"]
                    ?: quoteCache[cleanSymbol]?.takeIf { it.exchange.equals(initialEx, ignoreCase = true) }
            } else {
                quoteCache[cleanSymbol] ?: quoteCache[lookupSym]
            }
        } else null

        coroutineScope {
            val chartDef = async {
                cachedChart ?: fetchBestChartPayload(cleanSymbol, effectiveExKey, timeframe).also {
                    chartCache[cacheKey] = now to it
                }
            }
            val auxDef = if (timeframe.isIntraday && cachedAux == null) {
                async {
                    runCatching {
                        fetchBestChartPayload(cleanSymbol, effectiveExKey, ChartTimeframe.Y1).also {
                            chartCache[dailyKey] = now to it
                        }
                    }.getOrNull()
                }
            } else null

            val quoteDef = async {
                runCatching {
                    val queryTarget = if (initialEx.isNotBlank()) toCanonicalTvTicker(lookupSym, initialEx) else lookupSym
                    val prefMap = if (initialEx.isNotBlank()) mapOf(lookupSym to initialEx) else emptyMap()
                    tradingViewApi.fetchQuotes(listOf(queryTarget, lookupSym).distinct(), prefMap)
                }.getOrDefault(emptyList())
            }

            val benchmarkTf = resolveBenchmarkTimeframe(timeframe)
            val benchmarkDef = async {
                withTimeoutOrNull(1_100L) {
                    runCatching { fetchBenchmarkSnapshot(initialClass, initialEx, cleanSymbol, benchmarkTf) }.getOrNull()
                }
            }

            val rawChartPayload = chartDef.await()
            val targetEx = initialEx.ifBlank { rawChartPayload.exchangeName.trim().uppercase() }

            val analysisBars = if (rawChartPayload.bars.size < 20 && timeframe.isIntraday) {
                (cachedAux ?: auxDef?.await())?.bars ?: rawChartPayload.bars
            } else {
                auxDef?.cancel()
                rawChartPayload.bars
            }

            val fetchedQuotes = quoteDef.await()
            val rawTvQuote = fetchedQuotes.firstOrNull {
                symbolsMatchLoose(it.symbol, it.exchange, cleanSymbol, targetEx) &&
                    (targetEx.isBlank() || it.exchange.equals(targetEx, ignoreCase = true))
            }
                ?: fetchedQuotes.firstOrNull {
                    symbolsMatchLoose(it.symbol, it.exchange, cleanSymbol, targetEx)
                }
                ?: scopedCached
                ?: yahooApi.fallbackQuoteFromChart(rawChartPayload)

            val chartRefPrice = rawChartPayload.regularMarketPrice.takeIf { it > 0.0 } ?: rawChartPayload.bars.last().close
            val priceDivergence = if (chartRefPrice > 0.0 && rawTvQuote.price > 0.0) {
                kotlin.math.abs(rawTvQuote.price - chartRefPrice) / chartRefPrice
            } else 0.0
            val tvQuote = (if (priceDivergence > 0.25) {
                yahooApi.fallbackQuoteFromChart(rawChartPayload)
            } else {
                rawTvQuote
            }).let { q ->
                val ac = detectAssetClass(cleanSymbol, q.exchange.ifBlank { targetEx }, sector = q.sector)
                val ticker = q.tvTicker.ifBlank { toCanonicalTvTicker(cleanSymbol, q.exchange.ifBlank { targetEx }, ac) }
                q.copy(
                    assetClass = ac,
                    tvTicker = ticker,
                    marketSessionStartSec = rawChartPayload.marketSessionStartSec,
                    marketSessionEndSec = rawChartPayload.marketSessionEndSec,
                    exchangeTimezoneName = rawChartPayload.exchangeTimezoneName
                )
            }.also {
                quoteCache[cleanSymbol] = it
                quoteCache[lookupSym] = it
                quoteCache[it.symbol.uppercase()] = it
                if (it.exchange.isNotBlank()) {
                    quoteCache["${lookupSym}_${it.exchange.uppercase()}"] = it
                }
            }

            // Sync active intraday or open-market candle's close/high/low with live TradingView quote when newer
            val isHigherTfActiveWindow = !timeframe.isIntraday && isExchangeMarketOpen(
                exchange = tvQuote.exchange.ifBlank { targetEx },
                symbol = cleanSymbol,
                assetClass = tvQuote.assetClass,
                sessionStartSec = tvQuote.marketSessionStartSec,
                sessionEndSec = tvQuote.marketSessionEndSec
            )
            val syncedBars = if ((timeframe.isIntraday || isHigherTfActiveWindow) &&
                rawChartPayload.bars.isNotEmpty() &&
                tvQuote.price > 0.0
            ) {
                val lastBar = rawChartPayload.bars.last()
                val relDiff = kotlin.math.abs(tvQuote.price - lastBar.close) / lastBar.close.coerceAtLeast(1e-7)
                if (relDiff in 1e-6..0.05) {
                    rawChartPayload.bars.dropLast(1) + lastBar.copy(
                        close = tvQuote.price,
                        high = maxOf(lastBar.high, tvQuote.price),
                        low = minOf(lastBar.low, tvQuote.price)
                    )
                } else rawChartPayload.bars
            } else rawChartPayload.bars
            val syncedAnalysisBars = if (analysisBars === rawChartPayload.bars) syncedBars else analysisBars

            val benchmarkSnapshot = benchmarkDef.await()
            computeBundle(
                cleanSymbol = cleanSymbol,
                targetEx = tvQuote.exchange.ifBlank { targetEx },
                tvQuote = tvQuote,
                chartBars = syncedBars,
                analysisBars = syncedAnalysisBars,
                timeframe = timeframe,
                precomputedBenchmark = benchmarkSnapshot
            )
        }
    }

    suspend fun recomputeAnalyticsForBars(
        bundle: StockIntelligenceBundle
    ): StockIntelligenceBundle = withContext(Dispatchers.Default) {
        val q = bundle.quote
        val curr = currencyFor(q.exchange, q.symbol)
        val tech = TechnicalIndicatorEngine.analyze(
            symbol = q.symbol,
            bars = bundle.bars,
            tvQuote = q,
            currencySymbol = curr,
            isIntraday = bundle.timeframe.isIntraday,
            exchange = q.exchange
        )
        val rl = RlTradingAgent.evaluatePolicy(
            symbol = q.symbol,
            bars = bundle.bars,
            analysis = tech
        )
        val benchmark = runCatching {
            fetchBenchmarkSnapshot(q.assetClass, q.exchange, q.symbol, resolveBenchmarkTimeframe(bundle.timeframe))
        }.getOrNull()
        val pred = PredictionEngine.predict(
            symbol = q.symbol,
            bars = bundle.bars,
            tech = tech,
            rl = rl,
            quote = q,
            currencySymbol = curr,
            benchmark = benchmark
        )
        bundle.copy(technicals = tech, rlPolicy = rl, prediction = pred)
    }

    fun observeRealtimeTicks(
        symbol: String,
        exchange: String,
        tvTicker: String,
        timeframe: ChartTimeframe
    ): Flow<RealtimeTickUpdate> {
        val assetClass = detectAssetClass(symbol, exchange)
        val resolvedTicker = tvTicker.ifBlank { toCanonicalTvTicker(symbol, exchange, assetClass) }
        return realtimeStream.observeRealtimeTicks(
            symbol = symbol.substringAfter(':'),
            exchange = exchange,
            tvTicker = resolvedTicker,
            timeframe = timeframe
        ) { sym, ex ->
            // Lightweight quote-only micro-poll fallback (zero heavy quant computation)
            val clean = sym.trim().uppercase().substringAfter(':')
            val prefEx = ex.trim().uppercase()
            val lookupTarget = if (prefEx.isNotBlank()) toCanonicalTvTicker(clean, prefEx, assetClass) else clean
            val tvList = runCatching {
                tradingViewApi.fetchQuotes(
                    listOf(lookupTarget, clean).distinct(),
                    if (prefEx.isNotBlank()) mapOf(clean to prefEx) else emptyMap()
                )
            }.getOrDefault(emptyList())
            val q = tvList.firstOrNull {
                symbolsMatchLoose(it.symbol, it.exchange, clean, prefEx) &&
                    (prefEx.isBlank() || it.exchange.equals(prefEx, ignoreCase = true))
            } ?: tvList.firstOrNull {
                symbolsMatchLoose(it.symbol, it.exchange, clean, prefEx)
            } ?: tvList.firstOrNull()
            if (q != null && q.price > 0.0) {
                quoteCache[clean] = q
                quoteCache[normalizeBaseTicker(clean)] = q
                quoteCache[q.symbol.uppercase()] = q
                if (q.exchange.isNotBlank()) {
                    val qEx = q.exchange.uppercase()
                    quoteCache["${clean}_$qEx"] = q
                    quoteCache["${normalizeBaseTicker(clean)}_$qEx"] = q
                    quoteCache["${q.symbol.uppercase()}_$qEx"] = q
                }
                RealtimeTickUpdate(
                    symbol = q.symbol.ifBlank { clean },
                    exchange = q.exchange.ifBlank { prefEx },
                    tvTicker = q.tvTicker.ifBlank { resolvedTicker },
                    price = q.price,
                    changePct = q.changePct,
                    bar = null,
                    volume = q.volume,
                    timestampMs = System.currentTimeMillis(),
                    source = "TV-POLL"
                )
            } else {
                val payload = runCatching { fetchBestChartPayload(clean, prefEx, timeframe) }.getOrNull()
                val last = payload?.bars?.lastOrNull()
                if (payload != null && payload.regularMarketPrice > 0.0) {
                    val chg = if (payload.previousClose > 0.0) {
                        ((payload.regularMarketPrice - payload.previousClose) / payload.previousClose) * 100.0
                    } else null
                    RealtimeTickUpdate(
                        symbol = clean,
                        exchange = payload.exchangeName.ifBlank { prefEx },
                        tvTicker = resolvedTicker,
                        price = payload.regularMarketPrice,
                        changePct = chg,
                        bar = last,
                        volume = last?.volume,
                        timestampMs = System.currentTimeMillis(),
                        source = "CHART-POLL"
                    )
                } else null
            }
        }
    }

    private suspend fun computeBundle(
        cleanSymbol: String,
        targetEx: String,
        tvQuote: TradingViewQuote,
        chartBars: List<OhlcvBar>,
        analysisBars: List<OhlcvBar>,
        timeframe: ChartTimeframe,
        precomputedBenchmark: BenchmarkSnapshot? = null
    ): StockIntelligenceBundle {
        val resolvedEx = tvQuote.exchange.ifBlank { targetEx }
        val curr = currencyFor(resolvedEx, cleanSymbol)
        val chartTechnicals = TechnicalIndicatorEngine.analyze(
            symbol = cleanSymbol,
            bars = chartBars,
            tvQuote = tvQuote,
            currencySymbol = curr,
            isIntraday = timeframe.isIntraday,
            exchange = resolvedEx
        )
        val deepTechnicals = if (analysisBars !== chartBars) {
            TechnicalIndicatorEngine.analyze(
                symbol = cleanSymbol,
                bars = analysisBars,
                tvQuote = tvQuote,
                currencySymbol = curr,
                isIntraday = false,
                exchange = resolvedEx
            )
        } else {
            chartTechnicals
        }

        val keepChartLevels = chartBars.size >= 15
        val mergedTechnicals = if (deepTechnicals === chartTechnicals) {
            chartTechnicals
        } else {
            chartTechnicals.copy(
                rsi14 = if (keepChartLevels) chartTechnicals.rsi14 else deepTechnicals.rsi14,
                macd = if (keepChartLevels) chartTechnicals.macd else deepTechnicals.macd,
                macdSignal = if (keepChartLevels) chartTechnicals.macdSignal else deepTechnicals.macdSignal,
                macdHistogram = if (keepChartLevels) chartTechnicals.macdHistogram else deepTechnicals.macdHistogram,
                ema50 = deepTechnicals.ema50,
                ema200 = deepTechnicals.ema200,
                sma50 = deepTechnicals.sma50,
                sma200 = deepTechnicals.sma200,
                adx14 = deepTechnicals.adx14,
                atr14 = if (keepChartLevels) chartTechnicals.atr14 else deepTechnicals.atr14,
                vwap = chartTechnicals.vwap,
                supertrend = chartTechnicals.supertrend,
                supertrendBullish = chartTechnicals.supertrendBullish,
                mfi14 = if (keepChartLevels) chartTechnicals.mfi14 else deepTechnicals.mfi14,
                cci20 = if (keepChartLevels) chartTechnicals.cci20 else deepTechnicals.cci20,
                williamsR14 = if (keepChartLevels) chartTechnicals.williamsR14 else deepTechnicals.williamsR14,
                obvTrendBullish = deepTechnicals.obvTrendBullish,
                obvChangePct = deepTechnicals.obvChangePct,
                pivotLevels = deepTechnicals.pivotLevels,
                fibLevels = chartTechnicals.fibLevels,
                entryZoneLow = if (keepChartLevels) chartTechnicals.entryZoneLow else deepTechnicals.entryZoneLow,
                entryZoneHigh = if (keepChartLevels) chartTechnicals.entryZoneHigh else deepTechnicals.entryZoneHigh,
                stopLossLevel = if (keepChartLevels) chartTechnicals.stopLossLevel else deepTechnicals.stopLossLevel,
                takeProfit1 = if (keepChartLevels) chartTechnicals.takeProfit1 else deepTechnicals.takeProfit1,
                takeProfit2 = if (keepChartLevels) chartTechnicals.takeProfit2 else deepTechnicals.takeProfit2,
                riskRewardRatio = if (keepChartLevels) chartTechnicals.riskRewardRatio else deepTechnicals.riskRewardRatio,
                compositeScore = deepTechnicals.compositeScore,
                signalTier = deepTechnicals.signalTier,
                breakdown = deepTechnicals.breakdown
            )
        }

        val effectiveBenchmarkTf = if (analysisBars !== chartBars) ChartTimeframe.Y1 else resolveBenchmarkTimeframe(timeframe)
        val benchmarkSnapshot = (if (analysisBars !== chartBars) null else precomputedBenchmark)
            ?: withTimeoutOrNull(900L) {
                runCatching { fetchBenchmarkSnapshot(tvQuote.assetClass, targetEx, cleanSymbol, effectiveBenchmarkTf) }.getOrNull()
            }

        val rlPolicy = RlTradingAgent.evaluatePolicy(
            symbol = cleanSymbol,
            bars = analysisBars,
            analysis = deepTechnicals
        )

        val analysisTech = if (analysisBars !== chartBars) deepTechnicals else mergedTechnicals
        val prediction = PredictionEngine.predict(
            symbol = cleanSymbol,
            bars = analysisBars,
            tech = analysisTech,
            rl = rlPolicy,
            quote = tvQuote,
            currencySymbol = curr,
            benchmark = benchmarkSnapshot
        )

        return StockIntelligenceBundle(
            quote = tvQuote,
            bars = chartBars,
            technicals = mergedTechnicals,
            rlPolicy = rlPolicy,
            prediction = prediction,
            timeframe = timeframe
        )
    }

    private fun resolveBenchmarkTimeframe(timeframe: ChartTimeframe): ChartTimeframe = when (timeframe) {
        ChartTimeframe.Y5, ChartTimeframe.MAX -> ChartTimeframe.Y5
        ChartTimeframe.Y1, ChartTimeframe.M6, ChartTimeframe.YTD -> ChartTimeframe.Y1
        ChartTimeframe.M1, ChartTimeframe.M3 -> ChartTimeframe.M3
        else -> timeframe
    }

    private suspend fun fetchBenchmarkSnapshot(
        assetClass: AssetClass,
        exchange: String,
        symbol: String,
        timeframe: ChartTimeframe = ChartTimeframe.M3
    ): BenchmarkSnapshot? = withContext(Dispatchers.IO) {
        val isIndia = isIndianStock(exchange, symbol)
        val cleanBare = symbol.trim().uppercase().substringAfter(':')
        val isBtc = cleanBare == "BTC" || cleanBare == "BTCUSD" || cleanBare == "BTCUSDT" || cleanBare == "BTC-USD"
        val baseKey = when {
            assetClass == AssetClass.CRYPTO && isBtc -> "CRYPTO_BTC_ETH"
            assetClass == AssetClass.CRYPTO -> "CRYPTO_BTC"
            assetClass == AssetClass.FOREX -> "FX_DXY"
            assetClass == AssetClass.COMMODITIES -> "CMDTY_DXY"
            isIndia -> "INDIA"
            else -> "US"
        }
        val benchTf = resolveBenchmarkTimeframe(timeframe)
        val cacheKey = "${baseKey}_${benchTf.label}"
        val now = System.currentTimeMillis()
        val ttlMs = if (benchTf.isIntraday) 20_000L else 120_000L
        benchmarkCache[cacheKey]?.takeIf { now - it.first < ttlMs }?.let { return@withContext it.second }

        val benchSym = when (baseKey) {
            "CRYPTO_BTC_ETH" -> "ETH-USD"
            "CRYPTO_BTC" -> "BTC-USD"
            "FX_DXY", "CMDTY_DXY" -> "DXY"
            "INDIA" -> "^NSEI"
            else -> "^GSPC"
        }
        val vixSym = when {
            isIndia -> "^INDIAVIX"
            else -> "^VIX"
        }

        coroutineScope {
            val benchDef = async {
                try {
                    fetchBestChartPayload(benchSym, "", benchTf)
                } catch (_: Exception) {
                    null
                }
            }
            val vixDef = async {
                try {
                    yahooApi.fetchHistoricalChart(vixSym, "", ChartTimeframe.M1)
                } catch (_: Exception) {
                    null
                }
            }
            val benchPayload = benchDef.await() ?: return@coroutineScope null
            val vixPayload = vixDef.await()
            val benchBars = benchPayload.bars
            val benchChg = if (benchBars.size >= 2 && benchBars[benchBars.lastIndex - 1].close > 0.0) {
                val prev = benchBars[benchBars.lastIndex - 1].close
                ((benchBars.last().close - prev) / prev) * 100.0
            } else 0.0
            val vixBars = vixPayload?.bars.orEmpty()
            val vixLvl = vixPayload?.regularMarketPrice?.takeIf { it > 0.0 } ?: vixBars.lastOrNull()?.close
            val vixChg = if (vixBars.size >= 2 && vixBars[vixBars.lastIndex - 1].close > 0.0 && vixLvl != null) {
                val prevV = vixBars[vixBars.lastIndex - 1].close
                ((vixLvl - prevV) / prevV) * 100.0
            } else null

            BenchmarkSnapshot(
                benchmarkSymbol = benchSym,
                benchmarkBars = benchBars,
                benchmarkChangePct = benchChg,
                vixSymbol = vixSym,
                vixLevel = vixLvl,
                vixChangePct = vixChg
            ).also { benchmarkCache[cacheKey] = now to it }
        }
    }

    suspend fun scanIntradaySetups(
        symbols: List<Pair<String, String>>,
        timeframe: ChartTimeframe = ChartTimeframe.MIN5,
        quotesMap: Map<String, TradingViewQuote> = emptyMap(),
        forceRefresh: Boolean = true
    ): List<IntradayScanSetup> = withContext(Dispatchers.IO) {
        val defaultUniverse = listOf(
            "BTCUSDT" to "BINANCE",
            "XAUUSD" to "OANDA",
            "EURUSD" to "FX",
            "ES1!" to "CME_MINI",
            "RELIANCE" to "NSE",
            "TCS" to "NSE",
            "NVDA" to "NASDAQ",
            "TSLA" to "NASDAQ",
            "CL1!" to "NYMEX",
            "NIFTY" to "NSE"
        )
        val targets = (symbols + defaultUniverse)
            .map { it.first.trim().uppercase() to it.second.trim().uppercase() }
            .filter { it.first.isNotBlank() }
            .distinctBy { it.first.substringAfter(':').removeSuffix(".NS").removeSuffix(".BO") }
            .take(10)

        val scanTf = if (timeframe.isIntraday) timeframe else ChartTimeframe.MIN5
        val now = System.currentTimeMillis()
        val quotesBySym = quotesMap.toMutableMap()

        val needQuoteSyms = targets.filter { (sym, ex) ->
            findMatchingQuote(quotesBySym, sym, ex) == null
        }.map { it.first }
        if (needQuoteSyms.isNotEmpty()) {
            val prefEx = targets.filter { it.second.isNotBlank() }.associate { it.first to it.second }
            try {
                quotesBySym.putAll(getQuotesForSymbols(needQuoteSyms, prefEx))
            } catch (_: Exception) {
            }
        }

        coroutineScope {
            targets.take(8).map { (sym, ex) ->
                async {
                    withTimeoutOrNull(4_800L) {
                        try {
                            val bare = normalizeBaseTicker(sym)
                            val quote = findMatchingQuote(quotesBySym, sym, ex)
                                ?: findMatchingQuote(quoteCache, sym, ex)
                            val resolvedEx = ex.ifBlank { quote?.exchange.orEmpty() }
                            val cacheKey = "${sym}_${resolvedEx}_${scanTf.label}"
                            val payload = if (!forceRefresh) {
                                chartCache[cacheKey]?.takeIf { now - it.first < 2_500L }?.second
                            } else {
                                null
                            } ?: fetchBestChartPayload(sym, resolvedEx, scanTf).also {
                                chartCache[cacheKey] = now to it
                            }
                            IntradayScannerEngine.evaluateTicker(
                                symbol = bare,
                                exchange = resolvedEx.ifBlank { payload.exchangeName },
                                companyName = quote?.companyName ?: bare,
                                timeframe = scanTf,
                                bars = payload.bars,
                                quote = quote
                            )
                        } catch (e: Exception) {
                            Log.w(TAG, "Intraday scan skipped $sym: ${e.message}")
                            null
                        }
                    }
                }
            }.mapNotNull { it.await() }
        }.sortedWith(
            compareByDescending<IntradayScanSetup> { it.signalLabel.startsWith("STRONG") }
                .thenByDescending { it.confluenceScore }
        )
    }

    companion object {
        private const val TAG = "MarketDataRepo"
    }
}
