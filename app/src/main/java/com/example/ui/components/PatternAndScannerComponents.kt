package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ChartStructureAnalysis
import com.example.data.model.ChartTimeframe
import com.example.data.model.IntradayScanSetup
import com.example.data.model.PatternBotStatus
import com.example.data.model.RecognizedPattern
import com.example.data.model.UiState
import com.example.data.model.formatAssetNumber
import com.example.data.model.formatSignalTimestamp
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AiCyanDim
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralDim
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldDim
import com.example.ui.theme.MonoNumericMedium
import com.example.ui.theme.MonoNumericSmall
import com.example.ui.theme.RiskAmber
import com.example.ui.theme.RiskAmberDim
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ScannerSetupFilter(val label: String) {
    ALL("All Setups"),
    BUY("Buy Entries"),
    SELL("Sell / Exit"),
    PATTERNS("With Pattern Odds")
}

@Composable
fun LiveIntradayScannerSection(
    scanState: UiState<List<IntradayScanSetup>>,
    selectedTimeframe: ChartTimeframe,
    isLiveEnabled: Boolean,
    lastUpdatedMs: Long,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onToggleLive: () -> Unit,
    onManualRefresh: () -> Unit,
    onOpenSetupChart: (IntradayScanSetup) -> Unit,
    onCreateStopAlert: (IntradayScanSetup) -> Unit,
    modifier: Modifier = Modifier
) {
    var filter by remember { mutableStateOf(ScannerSetupFilter.ALL) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val pulseTransition = rememberInfiniteTransition(label = "scanner_live")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "scanner_alpha"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalSurface),
        border = BorderStroke(1.dp, AiCyan.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_intraday_scanner_card")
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
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = AiCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "REAL-TIME INTRADAY SCANNER",
                            style = MaterialTheme.typography.labelMedium,
                            color = AiCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Live ${selectedTimeframe.label} Entry & Stop Signals",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = if (isLiveEnabled) BullEmeraldDim else TerminalSurfaceElevated,
                        border = BorderStroke(1.dp, if (isLiveEnabled) BullEmerald.copy(alpha = 0.55f) else TerminalBorder),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleLive() }
                            .testTag("scanner_live_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .alpha(if (isLiveEnabled) pulseAlpha else 0.4f)
                                    .clip(CircleShape)
                                    .background(if (isLiveEnabled) BullEmerald else TextMuted)
                            )
                            Icon(
                                imageVector = if (isLiveEnabled) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isLiveEnabled) "Pause live scanner" else "Resume live scanner",
                                tint = if (isLiveEnabled) BullEmerald else TextSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isLiveEnabled) {
                                    val stamp = if (lastUpdatedMs > 0L) " ${timeFormatter.format(Date(lastUpdatedMs))}" else ""
                                    "LIVE$stamp"
                                } else {
                                    "PAUSED"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLiveEnabled) BullEmerald else TextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(
                        onClick = onManualRefresh,
                        modifier = Modifier.size(48.dp).testTag("scanner_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Scan Now", tint = AiCyan, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Timeframe & Setup Filters — cleanly separated pill rows
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(ChartTimeframe.MIN5, ChartTimeframe.MIN15, ChartTimeframe.H1).forEach { tf ->
                    CompactPillTab(
                        label = tf.label,
                        selected = selectedTimeframe == tf,
                        onClick = { onSelectTimeframe(tf) },
                        accentColor = AiCyan,
                        accentContainer = AiCyanDim,
                        modifier = Modifier.testTag("scanner_tf_${tf.name.lowercase()}")
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(width = 1.dp, height = 22.dp)
                        .background(TerminalBorder)
                )
                ScannerSetupFilter.entries.forEach { f ->
                    CompactPillTab(
                        label = f.label,
                        selected = filter == f,
                        onClick = { filter = f },
                        accentColor = MaterialTheme.colorScheme.onSurface,
                        accentContainer = TerminalSurfaceElevated,
                        modifier = Modifier.testTag("scanner_filter_${f.name.lowercase()}")
                    )
                }
            }

            when (scanState) {
                is UiState.Idle,
                is UiState.Loading -> LoadingCard("Scanning live ${selectedTimeframe.label} tape for entry/stop & pattern triggers...")
                is UiState.Error -> ErrorCard(scanState.message, onRetry = onManualRefresh)
                is UiState.Success -> {
                    val items = scanState.data.filter { setup ->
                        when (filter) {
                            ScannerSetupFilter.ALL -> true
                            ScannerSetupFilter.BUY -> setup.isBullishSetup
                            ScannerSetupFilter.SELL -> !setup.isBullishSetup
                            ScannerSetupFilter.PATTERNS -> setup.patternName != null
                        }
                    }
                    if (items.isEmpty()) {
                        Text(
                            text = "No ${filter.label.lowercase()} setups detected in the current ${selectedTimeframe.label} tape.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items.forEach { setup ->
                                IntradayScannerSetupRow(
                                    setup = setup,
                                    onClick = { onOpenSetupChart(setup) },
                                    onCreateStopAlert = { onCreateStopAlert(setup) }
                                )
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun IntradayScannerSetupRow(
    setup: IntradayScanSetup,
    onClick: () -> Unit,
    onCreateStopAlert: () -> Unit
) {
    val sigColor = when {
        setup.signalLabel.contains("BUY") -> BullEmerald
        setup.signalLabel.contains("SELL") -> BearCoral
        else -> RiskAmber
    }
    val sigBg = when {
        setup.signalLabel.contains("BUY") -> BullEmeraldDim
        setup.signalLabel.contains("SELL") -> BearCoralDim
        else -> RiskAmberDim
    }
    val curr = setup.currencySymbol

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TerminalSurfaceElevated)
            .clickable { onClick() }
            .padding(12.dp)
            .testTag("scanner_setup_${setup.symbol}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = setup.symbol,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(color = sigBg, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = setup.signalLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = sigColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "${setup.confluenceScore}/100",
                    style = MonoNumericSmall,
                    color = AiCyan
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$curr${fmtNum(setup.currentPrice, setup.exchange, setup.symbol)}",
                        style = MonoNumericMedium
                    )
                    Text(
                        text = String.format(Locale.US, "%+.2f%%", setup.changePct),
                        style = MonoNumericSmall,
                        color = if (setup.changePct >= 0.0) BullEmerald else BearCoral
                    )
                }
                IconButton(
                    onClick = onCreateStopAlert,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddAlert,
                        contentDescription = "Set Stop Alert for ${setup.symbol}",
                        tint = RiskAmber,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Text(
            text = setup.setupReason,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        if (setup.lastBarTimestampSec > 0L) {
            val barTimeText = formatSignalTimestamp(
                timestampSec = setup.lastBarTimestampSec,
                isIntraday = setup.timeframe.isIntraday,
                exchange = setup.exchange,
                symbol = setup.symbol,
                assetClass = setup.assetClass
            )
            Text(
                text = "${setup.exchange.ifBlank { setup.assetClass.shortBadge }} • ${setup.timeframe.label} bar: $barTimeText • Vol ${String.format(Locale.US, "%.1fx", setup.volumeRatio)} • RSI ${String.format(Locale.US, "%.1f", setup.rsi14)}",
                style = MonoNumericSmall,
                color = TextMuted
            )
        }

        if (setup.patternName != null) {
            Surface(
                color = AiCyanDim.copy(alpha = 0.6f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "Pattern: ${setup.patternName} (${setup.patternOddsPct ?: 60}% Historical Odds)",
                    style = MaterialTheme.typography.labelSmall,
                    color = AiCyan,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "ENTRY $curr${fmtNum(setup.entryLow, setup.exchange, setup.symbol)}–$curr${fmtNum(setup.entryHigh, setup.exchange, setup.symbol)}",
                style = MonoNumericSmall,
                color = AiCyan
            )
            Text(
                text = "SL $curr${fmtNum(setup.stopLossPrice, setup.exchange, setup.symbol)}",
                style = MonoNumericSmall,
                color = BearCoral
            )
            Text(
                text = "TP $curr${fmtNum(setup.takeProfit1, setup.exchange, setup.symbol)} (1:${String.format(Locale.US, "%.1f", setup.riskRewardRatio)})",
                style = MonoNumericSmall,
                color = BullEmerald
            )
        }
    }
}

@Composable
fun ChartPatternRecognitionCard(
    currency: String,
    structure: ChartStructureAnalysis,
    exchange: String = "",
    symbol: String = "",
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalSurface),
        border = BorderStroke(1.dp, AiCyan.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pattern_recognition_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.AutoGraph, contentDescription = null, tint = AiCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Pattern Recognition & Historical Odds",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Auto-Trendlines & Auto-Fibonacci Summary Pills
            if (structure.trendlines.isNotEmpty() || structure.autoFibonacci != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    structure.trendlines.forEach { tl ->
                        val color = if (tl.isSupport) BullEmerald else BearCoral
                        Surface(
                            color = color.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${if (tl.isSupport) "Support" else "Resistance"}: ${tl.status} (${tl.touches} touches • $currency${fmtNum(tl.projectedCurrentPrice, exchange, symbol)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = color,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    structure.autoFibonacci?.let { fib ->
                        Surface(
                            color = RiskAmberDim,
                            border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Auto Fib: ${fib.activeZoneLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (structure.patterns.isEmpty()) {
                Text(
                    text = "Price action is consolidating without a dominant chart formation on this timeframe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    structure.patterns.forEach { pat ->
                        RecognizedPatternRow(currency = currency, pattern = pat, exchange = exchange, symbol = symbol)
                    }
                }
            }

            if (structure.patternBots.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.SmartToy, contentDescription = null, tint = RiskAmber, modifier = Modifier.size(16.dp))
                    Text(
                        text = "AUTO-STRUCTURE & PATTERN BOTS",
                        style = MaterialTheme.typography.labelMedium,
                        color = RiskAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    structure.patternBots.forEach { bot ->
                        PatternBotRow(currency = currency, bot = bot, exchange = exchange, symbol = symbol)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecognizedPatternRow(
    currency: String,
    pattern: RecognizedPattern,
    exchange: String = "",
    symbol: String = ""
) {
    val dirColor = when (pattern.isBullish) {
        true -> BullEmerald
        false -> BearCoral
        null -> RiskAmber
    }
    val dirBg = when (pattern.isBullish) {
        true -> BullEmeraldDim
        false -> BearCoralDim
        null -> RiskAmberDim
    }
    val dirText = when (pattern.isBullish) {
        true -> "BULLISH"
        false -> "BEARISH"
        null -> "BREAKOUT"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TerminalSurfaceElevated)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pattern.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = pattern.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = dirBg, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = dirText,
                        style = MaterialTheme.typography.labelSmall,
                        color = dirColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Surface(color = AiCyanDim, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = "${pattern.confidencePct}% CONF",
                        style = MaterialTheme.typography.labelSmall,
                        color = AiCyan,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Historical Backtest Odds Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val histDesc = if (pattern.historicalMatches > 0) {
                "Historical Odds: ${pattern.historicalWinRatePct}% (${pattern.historicalWins}/${pattern.historicalMatches} past setups won)"
            } else {
                "Structural Odds: ${pattern.historicalWinRatePct}% (forming setup)"
            }
            Text(
                text = histDesc,
                style = MaterialTheme.typography.labelMedium,
                color = dirColor,
                fontWeight = FontWeight.SemiBold
            )
            if (pattern.historicalMatches > 0) {
                Text(
                    text = String.format(Locale.US, "Avg %+.1f%%", pattern.avgForwardMovePct),
                    style = MonoNumericSmall,
                    color = TextSecondary
                )
            }
        }

        // Visual Odds Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(TerminalSurface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((pattern.historicalWinRatePct / 100f).coerceIn(0.08f, 1f))
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(dirColor)
            )
        }

        Text(
            text = pattern.summary,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        if (pattern.targetPrice != null || pattern.invalidationPrice != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                pattern.targetPrice?.let {
                    Text(
                        text = "Measured Target: $currency${fmtNum(it, exchange, symbol)}",
                        style = MonoNumericSmall,
                        color = BullEmerald
                    )
                }
                pattern.invalidationPrice?.let {
                    Text(
                        text = "Invalidation: $currency${fmtNum(it, exchange, symbol)}",
                        style = MonoNumericSmall,
                        color = BearCoral
                    )
                }
            }
        }
    }
}

@Composable
private fun PatternBotRow(
    currency: String,
    bot: PatternBotStatus,
    exchange: String = "",
    symbol: String = ""
) {
    val botColor = when (bot.isBullish) {
        true -> BullEmerald
        false -> BearCoral
        null -> AiCyan
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TerminalSurfaceElevated)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = bot.botName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Surface(
                color = botColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "${bot.stateLabel} • ${bot.confidencePct}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = botColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = bot.triggerCondition,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Trig $currency${fmtNum(bot.entryPrice, exchange, symbol)}",
                style = MonoNumericSmall,
                color = AiCyan
            )
            Text(
                text = "SL $currency${fmtNum(bot.stopLossPrice, exchange, symbol)}",
                style = MonoNumericSmall,
                color = BearCoral
            )
            Text(
                text = "TP $currency${fmtNum(bot.targetPrice, exchange, symbol)}",
                style = MonoNumericSmall,
                color = BullEmerald
            )
        }
    }
}

private fun fmtNum(v: Double, exchange: String = "", symbol: String = ""): String =
    formatAssetNumber(v, exchange = exchange, symbol = symbol)
