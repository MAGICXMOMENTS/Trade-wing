package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.model.AiForecastResult
import com.example.data.model.AlertType
import com.example.data.model.ChartCandleStyle
import com.example.data.model.ChartDrawingTool
import com.example.data.model.ChartHorizontalDrawing
import com.example.data.model.ChartPositionOverlay
import com.example.data.model.ChartTimeframe
import com.example.data.model.ChartTrendDrawing
import com.example.data.model.OscillatorType
import com.example.data.model.RiskProfile
import com.example.data.model.WatchlistStock
import com.example.data.model.computePositionShares
import com.example.data.model.formatAssetNumber
import com.example.data.remote.StockIntelligenceBundle
import com.example.data.remote.currencyFor
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AiCyanDim
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralDim
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldDim
import com.example.ui.theme.MonoNumericSmall
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RiskAmber
import com.example.ui.theme.RiskAmberDim
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VwapViolet
import java.util.Locale
import kotlin.math.abs

private val QuickTerminalTickers = listOf(
    "NVDA" to "NASDAQ",
    "AAPL" to "NASDAQ",
    "TSLA" to "NASDAQ",
    "SPY" to "AMEX",
    "BTCUSDT" to "BINANCE",
    "ETHUSDT" to "BINANCE",
    "SOLUSDT" to "BINANCE",
    "EURUSD" to "FX",
    "USDINR" to "FX_IDC",
    "XAUUSD" to "OANDA",
    "USOIL" to "TVC",
    "ES1!" to "CME_MINI",
    "NQ1!" to "CME_MINI",
    "GC1!" to "COMEX",
    "CL1!" to "NYMEX",
    "NIFTY" to "NSE",
    "RELIANCE" to "NSE",
    "TCS" to "NSE"
)

@Composable
fun FullScreenTradingViewTerminal(
    bundle: StockIntelligenceBundle,
    selectedTimeframe: ChartTimeframe,
    aiForecast: AiForecastResult?,
    isAiLoading: Boolean,
    riskProfile: RiskProfile,
    watchlist: List<WatchlistStock>,
    isLiveStreaming: Boolean,
    lastUpdatedMs: Long,
    showBuySellMarkers: Boolean,
    onToggleBuySellMarkers: () -> Unit,
    showTrendlines: Boolean,
    onToggleTrendlines: () -> Unit,
    showAutoPatterns: Boolean,
    onToggleAutoPatterns: () -> Unit,
    showFibonacci: Boolean,
    onToggleFibonacci: () -> Unit,
    showSupertrend: Boolean,
    onToggleSupertrend: () -> Unit,
    showVwap: Boolean,
    onToggleVwap: () -> Unit,
    showBollinger: Boolean,
    onToggleBollinger: () -> Unit,
    showVolumeProfile: Boolean,
    onToggleVolumeProfile: () -> Unit,
    showIchimoku: Boolean,
    onToggleIchimoku: () -> Unit,
    showSmartMoney: Boolean,
    onToggleSmartMoney: () -> Unit,
    selectedOscillator: OscillatorType,
    onSelectOscillator: (OscillatorType) -> Unit,
    selectedChartBarIdx: Int?,
    onSelectedChartBarIdxChange: (Int?) -> Unit,
    chartVisibleStart: Int,
    chartVisibleCount: Int?,
    onViewportChanged: (Int, Int) -> Unit,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onSelectSymbol: (symbol: String, exchange: String) -> Unit,
    onToggleLiveStreaming: () -> Unit,
    onManualRefresh: () -> Unit,
    onRunAiVerify: () -> Unit,
    onOpenAlertDialog: (prefillPrice: Double?) -> Unit,
    onQuickCreateAlert: (symbol: String, alertType: AlertType, threshold: Double, notes: String) -> Unit,
    onAddTrackedPosition: (symbol: String, exchange: String, companyName: String, shares: Double, entry: Double, stopLoss: Double, target: Double, riskPct: Double) -> Unit,
    isChartLoading: Boolean = false,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current
    var orientationOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val isLandscapeMode = orientationOverride ?: (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    val isCompactHeight = configuration.screenHeightDp < 480

    LaunchedEffect(activity, orientationOverride, isLandscapeMode) {
        val act = activity ?: return@LaunchedEffect
        runCatching {
            act.requestedOrientation = when (orientationOverride) {
                true -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                false -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                null -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            val window = act.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (isLandscapeMode) {
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    DisposableEffect(activity) {
        onDispose {
            val act = activity ?: return@onDispose
            runCatching {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val window = act.window
                if (window != null) {
                    WindowCompat.getInsetsController(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    val q = bundle.quote
    val tech = bundle.technicals
    val pred = bundle.prediction
    val currency = currencyFor(q.exchange, q.symbol)
    val predictedUp = if (aiForecast != null) aiForecast.projectedTargetBase >= q.price else pred.isUp

    // Pro Terminal Chart Settings & Tools State
    var candleStyle by remember { mutableStateOf(ChartCandleStyle.CANDLES) }
    var isLogScale by remember { mutableStateOf(false) }
    var showVolumeBars by remember { mutableStateOf(true) }
    var showEma9AndSma200 by remember { mutableStateOf(true) }
    var showOscillatorPane by remember { mutableStateOf(true) }
    var showDrawingToolsBar by remember { mutableStateOf(false) }
    var showIndicatorsDrawer by remember { mutableStateOf(false) }
    var showSymbolSwitcher by remember { mutableStateOf(false) }
    var activeDrawingTool by remember { mutableStateOf(ChartDrawingTool.CURSOR_PAN) }
    var drawingHint by remember(q.symbol, q.exchange, bundle.timeframe) { mutableStateOf<String?>(null) }
    var activeDockTab by remember { mutableStateOf(ProDockTab.MAX_CHART) }
    var showLandscapeDockBar by remember { mutableStateOf(false) }

    // Interactive Drawings per symbol+timeframe
    val drawingScopeKey = "${q.symbol}_${bundle.timeframe.name}"
    val horizontalDrawings = remember(q.symbol) { mutableStateListOf<ChartHorizontalDrawing>() }
    val trendDrawings = remember(drawingScopeKey) { mutableStateListOf<ChartTrendDrawing>() }
    var nextDrawingId by remember { mutableLongStateOf(1L) }

    // Live Trade R:R Planner State synced with Chart Long/Short Risk Box
    var showPositionBoxOnChart by remember { mutableStateOf(false) }
    var plannerIsLong by remember(q.symbol, q.exchange, bundle.timeframe) { mutableStateOf(predictedUp) }
    var capitalText by remember(q.symbol, riskProfile.accountCapital) {
        mutableStateOf(String.format(Locale.US, "%.0f", riskProfile.accountCapital.coerceAtLeast(1000.0)))
    }
    var riskPctText by remember(q.symbol, riskProfile.defaultRiskPerTradePct) {
        mutableStateOf(String.format(Locale.US, "%.1f", riskProfile.defaultRiskPerTradePct.coerceIn(0.2, 10.0)))
    }
    val initialRiskDist = abs(tech.currentPrice - tech.stopLossLevel)
        .coerceAtLeast(tech.atr14 * 1.2)
        .coerceAtLeast(tech.currentPrice * 0.002)
    val initialRewardDist = abs(tech.takeProfit1 - tech.currentPrice)
        .coerceAtLeast(initialRiskDist * 1.5)
    var entryText by remember(q.symbol, q.exchange, bundle.timeframe) {
        mutableStateOf(formatAssetNumber(tech.currentPrice, q.exchange, q.symbol))
    }
    var stopLossText by remember(q.symbol, q.exchange, bundle.timeframe) {
        val sl = if (predictedUp) {
            if (tech.stopLossLevel > 0.0 && tech.stopLossLevel < tech.currentPrice) tech.stopLossLevel
            else (tech.currentPrice - initialRiskDist).coerceAtLeast(1e-7)
        } else {
            if (tech.stopLossLevel > tech.currentPrice) tech.stopLossLevel
            else tech.currentPrice + initialRiskDist
        }
        mutableStateOf(formatAssetNumber(sl, q.exchange, q.symbol))
    }
    var targetText by remember(q.symbol, q.exchange, bundle.timeframe) {
        val tp = if (predictedUp) {
            if (tech.takeProfit1 > tech.currentPrice) tech.takeProfit1
            else tech.currentPrice + initialRewardDist
        } else {
            if (tech.takeProfit1 > 0.0 && tech.takeProfit1 < tech.currentPrice) tech.takeProfit1
            else (tech.currentPrice - initialRewardDist).coerceAtLeast(1e-7)
        }
        mutableStateOf(formatAssetNumber(tp, q.exchange, q.symbol))
    }

    fun togglePlannerDirection(isLong: Boolean) {
        val ent = (entryText.toDoubleOrNull() ?: tech.currentPrice).coerceAtLeast(1e-7)
        val curSl = stopLossText.toDoubleOrNull() ?: tech.stopLossLevel
        val curTp = targetText.toDoubleOrNull() ?: tech.takeProfit1
        val riskDist = abs(ent - curSl).coerceAtLeast(tech.atr14 * 0.8).coerceAtLeast(ent * 0.002)
        val rewardDist = abs(curTp - ent).coerceAtLeast(riskDist * 1.5)
        if (isLong != plannerIsLong || (isLong && (curSl >= ent || curTp <= ent)) || (!isLong && (curSl <= ent || curTp >= ent))) {
            stopLossText = formatAssetNumber(
                if (isLong) (ent - riskDist).coerceAtLeast(1e-7) else ent + riskDist,
                q.exchange,
                q.symbol
            )
            targetText = formatAssetNumber(
                if (isLong) ent + rewardDist else (ent - rewardDist).coerceAtLeast(1e-7),
                q.exchange,
                q.symbol
            )
        }
        plannerIsLong = isLong
        showPositionBoxOnChart = true
        if (activeDrawingTool == ChartDrawingTool.LONG_POSITION || activeDrawingTool == ChartDrawingTool.SHORT_POSITION) {
            activeDrawingTool = if (isLong) ChartDrawingTool.LONG_POSITION else ChartDrawingTool.SHORT_POSITION
        }
    }

    val livePositionOverlay = remember(
        showPositionBoxOnChart,
        activeDrawingTool,
        plannerIsLong,
        capitalText,
        riskPctText,
        entryText,
        stopLossText,
        targetText,
        tech.currentPrice,
        tech.stopLossLevel,
        tech.takeProfit1
    ) {
        val showBox = showPositionBoxOnChart ||
            activeDrawingTool == ChartDrawingTool.LONG_POSITION ||
            activeDrawingTool == ChartDrawingTool.SHORT_POSITION
        if (!showBox) null
        else {
            val cap = capitalText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: riskProfile.accountCapital
            val rPct = riskPctText.toDoubleOrNull()?.coerceIn(0.1, 25.0) ?: riskProfile.defaultRiskPerTradePct
            val ent = entryText.toDoubleOrNull()?.coerceAtLeast(1e-7) ?: tech.currentPrice
            val sl = stopLossText.toDoubleOrNull()?.coerceAtLeast(1e-7) ?: tech.stopLossLevel
            val tp = targetText.toDoubleOrNull()?.coerceAtLeast(1e-7) ?: tech.takeProfit1
            val rps = abs(ent - sl).coerceAtLeast((ent * 0.0001).coerceAtLeast(1e-7))
            val rewPs = abs(tp - ent).coerceAtLeast((ent * 0.0001).coerceAtLeast(1e-7))
            val sh = computePositionShares(cap * (rPct / 100.0), rps)
            ChartPositionOverlay(
                isLong = plannerIsLong,
                entryPrice = ent,
                stopLossPrice = sl,
                targetPrice = tp,
                shares = sh,
                riskCash = sh * rps,
                rewardCash = sh * rewPs
            )
        }
    }

    val quickTickers = remember(watchlist, q.symbol, q.exchange) {
        val combined = LinkedHashMap<String, String>()
        combined[q.symbol.uppercase()] = q.exchange
        watchlist.forEach { combined.putIfAbsent(it.symbol.uppercase(), it.exchange) }
        QuickTerminalTickers.forEach { (sym, ex) -> combined.putIfAbsent(sym, ex) }
        combined.entries.map { it.key to it.value }
    }

    Surface(
        color = ObsidianBg,
        modifier = Modifier
            .fillMaxSize()
            .testTag("full_screen_trading_terminal")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 8.dp, vertical = if (isCompactHeight) 2.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 3.dp else 5.dp)
        ) {
                // 1. TradingView Top Bar (Symbol Switcher, Quote, Direction Pill, Panels, Rotate, Alert, Close)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = TerminalSurface,
                        border = BorderStroke(1.dp, TerminalBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showSymbolSwitcher = !showSymbolSwitcher }
                            .testTag("fullscreen_symbol_switcher")
                    ) {
                        if (isCompactHeight) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "${q.symbol} • ${q.exchange.ifBlank { "US" }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.ExpandMore,
                                        contentDescription = "Switch symbol",
                                        tint = AiCyan,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Text(
                                    text = "$currency${formatAssetNumber(q.price, q.exchange, q.symbol, withThousands = true)} (${String.format(Locale.US, "%+.2f%%", q.changePct)})",
                                    style = MonoNumericSmall,
                                    color = if (q.changePct >= 0.0) BullEmerald else BearCoral,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = if (predictedUp) BullEmeraldDim else BearCoralDim,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (predictedUp) "UP ▲" else "DOWN ▼",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (predictedUp) BullEmerald else BearCoral,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "${q.symbol} • ${q.exchange.ifBlank { "US" }}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.ExpandMore,
                                            contentDescription = "Switch symbol",
                                            tint = AiCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = "$currency${formatAssetNumber(q.price, q.exchange, q.symbol, withThousands = true)} (${String.format(Locale.US, "%+.2f%%", q.changePct)})  •  SL $currency${formatAssetNumber(tech.stopLossLevel, q.exchange, q.symbol)}",
                                        style = MonoNumericSmall,
                                        color = if (q.changePct >= 0.0) BullEmerald else BearCoral,
                                        maxLines = 1
                                    )
                                }
                                Surface(
                                    color = if (predictedUp) BullEmeraldDim else BearCoralDim,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (predictedUp) "UP ▲" else "DOWN ▼",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (predictedUp) BullEmerald else BearCoral,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isCompactHeight) {
                            ToolActionChip(
                                label = if (activeDockTab == ProDockTab.MAX_CHART) "Panels" else activeDockTab.label,
                                icon = Icons.Filled.Layers,
                                selected = showLandscapeDockBar || activeDockTab != ProDockTab.MAX_CHART,
                                accentColor = AiCyan,
                                onClick = { showLandscapeDockBar = !showLandscapeDockBar },
                                modifier = Modifier.testTag("fullscreen_landscape_panels_toggle")
                            )
                        }
                        IconButton(
                            onClick = { orientationOverride = !isLandscapeMode },
                            modifier = Modifier.size(48.dp).testTag("fullscreen_rotate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ScreenRotation,
                                contentDescription = if (isLandscapeMode) "Switch to Portrait" else "Rotate to Landscape",
                                tint = if (isLandscapeMode) AiCyan else TextSecondary
                            )
                        }
                        IconButton(
                            onClick = { onOpenAlertDialog(tech.stopLossLevel) },
                            modifier = Modifier.size(48.dp).testTag("fullscreen_alert_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddAlert,
                                contentDescription = "Create Price or Stop Alert",
                                tint = RiskAmber
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp).testTag("close_full_chart_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close Full-Screen Chart")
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

                // Expandable Quick Watchlist / Ticker Switcher inside Full-Screen Terminal
                AnimatedVisibility(visible = showSymbolSwitcher) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickTickers.forEach { (sym, exch) ->
                            val isCurr = sym.equals(q.symbol, ignoreCase = true)
                            FilterChip(
                                selected = isCurr,
                                onClick = {
                                    onSelectSymbol(sym, exch)
                                    showSymbolSwitcher = false
                                },
                                label = { Text(if (exch == "NSE") "$sym (NSE)" else sym) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AiCyanDim,
                                    selectedLabelColor = AiCyan
                                )
                            )
                        }
                    }
                }

                val hasActiveDrawing = activeDrawingTool != ChartDrawingTool.CURSOR_PAN ||
                    horizontalDrawings.isNotEmpty() || trendDrawings.isNotEmpty() || showPositionBoxOnChart

                if (isCompactHeight) {
                    // Unified single-line Timeframes + Pro Chart Tools strip in compact landscape
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChartTimeframe.entries.forEach { tf ->
                            val selected = selectedTimeframe == tf
                            Surface(
                                color = if (selected) AiCyanDim else TerminalSurface,
                                border = BorderStroke(1.dp, if (selected) AiCyan.copy(alpha = 0.7f) else TerminalBorder),
                                shape = RoundedCornerShape(7.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable { onSelectTimeframe(tf) }
                                    .testTag("fs_tf_${tf.name.lowercase()}")
                            ) {
                                Text(
                                    text = tf.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) AiCyan else TextSecondary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .size(width = 1.dp, height = 18.dp)
                                .background(TerminalBorder)
                        )
                        ToolActionChip(
                            label = if (activeDrawingTool != ChartDrawingTool.CURSOR_PAN) activeDrawingTool.label else "Draw",
                            icon = Icons.Filled.Timeline,
                            selected = showDrawingToolsBar || hasActiveDrawing,
                            accentColor = AiCyan,
                            onClick = { showDrawingToolsBar = !showDrawingToolsBar },
                            modifier = Modifier.testTag("fullscreen_draw_tools_toggle")
                        )
                        ToolActionChip(
                            label = "fx",
                            icon = Icons.Filled.Layers,
                            selected = showIndicatorsDrawer,
                            accentColor = RiskAmber,
                            onClick = { showIndicatorsDrawer = !showIndicatorsDrawer },
                            modifier = Modifier.testTag("fullscreen_indicators_toggle")
                        )
                        ToolActionChip(
                            label = candleStyle.shortLabel,
                            icon = Icons.AutoMirrored.Filled.ShowChart,
                            selected = candleStyle != ChartCandleStyle.CANDLES,
                            accentColor = RiskAmber,
                            onClick = {
                                val entries = ChartCandleStyle.entries
                                candleStyle = entries[(entries.indexOf(candleStyle) + 1) % entries.size]
                            },
                            modifier = Modifier.testTag("fullscreen_style_toggle")
                        )
                        ToolActionChip(
                            label = "LOG",
                            icon = Icons.Filled.BarChart,
                            selected = isLogScale,
                            accentColor = AiCyan,
                            onClick = { isLogScale = !isLogScale },
                            modifier = Modifier.testTag("fullscreen_log_toggle")
                        )
                        ToolActionChip(
                            label = "VOL",
                            icon = Icons.Filled.BarChart,
                            selected = showVolumeBars,
                            accentColor = BullEmerald,
                            onClick = { showVolumeBars = !showVolumeBars },
                            modifier = Modifier.testTag("fullscreen_vol_toggle")
                        )
                        ToolActionChip(
                            label = "OSC",
                            icon = Icons.AutoMirrored.Filled.ShowChart,
                            selected = showOscillatorPane,
                            accentColor = VwapViolet,
                            onClick = { showOscillatorPane = !showOscillatorPane },
                            modifier = Modifier.testTag("fullscreen_osc_toggle")
                        )
                    }
                } else {
                    // 2. Compact TradingView Timeframe + Candle Style + Scale Toolbar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChartTimeframe.entries.forEach { tf ->
                            val selected = selectedTimeframe == tf
                            Surface(
                                color = if (selected) AiCyanDim else TerminalSurface,
                                border = BorderStroke(1.dp, if (selected) AiCyan.copy(alpha = 0.7f) else TerminalBorder),
                                shape = RoundedCornerShape(7.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable { onSelectTimeframe(tf) }
                                    .testTag("fs_tf_${tf.name.lowercase()}")
                            ) {
                                Text(
                                    text = tf.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) AiCyan else TextSecondary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // 3. Clean Pro Chart Controls (Drawings Drawer, Indicators, Style, Log, Volume, Oscillator)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ToolActionChip(
                            label = if (activeDrawingTool != ChartDrawingTool.CURSOR_PAN) activeDrawingTool.label else "Draw Tools",
                            icon = Icons.Filled.Timeline,
                            selected = showDrawingToolsBar || hasActiveDrawing,
                            accentColor = AiCyan,
                            onClick = { showDrawingToolsBar = !showDrawingToolsBar },
                            modifier = Modifier.testTag("fullscreen_draw_tools_toggle")
                        )
                        ToolActionChip(
                            label = "fx Indicators",
                            icon = Icons.Filled.Layers,
                            selected = showIndicatorsDrawer,
                            accentColor = RiskAmber,
                            onClick = { showIndicatorsDrawer = !showIndicatorsDrawer },
                            modifier = Modifier.testTag("fullscreen_indicators_toggle")
                        )
                        ToolActionChip(
                            label = candleStyle.shortLabel,
                            icon = Icons.AutoMirrored.Filled.ShowChart,
                            selected = candleStyle != ChartCandleStyle.CANDLES,
                            accentColor = RiskAmber,
                            onClick = {
                                val entries = ChartCandleStyle.entries
                                candleStyle = entries[(entries.indexOf(candleStyle) + 1) % entries.size]
                            },
                            modifier = Modifier.testTag("fullscreen_style_toggle")
                        )
                        ToolActionChip(
                            label = "LOG",
                            icon = Icons.Filled.BarChart,
                            selected = isLogScale,
                            accentColor = AiCyan,
                            onClick = { isLogScale = !isLogScale },
                            modifier = Modifier.testTag("fullscreen_log_toggle")
                        )
                        ToolActionChip(
                            label = "VOL",
                            icon = Icons.Filled.BarChart,
                            selected = showVolumeBars,
                            accentColor = BullEmerald,
                            onClick = { showVolumeBars = !showVolumeBars },
                            modifier = Modifier.testTag("fullscreen_vol_toggle")
                        )
                        ToolActionChip(
                            label = "OSC",
                            icon = Icons.AutoMirrored.Filled.ShowChart,
                            selected = showOscillatorPane,
                            accentColor = VwapViolet,
                            onClick = { showOscillatorPane = !showOscillatorPane },
                            modifier = Modifier.testTag("fullscreen_osc_toggle")
                        )
                    }
                }

                // Expandable Drawing & R:R Tool Rail
                AnimatedVisibility(visible = showDrawingToolsBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(TerminalSurface)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ToolActionChip(
                            label = "Pan",
                            icon = Icons.Filled.OpenWith,
                            selected = activeDrawingTool == ChartDrawingTool.CURSOR_PAN,
                            onClick = { activeDrawingTool = ChartDrawingTool.CURSOR_PAN },
                            modifier = Modifier.testTag("tool_pan")
                        )
                        ToolActionChip(
                            label = "Crosshair",
                            icon = Icons.Filled.MyLocation,
                            selected = activeDrawingTool == ChartDrawingTool.CROSSHAIR,
                            onClick = { activeDrawingTool = ChartDrawingTool.CROSSHAIR },
                            modifier = Modifier.testTag("tool_crosshair")
                        )
                        ToolActionChip(
                            label = "Measure",
                            icon = Icons.Filled.Straighten,
                            selected = activeDrawingTool == ChartDrawingTool.RULER_MEASURE,
                            onClick = {
                                activeDrawingTool = if (activeDrawingTool == ChartDrawingTool.RULER_MEASURE) {
                                    ChartDrawingTool.CURSOR_PAN
                                } else ChartDrawingTool.RULER_MEASURE
                            },
                            modifier = Modifier.testTag("tool_measure")
                        )
                        ToolActionChip(
                            label = "H-Line",
                            icon = Icons.Filled.HorizontalRule,
                            selected = activeDrawingTool == ChartDrawingTool.HORIZONTAL_LINE,
                            onClick = {
                                activeDrawingTool = if (activeDrawingTool == ChartDrawingTool.HORIZONTAL_LINE) {
                                    ChartDrawingTool.CURSOR_PAN
                                } else ChartDrawingTool.HORIZONTAL_LINE
                            },
                            modifier = Modifier.testTag("tool_hline")
                        )
                        ToolActionChip(
                            label = "Trendline",
                            icon = Icons.Filled.Timeline,
                            selected = activeDrawingTool == ChartDrawingTool.TRENDLINE,
                            onClick = {
                                activeDrawingTool = if (activeDrawingTool == ChartDrawingTool.TRENDLINE) {
                                    ChartDrawingTool.CURSOR_PAN
                                } else ChartDrawingTool.TRENDLINE
                            },
                            modifier = Modifier.testTag("tool_trendline")
                        )
                        ToolActionChip(
                            label = "Long R:R",
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            selected = activeDrawingTool == ChartDrawingTool.LONG_POSITION || (showPositionBoxOnChart && plannerIsLong),
                            accentColor = BullEmerald,
                            onClick = {
                                plannerIsLong = true
                                val defaultRisk = abs(tech.currentPrice - tech.stopLossLevel).coerceAtLeast(tech.atr14 * 1.4)
                                entryText = formatAssetNumber(tech.currentPrice, q.exchange, q.symbol)
                                stopLossText = formatAssetNumber((tech.currentPrice - defaultRisk).coerceAtLeast(1e-7), q.exchange, q.symbol)
                                targetText = formatAssetNumber(tech.currentPrice + defaultRisk * 2.0, q.exchange, q.symbol)
                                showPositionBoxOnChart = true
                                activeDrawingTool = ChartDrawingTool.LONG_POSITION
                            },
                            modifier = Modifier.testTag("tool_long_rr")
                        )
                        ToolActionChip(
                            label = "Short R:R",
                            icon = Icons.AutoMirrored.Filled.TrendingDown,
                            selected = activeDrawingTool == ChartDrawingTool.SHORT_POSITION || (showPositionBoxOnChart && !plannerIsLong),
                            accentColor = BearCoral,
                            onClick = {
                                plannerIsLong = false
                                val defaultRisk = tech.atr14.coerceAtLeast(tech.currentPrice * 0.015)
                                entryText = formatAssetNumber(tech.currentPrice, q.exchange, q.symbol)
                                stopLossText = formatAssetNumber(tech.currentPrice + defaultRisk * 1.5, q.exchange, q.symbol)
                                targetText = formatAssetNumber((tech.currentPrice - defaultRisk * 3.0).coerceAtLeast(1e-7), q.exchange, q.symbol)
                                showPositionBoxOnChart = true
                                activeDrawingTool = ChartDrawingTool.SHORT_POSITION
                            },
                            modifier = Modifier.testTag("tool_short_rr")
                        )
                        if (horizontalDrawings.isNotEmpty() || trendDrawings.isNotEmpty() || showPositionBoxOnChart) {
                            ToolActionChip(
                                label = "Undo",
                                icon = Icons.AutoMirrored.Filled.Undo,
                                selected = false,
                                onClick = {
                                    when {
                                        trendDrawings.isNotEmpty() -> trendDrawings.removeAt(trendDrawings.lastIndex)
                                        horizontalDrawings.isNotEmpty() -> horizontalDrawings.removeAt(horizontalDrawings.lastIndex)
                                        showPositionBoxOnChart -> showPositionBoxOnChart = false
                                    }
                                }
                            )
                            ToolActionChip(
                                label = "Clear",
                                icon = Icons.Filled.DeleteSweep,
                                selected = false,
                                accentColor = BearCoral,
                                onClick = {
                                    horizontalDrawings.clear()
                                    trendDrawings.clear()
                                    showPositionBoxOnChart = false
                                    activeDrawingTool = ChartDrawingTool.CURSOR_PAN
                                }
                            )
                        }
                    }
                }

                // Contextual Active Tool Hint + Quick Alert from Last H-Line
                val latestHLine = horizontalDrawings.lastOrNull()
                if (drawingHint != null || latestHLine != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(TerminalSurfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = drawingHint ?: "Level @ $currency${formatAssetNumber(latestHLine!!.price, q.exchange, q.symbol)} placed",
                            style = MaterialTheme.typography.labelSmall,
                            color = AiCyan,
                            modifier = Modifier.weight(1f)
                        )
                        if (latestHLine != null) {
                            Surface(
                                color = RiskAmberDim,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        val alertType = if (latestHLine.price >= q.price) AlertType.TAKE_PROFIT else AlertType.STOP_LOSS
                                        onQuickCreateAlert(
                                            q.symbol,
                                            alertType,
                                            latestHLine.price,
                                            "Chart H-Line Level"
                                        )
                                    }
                            ) {
                                Text(
                                    text = "Alert @ $currency${formatAssetNumber(latestHLine.price, q.exchange, q.symbol)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskAmber,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                // Expandable Indicators & PRO Suite Drawer
                AnimatedVisibility(visible = showIndicatorsDrawer) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(TerminalSurface)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(selected = showBuySellMarkers, onClick = onToggleBuySellMarkers, label = { Text("Buy/Sell Marks") })
                            FilterChip(selected = showTrendlines, onClick = onToggleTrendlines, label = { Text("Auto Trendlines") })
                            FilterChip(selected = showAutoPatterns, onClick = onToggleAutoPatterns, label = { Text("Patterns + Odds") })
                            FilterChip(selected = showFibonacci, onClick = onToggleFibonacci, label = { Text("Auto Fib") })
                            FilterChip(selected = showSupertrend, onClick = onToggleSupertrend, label = { Text("Supertrend") })
                            FilterChip(selected = showVwap, onClick = onToggleVwap, label = { Text("VWAP") })
                            FilterChip(selected = showBollinger, onClick = onToggleBollinger, label = { Text("Bollinger") })
                            FilterChip(selected = showEma9AndSma200, onClick = { showEma9AndSma200 = !showEma9AndSma200 }, label = { Text("EMA9 / SMA200") })
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = showVolumeProfile,
                                onClick = onToggleVolumeProfile,
                                label = { Text("PRO: VPVR") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RiskAmberDim, selectedLabelColor = RiskAmber)
                            )
                            FilterChip(
                                selected = showIchimoku,
                                onClick = onToggleIchimoku,
                                label = { Text("PRO: Ichimoku") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RiskAmberDim, selectedLabelColor = RiskAmber)
                            )
                            FilterChip(
                                selected = showSmartMoney,
                                onClick = onToggleSmartMoney,
                                label = { Text("PRO: Smart Money FVG/OB") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RiskAmberDim, selectedLabelColor = RiskAmber)
                            )
                            FilterChip(
                                selected = !showOscillatorPane,
                                onClick = { showOscillatorPane = !showOscillatorPane },
                                label = { Text(if (showOscillatorPane) "Hide Osc" else "Show Osc") }
                            )
                            OscillatorType.entries.forEach { osc ->
                                FilterChip(
                                    selected = showOscillatorPane && selectedOscillator == osc,
                                    onClick = {
                                        showOscillatorPane = true
                                        onSelectOscillator(osc)
                                    },
                                    label = { Text(osc.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (osc.isPremium) RiskAmberDim else AiCyanDim,
                                        selectedLabelColor = if (osc.isPremium) RiskAmber else AiCyan
                                    )
                                )
                            }
                        }
                    }
                }

                // 4. Adaptive Chart + Pro Dock Workspace (unbounded edge-to-edge chart canvas in MAX_CHART mode)
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val isWideSideBySide = maxWidth >= 680.dp
                    val oscHeightWide = if (isCompactHeight || maxHeight < 250.dp) 52.dp else 76.dp
                    val minSplitChartHeightWide = if (showOscillatorPane) oscHeightWide + 130.dp else 130.dp
                    val canStretchWide = maxHeight >= minSplitChartHeightWide
                    val oscHeightPortrait = if (maxHeight < 260.dp) 56.dp else 82.dp
                    val minSplitChartHeightPortrait = if (showOscillatorPane) oscHeightPortrait + 150.dp else 150.dp
                    val canStretchPortrait = maxHeight >= minSplitChartHeightPortrait

                    if (isWideSideBySide) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(if (activeDockTab == ProDockTab.MAX_CHART) 1f else 0.63f)
                                    .fillMaxHeight()
                                    .then(if (canStretchWide) Modifier else Modifier.verticalScroll(rememberScrollState())),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PriceCandlestickChart(
                                    bars = bundle.bars,
                                    technicals = tech,
                                    currencySymbol = currency,
                                    exchangeHint = q.exchange,
                                    timeframe = bundle.timeframe,
                                    predictedUp = predictedUp,
                                    showBollinger = showBollinger,
                                    showVwap = showVwap,
                                    showSupertrend = showSupertrend,
                                    showFibonacci = showFibonacci,
                                    showTrendlines = showTrendlines,
                                    showAutoPatterns = showAutoPatterns,
                                    showIchimoku = showIchimoku,
                                    showVolumeProfile = showVolumeProfile,
                                    showSmartMoney = showSmartMoney,
                                    showBuySellMarkers = showBuySellMarkers,
                                    showTradeLevels = true,
                                    isLiveStreaming = isLiveStreaming,
                                    lastUpdatedMs = lastUpdatedMs,
                                    onToggleLiveStreaming = onToggleLiveStreaming,
                                    onManualRefresh = onManualRefresh,
                                    selectedIndex = selectedChartBarIdx,
                                    onSelectedIndexChange = onSelectedChartBarIdxChange,
                                    onViewportChanged = onViewportChanged,
                                    chartHeight = 200.dp,
                                    candleStyle = candleStyle,
                                    isLogScale = isLogScale,
                                    showVolumeBars = showVolumeBars,
                                    showEma9AndSma200 = showEma9AndSma200,
                                    activeDrawingTool = activeDrawingTool,
                                    horizontalDrawings = horizontalDrawings,
                                    trendDrawings = trendDrawings,
                                    positionOverlay = livePositionOverlay,
                                    onAddHorizontalDrawing = { tappedPrice ->
                                        horizontalDrawings.add(
                                            ChartHorizontalDrawing(
                                                id = nextDrawingId++,
                                                price = tappedPrice,
                                                label = "LVL"
                                            )
                                        )
                                    },
                                    onAddTrendDrawing = { sBar, sPrice, eBar, ePrice ->
                                        trendDrawings.add(
                                            ChartTrendDrawing(
                                                id = nextDrawingId++,
                                                startBarIndex = sBar,
                                                startPrice = sPrice,
                                                endBarIndex = eBar,
                                                endPrice = ePrice
                                            )
                                        )
                                    },
                                    onPositionEntryPriceTap = { tappedPrice ->
                                        val riskDist = abs((entryText.toDoubleOrNull() ?: tech.currentPrice) - (stopLossText.toDoubleOrNull() ?: tech.stopLossLevel))
                                            .coerceAtLeast(tech.atr14 * 1.2)
                                        val rewardDist = abs((targetText.toDoubleOrNull() ?: tech.takeProfit1) - (entryText.toDoubleOrNull() ?: tech.currentPrice))
                                            .coerceAtLeast(riskDist * 1.8)
                                        entryText = formatAssetNumber(tappedPrice, q.exchange, q.symbol)
                                        if (plannerIsLong) {
                                            stopLossText = formatAssetNumber((tappedPrice - riskDist).coerceAtLeast(1e-7), q.exchange, q.symbol)
                                            targetText = formatAssetNumber(tappedPrice + rewardDist, q.exchange, q.symbol)
                                        } else {
                                            stopLossText = formatAssetNumber(tappedPrice + riskDist, q.exchange, q.symbol)
                                            targetText = formatAssetNumber((tappedPrice - rewardDist).coerceAtLeast(1e-7), q.exchange, q.symbol)
                                        }
                                        showPositionBoxOnChart = true
                                    },
                                    onDrawingHintChange = { drawingHint = it },
                                    compactTerminalMode = true,
                                    fillAvailableHeight = canStretchWide,
                                    showLevelStrip = !isCompactHeight,
                                    marketSessionStartSec = q.marketSessionStartSec,
                                    marketSessionEndSec = q.marketSessionEndSec,
                                    exchangeTimezoneName = q.exchangeTimezoneName,
                                    modifier = if (canStretchWide) {
                                        Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                    } else {
                                        Modifier.fillMaxWidth()
                                    }
                                )

                                if (showOscillatorPane) {
                                    OscillatorSubChart(
                                        technicals = tech,
                                        oscillatorType = selectedOscillator,
                                        hasForecastGap = predictedUp != null,
                                        visibleStartIndex = chartVisibleStart,
                                        visibleCount = chartVisibleCount,
                                        selectedIndex = selectedChartBarIdx,
                                        compactTerminalMode = true,
                                        exchange = q.exchange,
                                        symbol = q.symbol,
                                        paneHeight = oscHeightWide
                                    )
                                }
                            }

                            if (activeDockTab != ProDockTab.MAX_CHART) {
                                Column(
                                    modifier = Modifier
                                        .weight(0.37f)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ProDockTabContent(
                                        tab = activeDockTab,
                                        bundle = bundle,
                                        currency = currency,
                                        aiForecast = aiForecast,
                                        isAiLoading = isAiLoading,
                                        riskProfile = riskProfile,
                                        plannerIsLong = plannerIsLong,
                                        onToggleDirection = ::togglePlannerDirection,
                                        capitalText = capitalText,
                                        onCapitalChange = { capitalText = it },
                                        riskPctText = riskPctText,
                                        onRiskPctChange = { riskPctText = it },
                                        entryText = entryText,
                                        onEntryChange = { entryText = it },
                                        stopLossText = stopLossText,
                                        onStopLossChange = { stopLossText = it },
                                        targetText = targetText,
                                        onTargetChange = { targetText = it },
                                        showPositionBoxOnChart = showPositionBoxOnChart,
                                        onTogglePositionBox = { showPositionBoxOnChart = !showPositionBoxOnChart },
                                        selectedChartBarIdx = selectedChartBarIdx,
                                        onJumpToMarkerBar = { barIdx -> onSelectedChartBarIdxChange(barIdx) },
                                        onRunAiVerify = onRunAiVerify,
                                        onQuickCreateAlert = onQuickCreateAlert,
                                        onAddTrackedPosition = onAddTrackedPosition
                                    )
                                }
                            }
                        }
                    } else if (activeDockTab == ProDockTab.MAX_CHART) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (canStretchPortrait) Modifier else Modifier.verticalScroll(rememberScrollState())),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PriceCandlestickChart(
                                bars = bundle.bars,
                                technicals = tech,
                                currencySymbol = currency,
                                exchangeHint = q.exchange,
                                timeframe = bundle.timeframe,
                                predictedUp = predictedUp,
                                showBollinger = showBollinger,
                                showVwap = showVwap,
                                showSupertrend = showSupertrend,
                                showFibonacci = showFibonacci,
                                showTrendlines = showTrendlines,
                                showAutoPatterns = showAutoPatterns,
                                showIchimoku = showIchimoku,
                                showVolumeProfile = showVolumeProfile,
                                showSmartMoney = showSmartMoney,
                                showBuySellMarkers = showBuySellMarkers,
                                showTradeLevels = true,
                                isLiveStreaming = isLiveStreaming,
                                lastUpdatedMs = lastUpdatedMs,
                                onToggleLiveStreaming = onToggleLiveStreaming,
                                onManualRefresh = onManualRefresh,
                                selectedIndex = selectedChartBarIdx,
                                onSelectedIndexChange = onSelectedChartBarIdxChange,
                                onViewportChanged = onViewportChanged,
                                chartHeight = 220.dp,
                                candleStyle = candleStyle,
                                isLogScale = isLogScale,
                                showVolumeBars = showVolumeBars,
                                showEma9AndSma200 = showEma9AndSma200,
                                activeDrawingTool = activeDrawingTool,
                                horizontalDrawings = horizontalDrawings,
                                trendDrawings = trendDrawings,
                                positionOverlay = livePositionOverlay,
                                onAddHorizontalDrawing = { tappedPrice ->
                                    horizontalDrawings.add(
                                        ChartHorizontalDrawing(
                                            id = nextDrawingId++,
                                            price = tappedPrice,
                                            label = "LVL"
                                        )
                                    )
                                },
                                onAddTrendDrawing = { sBar, sPrice, eBar, ePrice ->
                                    trendDrawings.add(
                                        ChartTrendDrawing(
                                            id = nextDrawingId++,
                                            startBarIndex = sBar,
                                            startPrice = sPrice,
                                            endBarIndex = eBar,
                                            endPrice = ePrice
                                        )
                                    )
                                },
                                onPositionEntryPriceTap = { tappedPrice ->
                                    val riskDist = abs((entryText.toDoubleOrNull() ?: tech.currentPrice) - (stopLossText.toDoubleOrNull() ?: tech.stopLossLevel))
                                        .coerceAtLeast(tech.atr14 * 1.2)
                                    val rewardDist = abs((targetText.toDoubleOrNull() ?: tech.takeProfit1) - (entryText.toDoubleOrNull() ?: tech.currentPrice))
                                        .coerceAtLeast(riskDist * 1.8)
                                    entryText = formatAssetNumber(tappedPrice, q.exchange, q.symbol)
                                    if (plannerIsLong) {
                                        stopLossText = formatAssetNumber((tappedPrice - riskDist).coerceAtLeast(1e-7), q.exchange, q.symbol)
                                        targetText = formatAssetNumber(tappedPrice + rewardDist, q.exchange, q.symbol)
                                    } else {
                                        stopLossText = formatAssetNumber(tappedPrice + riskDist, q.exchange, q.symbol)
                                        targetText = formatAssetNumber((tappedPrice - rewardDist).coerceAtLeast(1e-7), q.exchange, q.symbol)
                                    }
                                    showPositionBoxOnChart = true
                                },
                                onDrawingHintChange = { drawingHint = it },
                                compactTerminalMode = true,
                                fillAvailableHeight = canStretchPortrait,
                                marketSessionStartSec = q.marketSessionStartSec,
                                marketSessionEndSec = q.marketSessionEndSec,
                                exchangeTimezoneName = q.exchangeTimezoneName,
                                modifier = if (canStretchPortrait) {
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                } else {
                                    Modifier.fillMaxWidth()
                                }
                            )

                            if (showOscillatorPane) {
                                OscillatorSubChart(
                                    technicals = tech,
                                    oscillatorType = selectedOscillator,
                                    hasForecastGap = predictedUp != null,
                                    visibleStartIndex = chartVisibleStart,
                                    visibleCount = chartVisibleCount,
                                    selectedIndex = selectedChartBarIdx,
                                    compactTerminalMode = true,
                                    exchange = q.exchange,
                                    symbol = q.symbol,
                                    paneHeight = oscHeightPortrait
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PriceCandlestickChart(
                                bars = bundle.bars,
                                technicals = tech,
                                currencySymbol = currency,
                                exchangeHint = q.exchange,
                                timeframe = bundle.timeframe,
                                predictedUp = predictedUp,
                                showBollinger = showBollinger,
                                showVwap = showVwap,
                                showSupertrend = showSupertrend,
                                showFibonacci = showFibonacci,
                                showTrendlines = showTrendlines,
                                showAutoPatterns = showAutoPatterns,
                                showIchimoku = showIchimoku,
                                showVolumeProfile = showVolumeProfile,
                                showSmartMoney = showSmartMoney,
                                showBuySellMarkers = showBuySellMarkers,
                                showTradeLevels = true,
                                isLiveStreaming = isLiveStreaming,
                                lastUpdatedMs = lastUpdatedMs,
                                onToggleLiveStreaming = onToggleLiveStreaming,
                                onManualRefresh = onManualRefresh,
                                selectedIndex = selectedChartBarIdx,
                                onSelectedIndexChange = onSelectedChartBarIdxChange,
                                onViewportChanged = onViewportChanged,
                                chartHeight = 250.dp,
                                candleStyle = candleStyle,
                                isLogScale = isLogScale,
                                showVolumeBars = showVolumeBars,
                                showEma9AndSma200 = showEma9AndSma200,
                                activeDrawingTool = activeDrawingTool,
                                horizontalDrawings = horizontalDrawings,
                                trendDrawings = trendDrawings,
                                positionOverlay = livePositionOverlay,
                                onAddHorizontalDrawing = { tappedPrice ->
                                    horizontalDrawings.add(
                                        ChartHorizontalDrawing(
                                            id = nextDrawingId++,
                                            price = tappedPrice,
                                            label = "LVL"
                                        )
                                    )
                                },
                                onAddTrendDrawing = { sBar, sPrice, eBar, ePrice ->
                                    trendDrawings.add(
                                        ChartTrendDrawing(
                                            id = nextDrawingId++,
                                            startBarIndex = sBar,
                                            startPrice = sPrice,
                                            endBarIndex = eBar,
                                            endPrice = ePrice
                                        )
                                    )
                                },
                                onPositionEntryPriceTap = { tappedPrice ->
                                    val riskDist = abs((entryText.toDoubleOrNull() ?: tech.currentPrice) - (stopLossText.toDoubleOrNull() ?: tech.stopLossLevel))
                                        .coerceAtLeast(tech.atr14 * 1.2)
                                    val rewardDist = abs((targetText.toDoubleOrNull() ?: tech.takeProfit1) - (entryText.toDoubleOrNull() ?: tech.currentPrice))
                                        .coerceAtLeast(riskDist * 1.8)
                                    entryText = formatAssetNumber(tappedPrice, q.exchange, q.symbol)
                                    if (plannerIsLong) {
                                        stopLossText = formatAssetNumber((tappedPrice - riskDist).coerceAtLeast(1e-7), q.exchange, q.symbol)
                                        targetText = formatAssetNumber(tappedPrice + rewardDist, q.exchange, q.symbol)
                                    } else {
                                        stopLossText = formatAssetNumber(tappedPrice + riskDist, q.exchange, q.symbol)
                                        targetText = formatAssetNumber((tappedPrice - rewardDist).coerceAtLeast(1e-7), q.exchange, q.symbol)
                                    }
                                    showPositionBoxOnChart = true
                                },
                                onDrawingHintChange = { drawingHint = it },
                                compactTerminalMode = true,
                                marketSessionStartSec = q.marketSessionStartSec,
                                marketSessionEndSec = q.marketSessionEndSec,
                                exchangeTimezoneName = q.exchangeTimezoneName
                            )

                            if (showOscillatorPane) {
                                OscillatorSubChart(
                                    technicals = tech,
                                    oscillatorType = selectedOscillator,
                                    hasForecastGap = predictedUp != null,
                                    visibleStartIndex = chartVisibleStart,
                                    visibleCount = chartVisibleCount,
                                    selectedIndex = selectedChartBarIdx,
                                    compactTerminalMode = true,
                                    exchange = q.exchange,
                                    symbol = q.symbol,
                                    paneHeight = 76.dp
                                )
                            }

                            ProDockTabContent(
                                tab = activeDockTab,
                                bundle = bundle,
                                currency = currency,
                                aiForecast = aiForecast,
                                isAiLoading = isAiLoading,
                                riskProfile = riskProfile,
                                plannerIsLong = plannerIsLong,
                                onToggleDirection = ::togglePlannerDirection,
                                capitalText = capitalText,
                                onCapitalChange = { capitalText = it },
                                riskPctText = riskPctText,
                                onRiskPctChange = { riskPctText = it },
                                entryText = entryText,
                                onEntryChange = { entryText = it },
                                stopLossText = stopLossText,
                                onStopLossChange = { stopLossText = it },
                                targetText = targetText,
                                onTargetChange = { targetText = it },
                                showPositionBoxOnChart = showPositionBoxOnChart,
                                onTogglePositionBox = { showPositionBoxOnChart = !showPositionBoxOnChart },
                                selectedChartBarIdx = selectedChartBarIdx,
                                onJumpToMarkerBar = { barIdx -> onSelectedChartBarIdxChange(barIdx) },
                                onRunAiVerify = onRunAiVerify,
                                onQuickCreateAlert = onQuickCreateAlert,
                                onAddTrackedPosition = onAddTrackedPosition
                            )
                        }
                    }
                }

                // 5. Sleek TradingView Pro Bottom Dock Selector (auto-collapsed in compact landscape unless toggled)
                AnimatedVisibility(visible = !isCompactHeight || showLandscapeDockBar) {
                    Surface(
                        color = TerminalSurface,
                        border = BorderStroke(1.dp, TerminalBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProDockTab.entries.forEach { tab ->
                                val selected = activeDockTab == tab
                                CompactPillTab(
                                    label = tab.label,
                                    selected = selected,
                                    onClick = {
                                        activeDockTab = tab
                                        if (isCompactHeight && tab == ProDockTab.MAX_CHART) {
                                            showLandscapeDockBar = false
                                        }
                                    },
                                    modifier = Modifier.testTag("dock_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }
}

@Composable
private fun ProDockTabContent(
    tab: ProDockTab,
    bundle: StockIntelligenceBundle,
    currency: String,
    aiForecast: AiForecastResult?,
    isAiLoading: Boolean,
    riskProfile: RiskProfile,
    plannerIsLong: Boolean,
    onToggleDirection: (Boolean) -> Unit,
    capitalText: String,
    onCapitalChange: (String) -> Unit,
    riskPctText: String,
    onRiskPctChange: (String) -> Unit,
    entryText: String,
    onEntryChange: (String) -> Unit,
    stopLossText: String,
    onStopLossChange: (String) -> Unit,
    targetText: String,
    onTargetChange: (String) -> Unit,
    showPositionBoxOnChart: Boolean,
    onTogglePositionBox: () -> Unit,
    selectedChartBarIdx: Int?,
    onJumpToMarkerBar: (Int) -> Unit,
    onRunAiVerify: () -> Unit,
    onQuickCreateAlert: (symbol: String, alertType: AlertType, threshold: Double, notes: String) -> Unit,
    onAddTrackedPosition: (symbol: String, exchange: String, companyName: String, shares: Double, entry: Double, stopLoss: Double, target: Double, riskPct: Double) -> Unit
) {
    val q = bundle.quote
    val tech = bundle.technicals
    when (tab) {
        ProDockTab.MAX_CHART -> Unit
        ProDockTab.TRADE_PLANNER -> {
            FullScreenTradePlannerPanel(
                symbol = q.symbol,
                currencySymbol = currency,
                isLong = plannerIsLong,
                onToggleDirection = onToggleDirection,
                capitalText = capitalText,
                onCapitalChange = onCapitalChange,
                riskPctText = riskPctText,
                onRiskPctChange = onRiskPctChange,
                entryText = entryText,
                onEntryChange = onEntryChange,
                stopLossText = stopLossText,
                onStopLossChange = onStopLossChange,
                targetText = targetText,
                onTargetChange = onTargetChange,
                showPositionBoxOnChart = showPositionBoxOnChart,
                onTogglePositionBox = onTogglePositionBox,
                technicals = tech,
                defaultCapital = riskProfile.accountCapital,
                defaultRiskPct = riskProfile.defaultRiskPerTradePct,
                exchange = q.exchange,
                onSetPriceAlert = { type, lvl, note -> onQuickCreateAlert(q.symbol, type, lvl, note) },
                onTrackTrade = { shares, ent, sl, tp, rPct ->
                    onAddTrackedPosition(q.symbol, q.exchange, q.companyName, shares, ent, sl, tp, rPct)
                }
            )
        }
        ProDockTab.ORDER_FLOW -> {
            FullScreenOrderFlowAndLevelsPanel(
                bars = bundle.bars,
                currencySymbol = currency,
                technicals = tech,
                prediction = bundle.prediction,
                exchange = q.exchange,
                onCreateLevelAlert = { type, lvl, note -> onQuickCreateAlert(q.symbol, type, lvl, note) }
            )
        }
        ProDockTab.CONFLUENCE -> {
            FullScreenQuantConfluencePanel(
                currencySymbol = currency,
                currentPrice = q.price,
                technicals = tech,
                rlPolicy = bundle.rlPolicy,
                prediction = bundle.prediction,
                aiForecast = aiForecast,
                isAiLoading = isAiLoading,
                exchange = q.exchange,
                onRunAiVerify = onRunAiVerify
            )
        }
        ProDockTab.SIGNALS_PATTERNS -> {
            FullScreenSignalsAndPatternsPanel(
                currencySymbol = currency,
                technicals = tech,
                isIntraday = bundle.timeframe.isIntraday,
                selectedBarIndex = selectedChartBarIdx,
                exchange = q.exchange,
                exchangeTimezoneName = q.exchangeTimezoneName,
                onJumpToMarkerBar = onJumpToMarkerBar
            )
        }
    }
}

@Composable
private fun ToolActionChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color = AiCyan,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accentColor.copy(alpha = 0.18f) else TerminalSurface,
        border = BorderStroke(1.dp, if (selected) accentColor.copy(alpha = 0.75f) else TerminalBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accentColor else TextSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accentColor else TextSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
