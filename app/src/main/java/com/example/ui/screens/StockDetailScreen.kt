package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AiForecastResult
import com.example.data.model.AssetClass
import com.example.data.model.ChartTimeframe
import com.example.data.model.OscillatorType
import com.example.data.model.TimeframeCategory
import com.example.data.model.UiState
import com.example.data.model.formatAssetNumber
import com.example.data.model.formatSignalTimestamp
import com.example.data.model.watchlistSymbolsMatch
import com.example.data.remote.currencyFor
import com.example.quant.StrongPredictionResult
import com.example.quant.TradeSuggestion
import com.example.ui.components.AddRiskAlertDialog
import com.example.ui.components.ChartPatternRecognitionCard
import com.example.ui.components.CompactMultiAiComparisonStrip
import com.example.ui.components.CompactPillTab
import com.example.ui.components.ErrorCard
import com.example.ui.components.InstitutionalQuantEdgeCard
import com.example.ui.components.InteractivePositionCalculatorCard
import com.example.ui.components.KeyLevelsAndPivotsCard
import com.example.ui.components.LoadingCard
import com.example.ui.components.OscillatorSubChart
import com.example.ui.components.PriceCandlestickChart
import com.example.ui.components.RlActionBadge
import com.example.ui.components.SentimentBar
import com.example.ui.components.SignalBadge
import com.example.ui.components.TerminalPullToRefreshBox
import com.example.ui.components.TerminalSectionHeader
import com.example.ui.components.TerminalSegmentedTabBar
import com.example.ui.components.TrailingStopAndVolatilityCard
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AiCyanDim
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralDim
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldDim
import com.example.ui.theme.MonoNumericLarge
import com.example.ui.theme.MonoNumericMedium
import com.example.ui.theme.MonoNumericSmall
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RiskAmber
import com.example.ui.theme.RiskAmberDim
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ChartDisplayPrefs
import com.example.ui.viewmodel.TradePulseViewModel
import com.example.worker.AlertMonitorScheduler
import java.util.Locale

private enum class DetailWorkspaceTab(val label: String) {
    SIGNALS("Signals"),
    TECHNICALS("Technicals"),
    QUANT_AI("Quant & AI"),
    TOOLS("Risk Tools")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockDetailScreen(
    viewModel: TradePulseViewModel,
    onBack: () -> Unit,
    onOpenAiLab: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val selectedSymbol by viewModel.selectedSymbol.collectAsStateWithLifecycle()
    val selectedTimeframe by viewModel.selectedTimeframe.collectAsStateWithLifecycle()
    val intelState by viewModel.stockIntelligenceState.collectAsStateWithLifecycle()
    val forecastState by viewModel.aiForecastState.collectAsStateWithLifecycle()
    val watchlistUi by viewModel.watchlistState.collectAsStateWithLifecycle()
    val riskProfile by viewModel.riskProfileState.collectAsStateWithLifecycle()
    val isLiveStreaming by viewModel.isLiveChartEnabled.collectAsStateWithLifecycle()
    val lastUpdatedMs by viewModel.lastChartUpdatedMs.collectAsStateWithLifecycle()
    val isChartLoading by viewModel.isChartLoading.collectAsStateWithLifecycle()
    val isDetailRefreshing by viewModel.isDetailRefreshing.collectAsStateWithLifecycle()
    val chartPrefs by viewModel.chartPrefs.collectAsStateWithLifecycle()
    val selectedChartBarIdx by viewModel.selectedChartBarIdx.collectAsStateWithLifecycle()
    val chartVisibleStart by viewModel.chartVisibleStart.collectAsStateWithLifecycle()
    val chartVisibleCount by viewModel.chartVisibleCount.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        viewModel.setDetailChartActive(true)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumedForLiveChart()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setDetailChartActive(false)
        }
    }

    var selectedCategory by remember { mutableStateOf(TimeframeCategory.ALL) }
    var activeDetailTab by remember { mutableStateOf(DetailWorkspaceTab.SIGNALS) }
    var showIndicatorsPanel by remember { mutableStateOf(false) }

    var customPrefillAlertStop by remember { mutableStateOf<Double?>(null) }
    var showAlertDialog by remember { mutableStateOf(false) }

    val quoteExchange = (intelState as? UiState.Success)?.data?.quote?.exchange.orEmpty()
    val inWatchlist = remember(watchlistUi, selectedSymbol, quoteExchange) {
        (watchlistUi as? UiState.Success)?.data?.any {
            watchlistSymbolsMatch(it.symbol, it.exchange, selectedSymbol, quoteExchange)
        } == true
    }

    TerminalPullToRefreshBox(
        isRefreshing = isDetailRefreshing,
        onRefresh = { viewModel.pullRefreshStockTelemetry() },
        modifier = Modifier
            .fillMaxSize()
            .testTag("stock_detail_pull_to_refresh"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Sleek Top Navigation Bar
            item {
                val quote = (intelState as? UiState.Success)?.data?.quote
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = selectedSymbol,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                if (quote != null && quote.exchange.isNotBlank()) {
                                    Surface(
                                        color = TerminalSurfaceElevated,
                                        shape = RoundedCornerShape(5.dp)
                                    ) {
                                        Text(
                                            text = quote.exchange,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (quote != null) {
                                Text(
                                    text = quote.companyName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.openFullScreenChart() },
                            modifier = Modifier.testTag("detail_expand_chart_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = "Open Full-Screen TradingView Terminal",
                                tint = AiCyan
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.toggleWatchlist(
                                    symbol = selectedSymbol,
                                    exchange = quote?.exchange.orEmpty(),
                                    companyName = quote?.companyName ?: selectedSymbol,
                                    sector = quote?.sector ?: "Equities"
                                )
                            }
                        ) {
                            Icon(
                                imageVector = if (inWatchlist) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Toggle Watchlist",
                                tint = if (inWatchlist) RiskAmber else TextSecondary
                            )
                        }
                        IconButton(onClick = {
                            customPrefillAlertStop = (intelState as? UiState.Success)?.data?.technicals?.stopLossLevel
                            showAlertDialog = true
                        }) {
                            Icon(Icons.Filled.AddAlert, contentDescription = "Add Risk Alert", tint = RiskAmber)
                        }
                    }
                }
            }

            when (val state = intelState) {
                is UiState.Loading -> {
                    item {
                        SingleLineTimeframeBar(
                            selectedCategory = selectedCategory,
                            selectedTimeframe = selectedTimeframe,
                            isChartLoading = true,
                            onSelectCategory = { selectedCategory = it },
                            onSelectTimeframe = { viewModel.selectTimeframe(it) }
                        )
                    }
                    item { LoadingCard("Fetching high-fidelity historical OHLCV & computing indicators...") }
                }
                is UiState.Error -> {
                    item {
                        SingleLineTimeframeBar(
                            selectedCategory = selectedCategory,
                            selectedTimeframe = selectedTimeframe,
                            isChartLoading = isChartLoading,
                            onSelectCategory = { selectedCategory = it },
                            onSelectTimeframe = { viewModel.selectTimeframe(it) }
                        )
                    }
                    item { ErrorCard(state.message, onRetry = { viewModel.loadStockIntelligence(forceRefresh = true) }) }
                }
                is UiState.Success -> {
                    val bundle = state.data
                    val q = bundle.quote
                    val tech = bundle.technicals
                    val rl = bundle.rlPolicy
                    val pred = bundle.prediction
                    val isUp = q.changePct >= 0.0
                    val currency = currencyFor(q.exchange, q.symbol)
                    val aiForecast = (forecastState as? UiState.Success)?.data
                    val predictedUp = if (aiForecast != null) {
                        aiForecast.projectedTargetBase >= q.price
                    } else {
                        pred.isUp
                    }

                    // 2. Crisp Executive Price & Bias Header
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                            border = BorderStroke(1.dp, TerminalBorder),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "$currency${formatAssetNumber(q.price, q.exchange, q.symbol, withThousands = true)}",
                                                style = MonoNumericLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Surface(
                                                color = if (isUp) BullEmeraldDim else BearCoralDim,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = String.format(Locale.US, "%+.2f%%", q.changePct),
                                                    style = MonoNumericSmall,
                                                    color = if (isUp) BullEmerald else BearCoral,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${q.sector} • ${bundle.timeframe.useCase}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (q.assetClass != AssetClass.STOCKS) {
                                                Surface(color = AiCyanDim, shape = RoundedCornerShape(4.dp)) {
                                                    Text(
                                                        text = q.assetClass.shortBadge,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = AiCyan,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        SignalBadge(tech.signalTier)
                                        RlActionBadge(rl.optimalAction)
                                    }
                                }
                                SentimentBar(score = q.sentimentScore, label = q.sentimentLabel)
                            }
                        }
                    }

                    // 3. Unified Single-Row Timeframe Selector (Chart sits immediately above the fold!)
                    item {
                        SingleLineTimeframeBar(
                            selectedCategory = selectedCategory,
                            selectedTimeframe = selectedTimeframe,
                            isChartLoading = isChartLoading,
                            onSelectCategory = { selectedCategory = it },
                            onSelectTimeframe = { tf -> viewModel.selectTimeframe(tf) }
                        )
                    }

                    // 4. Real-Time Interactive Candlestick Chart + Compact Indicators & Oscillator Strip
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PriceCandlestickChart(
                                bars = bundle.bars,
                                technicals = tech,
                                currencySymbol = currency,
                                exchangeHint = q.exchange,
                                timeframe = bundle.timeframe,
                                predictedUp = predictedUp,
                                showBollinger = chartPrefs.showBollinger,
                                showVwap = chartPrefs.showVwap,
                                showSupertrend = chartPrefs.showSupertrend,
                                showFibonacci = chartPrefs.showFibonacci,
                                showTrendlines = chartPrefs.showTrendlines,
                                showAutoPatterns = chartPrefs.showAutoPatterns,
                                showIchimoku = chartPrefs.showIchimoku,
                                showVolumeProfile = chartPrefs.showVolumeProfile,
                                showSmartMoney = chartPrefs.showSmartMoney,
                                showBuySellMarkers = chartPrefs.showBuySellMarkers,
                                showTradeLevels = true,
                                isLiveStreaming = isLiveStreaming,
                                lastUpdatedMs = lastUpdatedMs,
                                onToggleLiveStreaming = { viewModel.toggleLiveChart() },
                                onManualRefresh = { viewModel.loadStockIntelligence(forceRefresh = true) },
                                selectedIndex = selectedChartBarIdx,
                                onSelectedIndexChange = { viewModel.setSelectedChartBarIdx(it) },
                                onViewportChanged = { start, count ->
                                    viewModel.setChartViewport(start, count)
                                },
                                onOpenFullChart = { viewModel.openFullScreenChart() },
                                marketSessionStartSec = q.marketSessionStartSec,
                                marketSessionEndSec = q.marketSessionEndSec,
                                exchangeTimezoneName = q.exchangeTimezoneName
                            )

                            CompactChartToolbarAndDrawer(
                                chartPrefs = chartPrefs,
                                showDrawer = showIndicatorsPanel,
                                onToggleDrawer = { showIndicatorsPanel = !showIndicatorsPanel },
                                onUpdatePrefs = { viewModel.updateChartPrefs(it) }
                            )

                            OscillatorSubChart(
                                technicals = tech,
                                oscillatorType = chartPrefs.selectedOscillator,
                                hasForecastGap = predictedUp != null,
                                visibleStartIndex = chartVisibleStart,
                                visibleCount = chartVisibleCount,
                                selectedIndex = selectedChartBarIdx,
                                compactTerminalMode = false,
                                exchange = q.exchange,
                                symbol = q.symbol
                            )
                        }
                    }

                    // 5. Organized 4-Tab Workspace Below Chart
                    item {
                        TerminalSegmentedTabBar(
                            items = DetailWorkspaceTab.entries,
                            selectedItem = activeDetailTab,
                            labelFor = { it.label },
                            onSelect = { activeDetailTab = it },
                            tagPrefix = "detail_tab"
                        )
                    }

                    when (activeDetailTab) {
                        DetailWorkspaceTab.SIGNALS -> {
                            item {
                                DirectionPredictionCard(
                                    currency = currency,
                                    currentPrice = q.price,
                                    predictedUp = predictedUp,
                                    prediction = pred,
                                    aiForecast = aiForecast,
                                    aiError = (forecastState as? UiState.Error)?.message,
                                    isAiLoading = forecastState is UiState.Loading,
                                    exchange = q.exchange,
                                    symbol = q.symbol,
                                    onVerifyWithAi = { viewModel.runAiForecast() },
                                    onExpandChart = { viewModel.openFullScreenChart() },
                                    onSetStopLossAlert = {
                                        customPrefillAlertStop = pred.stopLossPrice
                                        showAlertDialog = true
                                    }
                                )
                            }

                            item {
                                PrecisionEntryExitCard(currency = currency, tech = tech, exchange = q.exchange)
                            }

                            if (tech.tradeMarkers.isNotEmpty()) {
                                item {
                                    ChartSignalHistoryCard(
                                        currency = currency,
                                        markers = tech.tradeMarkers,
                                        isIntraday = selectedTimeframe.isIntraday,
                                        exchange = q.exchange,
                                        symbol = q.symbol,
                                        exchangeTimezoneName = q.exchangeTimezoneName,
                                        selectedBarIndex = selectedChartBarIdx,
                                        onSelectMarker = { barIdx -> viewModel.setSelectedChartBarIdx(barIdx) }
                                    )
                                }
                            }
                        }

                        DetailWorkspaceTab.TECHNICALS -> {
                            tech.structureAnalysis?.let { structure ->
                                item {
                                    ChartPatternRecognitionCard(
                                        currency = currency,
                                        structure = structure,
                                        exchange = q.exchange,
                                        symbol = q.symbol
                                    )
                                }
                            }

                            item {
                                MultiIndicatorConfluenceCard(tech = tech)
                            }
                        }

                        DetailWorkspaceTab.QUANT_AI -> {
                            pred.institutionalReport?.let { instReport ->
                                item {
                                    InstitutionalQuantEdgeCard(
                                        currency = currency,
                                        report = instReport,
                                        exchange = q.exchange,
                                        symbol = q.symbol
                                    )
                                }
                            }

                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                                    border = BorderStroke(1.dp, AiCyan.copy(alpha = 0.45f)),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        TerminalSectionHeader(
                                            title = "Multi-AI Ensemble Consensus",
                                            subtitle = "Compare specialist AI strategists & technical quant targets"
                                        )
                                        if (aiForecast != null) {
                                            CompactMultiAiComparisonStrip(
                                                forecast = aiForecast,
                                                currencySymbol = currency,
                                                currentPrice = q.price,
                                                exchange = q.exchange
                                            )
                                        }
                                        val aiErr = (forecastState as? UiState.Error)?.message
                                        if (!aiErr.isNullOrBlank()) {
                                            ErrorCard(
                                                message = aiErr,
                                                onRetry = { viewModel.runAiForecast() }
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { viewModel.runAiForecast() },
                                                enabled = forecastState !is UiState.Loading,
                                                border = BorderStroke(1.dp, AiCyan),
                                                modifier = Modifier.weight(1f).height(48.dp)
                                            ) {
                                                if (forecastState is UiState.Loading) {
                                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = AiCyan, strokeWidth = 2.dp)
                                                } else {
                                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AiCyan, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.size(6.dp))
                                                    Text(if (aiForecast != null) "Re-Run AI" else "Run AI Verify", color = AiCyan)
                                                }
                                            }
                                            Button(
                                                onClick = onOpenAiLab,
                                                colors = ButtonDefaults.buttonColors(containerColor = AiCyan, contentColor = ObsidianBg),
                                                modifier = Modifier.weight(1f).height(48.dp)
                                            ) {
                                                Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.size(6.dp))
                                                Text("AI & RL Lab", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        DetailWorkspaceTab.TOOLS -> {
                            item {
                                InteractivePositionCalculatorCard(
                                    symbol = q.symbol,
                                    currencySymbol = currency,
                                    defaultCapital = riskProfile.accountCapital,
                                    defaultRiskPct = riskProfile.defaultRiskPerTradePct,
                                    technicals = tech,
                                    exchange = q.exchange,
                                    onApplyToPositionEditor = { entry, stopLoss, target, shares ->
                                        viewModel.addPosition(
                                            symbol = q.symbol,
                                            exchange = q.exchange,
                                            companyName = q.companyName,
                                            shares = shares,
                                            avgEntryPrice = entry,
                                            stopLossPrice = stopLoss,
                                            takeProfitPrice = target,
                                            maxRiskPercent = riskProfile.defaultRiskPerTradePct,
                                            notes = "From ${bundle.timeframe.label} R:R Planner"
                                        )
                                    }
                                )
                            }

                            item {
                                KeyLevelsAndPivotsCard(
                                    currencySymbol = currency,
                                    technicals = tech,
                                    exchange = q.exchange
                                )
                            }

                            item {
                                TrailingStopAndVolatilityCard(
                                    currencySymbol = currency,
                                    technicals = tech,
                                    exchange = q.exchange
                                )
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    if (showAlertDialog) {
        val bundle = (intelState as? UiState.Success)?.data
        AddRiskAlertDialog(
            prefillSymbol = selectedSymbol,
            prefillExchange = bundle?.quote?.exchange.orEmpty(),
            prefillPrice = bundle?.quote?.price,
            prefillStopLoss = customPrefillAlertStop ?: bundle?.technicals?.stopLossLevel,
            onDismiss = { showAlertDialog = false },
            onSave = { sym, type, threshold, notes ->
                viewModel.addRiskAlert(sym, type, threshold, notes)
                AlertMonitorScheduler.runImmediateCheck(context, forceNotify = false)
                showAlertDialog = false
            }
        )
    }
}

@Composable
private fun SingleLineTimeframeBar(
    selectedCategory: TimeframeCategory,
    selectedTimeframe: ChartTimeframe,
    isChartLoading: Boolean,
    onSelectCategory: (TimeframeCategory) -> Unit,
    onSelectTimeframe: (ChartTimeframe) -> Unit
) {
    var showCategoryMenu by remember { mutableStateOf(false) }
    val visibleTimeframes = remember(selectedCategory, selectedTimeframe) {
        if (selectedCategory == TimeframeCategory.ALL) {
            ChartTimeframe.entries
        } else {
            ChartTimeframe.entries.filter { it.category == selectedCategory || it == selectedTimeframe }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                val filtered = selectedCategory != TimeframeCategory.ALL
                Surface(
                    color = if (filtered) AiCyanDim else TerminalSurfaceElevated,
                    border = BorderStroke(1.dp, if (filtered) AiCyan.copy(alpha = 0.7f) else TerminalBorder),
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { showCategoryMenu = true }
                        .testTag("tf_category_menu_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = selectedCategory.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (filtered) AiCyan else TextSecondary,
                            fontWeight = if (filtered) FontWeight.Bold else FontWeight.Medium
                        )
                        Icon(
                            imageVector = Icons.Filled.ExpandMore,
                            contentDescription = "Timeframe Category",
                            tint = if (filtered) AiCyan else TextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showCategoryMenu,
                    onDismissRequest = { showCategoryMenu = false },
                    modifier = Modifier.background(TerminalSurfaceElevated)
                ) {
                    TimeframeCategory.entries.forEach { cat ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = cat.label,
                                    fontWeight = if (selectedCategory == cat) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedCategory == cat) AiCyan else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                onSelectCategory(cat)
                                showCategoryMenu = false
                            },
                            modifier = Modifier.testTag("tf_category_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleTimeframes.forEach { tf ->
                    CompactPillTab(
                        label = tf.label,
                        selected = selectedTimeframe == tf,
                        onClick = { onSelectTimeframe(tf) },
                        modifier = Modifier.testTag("timeframe_${tf.name.lowercase()}")
                    )
                }
            }
        }
        if (isChartLoading) {
            LinearProgressIndicator(
                color = AiCyan,
                trackColor = TerminalSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactChartToolbarAndDrawer(
    chartPrefs: ChartDisplayPrefs,
    showDrawer: Boolean,
    onToggleDrawer: () -> Unit,
    onUpdatePrefs: ((ChartDisplayPrefs) -> ChartDisplayPrefs) -> Unit
) {
    val activeOverlayCount = remember(chartPrefs) {
        listOf(
            chartPrefs.showBuySellMarkers,
            chartPrefs.showTrendlines,
            chartPrefs.showAutoPatterns,
            chartPrefs.showFibonacci,
            chartPrefs.showSupertrend,
            chartPrefs.showVwap,
            chartPrefs.showBollinger,
            chartPrefs.showVolumeProfile,
            chartPrefs.showIchimoku,
            chartPrefs.showSmartMoney
        ).count { it }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (showDrawer) AiCyanDim else TerminalSurfaceElevated,
                border = BorderStroke(1.dp, if (showDrawer) AiCyan.copy(alpha = 0.7f) else TerminalBorder),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(9.dp))
                    .clickable(onClick = onToggleDrawer)
                    .testTag("toggle_indicators_panel_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Layers,
                        contentDescription = "Chart Indicators",
                        tint = if (showDrawer) AiCyan else RiskAmber,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Indicators ($activeOverlayCount)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (showDrawer) AiCyan else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = if (showDrawer) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OscillatorType.entries.forEach { osc ->
                    CompactPillTab(
                        label = osc.label,
                        selected = chartPrefs.selectedOscillator == osc,
                        onClick = { onUpdatePrefs { it.copy(selectedOscillator = osc) } },
                        accentColor = if (osc.isPremium) RiskAmber else AiCyan,
                        accentContainer = if (osc.isPremium) RiskAmberDim else AiCyanDim,
                        modifier = Modifier.testTag("osc_${osc.name.lowercase()}")
                    )
                }
            }
        }

        AnimatedVisibility(visible = showDrawer) {
            Card(
                colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                border = BorderStroke(1.dp, TerminalBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "STRUCTURE & SIGNALS",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactPillTab(
                            label = "Buy/Sell Marks",
                            selected = chartPrefs.showBuySellMarkers,
                            onClick = { onUpdatePrefs { it.copy(showBuySellMarkers = !it.showBuySellMarkers) } },
                            accentColor = BullEmerald,
                            accentContainer = BullEmeraldDim,
                            modifier = Modifier.testTag("toggle_buy_sell_markers")
                        )
                        CompactPillTab(
                            label = "Auto Trendlines",
                            selected = chartPrefs.showTrendlines,
                            onClick = { onUpdatePrefs { it.copy(showTrendlines = !it.showTrendlines) } },
                            accentColor = BullEmerald,
                            accentContainer = BullEmeraldDim,
                            modifier = Modifier.testTag("toggle_auto_trendlines")
                        )
                        CompactPillTab(
                            label = "Patterns + Odds",
                            selected = chartPrefs.showAutoPatterns,
                            onClick = { onUpdatePrefs { it.copy(showAutoPatterns = !it.showAutoPatterns) } },
                            modifier = Modifier.testTag("toggle_auto_patterns")
                        )
                        CompactPillTab(
                            label = "Auto Fibonacci",
                            selected = chartPrefs.showFibonacci,
                            onClick = { onUpdatePrefs { it.copy(showFibonacci = !it.showFibonacci) } },
                            accentColor = RiskAmber,
                            accentContainer = RiskAmberDim,
                            modifier = Modifier.testTag("toggle_auto_fib")
                        )
                    }

                    Text(
                        text = "TREND & VOLATILITY OVERLAYS",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactPillTab(
                            label = "Supertrend",
                            selected = chartPrefs.showSupertrend,
                            onClick = { onUpdatePrefs { it.copy(showSupertrend = !it.showSupertrend) } }
                        )
                        CompactPillTab(
                            label = "VWAP",
                            selected = chartPrefs.showVwap,
                            onClick = { onUpdatePrefs { it.copy(showVwap = !it.showVwap) } }
                        )
                        CompactPillTab(
                            label = "Bollinger",
                            selected = chartPrefs.showBollinger,
                            onClick = { onUpdatePrefs { it.copy(showBollinger = !it.showBollinger) } }
                        )
                    }

                    Text(
                        text = "PRO INSTITUTIONAL SUITE",
                        style = MaterialTheme.typography.labelSmall,
                        color = RiskAmber,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactPillTab(
                            label = "Volume Profile (VPVR)",
                            selected = chartPrefs.showVolumeProfile,
                            onClick = { onUpdatePrefs { it.copy(showVolumeProfile = !it.showVolumeProfile) } },
                            accentColor = RiskAmber,
                            accentContainer = RiskAmberDim,
                            modifier = Modifier.testTag("toggle_pro_vpvr")
                        )
                        CompactPillTab(
                            label = "Ichimoku Cloud",
                            selected = chartPrefs.showIchimoku,
                            onClick = { onUpdatePrefs { it.copy(showIchimoku = !it.showIchimoku) } },
                            accentColor = RiskAmber,
                            accentContainer = RiskAmberDim,
                            modifier = Modifier.testTag("toggle_pro_ichimoku")
                        )
                        CompactPillTab(
                            label = "Smart Money FVG/OB",
                            selected = chartPrefs.showSmartMoney,
                            onClick = { onUpdatePrefs { it.copy(showSmartMoney = !it.showSmartMoney) } },
                            accentColor = RiskAmber,
                            accentContainer = RiskAmberDim,
                            modifier = Modifier.testTag("toggle_pro_smc")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrecisionEntryExitCard(
    currency: String,
    tech: com.example.data.model.TechnicalAnalysisResult,
    exchange: String = ""
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalSurface),
        border = BorderStroke(1.dp, TerminalBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Precision Entry & Exit Levels", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "R:R 1:${fmt(tech.riskRewardRatio)}",
                    style = MonoNumericSmall,
                    color = AiCyan
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TradeLevelBox(
                    label = "ENTRY ZONE",
                    value = "$currency${fmt(tech.entryZoneLow, exchange, tech.symbol)}–$currency${fmt(tech.entryZoneHigh, exchange, tech.symbol)}",
                    color = AiCyan,
                    modifier = Modifier.weight(1f)
                )
                TradeLevelBox(
                    label = "STOP-LOSS",
                    value = "$currency${fmt(tech.stopLossLevel, exchange, tech.symbol)}",
                    color = BearCoral,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TradeLevelBox(
                    label = "TAKE PROFIT 1",
                    value = "$currency${fmt(tech.takeProfit1, exchange, tech.symbol)}",
                    color = BullEmerald,
                    modifier = Modifier.weight(1f)
                )
                TradeLevelBox(
                    label = "TAKE PROFIT 2",
                    value = "$currency${fmt(tech.takeProfit2, exchange, tech.symbol)}",
                    color = BullEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MultiIndicatorConfluenceCard(
    tech: com.example.data.model.TechnicalAnalysisResult
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalSurface),
        border = BorderStroke(1.dp, TerminalBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Multi-Indicator Confluence", style = MaterialTheme.typography.titleMedium)
                Surface(
                    color = AiCyanDim,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "${tech.compositeScore}/100",
                        style = MonoNumericSmall,
                        color = AiCyan,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            tech.breakdown.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(TerminalSurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            item.stance,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (item.bullish) {
                                true -> BullEmerald
                                false -> BearCoral
                                null -> TextSecondary
                            }
                        )
                    }
                    Text(
                        item.valueFormatted,
                        style = MonoNumericSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectionPredictionCard(
    currency: String,
    currentPrice: Double,
    predictedUp: Boolean,
    prediction: StrongPredictionResult,
    aiForecast: AiForecastResult?,
    aiError: String? = null,
    isAiLoading: Boolean,
    exchange: String = "",
    symbol: String = "",
    onVerifyWithAi: () -> Unit,
    onExpandChart: () -> Unit,
    onSetStopLossAlert: () -> Unit
) {
    val safePrice = currentPrice.coerceAtLeast(1e-7)
    val dirColor = if (predictedUp) BullEmerald else BearCoral
    val dirBg = if (predictedUp) BullEmeraldDim.copy(alpha = 0.45f) else BearCoralDim.copy(alpha = 0.45f)
    val stopLossDistPct = ((prediction.stopLossPrice - safePrice) / safePrice) * 100.0
    val target7d = aiForecast?.projectedTargetBase ?: prediction.target7d
    val target7dDistPct = ((target7d - safePrice) / safePrice) * 100.0
    val target30dDistPct = ((prediction.target30d - safePrice) / safePrice) * 100.0
    val dirProb = if (predictedUp) prediction.upProbabilityPct else (100 - prediction.upProbabilityPct)

    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalSurface),
        border = BorderStroke(1.dp, dirColor.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chart_prediction_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = dirBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, dirColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (predictedUp) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                            contentDescription = if (predictedUp) "Predicted Up" else "Predicted Down",
                            tint = dirColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${prediction.direction.label} ($dirProb% PROB)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = dirColor
                        )
                    }
                }

                TextButton(
                    onClick = onExpandChart,
                    modifier = Modifier.testTag("expand_chart_text_button")
                ) {
                    Icon(Icons.Filled.Fullscreen, contentDescription = null, tint = AiCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Full Chart", color = AiCyan)
                }
            }

            Surface(
                color = AiCyanDim.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, AiCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("SUGGESTED PLAY • CONVICTION ${prediction.convictionScore}/100", style = MaterialTheme.typography.labelSmall, color = AiCyan)
                    Text(prediction.primaryAction, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(prediction.headlineSummary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }

            Surface(
                color = BullEmeraldDim.copy(alpha = 0.28f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BullEmerald.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("WHEN TO BUY (CHART ENTRY)", style = MaterialTheme.typography.labelSmall, color = BullEmerald, fontWeight = FontWeight.Bold)
                        if (prediction.buyNowRecommended) {
                            Surface(color = BullEmerald.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "BUY ZONE ACTIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BullEmerald,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(prediction.whenToBuy, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            Surface(
                color = BearCoralDim.copy(alpha = 0.22f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("WHEN TO SELL (TAKE-PROFIT / EXIT)", style = MaterialTheme.typography.labelSmall, color = RiskAmber, fontWeight = FontWeight.Bold)
                    Text(prediction.whenToSell, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TerminalSurfaceElevated)
                        .padding(10.dp)
                ) {
                    Text(if (aiForecast != null) "AI TARGET" else "7D TARGET", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text(
                        text = "$currency${fmt(target7d, exchange, symbol)} (${String.format(Locale.US, "%+.1f%%", target7dDistPct)})",
                        style = MonoNumericSmall,
                        color = dirColor
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TerminalSurfaceElevated)
                        .padding(10.dp)
                ) {
                    Text("30D HORIZON", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text(
                        text = "$currency${fmt(prediction.target30d, exchange, symbol)} (${String.format(Locale.US, "%+.1f%%", target30dDistPct)})",
                        style = MonoNumericSmall,
                        color = AiCyan
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BearCoralDim.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = BearCoral, modifier = Modifier.size(18.dp))
                    Column {
                        Text("PROTECTIVE STOP-LOSS", style = MaterialTheme.typography.labelSmall, color = BearCoral)
                        Text(
                            text = "$currency${fmt(prediction.stopLossPrice, exchange, symbol)} (${String.format(Locale.US, "%.1f%%", stopLossDistPct)})",
                            style = MonoNumericMedium,
                            color = BearCoral,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                TextButton(
                    onClick = onSetStopLossAlert,
                    modifier = Modifier.testTag("set_stop_loss_alert_button")
                ) {
                    Icon(Icons.Filled.AddAlert, contentDescription = null, tint = RiskAmber, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Set Alert", color = RiskAmber)
                }
            }

            if (prediction.suggestions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    prediction.suggestions.forEach { sug ->
                        SuggestionRow(sug)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (aiForecast != null) {
                        "Multi-AI Consensus: ${aiForecast.consensusVerdict.ifBlank { aiForecast.shortTermBias }} (${aiForecast.confidencePercent}%)"
                    } else {
                        "Verify confluence with Multi-AI specialist ensemble"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onVerifyWithAi,
                    enabled = !isAiLoading,
                    border = BorderStroke(1.dp, AiCyan.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("verify_ai_prediction_button")
                ) {
                    if (isAiLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), color = AiCyan, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AiCyan, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(if (aiForecast != null) "Re-Run AI" else "AI Verify", color = AiCyan, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (aiForecast != null) {
                CompactMultiAiComparisonStrip(
                    forecast = aiForecast,
                    currencySymbol = currency,
                    currentPrice = currentPrice,
                    exchange = exchange
                )
            }

            if (!aiError.isNullOrBlank()) {
                ErrorCard(
                    message = aiError,
                    onRetry = onVerifyWithAi
                )
            }
        }
    }
}

@Composable
private fun SuggestionRow(suggestion: TradeSuggestion) {
    val badgeColor = when (suggestion.bullish) {
        true -> BullEmerald
        false -> BearCoral
        null -> RiskAmber
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TerminalSurfaceElevated)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(suggestion.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Surface(
                color = badgeColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = suggestion.actionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Text(suggestion.detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}

@Composable
private fun ChartSignalHistoryCard(
    currency: String,
    markers: List<com.example.data.model.ChartTradeMarker>,
    isIntraday: Boolean,
    exchange: String = "",
    symbol: String = "",
    exchangeTimezoneName: String = "",
    selectedBarIndex: Int? = null,
    onSelectMarker: ((Int) -> Unit)? = null
) {
    val recent = remember(markers) { markers.takeLast(6).reversed() }

    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalSurface),
        border = BorderStroke(1.dp, TerminalBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chart_signal_history_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Confluence Buy & Sell Signals",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Tap to inspect on chart",
                    style = MaterialTheme.typography.labelSmall,
                    color = AiCyan
                )
            }
            recent.forEach { marker ->
                val color = if (marker.isBuy) BullEmerald else BearCoral
                val bg = if (marker.isBuy) BullEmeraldDim else BearCoralDim
                val dateStr = formatSignalTimestamp(
                    timestampSec = marker.timestampSec,
                    isIntraday = isIntraday,
                    exchange = exchange,
                    symbol = symbol,
                    exchangeTimezoneName = exchangeTimezoneName
                )
                val isSelected = selectedBarIndex == marker.barIndex
                val labelText = when {
                    marker.isBuy && marker.isStrong -> "STRONG BUY"
                    marker.isBuy -> "BUY"
                    marker.isStrong -> "STRONG SELL"
                    else -> "SELL"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) color.copy(alpha = 0.14f) else TerminalSurfaceElevated
                        )
                        .let { mod ->
                            if (onSelectMarker != null) {
                                mod.clickable { onSelectMarker(marker.barIndex) }
                            } else mod
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = bg,
                            border = if (marker.isStrong) BorderStroke(1.dp, color.copy(alpha = 0.7f)) else null,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.labelSmall,
                                color = color,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = marker.reason,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val levelsSummary = buildString {
                                append(dateStr)
                                append(" • Score ${marker.score}/100")
                                marker.stopLossPrice?.let { append(" • SL $currency${fmt(it, exchange, symbol)}") }
                                marker.targetPrice?.let { append(" • TP $currency${fmt(it, exchange, symbol)}") }
                            }
                            Text(
                                text = levelsSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                    Text(
                        text = "$currency${fmt(marker.price, exchange, symbol)}",
                        style = MonoNumericSmall,
                        color = color,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun TradeLevelBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(TerminalSurfaceElevated)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(value, style = MonoNumericMedium, color = color)
    }
}

private fun fmt(v: Double, exchange: String = "", symbol: String = ""): String =
    formatAssetNumber(v, exchange = exchange, symbol = symbol)
