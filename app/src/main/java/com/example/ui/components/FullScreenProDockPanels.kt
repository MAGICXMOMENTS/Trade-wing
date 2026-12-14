package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AiForecastResult
import com.example.data.model.AlertType
import com.example.data.model.OhlcvBar
import com.example.data.model.RlPolicyResult
import com.example.data.model.TechnicalAnalysisResult
import com.example.data.model.computePositionShares
import com.example.data.model.formatAssetNumber
import com.example.data.model.formatPositionShares
import com.example.data.model.formatSignalTimestamp
import com.example.quant.StrongPredictionResult
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AiCyanDim
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralDim
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldDim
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
import com.example.ui.theme.VwapViolet
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ProDockTab(val label: String) {
    MAX_CHART("Chart Only"),
    TRADE_PLANNER("Trade & R:R"),
    ORDER_FLOW("Order Flow & Levels"),
    CONFLUENCE("Quant & AI"),
    SIGNALS_PATTERNS("Signals & Bots")
}

@Composable
fun FullScreenTradePlannerPanel(
    symbol: String,
    currencySymbol: String,
    isLong: Boolean,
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
    technicals: TechnicalAnalysisResult,
    defaultCapital: Double,
    defaultRiskPct: Double,
    exchange: String = "",
    onSetPriceAlert: (AlertType, Double, String) -> Unit,
    onTrackTrade: (shares: Double, entry: Double, stopLoss: Double, target: Double, riskPct: Double) -> Unit
) {
    val capital = capitalText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: defaultCapital
    val riskPct = riskPctText.toDoubleOrNull()?.coerceIn(0.1, 25.0) ?: defaultRiskPct
    val entry = entryText.toDoubleOrNull()?.coerceAtLeast(1e-7) ?: technicals.currentPrice
    val stopLoss = stopLossText.toDoubleOrNull()?.coerceAtLeast(1e-7) ?: technicals.stopLossLevel
    val target = targetText.toDoubleOrNull()?.coerceAtLeast(1e-7) ?: technicals.takeProfit1

    val maxRiskCash = capital * (riskPct / 100.0)
    val riskPerShare = abs(entry - stopLoss).coerceAtLeast((entry * 0.0001).coerceAtLeast(1e-7))
    val rewardPerShare = abs(target - entry).coerceAtLeast((entry * 0.0001).coerceAtLeast(1e-7))
    val shares = computePositionShares(maxRiskCash, riskPerShare)
    val sharesFormatted = formatPositionShares(shares)
    val requiredCapital = shares * entry
    val potentialProfit = shares * rewardPerShare
    val actualRiskCash = shares * riskPerShare
    val rrRatio = rewardPerShare / riskPerShare
    val breakevenWinRatePct = (1.0 / (1.0 + rrRatio)) * 100.0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TerminalSurface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                Icon(Icons.Filled.Calculate, contentDescription = null, tint = AiCyan, modifier = Modifier.size(18.dp))
                Text("TradingView Position & R:R Planner", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "1:${fmt2(rrRatio)} R:R",
                style = MonoNumericSmall,
                color = if (rrRatio >= 1.5) BullEmerald else RiskAmber,
                fontWeight = FontWeight.Bold
            )
        }

        // Direction + Chart Box Sync + Quick Presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = isLong,
                onClick = { onToggleDirection(true) },
                label = { Text("Long Setup") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BullEmeraldDim,
                    selectedLabelColor = BullEmerald
                ),
                modifier = Modifier.testTag("planner_long_chip")
            )
            FilterChip(
                selected = !isLong,
                onClick = { onToggleDirection(false) },
                label = { Text("Short Setup") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BearCoralDim,
                    selectedLabelColor = BearCoral
                ),
                modifier = Modifier.testTag("planner_short_chip")
            )
            FilterChip(
                selected = showPositionBoxOnChart,
                onClick = onTogglePositionBox,
                label = { Text(if (showPositionBoxOnChart) "Box On Chart ✓" else "Show R:R Box") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AiCyanDim,
                    selectedLabelColor = AiCyan
                ),
                modifier = Modifier.testTag("planner_chart_box_toggle")
            )
            listOf(0.5, 1.0, 2.0, 3.0).forEach { preset ->
                FilterChip(
                    selected = abs(riskPct - preset) < 0.05,
                    onClick = { onRiskPctChange(String.format(Locale.US, "%.1f", preset)) },
                    label = { Text("${preset}% Risk") }
                )
            }
        }

        // Quick Stop/Target Calibration Presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = false,
                onClick = {
                    val riskDist = abs(technicals.currentPrice - technicals.stopLossLevel)
                        .coerceAtLeast(technicals.atr14 * 1.2)
                        .coerceAtLeast(technicals.currentPrice * 0.002)
                    val rewardDist = abs(technicals.takeProfit1 - technicals.currentPrice)
                        .coerceAtLeast(riskDist * 1.8)
                    onEntryChange(formatAssetNumber(technicals.currentPrice, exchange = exchange, symbol = symbol))
                    if (isLong) {
                        val sl = if (technicals.stopLossLevel > 0.0 && technicals.stopLossLevel < technicals.currentPrice) {
                            technicals.stopLossLevel
                        } else (technicals.currentPrice - riskDist).coerceAtLeast(1e-7)
                        val tp = if (technicals.takeProfit1 > technicals.currentPrice) {
                            technicals.takeProfit1
                        } else technicals.currentPrice + rewardDist
                        onStopLossChange(formatAssetNumber(sl, exchange = exchange, symbol = symbol))
                        onTargetChange(formatAssetNumber(tp, exchange = exchange, symbol = symbol))
                    } else {
                        val sl = if (technicals.stopLossLevel > technicals.currentPrice) {
                            technicals.stopLossLevel
                        } else technicals.currentPrice + riskDist
                        val tp = if (technicals.takeProfit1 > 0.0 && technicals.takeProfit1 < technicals.currentPrice) {
                            technicals.takeProfit1
                        } else (technicals.currentPrice - rewardDist).coerceAtLeast(1e-7)
                        onStopLossChange(formatAssetNumber(sl, exchange = exchange, symbol = symbol))
                        onTargetChange(formatAssetNumber(tp, exchange = exchange, symbol = symbol))
                    }
                },
                label = { Text("Reset Auto ATR") }
            )
            FilterChip(
                selected = false,
                onClick = {
                    val minSlGap = technicals.atr14 * 0.5
                    val sl = if (isLong) {
                        min(technicals.pivotLevels.s1, entry - minSlGap)
                            .coerceAtLeast((entry * 0.0001).coerceAtLeast(1e-7))
                    } else {
                        max(technicals.pivotLevels.r1, entry + minSlGap)
                    }
                    onStopLossChange(formatAssetNumber(sl, exchange = exchange, symbol = symbol))
                },
                label = { Text(if (isLong) "S1 Pivot SL" else "R1 Pivot SL") }
            )
            FilterChip(
                selected = false,
                onClick = {
                    val dist = abs(entry - stopLoss).coerceAtLeast((entry * 0.0001).coerceAtLeast(1e-7))
                    val tp = if (isLong) entry + dist * 2.0 else (entry - dist * 2.0).coerceAtLeast(1e-7)
                    onTargetChange(formatAssetNumber(tp, exchange = exchange, symbol = symbol))
                },
                label = { Text("2:1 Target") }
            )
            FilterChip(
                selected = false,
                onClick = {
                    val dist = abs(entry - stopLoss).coerceAtLeast((entry * 0.0001).coerceAtLeast(1e-7))
                    val tp = if (isLong) entry + dist * 3.0 else (entry - dist * 3.0).coerceAtLeast(1e-7)
                    onTargetChange(formatAssetNumber(tp, exchange = exchange, symbol = symbol))
                },
                label = { Text("3:1 Target") }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = capitalText,
                onValueChange = onCapitalChange,
                label = { Text("Capital ($currencySymbol)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = riskPctText,
                onValueChange = onRiskPctChange,
                label = { Text("Risk %") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(0.75f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = entryText,
                onValueChange = onEntryChange,
                label = { Text("Entry") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = stopLossText,
                onValueChange = onStopLossChange,
                label = { Text("Stop") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = targetText,
                onValueChange = onTargetChange,
                label = { Text("Target") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DockMetricTile("QTY", "$sharesFormatted sh", BullEmerald, Modifier.weight(1f))
            DockMetricTile("CAPITAL", "$currencySymbol${fmtMoney(requiredCapital)}", AiCyan, Modifier.weight(1f))
            DockMetricTile("MAX RISK", "-$currencySymbol${fmtMoney(actualRiskCash)}", BearCoral, Modifier.weight(1f))
            DockMetricTile("PROFIT", "+$currencySymbol${fmtMoney(potentialProfit)}", BullEmerald, Modifier.weight(1f))
        }

        Text(
            text = "Breakeven win rate needed: ${String.format(Locale.US, "%.0f%%", breakevenWinRatePct)} • Per-share risk: $currencySymbol${formatAssetNumber(riskPerShare, exchange = exchange, symbol = symbol)}",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val slType = if (stopLoss > entry) AlertType.TAKE_PROFIT else AlertType.STOP_LOSS
                    val dirNote = if (isLong) "Long Stop-Loss" else "Short Stop-Loss"
                    onSetPriceAlert(slType, stopLoss, "$symbol $dirNote")
                },
                enabled = stopLoss > 0.0 && entry > 0.0,
                border = BorderStroke(1.dp, BearCoral.copy(alpha = 0.65f)),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Filled.AddAlert, contentDescription = null, tint = BearCoral, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("SL Alert", color = BearCoral, style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = {
                    val tpType = if (target < entry) AlertType.STOP_LOSS else AlertType.TAKE_PROFIT
                    val dirNote = if (isLong) "Long Target" else "Short Target"
                    onSetPriceAlert(tpType, target, "$symbol $dirNote")
                },
                enabled = target > 0.0 && entry > 0.0,
                border = BorderStroke(1.dp, BullEmerald.copy(alpha = 0.65f)),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Filled.AddAlert, contentDescription = null, tint = BullEmerald, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("TP Alert", color = BullEmerald, style = MaterialTheme.typography.labelMedium)
            }
            Button(
                onClick = { onTrackTrade(shares, entry, stopLoss, target, riskPct) },
                enabled = shares > 0.0 && entry > 0.0 && stopLoss > 0.0 && target > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = AiCyan, contentColor = ObsidianBg),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1.15f).height(48.dp).testTag("planner_track_trade_button")
            ) {
                Icon(Icons.Filled.AddTask, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("Track Trade", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun FullScreenOrderFlowAndLevelsPanel(
    bars: List<OhlcvBar>,
    currencySymbol: String,
    technicals: TechnicalAnalysisResult,
    prediction: StrongPredictionResult,
    exchange: String = "",
    onCreateLevelAlert: (AlertType, Double, String) -> Unit
) {
    val lastBar = bars.lastOrNull()
    val sym = technicals.symbol
    val price = technicals.currentPrice.coerceAtLeast(1e-7)
    val recent20 = remember(bars) { bars.takeLast(20) }
    val rangeLow = remember(recent20) { recent20.minOfOrNull { it.low } ?: price }
    val rangeHigh = remember(recent20) { recent20.maxOfOrNull { it.high } ?: price }
    val rangePos = ((price - rangeLow) / (rangeHigh - rangeLow).coerceAtLeast(1e-7)).toFloat().coerceIn(0f, 1f)

    val (bullVol, totalVol) = remember(recent20) {
        var bull = 0.0
        var total = 0.0
        for (b in recent20) {
            val v = b.volume.toDouble().coerceAtLeast(0.0)
            total += v
            if (b.close >= b.open) bull += v
        }
        bull to total.coerceAtLeast(1.0)
    }
    val buyPressureFrac = (bullVol / totalVol).toFloat().coerceIn(0.05f, 0.95f)
    val vwapSpreadPct = ((price - technicals.vwap) / technicals.vwap.coerceAtLeast(1e-7)) * 100.0
    val atrPct = (technicals.atr14 / price) * 100.0
    val instFeatures = prediction.institutionalReport?.features

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TerminalSurface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.Layers, contentDescription = null, tint = RiskAmber, modifier = Modifier.size(18.dp))
            Text("Order Flow, Tape & Key S/R Matrix", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }

        // Real-time Buy vs Sell Volume Delta Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TerminalSurfaceElevated)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Buy Vol ${(buyPressureFrac * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = BullEmerald,
                    fontWeight = FontWeight.Bold
                )
                Text("20-Bar Tape Pressure", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(
                    text = "Sell Vol ${((1f - buyPressureFrac) * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = BearCoral,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(BearCoral.copy(alpha = 0.75f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(buyPressureFrac)
                        .fillMaxHeight()
                        .background(BullEmerald)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "20-Bar Range: $currencySymbol${formatAssetNumber(rangeLow, exchange = exchange, symbol = sym)} – $currencySymbol${formatAssetNumber(rangeHigh, exchange = exchange, symbol = sym)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = "Pos ${(rangePos * 100).toInt()}%",
                    style = MonoNumericSmall,
                    color = AiCyan
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DockMetricTile(
                label = "VWAP SPREAD",
                value = String.format(Locale.US, "%+.2f%%", vwapSpreadPct),
                color = if (vwapSpreadPct >= 0) BullEmerald else BearCoral,
                modifier = Modifier.weight(1f)
            )
            DockMetricTile(
                label = "ATR(14) %",
                value = String.format(Locale.US, "%.2f%%", atrPct),
                color = RiskAmber,
                modifier = Modifier.weight(1f)
            )
            DockMetricTile(
                label = "VOL SURGE",
                value = String.format(Locale.US, "%.2fx", technicals.volumeRatio),
                color = if (technicals.volumeRatio >= 1.2) BullEmerald else TextSecondary,
                modifier = Modifier.weight(1f)
            )
            DockMetricTile(
                label = if (instFeatures != null) "FLOW IMB" else "OBV 10B",
                value = if (instFeatures != null) {
                    String.format(Locale.US, "%+.0f%%", instFeatures.orderFlowImbalancePct)
                } else {
                    String.format(Locale.US, "%+.1f%%", technicals.obvChangePct)
                },
                color = if ((instFeatures?.orderFlowImbalancePct ?: technicals.obvChangePct) >= 0) BullEmerald else BearCoral,
                modifier = Modifier.weight(1f)
            )
        }

        if (lastBar != null) {
            Text(
                text = "Latest Bar Vol: ${fmtVolume(lastBar.volume)} • Liquidity Toxicity: ${instFeatures?.liquidityToxicityScore ?: 25}/100",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }

        // Pivot & Auto-Fib Levels with 1-Tap Price Alert
        val levels = buildList {
            val p = technicals.pivotLevels
            add(Triple("Pivot R2", p.r2, BearCoral))
            add(Triple("Pivot R1", p.r1, RiskAmber))
            add(Triple("Daily Pivot", p.pivot, AiCyan))
            add(Triple("Pivot S1", p.s1, BullEmerald))
            add(Triple("Pivot S2", p.s2, BullEmerald))
            val f = technicals.structureAnalysis?.autoFibonacci
            if (f != null) {
                add(Triple("Fib 61.8% Golden", f.level618, VwapViolet))
                add(Triple("Fib 50.0% Mid", f.level500, VwapViolet))
                add(Triple("Fib 127.2% Ext", f.ext1272, BullEmerald))
            } else {
                add(Triple("Fib 61.8%", technicals.fibLevels.level618, VwapViolet))
            }
        }

        levels.forEach { (name, lvl, accent) ->
            val distPct = ((lvl - price) / price) * 100.0
            val alertType = if (lvl >= price) AlertType.TAKE_PROFIT else AlertType.STOP_LOSS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(TerminalSurfaceElevated)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Text(
                        text = "$currencySymbol${formatAssetNumber(lvl, exchange = exchange, symbol = sym)} (${String.format(Locale.US, "%+.2f%%", distPct)})",
                        style = MonoNumericSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Surface(
                    color = AiCyanDim.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, AiCyan.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onCreateLevelAlert(alertType, lvl, "$name Level") }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.AddAlert, contentDescription = "Alert at $name", tint = AiCyan, modifier = Modifier.size(13.dp))
                        Text("Alert", style = MaterialTheme.typography.labelSmall, color = AiCyan)
                    }
                }
            }
        }
    }
}

@Composable
fun FullScreenQuantConfluencePanel(
    currencySymbol: String,
    currentPrice: Double,
    technicals: TechnicalAnalysisResult,
    rlPolicy: RlPolicyResult,
    prediction: StrongPredictionResult,
    aiForecast: AiForecastResult?,
    isAiLoading: Boolean,
    exchange: String = "",
    onRunAiVerify: () -> Unit
) {
    val bullCount = remember(technicals.breakdown) { technicals.breakdown.count { it.bullish == true } }
    val bearCount = remember(technicals.breakdown) { technicals.breakdown.count { it.bullish == false } }
    val neutralCount = (technicals.breakdown.size - bullCount - bearCount).coerceAtLeast(0)
    val inst = prediction.institutionalReport

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TerminalSurface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                Icon(Icons.Filled.Psychology, contentDescription = null, tint = AiCyan, modifier = Modifier.size(18.dp))
                Text("Multi-Indicator & Quant Confluence", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "Score ${technicals.compositeScore}/100",
                style = MonoNumericSmall,
                color = if (technicals.compositeScore >= 0) BullEmerald else BearCoral,
                fontWeight = FontWeight.Bold
            )
        }

        // Bull / Neutral / Bear Gauge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DockMetricTile("BULLISH", "$bullCount ind", BullEmerald, Modifier.weight(1f))
            DockMetricTile("NEUTRAL", "$neutralCount ind", RiskAmber, Modifier.weight(1f))
            DockMetricTile("BEARISH", "$bearCount ind", BearCoral, Modifier.weight(1f))
            DockMetricTile("RL POLICY", rlPolicy.optimalAction.label.substringBefore(" "), AiCyan, Modifier.weight(1.2f))
        }

        if (inst != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DockMetricTile(
                    label = "REGIME",
                    value = inst.regime.label.substringBefore(" "),
                    color = AiCyan,
                    modifier = Modifier.weight(1f)
                )
                DockMetricTile(
                    label = "META-FILTER",
                    value = "${inst.metaLabel.metaPassProbabilityPct}%",
                    color = if (inst.metaLabel.passedFilter) BullEmerald else BearCoral,
                    modifier = Modifier.weight(1f)
                )
                DockMetricTile(
                    label = "CPCV OOS",
                    value = "${inst.cpcv.outOfSampleHitRatePct}%",
                    color = RiskAmber,
                    modifier = Modifier.weight(1f)
                )
                DockMetricTile(
                    label = "TP FIRST",
                    value = "${inst.tripleBarrier.tpFirstProbPct}%",
                    color = BullEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TerminalSurfaceElevated)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("WHEN TO BUY: ${prediction.whenToBuy}", style = MaterialTheme.typography.bodySmall, color = BullEmerald)
            Text("WHEN TO SELL: ${prediction.whenToSell}", style = MaterialTheme.typography.bodySmall, color = RiskAmber)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (aiForecast != null) {
                    "Multi-AI: ${aiForecast.consensusVerdict.ifBlank { aiForecast.shortTermBias }} (${aiForecast.confidencePercent}%)"
                } else {
                    "Run Multi-AI Ensemble inside Full-Screen Terminal"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onRunAiVerify,
                enabled = !isAiLoading,
                border = BorderStroke(1.dp, AiCyan.copy(alpha = 0.65f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                if (isAiLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = AiCyan, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = AiCyan, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(if (aiForecast != null) "Re-Run" else "Verify AI", color = AiCyan, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (aiForecast != null) {
            CompactMultiAiComparisonStrip(
                forecast = aiForecast,
                currencySymbol = currencySymbol,
                currentPrice = currentPrice,
                exchange = exchange
            )
        }
    }
}

@Composable
fun FullScreenSignalsAndPatternsPanel(
    currencySymbol: String,
    technicals: TechnicalAnalysisResult,
    isIntraday: Boolean,
    selectedBarIndex: Int?,
    exchange: String = "",
    exchangeTimezoneName: String = "",
    onJumpToMarkerBar: (Int) -> Unit
) {
    val markers = remember(technicals.tradeMarkers) { technicals.tradeMarkers.takeLast(8).reversed() }
    val structure = technicals.structureAnalysis

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TerminalSurface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.Bolt, contentDescription = null, tint = BullEmerald, modifier = Modifier.size(18.dp))
            Text("Chart Signals & Pattern Bots (Tap to Snap Crosshair)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }

        if (markers.isEmpty()) {
            Text(
                text = "No recent confluence BUY/SELL markers on this timeframe window.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        } else {
            markers.forEach { m ->
                val color = if (m.isBuy) BullEmerald else BearCoral
                val isSelected = selectedBarIndex == m.barIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) color.copy(alpha = 0.16f) else TerminalSurfaceElevated)
                        .clickable { onJumpToMarkerBar(m.barIndex) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (m.isBuy) (if (m.isStrong) "STRONG BUY" else "BUY") else (if (m.isStrong) "STRONG SELL" else "SELL")} • ${m.reason}",
                            style = MaterialTheme.typography.labelMedium,
                            color = color,
                            fontWeight = FontWeight.Bold
                        )
                        val formattedDate = formatSignalTimestamp(
                            timestampSec = m.timestampSec,
                            isIntraday = isIntraday,
                            exchange = exchange,
                            symbol = technicals.symbol,
                            exchangeTimezoneName = exchangeTimezoneName
                        )
                        Text(
                            text = "$formattedDate • Score ${m.score}/100" +
                                (m.stopLossPrice?.let { " • SL $currencySymbol${formatAssetNumber(it, exchange = exchange, symbol = technicals.symbol)}" }.orEmpty()) +
                                (m.targetPrice?.let { " • TP $currencySymbol${formatAssetNumber(it, exchange = exchange, symbol = technicals.symbol)}" }.orEmpty()),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    Text(
                        text = "$currencySymbol${formatAssetNumber(m.price, exchange = exchange, symbol = technicals.symbol)}",
                        style = MonoNumericSmall,
                        color = color,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (structure != null && (structure.patterns.isNotEmpty() || structure.patternBots.isNotEmpty())) {
            Text("RECOGNIZED PATTERNS & HISTORICAL ODDS", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            structure.patterns.take(3).forEach { p ->
                val pColor = when (p.isBullish) {
                    true -> BullEmerald
                    false -> BearCoral
                    null -> AiCyan
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerminalSurfaceElevated)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.labelMedium, color = pColor, fontWeight = FontWeight.Bold)
                        Text(p.summary, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Surface(color = pColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "${p.historicalWinRatePct}% Odds",
                            style = MaterialTheme.typography.labelSmall,
                            color = pColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            structure.patternBots.take(3).forEach { bot ->
                val bColor = when (bot.isBullish) {
                    true -> BullEmerald
                    false -> BearCoral
                    null -> RiskAmber
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerminalSurfaceElevated)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${bot.botName} • ${bot.stateLabel}", style = MaterialTheme.typography.labelMedium, color = bColor, fontWeight = FontWeight.SemiBold)
                        Text(bot.triggerCondition, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Text(
                        text = "${bot.confidencePct}%",
                        style = MonoNumericSmall,
                        color = bColor
                    )
                }
            }
        }
    }
}

@Composable
private fun DockMetricTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(TerminalSurfaceElevated)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1)
        Text(value, style = MonoNumericMedium, color = color, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

private fun fmtMoney(v: Double): String = when {
    v >= 1_000_000 -> String.format(Locale.US, "%.2fM", v / 1_000_000.0)
    v >= 10_000 -> String.format(Locale.US, "%.1fK", v / 1000.0)
    else -> String.format(Locale.US, "%,.2f", v)
}

private fun fmtVolume(v: Long): String = when {
    v >= 1_000_000_000L -> String.format(Locale.US, "%.2fB", v / 1_000_000_000.0)
    v >= 1_000_000L -> String.format(Locale.US, "%.2fM", v / 1_000_000.0)
    v >= 1_000L -> String.format(Locale.US, "%.1fK", v / 1_000.0)
    else -> v.toString()
}
