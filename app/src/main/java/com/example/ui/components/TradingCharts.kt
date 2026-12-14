package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.model.ChartCandleStyle
import com.example.data.model.ChartDrawingTool
import com.example.data.model.ChartHorizontalDrawing
import com.example.data.model.ChartPositionOverlay
import com.example.data.model.ChartTimeframe
import com.example.data.model.ChartTrendDrawing
import com.example.data.model.OhlcvBar
import com.example.data.model.OscillatorType
import com.example.data.model.TechnicalAnalysisResult
import com.example.data.model.computeCandleCountdown
import com.example.data.model.detectAssetClass
import com.example.data.model.formatAssetNumber
import com.example.data.model.formatAssetPrice
import com.example.data.model.formatChartAxisDate
import com.example.data.model.formatChartCrosshairAxisDate
import com.example.data.model.formatChartHeaderDate
import com.example.data.model.formatPositionShares
import com.example.data.model.formatWithZone
import com.example.data.model.resolveEffectiveBarTimeZoneId
import com.example.quant.TechnicalIndicatorEngine
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AiCyanDim
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralDim
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldDim
import com.example.ui.theme.MonoNumericSmall
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RiskAmber
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VwapViolet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val PLOT_AREA_FRACTION = 0.80f
private val IchimokuKijunPink = Color(0xFFF472B6)
private val Ema9SkyBlue = Color(0xFF38BDF8)
private val Sma200Pearl = Color(0xFFE2E8F0)

@Composable
fun PriceCandlestickChart(
    bars: List<OhlcvBar>,
    technicals: TechnicalAnalysisResult,
    currencySymbol: String = "$",
    exchangeHint: String = "",
    timeframe: ChartTimeframe? = null,
    predictedUp: Boolean? = null,
    showBollinger: Boolean = true,
    showVwap: Boolean = false,
    showSupertrend: Boolean = true,
    showFibonacci: Boolean = false,
    showTrendlines: Boolean = true,
    showAutoPatterns: Boolean = true,
    showIchimoku: Boolean = false,
    showVolumeProfile: Boolean = false,
    showSmartMoney: Boolean = false,
    showBuySellMarkers: Boolean = true,
    showTradeLevels: Boolean = true,
    isLiveStreaming: Boolean = false,
    lastUpdatedMs: Long = 0L,
    onToggleLiveStreaming: (() -> Unit)? = null,
    onManualRefresh: (() -> Unit)? = null,
    selectedIndex: Int? = null,
    onSelectedIndexChange: ((Int?) -> Unit)? = null,
    onViewportChanged: ((startIndex: Int, visibleCount: Int) -> Unit)? = null,
    chartHeight: Dp = 256.dp,
    onOpenFullChart: (() -> Unit)? = null,
    candleStyle: ChartCandleStyle = ChartCandleStyle.CANDLES,
    isLogScale: Boolean = false,
    showVolumeBars: Boolean = false,
    showEma9AndSma200: Boolean = false,
    activeDrawingTool: ChartDrawingTool = ChartDrawingTool.CURSOR_PAN,
    horizontalDrawings: List<ChartHorizontalDrawing> = emptyList(),
    trendDrawings: List<ChartTrendDrawing> = emptyList(),
    positionOverlay: ChartPositionOverlay? = null,
    onAddHorizontalDrawing: ((Double) -> Unit)? = null,
    onAddTrendDrawing: ((startBarIndex: Int, startPrice: Double, endBarIndex: Int, endPrice: Double) -> Unit)? = null,
    onPositionEntryPriceTap: ((Double) -> Unit)? = null,
    onDrawingHintChange: ((String?) -> Unit)? = null,
    compactTerminalMode: Boolean = false,
    fillAvailableHeight: Boolean = false,
    showLevelStrip: Boolean = true,
    marketSessionStartSec: Long = 0L,
    marketSessionEndSec: Long = 0L,
    exchangeTimezoneName: String = "",
    modifier: Modifier = Modifier
) {
    if (bars.isEmpty()) return

    val chartKey = remember(technicals.symbol, timeframe?.name) {
        "${technicals.symbol}_${timeframe?.name ?: "DEFAULT"}"
    }
    val displayBars = remember(bars, candleStyle) {
        if (candleStyle == ChartCandleStyle.HEIKIN_ASHI) toHeikinAshiBars(bars) else bars
    }
    val minZoomBars = min(displayBars.size, 14)
    val maxZoomBars = displayBars.size.coerceAtLeast(1)

    var zoomBarsFloat by remember(chartKey) { mutableFloatStateOf(displayBars.size.toFloat()) }
    var prevBarCount by remember(chartKey) { mutableIntStateOf(displayBars.size) }
    LaunchedEffect(chartKey, displayBars.size) {
        if (displayBars.size > prevBarCount && abs(zoomBarsFloat - prevBarCount.toFloat()) <= 1.5f) {
            zoomBarsFloat = displayBars.size.toFloat()
        }
        prevBarCount = displayBars.size
    }
    var scrollFromRightFloat by remember(chartKey) { mutableFloatStateOf(0f) }
    var crosshairScrubMode by remember(chartKey) { mutableStateOf(false) }

    var measureStart by remember(chartKey, activeDrawingTool) { mutableStateOf<Pair<Int, Double>?>(null) }
    var measureEnd by remember(chartKey, activeDrawingTool) { mutableStateOf<Pair<Int, Double>?>(null) }
    var pendingTrendStart by remember(chartKey, activeDrawingTool) { mutableStateOf<Pair<Int, Double>?>(null) }

    val effectiveScrubMode = crosshairScrubMode || activeDrawingTool == ChartDrawingTool.CROSSHAIR

    val clampedZoomFloat = zoomBarsFloat.coerceIn(minZoomBars.toFloat(), maxZoomBars.toFloat())
    val visibleCount = clampedZoomFloat.roundToInt().coerceIn(minZoomBars, maxZoomBars)
    val maxPan = (displayBars.size - visibleCount).coerceAtLeast(0)
    val panFromRight = scrollFromRightFloat.roundToInt().coerceIn(0, maxPan)
    val endIndex = (displayBars.size - panFromRight).coerceIn(visibleCount, displayBars.size)
    val startIndex = (endIndex - visibleCount).coerceAtLeast(0)

    LaunchedEffect(startIndex, visibleCount) {
        onViewportChanged?.invoke(startIndex, visibleCount)
    }

    LaunchedEffect(activeDrawingTool, measureStart, measureEnd, pendingTrendStart) {
        val hint = when (activeDrawingTool) {
            ChartDrawingTool.RULER_MEASURE -> when {
                measureStart == null -> "Ruler active: Tap 1st bar on chart to anchor measurement"
                measureEnd == null -> "Tap 2nd bar on chart to measure Δ price, % & ATR"
                else -> "Measurement locked — tap anywhere on chart to measure a new swing"
            }
            ChartDrawingTool.HORIZONTAL_LINE -> "H-Line active: Tap any price level on the chart to drop a line"
            ChartDrawingTool.TRENDLINE -> if (pendingTrendStart == null) {
                "Trendline active: Tap start anchor point on chart"
            } else {
                "Tap end point on chart to complete trendline"
            }
            ChartDrawingTool.LONG_POSITION -> "Long R:R Box active: Tap chart to move Entry level (or edit in dock)"
            ChartDrawingTool.SHORT_POSITION -> "Short R:R Box active: Tap chart to move Entry level (or edit in dock)"
            ChartDrawingTool.CROSSHAIR -> "Crosshair scrub active: Drag across bars for precision OHLCV readout"
            ChartDrawingTool.CURSOR_PAN -> null
        }
        onDrawingHintChange?.invoke(hint)
    }

    val visibleBars = remember(displayBars, startIndex, endIndex) {
        displayBars.safeSlice(startIndex, endIndex)
    }
    val ema9 = remember(technicals.ema9Series, startIndex, endIndex) { technicals.ema9Series.safeSlice(startIndex, endIndex) }
    val ema21 = remember(technicals.ema21Series, startIndex, endIndex) { technicals.ema21Series.safeSlice(startIndex, endIndex) }
    val ema50 = remember(technicals.ema50Series, startIndex, endIndex) { technicals.ema50Series.safeSlice(startIndex, endIndex) }
    val sma200 = remember(technicals.sma200Series, startIndex, endIndex) { technicals.sma200Series.safeSlice(startIndex, endIndex) }
    val bbUpper = remember(technicals.bollingerUpperSeries, startIndex, endIndex) { technicals.bollingerUpperSeries.safeSlice(startIndex, endIndex) }
    val bbLower = remember(technicals.bollingerLowerSeries, startIndex, endIndex) { technicals.bollingerLowerSeries.safeSlice(startIndex, endIndex) }
    val vwapSeries = remember(technicals.vwapSeries, startIndex, endIndex) { technicals.vwapSeries.safeSlice(startIndex, endIndex) }
    val stSeries = remember(technicals.supertrendSeries, startIndex, endIndex) { technicals.supertrendSeries.safeSlice(startIndex, endIndex) }
    val stBullSeries = remember(technicals.supertrendBullSeries, startIndex, endIndex) { technicals.supertrendBullSeries.safeSlice(startIndex, endIndex) }
    val ichiTenkan = remember(technicals.ichimokuTenkanSeries, bars.size, startIndex, endIndex) {
        if (technicals.ichimokuTenkanSeries.size == bars.size) technicals.ichimokuTenkanSeries.safeSlice(startIndex, endIndex) else emptyList()
    }
    val ichiKijun = remember(technicals.ichimokuKijunSeries, bars.size, startIndex, endIndex) {
        if (technicals.ichimokuKijunSeries.size == bars.size) technicals.ichimokuKijunSeries.safeSlice(startIndex, endIndex) else emptyList()
    }
    val ichiSenA = remember(technicals.ichimokuSenkouASeries, bars.size, startIndex, endIndex) {
        if (technicals.ichimokuSenkouASeries.size == bars.size) technicals.ichimokuSenkouASeries.safeSlice(startIndex, endIndex) else emptyList()
    }
    val ichiSenB = remember(technicals.ichimokuSenkouBSeries, bars.size, startIndex, endIndex) {
        if (technicals.ichimokuSenkouBSeries.size == bars.size) technicals.ichimokuSenkouBSeries.safeSlice(startIndex, endIndex) else emptyList()
    }

    val visibleVolumeProfile = remember(visibleBars, showVolumeProfile) {
        if (showVolumeProfile) TechnicalIndicatorEngine.computeVolumeProfile(visibleBars, 24) else null
    }
    val visibleSmcZones = remember(technicals.smartMoneyZones, startIndex, endIndex, showSmartMoney) {
        if (!showSmartMoney) emptyList()
        else technicals.smartMoneyZones.filter { it.endBarIndex >= startIndex && it.startBarIndex < endIndex }
    }

    val visibleMarkers = remember(technicals.tradeMarkers, startIndex, endIndex) {
        technicals.tradeMarkers.filter { it.barIndex in startIndex until endIndex }
    }
    val markerByGlobalIdx = remember(visibleMarkers) {
        visibleMarkers.associateBy { it.barIndex }
    }

    var internalSelectedIndex by remember(chartKey) { mutableStateOf<Int?>(null) }
    val resolvedGlobalIndex = (selectedIndex ?: internalSelectedIndex)?.takeIf { it in bars.indices }
    val updateSelection: (Int?) -> Unit = { idx ->
        if (onSelectedIndexChange != null) {
            onSelectedIndexChange(idx)
        } else {
            internalSelectedIndex = idx
        }
    }

    val activeGlobalIdx = resolvedGlobalIndex?.coerceIn(startIndex, endIndex - 1) ?: (endIndex - 1)
    val activeBar = displayBars[activeGlobalIdx]
    val activeMarker = markerByGlobalIdx[activeGlobalIdx]

    val medianSpacingSec = remember(visibleBars) {
        if (visibleBars.size < 2) 86_400L
        else {
            val deltas = (1 until visibleBars.size)
                .map { visibleBars[it].timestampSec - visibleBars[it - 1].timestampSec }
                .filter { it > 0L }
                .sorted()
            if (deltas.isEmpty()) 86_400L else deltas[deltas.size / 2]
        }
    }
    val spanSec = remember(visibleBars) {
        if (visibleBars.size >= 2) (visibleBars.last().timestampSec - visibleBars.first().timestampSec).coerceAtLeast(0L)
        else 0L
    }
    val isIntradayBars = timeframe?.isIntraday ?: (medianSpacingSec < 43_200L)
    val resolvedAssetClass = remember(technicals.symbol, exchangeHint) {
        detectAssetClass(technicals.symbol, exchangeHint)
    }
    val (crossesMultipleYears, crossesMultipleDays) = remember(visibleBars, resolvedAssetClass, exchangeHint, technicals.symbol, exchangeTimezoneName, isIntradayBars) {
        if (visibleBars.size < 2) false to false
        else {
            val firstTs = visibleBars.first().timestampSec
            val lastTs = visibleBars.last().timestampSec
            val firstTz = resolveEffectiveBarTimeZoneId(firstTs, isIntradayBars, exchangeHint, technicals.symbol, resolvedAssetClass, exchangeTimezoneName)
            val lastTz = resolveEffectiveBarTimeZoneId(lastTs, isIntradayBars, exchangeHint, technicals.symbol, resolvedAssetClass, exchangeTimezoneName)
            val firstYear = formatWithZone("yyyy", firstTs, firstTz)
            val lastYear = formatWithZone("yyyy", lastTs, lastTz)
            val firstDay = formatWithZone("yyyy-MM-dd", firstTs, firstTz)
            val lastDay = formatWithZone("yyyy-MM-dd", lastTs, lastTz)
            (firstYear != lastYear) to (firstDay != lastDay)
        }
    }
    val liveTimeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    val livePulseTransition = rememberInfiniteTransition(label = "live_dot")
    val livePulseAlpha by livePulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_alpha"
    )

    var currentClockMs by remember(chartKey) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(chartKey) {
        while (true) {
            currentClockMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val lastBarTsSec = bars.lastOrNull()?.timestampSec ?: 0L
    val candleCountdown = if (timeframe != null) {
        computeCandleCountdown(
            lastBarTimestampSec = lastBarTsSec,
            timeframe = timeframe,
            nowMs = currentClockMs,
            assetClass = resolvedAssetClass,
            exchange = exchangeHint,
            symbol = technicals.symbol,
            sessionStartSec = marketSessionStartSec,
            sessionEndSec = marketSessionEndSec
        )
    } else {
        null
    }
    val isMarketClosed = candleCountdown?.isMarketClosed == true

    val density = LocalDensity.current
    val axisLabelPx = with(density) { 10.sp.toPx() }
    val priceTagPx = with(density) { 10.sp.toPx() }
    val countdownTagPx = with(density) { 9.sp.toPx() }
    val markerTextPx = with(density) { 9.5.sp.toPx() }
    val markerBadgePx = with(density) { 8.5.sp.toPx() }
    val zoneLabelPx = with(density) { 8.5.sp.toPx() }
    val projReservePx = with(density) { if (predictedUp != null && panFromRight == 0) 14.dp.toPx() else 0f }

    val markerTextPaint = remember(markerTextPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ObsidianBg.toArgb()
            textSize = markerTextPx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val markerTagPaint = remember(markerBadgePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ObsidianBg.toArgb()
            textSize = markerBadgePx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val axisTextPaint = remember(axisLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMuted.toArgb()
            textSize = axisLabelPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.MONOSPACE
        }
    }
    val xAxisTextPaint = remember(axisLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMuted.toArgb()
            textSize = axisLabelPx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
        }
    }
    val crosshairAxisTextPaint = remember(axisLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.White.toArgb()
            textSize = axisLabelPx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val livePricePaint = remember(priceTagPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ObsidianBg.toArgb()
            textSize = priceTagPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val countdownAxisPaint = remember(countdownTagPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.White.toArgb()
            textSize = countdownTagPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val zoneTextPaint = remember(zoneLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.White.copy(alpha = 0.85f).toArgb()
            textSize = zoneLabelPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val levelPillTextPaint = remember(zoneLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.White.toArgb()
            textSize = zoneLabelPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    // Pre-allocated Path buffers to eliminate per-frame allocations during scrolling and live ticks
    val cloudPath = remember { Path() }
    val senAPath = remember { Path() }
    val senBPath = remember { Path() }
    val tenkanPath = remember { Path() }
    val kijunPath = remember { Path() }
    val bbUpperPath = remember { Path() }
    val bbLowerPath = remember { Path() }
    val areaLinePath = remember { Path() }
    val areaFillPath = remember { Path() }
    val vwapPath = remember { Path() }
    val ema9Path = remember { Path() }
    val sma200Path = remember { Path() }
    val ema21Path = remember { Path() }
    val ema50Path = remember { Path() }
    val triMarkerPath = remember { Path() }
    val symHint = technicals.symbol

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (compactTerminalMode) 10.dp else 16.dp))
            .background(TerminalSurface)
            .padding(
                horizontal = if (compactTerminalMode) 6.dp else 12.dp,
                vertical = if (compactTerminalMode) 3.dp else 12.dp
            )
    ) {
        // Real-Time Status Bar + OHLC Telemetry + Expand Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (onToggleLiveStreaming != null) {
                        val showLivePulse = isLiveStreaming && !isMarketClosed
                        Surface(
                            color = if (showLivePulse) BullEmeraldDim else TerminalSurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (showLivePulse) BullEmerald.copy(alpha = 0.5f) else TerminalBorder
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleLiveStreaming() }
                                .testTag("live_stream_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .alpha(if (showLivePulse) livePulseAlpha else 0.5f)
                                        .clip(CircleShape)
                                        .background(if (showLivePulse) BullEmerald else TextMuted)
                                )
                                if (!isMarketClosed) {
                                    Icon(
                                        imageVector = if (isLiveStreaming) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (isLiveStreaming) "Pause live chart" else "Resume live chart",
                                        tint = if (isLiveStreaming) BullEmerald else TextSecondary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Text(
                                    text = when {
                                        isMarketClosed -> "CLOSED"
                                        isLiveStreaming -> {
                                            val stamp = if (lastUpdatedMs > 0L) " ${liveTimeFormatter.format(Date(lastUpdatedMs))}" else ""
                                            "LIVE$stamp"
                                        }
                                        else -> "PAUSED"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (showLivePulse) BullEmerald else TextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else if (isMarketClosed) {
                        Surface(
                            color = TerminalSurfaceElevated,
                            border = BorderStroke(1.dp, TerminalBorder),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("market_closed_badge")
                        ) {
                            Text(
                                text = "CLOSED",
                                style = MonoNumericSmall,
                                color = TextMuted,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (timeframe != null) {
                        Text(
                            text = "${timeframe.label} • ${visibleCount}/${bars.size} bars",
                            style = MaterialTheme.typography.labelSmall,
                            color = AiCyan
                        )
                    }
                    if (candleCountdown != null && !isMarketClosed) {
                        Surface(
                            color = AiCyanDim,
                            border = BorderStroke(1.dp, AiCyan.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("candle_countdown_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = "Next candle timer",
                                    tint = AiCyan,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = if (compactTerminalMode) {
                                        candleCountdown.formattedTimer
                                    } else {
                                        "Next ${candleCountdown.formattedTimer}"
                                    },
                                    style = MonoNumericSmall,
                                    color = AiCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                val isCrosshairPinned = resolvedGlobalIndex != null && resolvedGlobalIndex in startIndex until endIndex
                val activeDateText = formatChartHeaderDate(
                    timestampSec = activeBar.timestampSec,
                    timeframe = timeframe,
                    isIntraday = isIntradayBars,
                    medianSpacingSec = medianSpacingSec,
                    exchange = exchangeHint,
                    symbol = symHint,
                    assetClass = resolvedAssetClass,
                    exchangeTimezoneName = exchangeTimezoneName
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isCrosshairPinned) {
                        Surface(
                            color = AiCyanDim,
                            border = BorderStroke(1.dp, AiCyan.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { updateSelection(null) }
                                .testTag("chart_pinned_date_clear")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = activeDateText,
                                    style = MonoNumericSmall,
                                    color = AiCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Reset to latest bar",
                                    tint = AiCyan,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = activeDateText,
                            style = MonoNumericSmall,
                            color = TextSecondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    val ohlcPrefix = if (candleStyle == ChartCandleStyle.HEIKIN_ASHI) "HA " else ""
                    Text(
                        text = "${ohlcPrefix}O:${formatCompact(activeBar.open, exchangeHint, symHint)} H:${formatCompact(activeBar.high, exchangeHint, symHint)} L:${formatCompact(activeBar.low, exchangeHint, symHint)} C:${formatCompact(activeBar.close, exchangeHint, symHint)}",
                        style = MonoNumericSmall,
                        color = if (activeBar.close >= activeBar.open) BullEmerald else BearCoral,
                        maxLines = 1
                    )
                }
                if (!compactTerminalMode && activeMarker != null) {
                    val tagTitle = when {
                        activeMarker.isBuy && activeMarker.isStrong -> "STRONG BUY (${activeMarker.score}%)"
                        activeMarker.isBuy -> "BUY (${activeMarker.score}%)"
                        activeMarker.isStrong -> "STRONG SELL (${activeMarker.score}%)"
                        else -> "SELL (${activeMarker.score}%)"
                    }
                    val targetTxt = activeMarker.targetPrice?.let { " • TP $currencySymbol${formatAssetNumber(it, exchangeHint, symHint)}" }.orEmpty()
                    val slTxt = activeMarker.stopLossPrice?.let { " • SL $currencySymbol${formatAssetNumber(it, exchangeHint, symHint)}" }.orEmpty()
                    Text(
                        text = "$tagTitle: ${activeMarker.reason} @ $currencySymbol${formatAssetNumber(activeMarker.price, exchangeHint, symHint)}$slTxt$targetTxt",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (activeMarker.isBuy) BullEmerald else BearCoral
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (compactTerminalMode) {
                    IconButton(
                        onClick = {
                            zoomBarsFloat = (clampedZoomFloat * 0.68f).coerceAtLeast(minZoomBars.toFloat())
                        },
                        modifier = Modifier.size(48.dp).testTag("chart_zoom_in_button")
                    ) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom In", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            zoomBarsFloat = (clampedZoomFloat * 1.45f).coerceAtMost(maxZoomBars.toFloat())
                            val newVis = zoomBarsFloat.roundToInt().coerceIn(minZoomBars, maxZoomBars)
                            scrollFromRightFloat = scrollFromRightFloat.coerceIn(0f, (bars.size - newVis).coerceAtLeast(0).toFloat())
                        },
                        modifier = Modifier.size(48.dp).testTag("chart_zoom_out_button")
                    ) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom Out", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    if (visibleCount < bars.size || panFromRight > 0 || resolvedGlobalIndex != null) {
                        IconButton(
                            onClick = {
                                if (panFromRight > 0) {
                                    scrollFromRightFloat = 0f
                                } else {
                                    zoomBarsFloat = bars.size.toFloat()
                                    scrollFromRightFloat = 0f
                                }
                                updateSelection(null)
                            },
                            modifier = Modifier.size(48.dp).testTag("chart_fit_live_button")
                        ) {
                            Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Fit Live", tint = AiCyan, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (onManualRefresh != null) {
                    IconButton(
                        onClick = onManualRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("manual_refresh_chart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh Live Chart",
                            tint = TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                if (!compactTerminalMode && onOpenFullChart != null) {
                    IconButton(
                        onClick = onOpenFullChart,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_full_chart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fullscreen,
                            contentDescription = "Expand to TradingView Full-Screen Chart",
                            tint = AiCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        if (!compactTerminalMode) {
            // Interactive Pan / Zoom / Crosshair / Reset Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartControlPill(
                    label = if (crosshairScrubMode) "Crosshair: Scrub" else "Drag: Swipe",
                    icon = Icons.Filled.MyLocation,
                    active = crosshairScrubMode,
                    onClick = {
                        val next = !crosshairScrubMode
                        crosshairScrubMode = next
                        if (!next) updateSelection(null)
                    },
                    modifier = Modifier.testTag("chart_crosshair_mode_toggle")
                )
                ChartControlPill(
                    label = "Zoom +",
                    icon = Icons.Filled.ZoomIn,
                    active = false,
                    onClick = {
                        zoomBarsFloat = (clampedZoomFloat * 0.68f).coerceAtLeast(minZoomBars.toFloat())
                    },
                    modifier = Modifier.testTag("chart_zoom_in_button")
                )
                ChartControlPill(
                    label = "Zoom -",
                    icon = Icons.Filled.ZoomOut,
                    active = false,
                    onClick = {
                        zoomBarsFloat = (clampedZoomFloat * 1.45f).coerceAtMost(maxZoomBars.toFloat())
                        val newVis = zoomBarsFloat.roundToInt().coerceIn(minZoomBars, maxZoomBars)
                        scrollFromRightFloat = scrollFromRightFloat.coerceIn(0f, (bars.size - newVis).coerceAtLeast(0).toFloat())
                    },
                    modifier = Modifier.testTag("chart_zoom_out_button")
                )
                if (visibleCount < bars.size || panFromRight > 0 || resolvedGlobalIndex != null) {
                    ChartControlPill(
                        label = if (panFromRight > 0) "Live →" else "Fit All",
                        icon = Icons.Filled.CenterFocusStrong,
                        active = true,
                        onClick = {
                            if (panFromRight > 0) {
                                scrollFromRightFloat = 0f
                            } else {
                                zoomBarsFloat = bars.size.toFloat()
                                scrollFromRightFloat = 0f
                            }
                            updateSelection(null)
                        },
                        modifier = Modifier.testTag("chart_fit_live_button")
                    )
                }
                if (onOpenFullChart != null) {
                    ChartControlPill(
                        label = "Full Chart",
                        icon = Icons.Filled.Fullscreen,
                        active = true,
                        onClick = onOpenFullChart,
                        modifier = Modifier.testTag("chart_bar_expand_button")
                    )
                }
            }
        }

        if (showLevelStrip && (showTradeLevels || showTrendlines)) {
            val stopLossPct = ((technicals.stopLossLevel - technicals.currentPrice) / technicals.currentPrice.coerceAtLeast(1e-7)) * 100.0
            val activeSup = technicals.structureAnalysis?.trendlines?.firstOrNull { it.isSupport }?.projectedCurrentPrice
                ?: technicals.pivotLevels.s1
            val activeRes = technicals.structureAnalysis?.trendlines?.firstOrNull { !it.isSupport }?.projectedCurrentPrice
                ?: technicals.pivotLevels.r1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showTradeLevels) {
                    Surface(color = AiCyan.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "BUY ${formatAxisPrice(technicals.entryZoneLow, currencySymbol, exchangeHint, symHint)}–${formatAxisPrice(technicals.entryZoneHigh, currencySymbol, exchangeHint, symHint)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AiCyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(color = BullEmeraldDim.copy(alpha = 0.9f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "TP1 ${formatAxisPrice(technicals.takeProfit1, currencySymbol, exchangeHint, symHint)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = BullEmerald,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(color = BearCoralDim.copy(alpha = 0.9f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "SL ${formatAxisPrice(technicals.stopLossLevel, currencySymbol, exchangeHint, symHint)} (${String.format(Locale.US, "%.1f%%", stopLossPct)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = BearCoral,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (showTrendlines) {
                    Surface(color = BullEmeraldDim.copy(alpha = 0.72f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "SUP ${formatAxisPrice(activeSup, currencySymbol, exchangeHint, symHint)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = BullEmerald,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(color = BearCoralDim.copy(alpha = 0.72f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "RES ${formatAxisPrice(activeRes, currencySymbol, exchangeHint, symHint)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = BearCoral,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (visibleVolumeProfile != null) {
                    Surface(color = RiskAmber.copy(alpha = 0.18f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "POC ${formatAxisPrice(visibleVolumeProfile.pocPrice, currencySymbol, exchangeHint, symHint)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        } else if (!compactTerminalMode || showLevelStrip) {
            Spacer(modifier = Modifier.height(4.dp))
        } else {
            Spacer(modifier = Modifier.height(2.dp))
        }

        val barMin = visibleBars.minOf { it.low }
        val barMax = visibleBars.maxOf { it.high }
        val minSpan = (barMax * 1e-4).coerceAtLeast(1e-7)
        val barSpan = (barMax - barMin).coerceAtLeast(barMax * 0.001).coerceAtLeast(minSpan)

        var rawMin = barMin
        var rawMax = barMax
        if (showBollinger) {
            bbLower.filterNotNull()
                .filter { it >= barMin - barSpan * 0.6 && it <= barMax + barSpan * 0.6 }
                .minOrNull()?.let { rawMin = min(rawMin, it) }
            bbUpper.filterNotNull()
                .filter { it >= barMin - barSpan * 0.6 && it <= barMax + barSpan * 0.6 }
                .maxOrNull()?.let { rawMax = max(rawMax, it) }
        }
        if (showSupertrend) {
            stSeries.filterNotNull()
                .filter { it >= barMin - barSpan * 0.6 && it <= barMax + barSpan * 0.6 }
                .minOrNull()?.let { rawMin = min(rawMin, it) }
            stSeries.filterNotNull()
                .filter { it >= barMin - barSpan * 0.6 && it <= barMax + barSpan * 0.6 }
                .maxOrNull()?.let { rawMax = max(rawMax, it) }
        }
        if (showIchimoku) {
            (ichiSenA + ichiSenB + ichiTenkan + ichiKijun).filterNotNull()
                .filter { it >= barMin - barSpan * 0.5 && it <= barMax + barSpan * 0.5 }
                .forEach {
                    rawMin = min(rawMin, it)
                    rawMax = max(rawMax, it)
                }
        }
        if (showTradeLevels) {
            if (technicals.stopLossLevel in (barMin - barSpan * 0.25)..barMax) {
                rawMin = min(rawMin, technicals.stopLossLevel)
            }
            if (technicals.takeProfit1 in barMin..(barMax + barSpan * 0.25)) {
                rawMax = max(rawMax, technicals.takeProfit1)
            }
        }
        positionOverlay?.let { pos ->
            listOf(pos.entryPrice, pos.stopLossPrice, pos.targetPrice).forEach { lvl ->
                if (lvl in (barMin - barSpan * 0.5)..(barMax + barSpan * 0.5)) {
                    rawMin = min(rawMin, lvl)
                    rawMax = max(rawMax, lvl)
                }
            }
        }
        val rawSpan = (rawMax - rawMin).coerceAtLeast(minSpan)
        val padFrac = if (showBuySellMarkers && visibleMarkers.isNotEmpty()) 0.11 else 0.06
        val minPrice = (rawMin - rawSpan * padFrac).let { if (isLogScale) it.coerceAtLeast(1e-7) else it }
        val maxPrice = (rawMax + rawSpan * padFrac).coerceAtLeast(minPrice * 1.0002)
        val range = (maxPrice - minPrice).coerceAtLeast(minSpan)

        val latestMinPrice by rememberUpdatedState(minPrice)
        val latestMaxPrice by rememberUpdatedState(maxPrice)
        val latestRange by rememberUpdatedState(range)
        val latestLogScale by rememberUpdatedState(isLogScale)
        val latestTool by rememberUpdatedState(activeDrawingTool)
        val latestScrubMode by rememberUpdatedState(effectiveScrubMode)

        val canvasBoxModifier = if (fillAvailableHeight) {
            Modifier
                .fillMaxWidth()
                .weight(1f)
        } else {
            Modifier
                .fillMaxWidth()
                .height(chartHeight)
        }
        Box(
            modifier = canvasBoxModifier
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(chartKey, displayBars.size, projReservePx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var moved = false
                            var totalHorizontal = 0f
                            var totalVertical = 0f
                            val downPos = down.position

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) {
                                    if (!moved) {
                                        val curZoom = zoomBarsFloat.roundToInt().coerceIn(minZoomBars, displayBars.size)
                                        val curMaxPan = (displayBars.size - curZoom).coerceAtLeast(0)
                                        val curPan = scrollFromRightFloat.roundToInt().coerceIn(0, curMaxPan)
                                        val curEnd = (displayBars.size - curPan).coerceIn(curZoom, displayBars.size)
                                        val curStart = (curEnd - curZoom).coerceAtLeast(0)
                                        val curReserve = if (predictedUp != null && curPan == 0) projReservePx else 0f
                                        val candlePlotW = (size.width * PLOT_AREA_FRACTION - curReserve).coerceAtLeast(40f)
                                        val localIdx = ((downPos.x / candlePlotW) * curZoom).toInt().coerceIn(0, curZoom - 1)
                                        val targetGlobal = curStart + localIdx

                                        val topPadPx = 14f
                                        val bottomPadPx = with(density) { 18.dp.toPx() }
                                        val chartBottomPx = (size.height - bottomPadPx).coerceAtLeast(topPadPx + 20f)
                                        val chartHPx = (chartBottomPx - topPadPx).coerceAtLeast(10f)
                                        val yNorm = (1.0 - ((downPos.y - topPadPx) / chartHPx)).coerceIn(0.0, 1.0)
                                        val tappedPrice = if (latestLogScale) {
                                            val lMin = ln(latestMinPrice.coerceAtLeast(1e-7))
                                            val lMax = ln(latestMaxPrice.coerceAtLeast(latestMinPrice * 1.0002))
                                            exp(lMin + (lMax - lMin) * yNorm)
                                        } else {
                                            latestMinPrice + latestRange * yNorm
                                        }

                                        when (latestTool) {
                                            ChartDrawingTool.RULER_MEASURE -> {
                                                if (measureStart == null || measureEnd != null) {
                                                    measureStart = targetGlobal to tappedPrice
                                                    measureEnd = null
                                                } else {
                                                    measureEnd = targetGlobal to tappedPrice
                                                }
                                            }
                                            ChartDrawingTool.HORIZONTAL_LINE -> {
                                                onAddHorizontalDrawing?.invoke(tappedPrice)
                                            }
                                            ChartDrawingTool.TRENDLINE -> {
                                                val anchor = pendingTrendStart
                                                if (anchor == null) {
                                                    pendingTrendStart = targetGlobal to tappedPrice
                                                } else {
                                                    onAddTrendDrawing?.invoke(
                                                        anchor.first,
                                                        anchor.second,
                                                        targetGlobal,
                                                        tappedPrice
                                                    )
                                                    pendingTrendStart = null
                                                }
                                            }
                                            ChartDrawingTool.LONG_POSITION,
                                            ChartDrawingTool.SHORT_POSITION -> {
                                                onPositionEntryPriceTap?.invoke(tappedPrice)
                                            }
                                            ChartDrawingTool.CURSOR_PAN,
                                            ChartDrawingTool.CROSSHAIR -> {
                                                updateSelection(if (resolvedGlobalIndex == targetGlobal) null else targetGlobal)
                                            }
                                        }
                                    }
                                    break
                                }

                                if (pressedCount >= 2) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (abs(zoom - 1f) > 0.005f) {
                                        moved = true
                                        val prevZoom = zoomBarsFloat.coerceIn(minZoomBars.toFloat(), displayBars.size.toFloat())
                                        val nextZoom = (prevZoom / zoom).coerceIn(minZoomBars.toFloat(), displayBars.size.toFloat())
                                        zoomBarsFloat = nextZoom
                                        val nextMaxPan = (displayBars.size - nextZoom).coerceAtLeast(0f)
                                        val curPan = scrollFromRightFloat.roundToInt().coerceIn(0, nextMaxPan.roundToInt())
                                        val curReserve = if (predictedUp != null && curPan == 0) projReservePx else 0f
                                        val candlePlotW = (size.width * PLOT_AREA_FRACTION - curReserve).coerceAtLeast(40f)
                                        val panBars = (pan.x / candlePlotW) * nextZoom
                                        scrollFromRightFloat = (scrollFromRightFloat + panBars).coerceIn(0f, nextMaxPan)
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                } else {
                                    val change = event.changes.first()
                                    val dx = change.position.x - change.previousPosition.x
                                    val dy = change.position.y - change.previousPosition.y
                                    totalHorizontal += abs(dx)
                                    totalVertical += abs(dy)

                                    if (totalHorizontal > 8f || totalVertical > 8f) {
                                        moved = true
                                    }

                                    if (latestScrubMode) {
                                        val curZoom = zoomBarsFloat.roundToInt().coerceIn(minZoomBars, displayBars.size)
                                        val curMaxPan = (displayBars.size - curZoom).coerceAtLeast(0)
                                        val curPan = scrollFromRightFloat.roundToInt().coerceIn(0, curMaxPan)
                                        val curEnd = (displayBars.size - curPan).coerceIn(curZoom, displayBars.size)
                                        val curStart = (curEnd - curZoom).coerceAtLeast(0)
                                        val curReserve = if (predictedUp != null && curPan == 0) projReservePx else 0f
                                        val candlePlotW = (size.width * PLOT_AREA_FRACTION - curReserve).coerceAtLeast(40f)
                                        val localIdx = ((change.position.x / candlePlotW) * curZoom).toInt().coerceIn(0, curZoom - 1)
                                        updateSelection(curStart + localIdx)
                                        if (abs(dx) >= abs(dy)) change.consume()
                                    } else if (totalHorizontal > totalVertical * 0.9f && abs(dx) > 0.5f) {
                                        val curZoom = zoomBarsFloat.coerceIn(minZoomBars.toFloat(), displayBars.size.toFloat())
                                        val curMaxPan = (displayBars.size - curZoom).coerceAtLeast(0f)
                                        if (curMaxPan > 0f) {
                                            val curPan = scrollFromRightFloat.roundToInt().coerceIn(0, curMaxPan.roundToInt())
                                            val curReserve = if (predictedUp != null && curPan == 0) projReservePx else 0f
                                            val candlePlotW = (size.width * PLOT_AREA_FRACTION - curReserve).coerceAtLeast(40f)
                                            val panBars = (dx / candlePlotW) * curZoom
                                            scrollFromRightFloat = (scrollFromRightFloat + panBars).coerceIn(0f, curMaxPan)
                                        }
                                        change.consume()
                                    }
                                }
                            }
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                if (w < 8f || h < 8f) return@Canvas
                val plotW = w * PLOT_AREA_FRACTION
                val candlePlotW = (plotW - projReservePx).coerceAtLeast(40f)
                val topPad = 14f
                val bottomPad = with(density) { 18.dp.toPx() }.coerceAtMost(h * 0.25f)
                val chartBottom = (h - bottomPad).coerceAtLeast(topPad + 20f)
                val chartH = (chartBottom - topPad).coerceAtLeast(10f)
                val logMin = ln(minPrice.coerceAtLeast(1e-7))
                val logMax = ln(maxPrice.coerceAtLeast(minPrice * 1.0002))
                val logRange = (logMax - logMin).coerceAtLeast(1e-6)

                fun yFor(price: Double): Float {
                    return if (isLogScale) {
                        val lp = ln(price.coerceAtLeast(1e-7))
                        topPad + chartH * (1f - ((lp - logMin) / logRange).toFloat())
                    } else {
                        topPad + chartH * (1f - ((price - minPrice) / range).toFloat())
                    }
                }

                val lastBarForAxis = visibleBars.last()
                val lastAxisY = yFor(lastBarForAxis.close).coerceIn(topPad, chartBottom)
                val axisPillH = priceTagPx + 10f
                val activeAxisCountdown = candleCountdown?.takeIf { !it.isMarketClosed }
                val countdownPillH = if (activeAxisCountdown != null) countdownTagPx + 7f else 0f
                val axisStackH = axisPillH + if (activeAxisCountdown != null) countdownPillH + 1f else 0f
                val lastAxisPillTop = (lastAxisY - axisPillH / 2f).coerceIn(topPad, (chartBottom - axisStackH).coerceAtLeast(topPad))
                val occupiedAxisPills = mutableListOf(
                    (lastAxisPillTop - 4f)..(lastAxisPillTop + axisStackH + 4f)
                )
                val inlinePillH = zoneLabelPx + 8f
                val occupiedInlineRects = mutableListOf<FloatArray>()
                data class DeferredInlinePill(
                    val priority: Int,
                    val text: String,
                    val anchorY: Float,
                    val accentColor: Color,
                    val preferredX: Float,
                    val avoidLeftOverlap: Boolean,
                    val placeAbove: Boolean
                )
                val deferredInlinePills = mutableListOf<DeferredInlinePill>()

                fun collidesWithInline(left: Float, top: Float, right: Float, bottom: Float): Boolean {
                    return occupiedInlineRects.any { r ->
                        left <= r[2] + 4f && right >= r[0] - 4f &&
                            top <= r[3] + 2f && bottom >= r[1] - 2f
                    }
                }

                fun drawLevelInlinePill(
                    text: String,
                    anchorY: Float,
                    accentColor: Color,
                    preferredX: Float = 6f,
                    avoidLeftOverlap: Boolean = true,
                    placeAbove: Boolean = true
                ) {
                    levelPillTextPaint.color = accentColor.toArgb()
                    val textW = levelPillTextPaint.measureText(text)
                    val boxW = textW + 10f
                    val boxX = preferredX.coerceIn(4f, (plotW - boxW - 4f).coerceAtLeast(4f))
                    val minTop = topPad + 1f
                    val maxTop = (chartBottom - inlinePillH - 1f).coerceAtLeast(minTop)
                    var boxTop = (if (placeAbove) anchorY - inlinePillH - 2f else anchorY + 2f)
                        .coerceIn(minTop, maxTop)

                    if (avoidLeftOverlap) {
                        val stepShift = inlinePillH + 2f
                        if (collidesWithInline(boxX, boxTop, boxX + boxW, boxTop + inlinePillH)) {
                            var resolvedTop: Float? = null
                            for (step in 1..6) {
                                val candA = if (placeAbove) boxTop - step * stepShift else boxTop + step * stepShift
                                val candB = if (placeAbove) boxTop + step * stepShift else boxTop - step * stepShift
                                if (candA in minTop..maxTop && !collidesWithInline(boxX, candA, boxX + boxW, candA + inlinePillH)) {
                                    resolvedTop = candA
                                    break
                                }
                                if (candB in minTop..maxTop && !collidesWithInline(boxX, candB, boxX + boxW, candB + inlinePillH)) {
                                    resolvedTop = candB
                                    break
                                }
                            }
                            if (resolvedTop == null) return
                            boxTop = resolvedTop
                        }
                    }
                    occupiedInlineRects.add(floatArrayOf(boxX, boxTop, boxX + boxW, boxTop + inlinePillH))

                    drawRoundRect(
                        color = ObsidianBg.copy(alpha = 0.90f),
                        topLeft = Offset(boxX, boxTop),
                        size = Size(boxW, inlinePillH),
                        cornerRadius = CornerRadius(5f, 5f)
                    )
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.72f),
                        topLeft = Offset(boxX, boxTop),
                        size = Size(boxW, inlinePillH),
                        cornerRadius = CornerRadius(5f, 5f),
                        style = Stroke(width = 1.2f)
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        text,
                        boxX + 5f,
                        boxTop + inlinePillH / 2f + zoneLabelPx * 0.34f,
                        levelPillTextPaint
                    )
                }

                fun drawLevelAxisPill(price: Double, accentColor: Color) {
                    if (price !in minPrice..maxPrice) return
                    val y = yFor(price).coerceIn(topPad, chartBottom)
                    val pTop = (y - inlinePillH / 2f).coerceIn(topPad, (chartBottom - inlinePillH).coerceAtLeast(topPad))
                    val rangePill = (pTop - 4f)..(pTop + inlinePillH + 4f)
                    if (occupiedAxisPills.any { rangePill.start <= it.endInclusive && rangePill.endInclusive >= it.start }) {
                        return
                    }
                    occupiedAxisPills.add(rangePill)
                    val pillWidth = (w - plotW - 6f).coerceAtLeast(24f)
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.22f),
                        topLeft = Offset(plotW + 4f, pTop),
                        size = Size(pillWidth, inlinePillH),
                        cornerRadius = CornerRadius(5f, 5f)
                    )
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.85f),
                        topLeft = Offset(plotW + 4f, pTop),
                        size = Size(pillWidth, inlinePillH),
                        cornerRadius = CornerRadius(5f, 5f),
                        style = Stroke(width = 1.1f)
                    )
                    levelPillTextPaint.color = accentColor.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        formatAxisPrice(price, currencySymbol, exchangeHint, symHint),
                        plotW + 7f,
                        pTop + inlinePillH / 2f + zoneLabelPx * 0.34f,
                        levelPillTextPaint
                    )
                }

                // Horizontal gridlines + deferred Right Y-Axis price scale labels (drawn after pills to avoid overlap)
                val gridEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
                val gridSteps = if (chartH < 240f) 2 else 3
                val pendingGridAxisLabels = mutableListOf<Pair<Float, String>>()
                for (step in 0..gridSteps) {
                    val frac = step.toFloat() / gridSteps
                    val y = topPad + chartH * frac
                    val gridPrice = if (isLogScale) {
                        exp(logMax - logRange * frac)
                    } else {
                        maxPrice - range * frac
                    }
                    drawLine(
                        color = TerminalBorder.copy(alpha = 0.55f),
                        start = Offset(0f, y),
                        end = Offset(plotW, y),
                        strokeWidth = 1f,
                        pathEffect = gridEffect
                    )
                    val labelMinY = topPad + axisLabelPx
                    val labelMaxY = chartBottom.coerceAtLeast(labelMinY)
                    val labelY = (y + axisLabelPx * 0.35f).coerceIn(labelMinY, labelMaxY)
                    pendingGridAxisLabels.add(
                        labelY to formatAxisPrice(gridPrice, currencySymbol, exchangeHint, symHint)
                    )
                }

                // Axis dividers
                drawLine(
                    color = TerminalBorder.copy(alpha = 0.7f),
                    start = Offset(plotW, topPad),
                    end = Offset(plotW, chartBottom),
                    strokeWidth = 1f
                )
                drawLine(
                    color = TerminalBorder.copy(alpha = 0.7f),
                    start = Offset(0f, chartBottom),
                    end = Offset(plotW, chartBottom),
                    strokeWidth = 1f
                )

                val stepX = candlePlotW / visibleBars.size.coerceAtLeast(1)

                val visibleCrosshairIdx = resolvedGlobalIndex?.takeIf { it in startIndex until endIndex }
                val crosshairAxisText = visibleCrosshairIdx?.let { gIdx ->
                    formatChartCrosshairAxisDate(
                        timestampSec = displayBars[gIdx].timestampSec,
                        timeframe = timeframe,
                        isIntraday = isIntradayBars,
                        spanSec = spanSec,
                        medianSpacingSec = medianSpacingSec,
                        crossesMultipleDays = crossesMultipleDays,
                        exchange = exchangeHint,
                        symbol = symHint,
                        assetClass = resolvedAssetClass,
                        exchangeTimezoneName = exchangeTimezoneName
                    )
                }
                val crosshairPillBounds = if (visibleCrosshairIdx != null && crosshairAxisText != null) {
                    val localIdx = visibleCrosshairIdx - startIndex
                    val cx = stepX * localIdx + stepX * 0.5f
                    val textW = crosshairAxisTextPaint.measureText(crosshairAxisText)
                    val pillW = (textW + 12f).coerceAtMost(plotW - 4f)
                    val pillLeft = (cx - pillW / 2f).coerceIn(2f, (plotW - pillW - 2f).coerceAtLeast(2f))
                    pillLeft..(pillLeft + pillW)
                } else null

                // X-Axis time/date labels (non-overlapping, anchored to market/bar timezone)
                val tickIndices = if (visibleBars.size <= 4) {
                    visibleBars.indices.toList()
                } else {
                    listOf(
                        0,
                        visibleBars.lastIndex / 3,
                        (visibleBars.lastIndex * 2) / 3,
                        visibleBars.lastIndex
                    ).distinct()
                }
                var lastTickRight = Float.NEGATIVE_INFINITY
                tickIndices.forEach { tIdx ->
                    val label = formatChartAxisDate(
                        timestampSec = visibleBars[tIdx].timestampSec,
                        timeframe = timeframe,
                        isIntraday = isIntradayBars,
                        spanSec = spanSec,
                        medianSpacingSec = medianSpacingSec,
                        crossesMultipleYears = crossesMultipleYears,
                        crossesMultipleDays = crossesMultipleDays,
                        exchange = exchangeHint,
                        symbol = symHint,
                        assetClass = resolvedAssetClass,
                        exchangeTimezoneName = exchangeTimezoneName
                    )
                    val rawX = stepX * tIdx + stepX * 0.5f
                    val textW = xAxisTextPaint.measureText(label)
                    val halfText = textW / 2f
                    val clampedX = rawX.coerceIn(halfText + 2f, (plotW - halfText - 2f).coerceAtLeast(halfText + 2f))
                    val tickLeft = clampedX - halfText
                    val tickRight = clampedX + halfText
                    val overlapsPrev = tickLeft < lastTickRight + 8f
                    val overlapsCrosshair = crosshairPillBounds != null &&
                        tickLeft <= crosshairPillBounds.endInclusive + 6f &&
                        tickRight >= crosshairPillBounds.start - 6f
                    if (!overlapsPrev && !overlapsCrosshair) {
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            clampedX,
                            h - 4f,
                            xAxisTextPaint
                        )
                        lastTickRight = tickRight
                    }
                }

                // PRO Indicator 1: Visible-Range Volume Profile (VPVR) + POC + Value Area
                if (visibleVolumeProfile != null) {
                    val vp = visibleVolumeProfile
                    val vaTopY = yFor(vp.vahPrice).coerceIn(topPad, chartBottom)
                    val vaBotY = yFor(vp.valPrice).coerceIn(topPad, chartBottom)
                    drawRect(
                        color = AiCyan.copy(alpha = 0.05f),
                        topLeft = Offset(0f, min(vaTopY, vaBotY)),
                        size = Size(plotW, abs(vaBotY - vaTopY).coerceAtLeast(2f))
                    )
                    val maxBarW = plotW * 0.20f
                    vp.bins.forEach { bin ->
                        val topY = yFor(bin.highPrice).coerceIn(topPad, chartBottom)
                        val botY = yFor(bin.lowPrice).coerceIn(topPad, chartBottom)
                        val rowH = abs(botY - topY).coerceAtLeast(2f)
                        val rowTop = min(topY, botY)
                        val totalW = ((bin.totalVolume / vp.maxBucketVolume) * maxBarW).toFloat()
                        val bullW = ((bin.bullVolume / vp.maxBucketVolume) * maxBarW).toFloat()
                        val bearW = (totalW - bullW).coerceAtLeast(0f)
                        val isPoc = vp.pocPrice in bin.lowPrice..bin.highPrice
                        if (bullW > 0f) {
                            drawRect(
                                color = if (isPoc) RiskAmber.copy(alpha = 0.55f) else BullEmerald.copy(alpha = 0.22f),
                                topLeft = Offset(plotW - totalW, rowTop),
                                size = Size(bullW, (rowH - 1f).coerceAtLeast(1f))
                            )
                        }
                        if (bearW > 0f) {
                            drawRect(
                                color = if (isPoc) RiskAmber.copy(alpha = 0.42f) else BearCoral.copy(alpha = 0.22f),
                                topLeft = Offset(plotW - bearW, rowTop),
                                size = Size(bearW, (rowH - 1f).coerceAtLeast(1f))
                            )
                        }
                    }
                    if (vp.pocPrice in minPrice..maxPrice) {
                        val pocY = yFor(vp.pocPrice)
                        drawLine(
                            color = RiskAmber.copy(alpha = 0.85f),
                            start = Offset(0f, pocY),
                            end = Offset(plotW, pocY),
                            strokeWidth = 1.6f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 4f), 0f)
                        )
                        if (!(chartH < 175f && showLevelStrip && showTradeLevels)) {
                            deferredInlinePills.add(
                                DeferredInlinePill(
                                    priority = 4,
                                    text = "POC ${formatAxisPrice(vp.pocPrice, currencySymbol, exchangeHint, symHint)}",
                                    anchorY = pocY,
                                    accentColor = RiskAmber,
                                    preferredX = 6f,
                                    avoidLeftOverlap = true,
                                    placeAbove = true
                                )
                            )
                        }
                    }
                }

                // PRO Indicator 2: Smart Money Concepts (FVG & Order Blocks)
                if (visibleSmcZones.isNotEmpty()) {
                    visibleSmcZones.forEach { zone ->
                        if (zone.highPrice < minPrice || zone.lowPrice > maxPrice) return@forEach
                        val localStart = (zone.startBarIndex - startIndex).coerceIn(0, visibleBars.lastIndex)
                        val zoneX = stepX * localStart
                        val topY = yFor(zone.highPrice).coerceIn(topPad, chartBottom)
                        val botY = yFor(zone.lowPrice).coerceIn(topPad, chartBottom)
                        val boxTop = min(topY, botY)
                        val boxH = abs(botY - topY).coerceAtLeast(4f)
                        val zoneColor = if (zone.isBullish) BullEmerald else BearCoral
                        drawRect(
                            color = zoneColor.copy(alpha = 0.13f),
                            topLeft = Offset(zoneX, boxTop),
                            size = Size((plotW - zoneX).coerceAtLeast(6f), boxH)
                        )
                        drawRect(
                            color = zoneColor.copy(alpha = 0.48f),
                            topLeft = Offset(zoneX, boxTop),
                            size = Size((plotW - zoneX).coerceAtLeast(6f), boxH),
                            style = Stroke(width = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f))
                        )
                        val tagX = zoneX + 4f
                        val tagBaseline = (boxTop + zoneLabelPx + 2f).coerceAtMost(chartBottom - 2f)
                        val tagW = zoneTextPaint.measureText(zone.type.tag)
                        val tagTop = (tagBaseline - zoneLabelPx).coerceAtLeast(topPad)
                        if (!collidesWithInline(tagX, tagTop, tagX + tagW, tagBaseline)) {
                            occupiedInlineRects.add(floatArrayOf(tagX, tagTop, tagX + tagW, tagBaseline))
                            drawContext.canvas.nativeCanvas.drawText(
                                zone.type.tag,
                                tagX,
                                tagBaseline,
                                zoneTextPaint
                            )
                        }
                    }
                }

                // PRO Indicator 3: Ichimoku Cloud (Kumo fill + Tenkan + Kijun)
                if (showIchimoku && ichiSenA.size == visibleBars.size && ichiSenB.size == visibleBars.size) {
                    for (i in 1 until visibleBars.size) {
                        val a1 = ichiSenA[i - 1] ?: continue
                        val a2 = ichiSenA[i] ?: continue
                        val b1 = ichiSenB[i - 1] ?: continue
                        val b2 = ichiSenB[i] ?: continue
                        val x1 = stepX * (i - 1) + stepX * 0.5f
                        val x2 = stepX * i + stepX * 0.5f
                        cloudPath.reset()
                        cloudPath.moveTo(x1, yFor(a1).coerceIn(topPad, chartBottom))
                        cloudPath.lineTo(x2, yFor(a2).coerceIn(topPad, chartBottom))
                        cloudPath.lineTo(x2, yFor(b2).coerceIn(topPad, chartBottom))
                        cloudPath.lineTo(x1, yFor(b1).coerceIn(topPad, chartBottom))
                        cloudPath.close()
                        val bullCloud = (a1 + a2) >= (b1 + b2)
                        drawPath(
                            path = cloudPath,
                            color = if (bullCloud) BullEmerald.copy(alpha = 0.16f) else BearCoral.copy(alpha = 0.16f)
                        )
                    }

                    senAPath.reset()
                    senBPath.reset()
                    tenkanPath.reset()
                    kijunPath.reset()
                    var aStart = false
                    var bStart = false
                    var tStart = false
                    var kStart = false
                    for (i in visibleBars.indices) {
                        val x = stepX * i + stepX * 0.5f
                        ichiSenA[i]?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!aStart) { senAPath.moveTo(x, y); aStart = true } else senAPath.lineTo(x, y)
                        }
                        ichiSenB[i]?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!bStart) { senBPath.moveTo(x, y); bStart = true } else senBPath.lineTo(x, y)
                        }
                        ichiTenkan.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!tStart) { tenkanPath.moveTo(x, y); tStart = true } else tenkanPath.lineTo(x, y)
                        }
                        ichiKijun.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!kStart) { kijunPath.moveTo(x, y); kStart = true } else kijunPath.lineTo(x, y)
                        }
                    }
                    drawPath(senAPath, color = BullEmerald.copy(alpha = 0.5f), style = Stroke(1.3f))
                    drawPath(senBPath, color = BearCoral.copy(alpha = 0.5f), style = Stroke(1.3f))
                    drawPath(tenkanPath, color = AiCyan.copy(alpha = 0.85f), style = Stroke(1.6f))
                    drawPath(kijunPath, color = IchimokuKijunPink.copy(alpha = 0.85f), style = Stroke(1.6f))
                }

                // Auto-Anchored Fibonacci Retracement, Golden Pocket & Extension
                if (showFibonacci) {
                    val autoFib = technicals.structureAnalysis?.autoFibonacci
                    val fibDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                    if (autoFib != null) {
                        val pocketTopY = yFor(max(autoFib.level500, autoFib.level618).coerceIn(minPrice, maxPrice))
                        val pocketBotY = yFor(min(autoFib.level500, autoFib.level618).coerceIn(minPrice, maxPrice))
                        drawRect(
                            color = RiskAmber.copy(alpha = 0.08f),
                            topLeft = Offset(0f, min(pocketTopY, pocketBotY)),
                            size = Size(plotW, abs(pocketBotY - pocketTopY).coerceAtLeast(3f))
                        )
                        val fibPairs = listOf(
                            "23.6%" to autoFib.level236,
                            "38.2%" to autoFib.level382,
                            "50.0%" to autoFib.level500,
                            "61.8%" to autoFib.level618,
                            "78.6%" to autoFib.level786,
                            "127.2%" to autoFib.ext1272
                        )
                        fibPairs.forEach { (ratioLabel, lvl) ->
                            if (lvl in minPrice..maxPrice) {
                                val fy = yFor(lvl)
                                val isGolden = ratioLabel == "50.0%" || ratioLabel == "61.8%"
                                val lineColor = when {
                                    ratioLabel == "127.2%" -> BullEmerald.copy(alpha = 0.55f)
                                    isGolden -> RiskAmber.copy(alpha = 0.72f)
                                    else -> RiskAmber.copy(alpha = 0.40f)
                                }
                                drawLine(
                                    color = lineColor,
                                    start = Offset(0f, fy),
                                    end = Offset(plotW, fy),
                                    strokeWidth = if (isGolden) 1.7f else 1.2f,
                                    pathEffect = fibDash
                                )
                                val fibText = "$ratioLabel ${formatAxisPrice(lvl, currencySymbol, exchangeHint, symHint)}"
                                val fibBaseY = (fy - 3f).coerceAtLeast(topPad + zoneLabelPx)
                                val fibW = zoneTextPaint.measureText(fibText)
                                val fibTop = (fibBaseY - zoneLabelPx).coerceAtLeast(topPad)
                                if (!collidesWithInline(4f, fibTop, 4f + fibW, fibBaseY)) {
                                    occupiedInlineRects.add(floatArrayOf(4f, fibTop, 4f + fibW, fibBaseY))
                                    drawContext.canvas.nativeCanvas.drawText(
                                        fibText,
                                        4f,
                                        fibBaseY,
                                        zoneTextPaint
                                    )
                                }
                            }
                        }
                        // Draw auto-anchored swing impulse vector if endpoints are visible
                        val loLocal = autoFib.anchorLowBar - startIndex
                        val hiLocal = autoFib.anchorHighBar - startIndex
                        if (loLocal in visibleBars.indices || hiLocal in visibleBars.indices) {
                            val x1 = stepX * loLocal + stepX * 0.5f
                            val y1 = yFor(autoFib.swingLow).coerceIn(topPad, chartBottom)
                            val x2 = stepX * hiLocal + stepX * 0.5f
                            val y2 = yFor(autoFib.swingHigh).coerceIn(topPad, chartBottom)
                            drawLine(
                                color = RiskAmber.copy(alpha = 0.50f),
                                start = Offset(x1.coerceIn(0f, plotW), y1),
                                end = Offset(x2.coerceIn(0f, plotW), y2),
                                strokeWidth = 1.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f), 0f)
                            )
                        }
                    } else {
                        val fibs = listOf(
                            "38.2%" to technicals.fibLevels.level382,
                            "50.0%" to technicals.fibLevels.level500,
                            "61.8%" to technicals.fibLevels.level618
                        )
                        fibs.forEach { (ratioLabel, lvl) ->
                            if (lvl in minPrice..maxPrice) {
                                val fy = yFor(lvl)
                                drawLine(
                                    color = RiskAmber.copy(alpha = 0.52f),
                                    start = Offset(0f, fy),
                                    end = Offset(plotW, fy),
                                    strokeWidth = 1.4f,
                                    pathEffect = fibDash
                                )
                                val fibBaseY = (fy - 3f).coerceAtLeast(topPad + zoneLabelPx)
                                val fibW = zoneTextPaint.measureText(ratioLabel)
                                val fibTop = (fibBaseY - zoneLabelPx).coerceAtLeast(topPad)
                                if (!collidesWithInline(4f, fibTop, 4f + fibW, fibBaseY)) {
                                    occupiedInlineRects.add(floatArrayOf(4f, fibTop, 4f + fibW, fibBaseY))
                                    drawContext.canvas.nativeCanvas.drawText(
                                        ratioLabel,
                                        4f,
                                        fibBaseY,
                                        zoneTextPaint
                                    )
                                }
                            }
                        }
                    }
                }

                // Auto-Drawn Support & Resistance Trendlines + Key Pivot S1/R1 Price Lines
                val structure = technicals.structureAnalysis
                if (showTrendlines) {
                    val srDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    val s1Price = technicals.pivotLevels.s1
                    if (s1Price in minPrice..maxPrice) {
                        val s1Y = yFor(s1Price)
                        drawLine(
                            color = BullEmerald.copy(alpha = 0.60f),
                            start = Offset(0f, s1Y),
                            end = Offset(plotW, s1Y),
                            strokeWidth = 1.5f,
                            pathEffect = srDash
                        )
                        if (!(chartH < 175f && showLevelStrip && showTradeLevels)) {
                            deferredInlinePills.add(
                                DeferredInlinePill(
                                    priority = 3,
                                    text = "SUP ${formatAxisPrice(s1Price, currencySymbol, exchangeHint, symHint)}",
                                    anchorY = s1Y,
                                    accentColor = BullEmerald,
                                    preferredX = 6f,
                                    avoidLeftOverlap = true,
                                    placeAbove = false
                                )
                            )
                        }
                        drawLevelAxisPill(s1Price, BullEmerald)
                    }
                    val r1Price = technicals.pivotLevels.r1
                    if (r1Price in minPrice..maxPrice) {
                        val r1Y = yFor(r1Price)
                        drawLine(
                            color = BearCoral.copy(alpha = 0.60f),
                            start = Offset(0f, r1Y),
                            end = Offset(plotW, r1Y),
                            strokeWidth = 1.5f,
                            pathEffect = srDash
                        )
                        if (!(chartH < 175f && showLevelStrip && showTradeLevels)) {
                            deferredInlinePills.add(
                                DeferredInlinePill(
                                    priority = 3,
                                    text = "RES ${formatAxisPrice(r1Price, currencySymbol, exchangeHint, symHint)}",
                                    anchorY = r1Y,
                                    accentColor = BearCoral,
                                    preferredX = 6f,
                                    avoidLeftOverlap = true,
                                    placeAbove = true
                                )
                            )
                        }
                        drawLevelAxisPill(r1Price, BearCoral)
                    }

                    if (structure != null && structure.trendlines.isNotEmpty()) {
                        structure.trendlines.forEach { line ->
                            val drawStartIdx = max(line.start.barIndex, startIndex)
                            val drawEndIdx = min(line.end.barIndex, endIndex - 1)
                            if (drawEndIdx <= drawStartIdx) return@forEach

                            val startPrice = line.start.price + line.slopePerBar * (drawStartIdx - line.start.barIndex)
                            val endPrice = line.start.price + line.slopePerBar * (drawEndIdx - line.start.barIndex)
                            val x1 = stepX * (drawStartIdx - startIndex) + stepX * 0.5f
                            val x2 = stepX * (drawEndIdx - startIndex) + stepX * 0.5f
                            val y1 = yFor(startPrice).coerceIn(topPad, chartBottom)
                            val y2 = yFor(endPrice).coerceIn(topPad, chartBottom)

                            val lineColor = if (line.isSupport) {
                                if (line.breakoutTriggered) BearCoral else BullEmerald
                            } else {
                                if (line.breakoutTriggered) BullEmerald else BearCoral
                            }
                            drawLine(
                                color = lineColor.copy(alpha = 0.85f),
                                start = Offset(x1, y1),
                                end = Offset(x2, y2),
                                strokeWidth = if (line.breakoutTriggered) 2.8f else 2.1f,
                                cap = StrokeCap.Round
                            )
                            if (line.start.barIndex in startIndex until endIndex) {
                                drawCircle(
                                    color = lineColor,
                                    radius = 4f,
                                    center = Offset(x1, y1)
                                )
                            }
                            drawCircle(
                                color = lineColor,
                                radius = if (line.breakoutTriggered) 5.5f else 3.8f,
                                center = Offset(x2, y2)
                            )
                            val priceTag = formatAxisPrice(endPrice, currencySymbol, exchangeHint, symHint)
                            val tag = if (line.isSupport) {
                                if (line.breakoutTriggered) "SUP $priceTag • BRK" else "SUP $priceTag"
                            } else {
                                if (line.breakoutTriggered) "RES $priceTag • BRK" else "RES $priceTag"
                            }
                            levelPillTextPaint.color = lineColor.toArgb()
                            val tagW = levelPillTextPaint.measureText(tag)
                            val labelX = (x2 - tagW - 14f).coerceIn(4f, (plotW - tagW - 14f).coerceAtLeast(4f))
                            deferredInlinePills.add(
                                DeferredInlinePill(
                                    priority = 2,
                                    text = tag,
                                    anchorY = y2,
                                    accentColor = lineColor,
                                    preferredX = labelX,
                                    avoidLeftOverlap = true,
                                    placeAbove = !line.isSupport
                                )
                            )
                            drawLevelAxisPill(endPrice, lineColor)
                        }
                    }
                }

                // Recognized Chart Pattern Geometry Overlay
                if (showAutoPatterns && structure != null && structure.patterns.isNotEmpty()) {
                    val topPattern = structure.patterns.first()
                    topPattern.lines.forEach { seg ->
                        val clampedStart = seg.startBar.coerceIn(startIndex, endIndex - 1)
                        val clampedEnd = seg.endBar.coerceIn(startIndex, endIndex - 1)
                        if (clampedEnd <= clampedStart && seg.startBar != seg.endBar) return@forEach
                        val dxSeg = (seg.endBar - seg.startBar).coerceAtLeast(1)
                        val pStart = seg.startPrice + (seg.endPrice - seg.startPrice) * ((clampedStart - seg.startBar).toDouble() / dxSeg)
                        val pEnd = seg.startPrice + (seg.endPrice - seg.startPrice) * ((clampedEnd - seg.startBar).toDouble() / dxSeg)
                        val sx1 = stepX * (clampedStart - startIndex) + stepX * 0.5f
                        val sx2 = stepX * (clampedEnd - startIndex) + stepX * 0.5f
                        val sy1 = yFor(pStart).coerceIn(topPad, chartBottom)
                        val sy2 = yFor(pEnd).coerceIn(topPad, chartBottom)
                        val patColor = when (topPattern.isBullish) {
                            true -> BullEmerald.copy(alpha = 0.72f)
                            false -> BearCoral.copy(alpha = 0.72f)
                            null -> AiCyan.copy(alpha = 0.72f)
                        }
                        drawLine(
                            color = patColor,
                            start = Offset(sx1, sy1),
                            end = Offset(sx2, sy2),
                            strokeWidth = 2.0f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 5f), 0f)
                        )
                    }
                    if (chartH >= 110f) {
                        val patColor = when (topPattern.isBullish) {
                            true -> BullEmerald
                            false -> BearCoral
                            null -> AiCyan
                        }
                        deferredInlinePills.add(
                            DeferredInlinePill(
                                priority = 1,
                                text = "${topPattern.name} • ${topPattern.historicalWinRatePct}% Odds",
                                anchorY = topPad + inlinePillH + 4f,
                                accentColor = patColor,
                                preferredX = 6f,
                                avoidLeftOverlap = true,
                                placeAbove = true
                            )
                        )
                    }
                }

                // Entry Zone, Take-Profit Target & Stop-Loss
                if (showTradeLevels) {
                    val entryHigh = technicals.entryZoneHigh
                    val entryLow = technicals.entryZoneLow
                    if (entryHigh >= minPrice && entryLow <= maxPrice) {
                        val bandTop = yFor(entryHigh.coerceIn(minPrice, maxPrice))
                        val bandBot = yFor(entryLow.coerceIn(minPrice, maxPrice))
                        val top = min(bandTop, bandBot)
                        val bandH = max(3f, abs(bandBot - bandTop))
                        drawRect(
                            color = AiCyan.copy(alpha = 0.11f),
                            topLeft = Offset(0f, top),
                            size = Size(plotW, bandH)
                        )
                        drawLine(
                            color = AiCyan.copy(alpha = 0.65f),
                            start = Offset(0f, top),
                            end = Offset(plotW, top),
                            strokeWidth = 1.4f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                        deferredInlinePills.add(
                            DeferredInlinePill(
                                priority = 0,
                                text = "ENTRY ${formatAxisPrice(entryLow, currencySymbol, exchangeHint, symHint)}–${formatAxisPrice(entryHigh, currencySymbol, exchangeHint, symHint)}",
                                anchorY = top,
                                accentColor = AiCyan,
                                preferredX = 6f,
                                avoidLeftOverlap = true,
                                placeAbove = true
                            )
                        )
                    }

                    val levelDash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                    if (technicals.stopLossLevel in minPrice..maxPrice) {
                        val slY = yFor(technicals.stopLossLevel)
                        drawRect(
                            color = BearCoral.copy(alpha = 0.09f),
                            topLeft = Offset(0f, slY),
                            size = Size(plotW, (chartBottom - slY).coerceAtLeast(0f))
                        )
                        drawLine(
                            color = BearCoral.copy(alpha = 0.90f),
                            start = Offset(0f, slY),
                            end = Offset(plotW, slY),
                            strokeWidth = 2.2f,
                            pathEffect = levelDash
                        )
                        deferredInlinePills.add(
                            DeferredInlinePill(
                                priority = 0,
                                text = "SL ${formatAxisPrice(technicals.stopLossLevel, currencySymbol, exchangeHint, symHint)}",
                                anchorY = slY,
                                accentColor = BearCoral,
                                preferredX = 6f,
                                avoidLeftOverlap = true,
                                placeAbove = false
                            )
                        )
                        drawLevelAxisPill(technicals.stopLossLevel, BearCoral)
                    }

                    if (technicals.takeProfit1 in minPrice..maxPrice) {
                        val tpY = yFor(technicals.takeProfit1)
                        drawLine(
                            color = BullEmerald.copy(alpha = 0.88f),
                            start = Offset(0f, tpY),
                            end = Offset(plotW, tpY),
                            strokeWidth = 2.2f,
                            pathEffect = levelDash
                        )
                        deferredInlinePills.add(
                            DeferredInlinePill(
                                priority = 0,
                                text = "TP1 ${formatAxisPrice(technicals.takeProfit1, currencySymbol, exchangeHint, symHint)}",
                                anchorY = tpY,
                                accentColor = BullEmerald,
                                preferredX = 6f,
                                avoidLeftOverlap = true,
                                placeAbove = true
                            )
                        )
                        drawLevelAxisPill(technicals.takeProfit1, BullEmerald)
                    }
                }

                val maxInlinePills = if (chartH < 175f) 4 else 8
                deferredInlinePills
                    .sortedBy { it.priority }
                    .take(maxInlinePills)
                    .forEach { pill ->
                        drawLevelInlinePill(
                            text = pill.text,
                            anchorY = pill.anchorY,
                            accentColor = pill.accentColor,
                            preferredX = pill.preferredX,
                            avoidLeftOverlap = pill.avoidLeftOverlap,
                            placeAbove = pill.placeAbove
                        )
                    }

                val candleW = (stepX * 0.64f).coerceIn(1.3f, 18f)
                val wickW = (stepX * 0.18f).coerceIn(1f, 2.4f)

                // Bollinger envelope
                if (showBollinger) {
                    bbUpperPath.reset()
                    bbLowerPath.reset()
                    var uStarted = false
                    var lStarted = false
                    for (i in visibleBars.indices) {
                        val x = stepX * i + stepX * 0.5f
                        bbUpper.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!uStarted) { bbUpperPath.moveTo(x, y); uStarted = true } else bbUpperPath.lineTo(x, y)
                        }
                        bbLower.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!lStarted) { bbLowerPath.moveTo(x, y); lStarted = true } else bbLowerPath.lineTo(x, y)
                        }
                    }
                    drawPath(bbUpperPath, color = AiCyan.copy(alpha = 0.35f), style = Stroke(1.4f))
                    drawPath(bbLowerPath, color = AiCyan.copy(alpha = 0.35f), style = Stroke(1.4f))
                }

                // Supertrend trailing line segments
                if (showSupertrend) {
                    for (i in 1 until visibleBars.size) {
                        val prevVal = stSeries.getOrNull(i - 1) ?: continue
                        val curVal = stSeries.getOrNull(i) ?: continue
                        val curBull = stBullSeries.getOrNull(i) ?: true
                        val prevBull = stBullSeries.getOrNull(i - 1) ?: curBull
                        if (curBull == prevBull && prevVal in minPrice..maxPrice && curVal in minPrice..maxPrice) {
                            val x1 = stepX * (i - 1) + stepX * 0.5f
                            val x2 = stepX * i + stepX * 0.5f
                            drawLine(
                                color = if (curBull) BullEmerald.copy(alpha = 0.78f) else BearCoral.copy(alpha = 0.78f),
                                start = Offset(x1, yFor(prevVal)),
                                end = Offset(x2, yFor(curVal)),
                                strokeWidth = 2.2f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }

                // Optional Volume Histogram Bars at Bottom 18% of Price Pane
                if (showVolumeBars) {
                    val maxVol = visibleBars.maxOfOrNull { it.volume }?.toDouble()?.coerceAtLeast(1.0) ?: 1.0
                    val volMaxH = chartH * 0.18f
                    val volBarW = (stepX * 0.62f).coerceIn(1.2f, 16f)
                    for (i in visibleBars.indices) {
                        val b = visibleBars[i]
                        val cx = stepX * i + stepX * 0.5f
                        val vh = ((b.volume.toDouble() / maxVol) * volMaxH).toFloat().coerceAtLeast(1.5f)
                        val vColor = if (b.close >= b.open) BullEmerald.copy(alpha = 0.28f) else BearCoral.copy(alpha = 0.28f)
                        drawRect(
                            color = vColor,
                            topLeft = Offset(cx - volBarW / 2f, chartBottom - vh),
                            size = Size(volBarW, vh)
                        )
                    }
                }

                // Candlesticks / Heikin-Ashi / Area Line
                if (candleStyle == ChartCandleStyle.AREA_LINE) {
                    areaLinePath.reset()
                    areaFillPath.reset()
                    for (i in visibleBars.indices) {
                        val cx = stepX * i + stepX * 0.5f
                        val cy = yFor(visibleBars[i].close).coerceIn(topPad, chartBottom)
                        if (i == 0) {
                            areaLinePath.moveTo(cx, cy)
                            areaFillPath.moveTo(cx, chartBottom)
                            areaFillPath.lineTo(cx, cy)
                        } else {
                            areaLinePath.lineTo(cx, cy)
                            areaFillPath.lineTo(cx, cy)
                        }
                    }
                    val lastX = stepX * visibleBars.lastIndex + stepX * 0.5f
                    areaFillPath.lineTo(lastX, chartBottom)
                    areaFillPath.close()
                    val areaColor = if (visibleBars.last().close >= visibleBars.first().open) BullEmerald else BearCoral
                    drawPath(
                        path = areaFillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(areaColor.copy(alpha = 0.28f), Color.Transparent),
                            startY = topPad,
                            endY = chartBottom
                        )
                    )
                    drawPath(areaLinePath, color = areaColor, style = Stroke(2.4f, cap = StrokeCap.Round))
                } else {
                    for (i in visibleBars.indices) {
                        val bar = visibleBars[i]
                        val cx = stepX * i + stepX * 0.5f
                        val isBull = bar.close >= bar.open
                        val color = if (isBull) BullEmerald else BearCoral

                        val yHigh = yFor(bar.high)
                        val yLow = yFor(bar.low)
                        val yOpen = yFor(bar.open)
                        val yClose = yFor(bar.close)

                        drawLine(
                            color = color,
                            start = Offset(cx, yHigh),
                            end = Offset(cx, yLow),
                            strokeWidth = wickW
                        )

                        val bodyTop = min(yOpen, yClose)
                        val bodyHeight = max(1.8f, abs(yClose - yOpen))
                        drawRect(
                            color = color,
                            topLeft = Offset(cx - candleW / 2f, bodyTop),
                            size = Size(candleW, bodyHeight)
                        )
                    }
                }

                // VWAP Overlay
                if (showVwap) {
                    vwapPath.reset()
                    var vStarted = false
                    for (i in visibleBars.indices) {
                        val x = stepX * i + stepX * 0.5f
                        vwapSeries.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!vStarted) { vwapPath.moveTo(x, y); vStarted = true } else vwapPath.lineTo(x, y)
                        }
                    }
                    drawPath(vwapPath, color = VwapViolet, style = Stroke(2.2f, cap = StrokeCap.Round))
                }

                // EMA 9 & SMA 200 Institutional Ribbon
                if (showEma9AndSma200) {
                    ema9Path.reset()
                    sma200Path.reset()
                    var e9Started = false
                    var s200Started = false
                    for (i in visibleBars.indices) {
                        val x = stepX * i + stepX * 0.5f
                        ema9.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!e9Started) { ema9Path.moveTo(x, y); e9Started = true } else ema9Path.lineTo(x, y)
                        }
                        sma200.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!s200Started) { sma200Path.moveTo(x, y); s200Started = true } else sma200Path.lineTo(x, y)
                        }
                    }
                    drawPath(ema9Path, color = Ema9SkyBlue, style = Stroke(1.6f, cap = StrokeCap.Round))
                    drawPath(sma200Path, color = Sma200Pearl.copy(alpha = 0.85f), style = Stroke(2.3f, cap = StrokeCap.Round))
                }

                // EMA 21 & EMA 50 overlays
                ema21Path.reset()
                var e21Started = false
                ema50Path.reset()
                var e50Started = false
                for (i in visibleBars.indices) {
                    val x = stepX * i + stepX * 0.5f
                    ema21.getOrNull(i)?.let {
                        val y = yFor(it).coerceIn(topPad, chartBottom)
                        if (!e21Started) { ema21Path.moveTo(x, y); e21Started = true } else ema21Path.lineTo(x, y)
                    }
                    ema50.getOrNull(i)?.let {
                        val y = yFor(it).coerceIn(topPad, chartBottom)
                        if (!e50Started) { ema50Path.moveTo(x, y); e50Started = true } else ema50Path.lineTo(x, y)
                    }
                }
                drawPath(ema21Path, color = AiCyan, style = Stroke(2.1f, cap = StrokeCap.Round))
                drawPath(ema50Path, color = RiskAmber, style = Stroke(2.1f, cap = StrokeCap.Round))

                // Strong Institutional BUY & SELL Trade Markers
                if (showBuySellMarkers && visibleMarkers.isNotEmpty()) {
                    var lastBuyBadgeRight = Float.NEGATIVE_INFINITY
                    var lastSellBadgeRight = Float.NEGATIVE_INFINITY

                    visibleMarkers.forEach { marker ->
                        val localIdx = marker.barIndex - startIndex
                        val bar = visibleBars.getOrNull(localIdx) ?: return@forEach
                        val cx = stepX * localIdx + stepX * 0.5f
                        val markerColor = if (marker.isBuy) BullEmerald else BearCoral
                        val isSelectedMarker = resolvedGlobalIndex == marker.barIndex
                        val showFullPill = marker.isStrong && stepX >= 10f

                        if (marker.isBuy) {
                            val buyMinY = topPad + 10f
                            val buyMaxY = (chartBottom - 26f).coerceAtLeast(buyMinY)
                            val candleLowY = yFor(bar.low).coerceIn(buyMinY, buyMaxY)
                            val tipY = (candleLowY + 4f).coerceAtMost((chartBottom - 22f).coerceAtLeast(buyMinY))
                            val arrowBaseY = (tipY + if (marker.isStrong) 9f else 7f).coerceAtMost((chartBottom - 13f).coerceAtLeast(tipY + 2f))

                            if (marker.isStrong || isSelectedMarker) {
                                drawLine(
                                    color = markerColor.copy(alpha = if (isSelectedMarker) 0.55f else 0.25f),
                                    start = Offset(cx, yFor(bar.high).coerceIn(topPad, chartBottom)),
                                    end = Offset(cx, tipY),
                                    strokeWidth = if (isSelectedMarker) 2.2f else 1.4f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f)
                                )
                            }

                            val arrowHalf = if (marker.isStrong) 6.5f else 5f
                            triMarkerPath.reset()
                            triMarkerPath.moveTo(cx, tipY)
                            triMarkerPath.lineTo(cx - arrowHalf, arrowBaseY)
                            triMarkerPath.lineTo(cx + arrowHalf, arrowBaseY)
                            triMarkerPath.close()
                            drawPath(triMarkerPath, color = ObsidianBg, style = Stroke(width = 3f))
                            drawPath(triMarkerPath, color = markerColor)

                            val label = when {
                                showFullPill -> "BUY+"
                                marker.isStrong -> "B+"
                                else -> "B"
                            }
                            val textW = markerTagPaint.measureText(label)
                            val pillW = max(if (marker.isStrong) 22f else 18f, textW + 10f)
                            val pillH = if (marker.isStrong) 17f else 15f
                            val pillLeft = (cx - pillW / 2f).coerceIn(2f, (plotW - pillW - 2f).coerceAtLeast(2f))
                            val maxPillTop = (chartBottom - pillH - 2f).coerceAtLeast(topPad + 2f)
                            val pillTop = (arrowBaseY + 1f).coerceIn(topPad + 2f, maxPillTop)

                            val canDrawBadge = pillLeft >= lastBuyBadgeRight + 3f || marker.isStrong || isSelectedMarker
                            if (canDrawBadge) {
                                if (marker.isStrong || isSelectedMarker) {
                                    drawRoundRect(
                                        color = markerColor.copy(alpha = if (isSelectedMarker) 0.45f else 0.26f),
                                        topLeft = Offset(pillLeft - 2.5f, pillTop - 2.5f),
                                        size = Size(pillW + 5f, pillH + 5f),
                                        cornerRadius = CornerRadius(7f, 7f)
                                    )
                                }
                                drawRoundRect(
                                    color = ObsidianBg,
                                    topLeft = Offset(pillLeft - 1f, pillTop - 1f),
                                    size = Size(pillW + 2f, pillH + 2f),
                                    cornerRadius = CornerRadius(5.5f, 5.5f)
                                )
                                drawRoundRect(
                                    color = markerColor,
                                    topLeft = Offset(pillLeft, pillTop),
                                    size = Size(pillW, pillH),
                                    cornerRadius = CornerRadius(5f, 5f)
                                )
                                drawContext.canvas.nativeCanvas.drawText(
                                    label,
                                    pillLeft + pillW / 2f,
                                    pillTop + pillH / 2f + markerBadgePx * 0.34f,
                                    markerTagPaint
                                )
                                lastBuyBadgeRight = pillLeft + pillW
                            }
                        } else {
                            val sellMinY = topPad + 26f
                            val sellMaxY = (chartBottom - 10f).coerceAtLeast(sellMinY)
                            val candleHighY = yFor(bar.high).coerceIn(sellMinY, sellMaxY)
                            val tipY = (candleHighY - 4f).coerceAtLeast((topPad + 22f).coerceAtMost(sellMaxY))
                            val arrowBaseY = (tipY - if (marker.isStrong) 9f else 7f).coerceAtLeast(topPad + 13f)

                            if (marker.isStrong || isSelectedMarker) {
                                drawLine(
                                    color = markerColor.copy(alpha = if (isSelectedMarker) 0.55f else 0.25f),
                                    start = Offset(cx, tipY),
                                    end = Offset(cx, yFor(bar.low).coerceIn(topPad, chartBottom)),
                                    strokeWidth = if (isSelectedMarker) 2.2f else 1.4f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f)
                                )
                            }

                            val arrowHalf = if (marker.isStrong) 6.5f else 5f
                            triMarkerPath.reset()
                            triMarkerPath.moveTo(cx, tipY)
                            triMarkerPath.lineTo(cx - arrowHalf, arrowBaseY)
                            triMarkerPath.lineTo(cx + arrowHalf, arrowBaseY)
                            triMarkerPath.close()
                            drawPath(triMarkerPath, color = ObsidianBg, style = Stroke(width = 3f))
                            drawPath(triMarkerPath, color = markerColor)

                            val label = when {
                                showFullPill -> "SELL+"
                                marker.isStrong -> "S+"
                                else -> "S"
                            }
                            val textW = markerTagPaint.measureText(label)
                            val pillW = max(if (marker.isStrong) 22f else 18f, textW + 10f)
                            val pillH = if (marker.isStrong) 17f else 15f
                            val pillLeft = (cx - pillW / 2f).coerceIn(2f, (plotW - pillW - 2f).coerceAtLeast(2f))
                            val maxPillTop = (chartBottom - pillH - 2f).coerceAtLeast(topPad + 2f)
                            val pillTop = (arrowBaseY - pillH - 1f).coerceIn(topPad + 2f, maxPillTop)

                            val canDrawBadge = pillLeft >= lastSellBadgeRight + 3f || marker.isStrong || isSelectedMarker
                            if (canDrawBadge) {
                                if (marker.isStrong || isSelectedMarker) {
                                    drawRoundRect(
                                        color = markerColor.copy(alpha = if (isSelectedMarker) 0.45f else 0.26f),
                                        topLeft = Offset(pillLeft - 2.5f, pillTop - 2.5f),
                                        size = Size(pillW + 5f, pillH + 5f),
                                        cornerRadius = CornerRadius(7f, 7f)
                                    )
                                }
                                drawRoundRect(
                                    color = ObsidianBg,
                                    topLeft = Offset(pillLeft - 1f, pillTop - 1f),
                                    size = Size(pillW + 2f, pillH + 2f),
                                    cornerRadius = CornerRadius(5.5f, 5.5f)
                                )
                                drawRoundRect(
                                    color = markerColor,
                                    topLeft = Offset(pillLeft, pillTop),
                                    size = Size(pillW, pillH),
                                    cornerRadius = CornerRadius(5f, 5f)
                                )
                                drawContext.canvas.nativeCanvas.drawText(
                                    label,
                                    pillLeft + pillW / 2f,
                                    pillTop + pillH / 2f + markerBadgePx * 0.34f,
                                    markerTagPaint
                                )
                                lastSellBadgeRight = pillLeft + pillW
                            }
                        }
                    }

                    // Show selected marker's suggested Target & Stop-Loss preview segment + amounts on chart
                    activeMarker?.let { sel ->
                        val localIdx = sel.barIndex - startIndex
                        if (localIdx in visibleBars.indices) {
                            val startX = stepX * localIdx + stepX * 0.5f
                            val endX = (startX + stepX * 6f).coerceAtMost(plotW)
                            val guideDash = PathEffect.dashPathEffect(floatArrayOf(5f, 3f), 0f)
                            sel.stopLossPrice?.takeIf { it in minPrice..maxPrice }?.let { sl ->
                                val ySl = yFor(sl)
                                drawLine(
                                    color = BearCoral.copy(alpha = 0.85f),
                                    start = Offset(startX, ySl),
                                    end = Offset(endX, ySl),
                                    strokeWidth = 2f,
                                    pathEffect = guideDash
                                )
                                drawLevelInlinePill(
                                    text = "SL ${formatAxisPrice(sl, currencySymbol, exchangeHint, symHint)}",
                                    anchorY = ySl,
                                    accentColor = BearCoral,
                                    preferredX = endX + 4f,
                                    avoidLeftOverlap = false,
                                    placeAbove = false
                                )
                            }
                            sel.targetPrice?.takeIf { it in minPrice..maxPrice }?.let { tp ->
                                val yTp = yFor(tp)
                                drawLine(
                                    color = BullEmerald.copy(alpha = 0.85f),
                                    start = Offset(startX, yTp),
                                    end = Offset(endX, yTp),
                                    strokeWidth = 2f,
                                    pathEffect = guideDash
                                )
                                drawLevelInlinePill(
                                    text = "TP ${formatAxisPrice(tp, currencySymbol, exchangeHint, symHint)}",
                                    anchorY = yTp,
                                    accentColor = BullEmerald,
                                    preferredX = endX + 4f,
                                    avoidLeftOverlap = false,
                                    placeAbove = true
                                )
                            }
                        }
                    }
                }

                // Current/last bar horizontal price line & TradingView-style Y-axis price + countdown stack
                val lastBar = visibleBars.last()
                val lastY = yFor(lastBar.close).coerceIn(topPad, chartBottom)
                val lastColor = if (lastBar.close >= lastBar.open) BullEmerald else BearCoral
                drawLine(
                    color = lastColor.copy(alpha = 0.65f),
                    start = Offset(0f, lastY),
                    end = Offset(plotW, lastY),
                    strokeWidth = 1.4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                )
                val pillH = axisPillH
                val pillTop = lastAxisPillTop
                val axisPillW = (w - plotW - 6f).coerceAtLeast(24f)
                drawRoundRect(
                    color = lastColor,
                    topLeft = Offset(plotW + 4f, pillTop),
                    size = Size(axisPillW, pillH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawContext.canvas.nativeCanvas.drawText(
                    formatAxisPrice(lastBar.close, currencySymbol, exchangeHint, symHint),
                    plotW + 8f,
                    pillTop + pillH / 2f + priceTagPx * 0.35f,
                    livePricePaint
                )

                if (activeAxisCountdown != null) {
                    val cdTop = pillTop + pillH + 1f
                    val cdText = activeAxisCountdown.formattedTimer
                    val cdAccent = lastColor
                    drawRoundRect(
                        color = ObsidianBg.copy(alpha = 0.94f),
                        topLeft = Offset(plotW + 4f, cdTop),
                        size = Size(axisPillW, countdownPillH),
                        cornerRadius = CornerRadius(5f, 5f)
                    )
                    drawRoundRect(
                        color = cdAccent.copy(alpha = 0.24f),
                        topLeft = Offset(plotW + 4f, cdTop),
                        size = Size(axisPillW, countdownPillH),
                        cornerRadius = CornerRadius(5f, 5f)
                    )
                    drawRoundRect(
                        color = cdAccent.copy(alpha = 0.80f),
                        topLeft = Offset(plotW + 4f, cdTop),
                        size = Size(axisPillW, countdownPillH),
                        cornerRadius = CornerRadius(5f, 5f),
                        style = Stroke(width = 1.1f)
                    )
                    countdownAxisPaint.textSize = countdownTagPx
                    val rawTextW = countdownAxisPaint.measureText(cdText)
                    val maxTextW = (axisPillW - 8f).coerceAtLeast(12f)
                    if (rawTextW > maxTextW) {
                        countdownAxisPaint.textSize = (countdownTagPx * (maxTextW / rawTextW)).coerceAtLeast(7f)
                    }
                    countdownAxisPaint.color = Color.White.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        cdText,
                        plotW + 8f,
                        cdTop + countdownPillH / 2f + countdownAxisPaint.textSize * 0.35f,
                        countdownAxisPaint
                    )
                }

                // Live close beacon + Forecast trajectory arrow when pinned at live edge
                if (panFromRight == 0) {
                    val lastX = stepX * visibleBars.lastIndex + stepX * 0.5f
                    if (isLiveStreaming && !isMarketClosed) {
                        drawCircle(
                            color = lastColor.copy(alpha = 0.25f * livePulseAlpha),
                            radius = 9f,
                            center = Offset(lastX, lastY)
                        )
                        drawCircle(
                            color = lastColor,
                            radius = 3.8f,
                            center = Offset(lastX, lastY)
                        )
                    }
                    if (predictedUp != null) {
                        val targetPrice = if (predictedUp) technicals.takeProfit1 else technicals.stopLossLevel
                        val targetMinY = topPad + 6f
                        val targetMaxY = (chartBottom - 6f).coerceAtLeast(targetMinY)
                        val targetY = yFor(targetPrice).coerceIn(targetMinY, targetMaxY)
                        val endX = (plotW - 5f).coerceAtLeast(lastX + 6f)
                        val projColor = if (predictedUp) BullEmerald else BearCoral
                        val projDash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                        drawLine(
                            color = projColor,
                            start = Offset(lastX, lastY),
                            end = Offset(endX, targetY),
                            strokeWidth = 2.6f,
                            pathEffect = projDash,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = projColor.copy(alpha = 0.28f),
                            radius = 8f,
                            center = Offset(endX, targetY)
                        )
                        drawCircle(
                            color = projColor,
                            radius = 4.5f,
                            center = Offset(endX, targetY)
                        )
                    }
                }

                // TradingView Interactive Position Risk/Reward Box (Long or Short)
                positionOverlay?.let { pos ->
                    val entryY = yFor(pos.entryPrice).coerceIn(topPad, chartBottom)
                    val targetY = yFor(pos.targetPrice).coerceIn(topPad, chartBottom)
                    val slY = yFor(pos.stopLossPrice).coerceIn(topPad, chartBottom)
                    val boxLeft = (plotW * 0.36f).coerceAtLeast(16f)
                    val boxW = (plotW - boxLeft - 6f).coerceAtLeast(36f)

                    val rewardTop = min(entryY, targetY)
                    val rewardH = abs(targetY - entryY).coerceAtLeast(3f)
                    drawRect(
                        color = BullEmerald.copy(alpha = 0.16f),
                        topLeft = Offset(boxLeft, rewardTop),
                        size = Size(boxW, rewardH)
                    )
                    drawRect(
                        color = BullEmerald.copy(alpha = 0.60f),
                        topLeft = Offset(boxLeft, rewardTop),
                        size = Size(boxW, rewardH),
                        style = Stroke(width = 1.4f)
                    )

                    val riskTop = min(entryY, slY)
                    val riskH = abs(slY - entryY).coerceAtLeast(3f)
                    drawRect(
                        color = BearCoral.copy(alpha = 0.16f),
                        topLeft = Offset(boxLeft, riskTop),
                        size = Size(boxW, riskH)
                    )
                    drawRect(
                        color = BearCoral.copy(alpha = 0.60f),
                        topLeft = Offset(boxLeft, riskTop),
                        size = Size(boxW, riskH),
                        style = Stroke(width = 1.4f)
                    )

                    drawLine(
                        color = AiCyan,
                        start = Offset(boxLeft, entryY),
                        end = Offset(boxLeft + boxW, entryY),
                        strokeWidth = 2.2f
                    )
                    val floorEps = (pos.entryPrice * 0.0001).coerceAtLeast(1e-9)
                    val riskPerSh = abs(pos.entryPrice - pos.stopLossPrice).coerceAtLeast(floorEps)
                    val rewardPerSh = abs(pos.targetPrice - pos.entryPrice).coerceAtLeast(floorEps)
                    val rr = rewardPerSh / riskPerSh
                    val tagDir = if (pos.isLong) "LONG" else "SHORT"
                    val qtyNote = if (pos.shares > 0.0) " • ${formatPositionShares(pos.shares)}sh" else ""
                    drawLevelInlinePill(
                        text = "$tagDir R:R 1:${String.format(Locale.US, "%.2f", rr)}$qtyNote",
                        anchorY = entryY,
                        accentColor = AiCyan,
                        preferredX = boxLeft + 4f,
                        avoidLeftOverlap = false,
                        placeAbove = pos.isLong
                    )
                }

                // Custom User Horizontal Lines
                horizontalDrawings.forEach { hLine ->
                    if (hLine.price in minPrice..maxPrice) {
                        val hy = yFor(hLine.price)
                        drawLine(
                            color = AiCyan,
                            start = Offset(0f, hy),
                            end = Offset(plotW, hy),
                            strokeWidth = 1.8f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 4f), 0f)
                        )
                        drawLevelInlinePill(
                            text = "${hLine.label} ${formatAxisPrice(hLine.price, currencySymbol, exchangeHint, symHint)}",
                            anchorY = hy,
                            accentColor = AiCyan,
                            preferredX = 8f,
                            avoidLeftOverlap = true,
                            placeAbove = true
                        )
                        drawLevelAxisPill(hLine.price, AiCyan)
                    }
                }

                // Custom User Trendlines (Rays)
                trendDrawings.forEach { tLine ->
                    val x1 = stepX * (tLine.startBarIndex - startIndex) + stepX * 0.5f
                    val y1 = yFor(tLine.startPrice).coerceIn(topPad, chartBottom)
                    val x2 = stepX * (tLine.endBarIndex - startIndex) + stepX * 0.5f
                    val y2 = yFor(tLine.endPrice).coerceIn(topPad, chartBottom)
                    drawLine(
                        color = VwapViolet,
                        start = Offset(x1.coerceIn(0f, plotW), y1),
                        end = Offset(x2.coerceIn(0f, plotW), y2),
                        strokeWidth = 2.4f,
                        cap = StrokeCap.Round
                    )
                    if (x1 in 0f..plotW) drawCircle(color = VwapViolet, radius = 4.5f, center = Offset(x1, y1))
                    if (x2 in 0f..plotW) drawCircle(color = VwapViolet, radius = 4.5f, center = Offset(x2, y2))
                    val pctMove = ((tLine.endPrice - tLine.startPrice) / tLine.startPrice.coerceAtLeast(1e-7)) * 100.0
                    drawLevelInlinePill(
                        text = String.format(Locale.US, "%+.2f%%", pctMove),
                        anchorY = y2,
                        accentColor = VwapViolet,
                        preferredX = (x2 + 6f).coerceIn(6f, (plotW - 60f).coerceAtLeast(6f)),
                        avoidLeftOverlap = false,
                        placeAbove = true
                    )
                }

                // Pending Trendline 1st Anchor Marker
                pendingTrendStart?.let { (bIdx, pVal) ->
                    if (bIdx in startIndex until endIndex) {
                        val ax = stepX * (bIdx - startIndex) + stepX * 0.5f
                        val ay = yFor(pVal).coerceIn(topPad, chartBottom)
                        drawCircle(color = VwapViolet.copy(alpha = 0.35f), radius = 10f, center = Offset(ax, ay))
                        drawCircle(color = VwapViolet, radius = 4.5f, center = Offset(ax, ay))
                    }
                }

                // TradingView Price Ruler / Measurement Overlay
                measureStart?.let { (b1, p1) ->
                    val x1 = (stepX * (b1 - startIndex) + stepX * 0.5f).coerceIn(0f, plotW)
                    val y1 = yFor(p1).coerceIn(topPad, chartBottom)
                    val endPt = measureEnd
                    if (endPt == null) {
                        drawCircle(color = AiCyan.copy(alpha = 0.35f), radius = 10f, center = Offset(x1, y1))
                        drawCircle(color = AiCyan, radius = 4.5f, center = Offset(x1, y1))
                    } else {
                        val (b2, p2) = endPt
                        val x2 = (stepX * (b2 - startIndex) + stepX * 0.5f).coerceIn(0f, plotW)
                        val y2 = yFor(p2).coerceIn(topPad, chartBottom)
                        val isGain = p2 >= p1
                        val rColor = if (isGain) BullEmerald else BearCoral
                        val left = min(x1, x2)
                        val top = min(y1, y2)
                        val rectW = abs(x2 - x1).coerceAtLeast(4f)
                        val rectH = abs(y2 - y1).coerceAtLeast(4f)
                        drawRect(color = rColor.copy(alpha = 0.16f), topLeft = Offset(left, top), size = Size(rectW, rectH))
                        drawRect(
                            color = rColor.copy(alpha = 0.72f),
                            topLeft = Offset(left, top),
                            size = Size(rectW, rectH),
                            style = Stroke(width = 1.4f)
                        )
                        drawLine(color = rColor, start = Offset(x1, y1), end = Offset(x2, y2), strokeWidth = 2.0f)
                        val delta = p2 - p1
                        val pct = (delta / p1.coerceAtLeast(1e-7)) * 100.0
                        val barCount = abs(b2 - b1) + 1
                        val atrMult = abs(delta) / technicals.atr14.coerceAtLeast(1e-7)
                        val deltaStr = "${if (delta >= 0) "+" else ""}${formatAssetNumber(delta, exchangeHint, symHint)}"
                        val measureTxt = "$currencySymbol$deltaStr (${String.format(Locale.US, "%+.2f%%", pct)}) • $barCount bars • ${String.format(Locale.US, "%.1f", atrMult)}×ATR"
                        drawLevelInlinePill(
                            text = measureTxt,
                            anchorY = if (isGain) top else top + rectH,
                            accentColor = rColor,
                            preferredX = left.coerceIn(4f, (plotW - 180f).coerceAtLeast(4f)),
                            avoidLeftOverlap = false,
                            placeAbove = isGain
                        )
                    }
                }

                // Vertical + Horizontal Crosshair Lines + TradingView-style X-Axis Date Pill
                resolvedGlobalIndex?.takeIf { it in startIndex until endIndex }?.let { gIdx ->
                    val localIdx = gIdx - startIndex
                    val cx = stepX * localIdx + stepX * 0.5f
                    val cy = yFor(displayBars[gIdx].close).coerceIn(topPad, chartBottom)
                    val crossDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.55f),
                        start = Offset(cx, topPad),
                        end = Offset(cx, chartBottom),
                        strokeWidth = 1.4f,
                        pathEffect = crossDash
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.35f),
                        start = Offset(0f, cy),
                        end = Offset(plotW, cy),
                        strokeWidth = 1.2f,
                        pathEffect = crossDash
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 4.5f,
                        center = Offset(cx, cy)
                    )
                    if (crosshairAxisText != null && crosshairPillBounds != null) {
                        val pillLeft = crosshairPillBounds.start
                        val pillW = crosshairPillBounds.endInclusive - crosshairPillBounds.start
                        val pillTop = (chartBottom + 1.5f).coerceAtMost(h - 14f)
                        val pillH = (h - pillTop - 1f).coerceAtLeast(12f)
                        drawRoundRect(
                            color = ObsidianBg,
                            topLeft = Offset(pillLeft, pillTop),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                        drawRoundRect(
                            color = AiCyan.copy(alpha = 0.85f),
                            topLeft = Offset(pillLeft, pillTop),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(4f, 4f),
                            style = Stroke(width = 1.2f)
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            crosshairAxisText,
                            pillLeft + pillW / 2f,
                            pillTop + pillH / 2f + axisLabelPx * 0.35f,
                            crosshairAxisTextPaint
                        )
                    }
                }

                // Draw non-overlapping Right Y-Axis grid scale labels last after all level pills are placed
                pendingGridAxisLabels.forEach { (labelY, labelText) ->
                    val labelTop = labelY - axisLabelPx * 1.15f
                    val labelBot = labelY + axisLabelPx * 0.45f
                    val collidesAxis = occupiedAxisPills.any { labelTop <= it.endInclusive && labelBot >= it.start }
                    if (!collidesAxis) {
                        drawContext.canvas.nativeCanvas.drawText(
                            labelText,
                            plotW + 8f,
                            labelY,
                            axisTextPaint
                        )
                    }
                }
            }

            // Floating Map/TradingView-style Expand Icon right on the chart canvas corner
            if (!compactTerminalMode && onOpenFullChart != null) {
                IconButton(
                    onClick = onOpenFullChart,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 66.dp)
                        .size(48.dp)
                        .zIndex(8f)
                        .testTag("chart_canvas_expand_button")
                ) {
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.84f),
                        border = BorderStroke(1.dp, AiCyan.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = "Expand Chart Full Screen",
                                tint = AiCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        if (!compactTerminalMode) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showBuySellMarkers) {
                    ChartLegendDot("BUY+ / B = High-Conviction Buy", BullEmerald)
                    ChartLegendDot("SELL+ / S = High-Conviction Sell", BearCoral)
                }
                if (candleStyle == ChartCandleStyle.HEIKIN_ASHI) ChartLegendDot("Heikin-Ashi", BullEmerald)
                if (isLogScale) ChartLegendDot("LOG Scale", AiCyan)
                if (showEma9AndSma200) {
                    ChartLegendDot("EMA9", Ema9SkyBlue)
                    ChartLegendDot("SMA200", Sma200Pearl)
                }
                ChartLegendDot("EMA21", AiCyan)
                ChartLegendDot("EMA50", RiskAmber)
                if (showVwap) ChartLegendDot("VWAP", VwapViolet)
                if (showTrendlines) ChartLegendDot("Auto Trendlines", AiCyan)
                if (showAutoPatterns) ChartLegendDot("Auto Patterns", BullEmerald)
                if (showFibonacci) ChartLegendDot("Auto Fib & Golden Pocket", RiskAmber)
                if (showSupertrend) ChartLegendDot("Supertrend", if (technicals.supertrendBullish) BullEmerald else BearCoral)
                if (showIchimoku) {
                    ChartLegendDot("Kumo Cloud", BullEmerald)
                    ChartLegendDot("Tenkan / Kijun", IchimokuKijunPink)
                }
                if (showVolumeProfile) ChartLegendDot("VPVR & POC", RiskAmber)
                if (showSmartMoney) ChartLegendDot("SMC FVG/OB", AiCyan)
            }
        }
    }
}

@Composable
private fun ChartControlPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) AiCyanDim else TerminalSurfaceElevated,
        border = BorderStroke(1.dp, if (active) AiCyan.copy(alpha = 0.55f) else TerminalBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) AiCyan else TextSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) AiCyan else TextSecondary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun OscillatorSubChart(
    technicals: TechnicalAnalysisResult,
    oscillatorType: OscillatorType,
    hasForecastGap: Boolean = true,
    visibleStartIndex: Int = 0,
    visibleCount: Int? = null,
    selectedIndex: Int? = null,
    compactTerminalMode: Boolean = false,
    exchange: String = "",
    symbol: String = technicals.symbol,
    paneHeight: Dp = 106.dp,
    modifier: Modifier = Modifier
) {
    val totalCount = technicals.rsiSeries.size
    if (totalCount == 0) return

    val safeStart = visibleStartIndex.coerceIn(0, (totalCount - 1).coerceAtLeast(0))
    val safeCount = (visibleCount ?: (totalCount - safeStart)).coerceIn(1, totalCount - safeStart)
    val safeEnd = (safeStart + safeCount).coerceAtMost(totalCount)
    val pinnedIdx = selectedIndex?.takeIf { it in safeStart until safeEnd }

    val density = LocalDensity.current
    val axisLabelPx = with(density) { 9.5.sp.toPx() }
    val projReservePx = with(density) { if (hasForecastGap && safeEnd == totalCount) 14.dp.toPx() else 0f }
    val axisTextPaint = remember(axisLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMuted.toArgb()
            textSize = axisLabelPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.MONOSPACE
        }
    }

    val oscPrimaryPath = remember { Path() }
    val oscSecondaryPath = remember { Path() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(paneHeight)
            .clip(RoundedCornerShape(if (compactTerminalMode) 10.dp else 12.dp))
            .background(TerminalSurface)
            .padding(horizontal = if (compactTerminalMode) 6.dp else 12.dp, vertical = 6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w < 8f || h < 8f) return@Canvas
            val plotW = w * PLOT_AREA_FRACTION
            val candlePlotW = (plotW - projReservePx).coerceAtLeast(40f)
            val stepX = candlePlotW / safeCount.coerceAtLeast(1)

            drawLine(
                color = TerminalBorder.copy(alpha = 0.65f),
                start = Offset(plotW, 0f),
                end = Offset(plotW, h),
                strokeWidth = 1f
            )

            when (oscillatorType) {
                OscillatorType.RSI -> {
                    fun yRsi(v: Double): Float = h * (1f - (v.coerceIn(0.0, 100.0) / 100.0).toFloat())
                    val y70 = yRsi(70.0)
                    val y30 = yRsi(30.0)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    drawLine(BearCoral.copy(alpha = 0.5f), Offset(0f, y70), Offset(plotW, y70), 1.4f, pathEffect = dash)
                    drawLine(BullEmerald.copy(alpha = 0.5f), Offset(0f, y30), Offset(plotW, y30), 1.4f, pathEffect = dash)
                    drawContext.canvas.nativeCanvas.drawText("70", plotW + 8f, y70 + axisLabelPx * 0.35f, axisTextPaint)
                    drawContext.canvas.nativeCanvas.drawText("30", plotW + 8f, y30 + axisLabelPx * 0.35f, axisTextPaint)

                    oscPrimaryPath.reset()
                    var started = false
                    for (local in 0 until safeCount) {
                        val v = technicals.rsiSeries.getOrNull(safeStart + local) ?: continue
                        val x = stepX * local + stepX * 0.5f
                        val y = yRsi(v)
                        if (!started) { oscPrimaryPath.moveTo(x, y); started = true } else oscPrimaryPath.lineTo(x, y)
                    }
                    drawPath(oscPrimaryPath, color = AiCyan, style = Stroke(2.2f, cap = StrokeCap.Round))
                }
                OscillatorType.MFI -> {
                    fun yMfi(v: Double): Float = h * (1f - (v.coerceIn(0.0, 100.0) / 100.0).toFloat())
                    val y80 = yMfi(80.0)
                    val y20 = yMfi(20.0)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    drawLine(BearCoral.copy(alpha = 0.5f), Offset(0f, y80), Offset(plotW, y80), 1.4f, pathEffect = dash)
                    drawLine(BullEmerald.copy(alpha = 0.5f), Offset(0f, y20), Offset(plotW, y20), 1.4f, pathEffect = dash)
                    drawContext.canvas.nativeCanvas.drawText("80", plotW + 8f, y80 + axisLabelPx * 0.35f, axisTextPaint)
                    drawContext.canvas.nativeCanvas.drawText("20", plotW + 8f, y20 + axisLabelPx * 0.35f, axisTextPaint)

                    oscPrimaryPath.reset()
                    var started = false
                    for (local in 0 until safeCount) {
                        val v = technicals.mfiSeries.getOrNull(safeStart + local) ?: continue
                        val x = stepX * local + stepX * 0.5f
                        val y = yMfi(v)
                        if (!started) { oscPrimaryPath.moveTo(x, y); started = true } else oscPrimaryPath.lineTo(x, y)
                    }
                    drawPath(oscPrimaryPath, color = VwapViolet, style = Stroke(2.2f, cap = StrokeCap.Round))
                }
                OscillatorType.STOCHASTIC -> {
                    fun yStoch(v: Double): Float = h * (1f - (v.coerceIn(0.0, 100.0) / 100.0).toFloat())
                    val y80 = yStoch(80.0)
                    val y20 = yStoch(20.0)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    drawLine(BearCoral.copy(alpha = 0.5f), Offset(0f, y80), Offset(plotW, y80), 1.4f, pathEffect = dash)
                    drawLine(BullEmerald.copy(alpha = 0.5f), Offset(0f, y20), Offset(plotW, y20), 1.4f, pathEffect = dash)
                    drawContext.canvas.nativeCanvas.drawText("80", plotW + 8f, y80 + axisLabelPx * 0.35f, axisTextPaint)
                    drawContext.canvas.nativeCanvas.drawText("20", plotW + 8f, y20 + axisLabelPx * 0.35f, axisTextPaint)

                    oscPrimaryPath.reset()
                    oscSecondaryPath.reset()
                    var kStarted = false
                    var dStarted = false
                    for (local in 0 until safeCount) {
                        val x = stepX * local + stepX * 0.5f
                        technicals.stochKSeries.getOrNull(safeStart + local)?.let {
                            val y = yStoch(it)
                            if (!kStarted) { oscPrimaryPath.moveTo(x, y); kStarted = true } else oscPrimaryPath.lineTo(x, y)
                        }
                        technicals.stochDSeries.getOrNull(safeStart + local)?.let {
                            val y = yStoch(it)
                            if (!dStarted) { oscSecondaryPath.moveTo(x, y); dStarted = true } else oscSecondaryPath.lineTo(x, y)
                        }
                    }
                    drawPath(oscPrimaryPath, color = AiCyan, style = Stroke(2.2f, cap = StrokeCap.Round))
                    drawPath(oscSecondaryPath, color = RiskAmber, style = Stroke(1.9f, cap = StrokeCap.Round))
                }
                OscillatorType.MACD -> {
                    val mSlice = technicals.macdSeries.safeSlice(safeStart, safeEnd)
                    val sSlice = technicals.macdSignalSeries.safeSlice(safeStart, safeEnd)
                    val hSlice = technicals.macdHistSeries.safeSlice(safeStart, safeEnd)

                    val allVals = (mSlice + sSlice + hSlice).filterNotNull()
                    val maxAbs = allVals.maxOfOrNull { abs(it) }?.coerceAtLeast(1e-7) ?: 1.0
                    val midY = h / 2f

                    fun yMacd(v: Double): Float = midY - ((v / maxAbs).toFloat() * (h * 0.44f))

                    drawLine(TerminalBorder, Offset(0f, midY), Offset(plotW, midY), 1f)
                    drawContext.canvas.nativeCanvas.drawText("0", plotW + 8f, midY + axisLabelPx * 0.35f, axisTextPaint)

                    val barW = (stepX * 0.55f).coerceIn(1.2f, 12f)
                    for (local in 0 until safeCount) {
                        val hv = hSlice.getOrNull(local) ?: continue
                        val cx = stepX * local + stepX * 0.5f
                        val barY = yMacd(hv)
                        val top = min(midY, barY)
                        val height = max(1.5f, abs(barY - midY))
                        drawRect(
                            color = if (hv >= 0) BullEmerald.copy(alpha = 0.65f) else BearCoral.copy(alpha = 0.65f),
                            topLeft = Offset(cx - barW / 2f, top),
                            size = Size(barW, height)
                        )
                    }

                    oscPrimaryPath.reset()
                    oscSecondaryPath.reset()
                    var mStart = false
                    var sStart = false
                    for (local in 0 until safeCount) {
                        val x = stepX * local + stepX * 0.5f
                        mSlice.getOrNull(local)?.let {
                            val y = yMacd(it)
                            if (!mStart) { oscPrimaryPath.moveTo(x, y); mStart = true } else oscPrimaryPath.lineTo(x, y)
                        }
                        sSlice.getOrNull(local)?.let {
                            val y = yMacd(it)
                            if (!sStart) { oscSecondaryPath.moveTo(x, y); sStart = true } else oscSecondaryPath.lineTo(x, y)
                        }
                    }
                    drawPath(oscPrimaryPath, color = AiCyan, style = Stroke(2.1f))
                    drawPath(oscSecondaryPath, color = RiskAmber, style = Stroke(1.9f))
                }
                OscillatorType.SQUEEZE_MOMENTUM -> {
                    val momSlice = technicals.squeezeMomentumSeries.safeSlice(safeStart, safeEnd)
                    val sqzSlice = technicals.squeezeOnSeries.safeSlice(safeStart, safeEnd)

                    val maxAbs = momSlice.filterNotNull().maxOfOrNull { abs(it) }?.coerceAtLeast(1e-7) ?: 1.0
                    val midY = h / 2f
                    fun ySqz(v: Double): Float = midY - ((v / maxAbs).toFloat() * (h * 0.42f))

                    drawLine(TerminalBorder, Offset(0f, midY), Offset(plotW, midY), 1f)
                    drawContext.canvas.nativeCanvas.drawText("SQZ", plotW + 8f, midY + axisLabelPx * 0.35f, axisTextPaint)

                    val barW = (stepX * 0.60f).coerceIn(1.2f, 14f)
                    for (local in momSlice.indices) {
                        val v = momSlice[local] ?: continue
                        val prev = if (local > 0) momSlice[local - 1] else null
                        val cx = stepX * local + stepX * 0.5f
                        val barY = ySqz(v)
                        val top = min(midY, barY)
                        val barH = max(1.5f, abs(barY - midY))
                        val barColor = when {
                            v >= 0 && (prev == null || v >= prev) -> BullEmerald
                            v >= 0 -> BullEmerald.copy(alpha = 0.45f)
                            v < 0 && (prev == null || v <= prev) -> BearCoral
                            else -> BearCoral.copy(alpha = 0.45f)
                        }
                        drawRect(
                            color = barColor,
                            topLeft = Offset(cx - barW / 2f, top),
                            size = Size(barW, barH)
                        )
                    }
                    // Squeeze compression / release dots on zero line
                    val dotRadius = (stepX * 0.25f).coerceIn(1.5f, 3.2f)
                    for (local in sqzSlice.indices) {
                        val isSqz = sqzSlice[local] ?: continue
                        val cx = stepX * local + stepX * 0.5f
                        drawCircle(
                            color = if (isSqz) RiskAmber else BullEmerald,
                            radius = dotRadius,
                            center = Offset(cx, midY)
                        )
                    }
                }
            }

            selectedIndex?.takeIf { it in safeStart until safeEnd }?.let { gIdx ->
                val localIdx = gIdx - safeStart
                val cx = stepX * localIdx + stepX * 0.5f
                drawLine(
                    color = Color.White.copy(alpha = 0.45f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, h),
                    strokeWidth = 1.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                )
            }
        }

        val rsiVal = pinnedIdx?.let { technicals.rsiSeries.getOrNull(it) } ?: technicals.rsi14
        val macdVal = pinnedIdx?.let { technicals.macdSeries.getOrNull(it) } ?: technicals.macd
        val sigVal = pinnedIdx?.let { technicals.macdSignalSeries.getOrNull(it) } ?: technicals.macdSignal
        val stochKVal = pinnedIdx?.let { technicals.stochKSeries.getOrNull(it) } ?: technicals.stochK
        val stochDVal = pinnedIdx?.let { technicals.stochDSeries.getOrNull(it) } ?: technicals.stochD
        val mfiVal = pinnedIdx?.let { technicals.mfiSeries.getOrNull(it) } ?: technicals.mfi14
        val sqzFlag = pinnedIdx?.let { technicals.squeezeOnSeries.getOrNull(it) } ?: technicals.squeezeOnSeries.lastOrNull { it != null }
        val sqzMom = pinnedIdx?.let { technicals.squeezeMomentumSeries.getOrNull(it) } ?: technicals.squeezeMomentumSeries.lastOrNull { it != null } ?: 0.0

        val headerText = when (oscillatorType) {
            OscillatorType.RSI -> "RSI(14): ${fmt(rsiVal)}"
            OscillatorType.MACD -> "MACD: ${formatAssetNumber(macdVal, exchange, symbol)} / Sig: ${formatAssetNumber(sigVal, exchange, symbol)}"
            OscillatorType.STOCHASTIC -> "Stoch %K/%D: ${fmt(stochKVal)} / ${fmt(stochDVal)}"
            OscillatorType.MFI -> "MFI(14): ${fmt(mfiVal)} (Vol-Weighted)"
            OscillatorType.SQUEEZE_MOMENTUM -> {
                val tag = if (sqzFlag == true) "SQUEEZE ON" else "FIRED"
                val momPrefix = if (sqzMom >= 0.0) "+" else "-"
                "TTM Squeeze ($tag): $momPrefix${formatAssetNumber(abs(sqzMom), exchange, symbol)}"
            }
        }

        Text(
            text = headerText,
            style = MonoNumericSmall,
            color = if (pinnedIdx != null) AiCyan else TextSecondary,
            modifier = Modifier.align(Alignment.TopStart)
        )
    }
}

@Composable
fun RlEquityCurveChart(
    strategyCurve: List<Double>,
    benchmarkCurve: List<Double>,
    backtestTimestampsSec: List<Long> = emptyList(),
    bars: List<OhlcvBar> = emptyList(),
    timeframe: ChartTimeframe? = null,
    exchange: String = "",
    symbol: String = "",
    exchangeTimezoneName: String = "",
    modifier: Modifier = Modifier
) {
    if (strategyCurve.size < 2 || benchmarkCurve.size < 2) return

    val curveCount = min(strategyCurve.size, benchmarkCurve.size)
    val usedExactBacktestTimestamps = backtestTimestampsSec.size >= curveCount
    val curveTimestamps = remember(backtestTimestampsSec, bars, curveCount, usedExactBacktestTimestamps) {
        when {
            usedExactBacktestTimestamps -> backtestTimestampsSec.take(curveCount)
            bars.size >= curveCount -> bars.takeLast(curveCount).map { it.timestampSec }
            else -> emptyList()
        }
    }
    val effectiveTimeframe = if (usedExactBacktestTimestamps && bars.size < curveCount) null else timeframe
    val spanSec = remember(curveTimestamps) {
        if (curveTimestamps.size >= 2) (curveTimestamps.last() - curveTimestamps.first()).coerceAtLeast(0L)
        else 0L
    }
    val medianSpacingSec = remember(curveTimestamps) {
        if (curveTimestamps.size < 2) 86_400L
        else {
            val deltas = (1 until curveTimestamps.size)
                .map { curveTimestamps[it] - curveTimestamps[it - 1] }
                .filter { it > 0L }
                .sorted()
            if (deltas.isEmpty()) 86_400L else deltas[deltas.size / 2]
        }
    }
    val isIntradayBars = effectiveTimeframe?.isIntraday ?: (medianSpacingSec < 43_200L)
    val resolvedAssetClass = remember(symbol, exchange) { detectAssetClass(symbol, exchange) }
    val (crossesMultipleYears, crossesMultipleDays) = remember(curveTimestamps, resolvedAssetClass, exchange, symbol, exchangeTimezoneName, isIntradayBars) {
        if (curveTimestamps.size < 2) false to false
        else {
            val firstTs = curveTimestamps.first()
            val lastTs = curveTimestamps.last()
            val firstTz = resolveEffectiveBarTimeZoneId(firstTs, isIntradayBars, exchange, symbol, resolvedAssetClass, exchangeTimezoneName)
            val lastTz = resolveEffectiveBarTimeZoneId(lastTs, isIntradayBars, exchange, symbol, resolvedAssetClass, exchangeTimezoneName)
            val y1 = formatWithZone("yyyy", firstTs, firstTz)
            val y2 = formatWithZone("yyyy", lastTs, lastTz)
            val d1 = formatWithZone("yyyy-MM-dd", firstTs, firstTz)
            val d2 = formatWithZone("yyyy-MM-dd", lastTs, lastTz)
            (y1 != y2) to (d1 != d2)
        }
    }

    val density = LocalDensity.current
    val axisLabelPx = with(density) { 10.sp.toPx() }
    val axisTextPaint = remember(axisLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMuted.toArgb()
            textSize = axisLabelPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.MONOSPACE
        }
    }
    val xAxisTextPaint = remember(axisLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMuted.toArgb()
            textSize = axisLabelPx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
        }
    }

    val stratFinalRet = strategyCurve[curveCount - 1] - 100.0
    val benchFinalRet = benchmarkCurve[curveCount - 1] - 100.0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TerminalSurface)
            .padding(12.dp)
    ) {
        val benchPath = remember { Path() }
        val stratPath = remember { Path() }
        val fillPath = remember { Path() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (curveTimestamps.size >= 2) 162.dp else 145.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val plotW = w * PLOT_AREA_FRACTION
                val h = size.height
                if (w < 8f || h < 8f) return@Canvas
                val bottomPad = if (curveTimestamps.size >= 2) with(density) { 18.dp.toPx() }.coerceAtMost(h * 0.25f) else 0f
                val chartBottom = (h - bottomPad).coerceAtLeast(24f)
                val chartH = (chartBottom - 10f).coerceAtLeast(10f)
                val minVal = min(strategyCurve.take(curveCount).min(), benchmarkCurve.take(curveCount).min())
                val maxVal = max(strategyCurve.take(curveCount).max(), benchmarkCurve.take(curveCount).max())
                val range = (maxVal - minVal).coerceAtLeast(0.5)

                fun yFor(v: Double): Float = 10f + chartH * (1f - ((v - minVal) / range).toFloat())

                if (100.0 in minVal..maxVal) {
                    val baseY = yFor(100.0)
                    drawLine(
                        color = TerminalBorder.copy(alpha = 0.7f),
                        start = Offset(0f, baseY),
                        end = Offset(plotW, baseY),
                        strokeWidth = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                listOf(maxVal, (maxVal + minVal) / 2.0, minVal).forEach { lvl ->
                    val y = yFor(lvl)
                    val retPct = lvl - 100.0
                    val minLblY = axisLabelPx + 2f
                    val maxLblY = chartBottom.coerceAtLeast(minLblY)
                    drawContext.canvas.nativeCanvas.drawText(
                        String.format(Locale.US, "%+.1f%%", retPct),
                        plotW + 8f,
                        (y + axisLabelPx * 0.35f).coerceIn(minLblY, maxLblY),
                        axisTextPaint
                    )
                }

                if (curveTimestamps.size >= 2) {
                    drawLine(
                        color = TerminalBorder.copy(alpha = 0.7f),
                        start = Offset(0f, chartBottom),
                        end = Offset(plotW, chartBottom),
                        strokeWidth = 1f
                    )
                }
                drawLine(
                    color = TerminalBorder.copy(alpha = 0.7f),
                    start = Offset(plotW, 8f),
                    end = Offset(plotW, chartBottom),
                    strokeWidth = 1f
                )

                benchPath.reset()
                stratPath.reset()
                fillPath.reset()
                val stepX = plotW / (curveCount - 1).coerceAtLeast(1)

                for (i in 0 until curveCount) {
                    val x = stepX * i
                    val ys = yFor(strategyCurve[i])
                    val yb = yFor(benchmarkCurve[i])
                    if (i == 0) {
                        stratPath.moveTo(x, ys)
                        benchPath.moveTo(x, yb)
                        fillPath.moveTo(x, chartBottom)
                        fillPath.lineTo(x, ys)
                    } else {
                        stratPath.lineTo(x, ys)
                        benchPath.lineTo(x, yb)
                        fillPath.lineTo(x, ys)
                    }
                }
                fillPath.lineTo(plotW, chartBottom)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(BullEmerald.copy(alpha = 0.24f), Color.Transparent),
                        startY = 10f,
                        endY = chartBottom
                    )
                )
                drawPath(benchPath, color = TextMuted.copy(alpha = 0.8f), style = Stroke(2.2f))
                drawPath(stratPath, color = BullEmerald, style = Stroke(3.0f, cap = StrokeCap.Round))

                if (curveTimestamps.size >= 2) {
                    val tickIndices = if (curveTimestamps.size <= 3) {
                        curveTimestamps.indices.toList()
                    } else {
                        listOf(0, curveTimestamps.lastIndex / 2, curveTimestamps.lastIndex).distinct()
                    }
                    var lastRight = Float.NEGATIVE_INFINITY
                    tickIndices.forEach { idx ->
                        val lbl = formatChartAxisDate(
                            timestampSec = curveTimestamps[idx],
                            timeframe = effectiveTimeframe,
                            isIntraday = isIntradayBars,
                            spanSec = spanSec,
                            medianSpacingSec = medianSpacingSec,
                            crossesMultipleYears = crossesMultipleYears,
                            crossesMultipleDays = crossesMultipleDays,
                            exchange = exchange,
                            symbol = symbol,
                            assetClass = resolvedAssetClass,
                            exchangeTimezoneName = exchangeTimezoneName
                        )
                        val rawX = stepX * idx
                        val halfW = xAxisTextPaint.measureText(lbl) / 2f
                        val clampedX = rawX.coerceIn(halfW + 2f, (plotW - halfW - 2f).coerceAtLeast(halfW + 2f))
                        if (clampedX - halfW >= lastRight + 8f) {
                            drawContext.canvas.nativeCanvas.drawText(lbl, clampedX, h - 4f, xAxisTextPaint)
                            lastRight = clampedX + halfW
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ChartLegendDot(
                "RL Q-Policy (${String.format(Locale.US, "%+.1f%%", stratFinalRet)})",
                BullEmerald
            )
            ChartLegendDot(
                "Buy & Hold (${String.format(Locale.US, "%+.1f%%", benchFinalRet)})",
                TextMuted
            )
        }
    }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

private fun formatAxisPrice(
    value: Double,
    currencySymbol: String,
    exchange: String = "",
    symbol: String = ""
): String = formatAssetPrice(value, currencySymbol, exchange = exchange, symbol = symbol, isAxis = true)

private fun formatCompact(v: Double, exchange: String = "", symbol: String = ""): String =
    formatAssetNumber(v, exchange = exchange, symbol = symbol)

private fun toHeikinAshiBars(bars: List<OhlcvBar>): List<OhlcvBar> {
    if (bars.isEmpty()) return emptyList()
    val result = ArrayList<OhlcvBar>(bars.size)
    var prevHaOpen = (bars.first().open + bars.first().close) / 2.0
    var prevHaClose = (bars.first().open + bars.first().high + bars.first().low + bars.first().close) / 4.0
    for (i in bars.indices) {
        val b = bars[i]
        val haClose = (b.open + b.high + b.low + b.close) / 4.0
        val haOpen = if (i == 0) prevHaOpen else (prevHaOpen + prevHaClose) / 2.0
        val haHigh = max(b.high, max(haOpen, haClose))
        val haLow = min(b.low, min(haOpen, haClose))
        result.add(
            OhlcvBar(
                timestampSec = b.timestampSec,
                open = haOpen,
                high = haHigh,
                low = haLow,
                close = haClose,
                volume = b.volume
            )
        )
        prevHaOpen = haOpen
        prevHaClose = haClose
    }
    return result
}

private fun <T> List<T>.safeSlice(start: Int, end: Int): List<T> {
    if (isEmpty() || start >= size || end <= start) return emptyList()
    return subList(start.coerceAtLeast(0), end.coerceAtMost(size))
}

private fun fmt(v: Double): String = formatAssetNumber(v)
