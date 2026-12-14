package com.example.quant

import com.example.data.model.OhlcvBar
import com.example.data.model.RlAction
import com.example.data.model.RlPolicyResult
import com.example.data.model.TechnicalAnalysisResult
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Genuine Tabular Q-Learning Reinforcement Learning Trading Policy Agent.
 * Trains on historical OHLCV bars using discretized market states (Trend, RSI Zone,
 * MACD Momentum, Volatility Regime) and a risk-adjusted reward function, then evaluates
 * out-of-sample policy equity vs Buy-and-Hold and outputs real-time Q-values.
 */
object RlTradingAgent {

    // Actions: 0 = LONG (1.0x), 1 = FLAT (0.0x), 2 = REDUCE (0.5x)
    private val exposureByAction = doubleArrayOf(1.0, 0.0, 0.5)

    fun evaluatePolicy(
        symbol: String,
        bars: List<OhlcvBar>,
        analysis: TechnicalAnalysisResult,
        episodes: Int = 24
    ): RlPolicyResult {
        if (bars.size < 25) {
            return fallbackPolicy(symbol, analysis)
        }

        val closes = bars.map { it.close }
        val ema21 = analysis.ema21Series
        val ema50 = analysis.ema50Series
        val rsi = analysis.rsiSeries
        val macdHist = analysis.macdHistSeries
        val atr = TechnicalIndicatorEngine.atrSeries(bars, 14)

        val atrPctSeries = DoubleArray(bars.size) { i ->
            val c = closes[i].coerceAtLeast(1e-9)
            ((atr.getOrNull(i) ?: (c * 0.008)) / c) * 100.0
        }
        val sortedAtrPcts = atrPctSeries.sorted()
        val medianAtrPct = sortedAtrPcts[sortedAtrPcts.size / 2].coerceAtLeast(0.05)

        val periodsPerYear = estimatePeriodsPerYear(bars)

        // Build state sequence aligned to bars
        val states = Array(bars.size) { i ->
            encodeState(
                close = closes[i],
                emaFast = ema21.getOrNull(i) ?: closes[i],
                emaSlow = ema50.getOrNull(i) ?: closes[i],
                rsi = rsi.getOrNull(i) ?: 50.0,
                macdHist = macdHist.getOrNull(i) ?: 0.0,
                atrPct = atrPctSeries[i],
                medianAtrPct = medianAtrPct
            )
        }

        // Split 68% train / 32% walk-forward validation (or min 8 bars validation)
        val splitIdx = ((bars.size * 0.68).toInt()).coerceIn(14, bars.size - 8)
        val qTable = HashMap<String, DoubleArray>()
        val coarseTrendMacd = HashMap<String, DoubleArray>()
        val coarseTrend = HashMap<String, DoubleArray>()

        val alpha = 0.14
        val gamma = 0.88
        val txCostBps = 0.0005 // 5 bps slippage + commission penalty
        val volScalePct = (1.5 / medianAtrPct).coerceIn(0.4, 25.0)
        val drawdownTrigger = (medianAtrPct / 100.0) * 1.35

        // Counterfactual Q-Learning training loop across all actions + hierarchical backoff tables
        for (ep in 0 until episodes) {
            val epsilon = 0.25 * (1.0 - ep.toDouble() / episodes)
            var prevAction = 1 // start flat
            for (t in 1 until splitIdx) {
                val s = states[t - 1]
                val sTm = coarseTrendMacdKey(s)
                val sTr = coarseTrendKey(s)
                val qVals = qTable.getOrPut(s) { DoubleArray(3) }
                val qTm = coarseTrendMacd.getOrPut(sTm) { DoubleArray(3) }
                val qTr = coarseTrend.getOrPut(sTr) { DoubleArray(3) }

                val nextState = states[t]
                val nextQ = qTable.getOrPut(nextState) { DoubleArray(3) }
                val nextQTm = coarseTrendMacd.getOrPut(coarseTrendMacdKey(nextState)) { DoubleArray(3) }
                val nextQTr = coarseTrend.getOrPut(coarseTrendKey(nextState)) { DoubleArray(3) }

                val ret = ln((closes[t] / closes[t - 1].coerceAtLeast(1e-9)).coerceAtLeast(1e-4))
                val nextMax = nextQ.maxOrNull() ?: 0.0
                val nextTmMax = nextQTm.maxOrNull() ?: 0.0
                val nextTrMax = nextQTr.maxOrNull() ?: 0.0

                // Retail trade doesn't move market history: update Q-values across all 3 actions
                for (a in 0..2) {
                    val expWeight = exposureByAction[a]
                    val turnoverPenalty = if (a != prevAction) txCostBps else 0.0
                    val drawdownPenalty = if (ret < -drawdownTrigger && expWeight > 0.0) {
                        absPenalty(ret, expWeight, volScalePct)
                    } else 0.0
                    val reward = (expWeight * ret * 100.0 * volScalePct) -
                        (turnoverPenalty * 100.0 * volScalePct) -
                        drawdownPenalty

                    val tdTarget = reward + gamma * nextMax
                    qVals[a] = qVals[a] + alpha * (tdTarget - qVals[a])

                    val tdTm = reward + gamma * nextTmMax
                    qTm[a] = qTm[a] + (alpha * 0.65) * (tdTm - qTm[a])

                    val tdTr = reward + gamma * nextTrMax
                    qTr[a] = qTr[a] + (alpha * 0.45) * (tdTr - qTr[a])
                }

                prevAction = if ((t + ep) % 9 == 0 && epsilon > 0.06) {
                    (t + ep) % 3
                } else {
                    argmaxSafe(qVals)
                }
            }
        }

        fun lookupQ(state: String): DoubleArray {
            qTable[state]?.let { return it }
            coarseTrendMacd[coarseTrendMacdKey(state)]?.let { return it }
            coarseTrend[coarseTrendKey(state)]?.let { return it }
            return priorQForState(state)
        }

        // Walk-forward backtest on unseen bars [splitIdx .. bars.lastIndex]
        val strategyEquity = mutableListOf(100.0)
        val benchmarkEquity = mutableListOf(100.0)
        val backtestTimestamps = mutableListOf(bars[splitIdx - 1].timestampSec)
        val strategyReturns = mutableListOf<Double>()
        var trades = 0
        var wins = 0
        var prevExp = 0.0

        for (t in splitIdx until bars.size) {
            val s = states[t - 1]
            val qVals = lookupQ(s)
            val bestAct = argmaxSafe(qVals)
            val expWeight = exposureByAction[bestAct]
            val barRet = (closes[t] - closes[t - 1]) / closes[t - 1].coerceAtLeast(1e-9)

            val stratRet = (expWeight * barRet) - (if (expWeight != prevExp) txCostBps else 0.0)
            strategyReturns.add(stratRet)
            if (expWeight > 0.0) {
                trades++
                if (stratRet > 0.0) wins++
            }
            prevExp = expWeight

            strategyEquity.add(strategyEquity.last() * (1.0 + stratRet))
            benchmarkEquity.add(benchmarkEquity.last() * (1.0 + barRet))
            backtestTimestamps.add(bars[t].timestampSec)
        }

        val strategyTotalRetPct = strategyEquity.last() - 100.0
        val buyHoldRetPct = benchmarkEquity.last() - 100.0
        val winRate = if (trades > 0) (wins.toDouble() / trades) * 100.0 else 50.0
        val sharpe = computeSharpe(strategyReturns, periodsPerYear)
        val maxDd = computeMaxDrawdownPct(strategyEquity)

        // Evaluate current live state Q-values
        val livePrice = analysis.currentPrice.coerceAtLeast(1e-9)
        val liveState = encodeState(
            close = livePrice,
            emaFast = analysis.ema21,
            emaSlow = analysis.ema50,
            rsi = analysis.rsi14,
            macdHist = analysis.macdHistogram,
            atrPct = (analysis.atr14 / livePrice) * 100.0,
            medianAtrPct = medianAtrPct
        )
        val liveQ = lookupQ(liveState)
        val qLong = liveQ[0]
        val qFlat = liveQ[1]
        val qReduce = liveQ[2]

        // Softmax confidence over Q-values
        val probs = softmax(liveQ)
        val bestIdx = argmaxSafe(liveQ)
        val confidence = (probs[bestIdx] * 100.0).toInt().coerceIn(38, 96)

        val optimalAction = when (bestIdx) {
            0 -> if (analysis.compositeScore >= 15) RlAction.ENTER_LONG else RlAction.HOLD_POSITION
            2 -> RlAction.TRIM_REDUCE
            else -> RlAction.STAY_FLAT
        }

        val rationale = buildString {
            append("State [$liveState] evaluated over $episodes Q-learning episodes. ")
            append(
                when (optimalAction) {
                    RlAction.ENTER_LONG -> "Q(Long)=${fmtQ(qLong)} outperforms Flat/Reduce; trend & momentum reward entry."
                    RlAction.HOLD_POSITION -> "Q(Long)=${fmtQ(qLong)} supports holding existing exposure while guarding stop-loss."
                    RlAction.TRIM_REDUCE -> "Q(Reduce)=${fmtQ(qReduce)} favors scaling down risk amid stretched momentum/volatility."
                    RlAction.STAY_FLAT -> "Q(Flat)=${fmtQ(qFlat)} dominates; expected risk-adjusted return is negative."
                }
            )
        }

        return RlPolicyResult(
            symbol = symbol,
            optimalAction = optimalAction,
            confidencePct = confidence,
            qLong = qLong,
            qFlat = qFlat,
            qReduce = qReduce,
            currentStateDescription = liveState,
            historicalWinRatePct = winRate,
            strategyReturnPct = strategyTotalRetPct,
            buyAndHoldReturnPct = buyHoldRetPct,
            sharpeRatio = sharpe,
            maxDrawdownPct = maxDd,
            episodesTrained = episodes,
            strategyEquityCurve = strategyEquity,
            benchmarkEquityCurve = benchmarkEquity,
            rationale = rationale,
            backtestTimestampsSec = backtestTimestamps
        )
    }

    private fun encodeState(
        close: Double,
        emaFast: Double,
        emaSlow: Double,
        rsi: Double,
        macdHist: Double,
        atrPct: Double,
        medianAtrPct: Double
    ): String {
        val trend = when {
            close > emaFast && emaFast > emaSlow -> "BULL"
            close < emaFast && emaFast < emaSlow -> "BEAR"
            else -> "CHOP"
        }
        val rsiZone = when {
            rsi < 34.0 -> "OS"
            rsi > 68.0 -> "OB"
            else -> "MID"
        }
        val macdDir = if (macdHist >= 0.0) "POS" else "NEG"
        val vol = when {
            atrPct > medianAtrPct * 1.35 -> "HI_VOL"
            atrPct < medianAtrPct * 0.72 -> "LO_VOL"
            else -> "MD_VOL"
        }
        return "$trend|$rsiZone|$macdDir|$vol"
    }

    private fun coarseTrendMacdKey(fullState: String): String {
        val parts = fullState.split('|')
        return if (parts.size >= 3) "${parts[0]}|${parts[2]}" else fullState
    }

    private fun coarseTrendKey(fullState: String): String = fullState.substringBefore('|')

    private fun priorQForState(state: String): DoubleArray {
        val trend = coarseTrendKey(state)
        val isPosMacd = state.contains("|POS|")
        return when {
            trend == "BULL" && isPosMacd -> doubleArrayOf(0.25, 0.0, 0.08)
            trend == "BEAR" -> doubleArrayOf(-0.35, 0.15, -0.05)
            else -> doubleArrayOf(0.0, 0.12, 0.06)
        }
    }

    private fun absPenalty(ret: Double, exposure: Double, volScalePct: Double): Double {
        return kotlin.math.abs(ret) * exposure * 45.0 * volScalePct
    }

    private fun argmaxSafe(arr: DoubleArray): Int {
        // Prefer FLAT (index 1) on exact zero ties so unvisited states don't blindly force 1.0x LONG
        if (arr[0] == arr[1] && arr[1] == arr[2]) return 1
        var idx = 0
        var best = arr[0]
        for (i in 1 until arr.size) {
            if (arr[i] > best) {
                best = arr[i]
                idx = i
            }
        }
        return idx
    }

    private fun softmax(arr: DoubleArray): DoubleArray {
        val maxVal = arr.maxOrNull() ?: 0.0
        val exps = DoubleArray(arr.size) { exp((arr[it] - maxVal).coerceIn(-10.0, 10.0)) }
        val sum = exps.sum().coerceAtLeast(1e-9)
        return DoubleArray(arr.size) { exps[it] / sum }
    }

    private fun estimatePeriodsPerYear(bars: List<OhlcvBar>): Double {
        if (bars.size < 4) return 252.0
        val diffs = (1 until bars.size).map { bars[it].timestampSec - bars[it - 1].timestampSec }.filter { it > 0L }.sorted()
        if (diffs.isEmpty()) return 252.0
        val dt = diffs[diffs.size / 2]
        return when {
            dt < 43_200L -> (252.0 * (23_400.0 / dt.toDouble())).coerceIn(252.0, 252.0 * 78.0)
            dt <= 172_800L -> 252.0
            dt <= 900_000L -> 52.0
            else -> 12.0
        }
    }

    private fun computeSharpe(returns: List<Double>, periodsPerYear: Double = 252.0): Double {
        if (returns.size < 2) return 0.0
        val mean = returns.average()
        val variance = returns.map { (it - mean) * (it - mean) }.average()
        val std = sqrt(variance)
        return if (std < 1e-6) 0.0 else (mean / std) * sqrt(periodsPerYear)
    }

    private fun computeMaxDrawdownPct(equity: List<Double>): Double {
        var peak = equity.firstOrNull() ?: 100.0
        var maxDd = 0.0
        for (v in equity) {
            if (v > peak) peak = v
            val dd = ((peak - v) / peak.coerceAtLeast(1e-6)) * 100.0
            maxDd = max(maxDd, dd)
        }
        return maxDd
    }

    private fun fmtQ(value: Double): String = String.format(Locale.US, "%+.2f", value)

    private fun fallbackPolicy(symbol: String, analysis: TechnicalAnalysisResult): RlPolicyResult {
        val action = when {
            analysis.compositeScore >= 25 -> RlAction.ENTER_LONG
            analysis.compositeScore <= -20 -> RlAction.STAY_FLAT
            else -> RlAction.HOLD_POSITION
        }
        return RlPolicyResult(
            symbol = symbol,
            optimalAction = action,
            confidencePct = 58,
            qLong = if (analysis.compositeScore >= 0) 0.45 else -0.20,
            qFlat = 0.10,
            qReduce = 0.05,
            currentStateDescription = "SHORT_HISTORY",
            historicalWinRatePct = 55.0,
            strategyReturnPct = 0.0,
            buyAndHoldReturnPct = 0.0,
            sharpeRatio = 0.0,
            maxDrawdownPct = 0.0,
            episodesTrained = 0,
            strategyEquityCurve = listOf(100.0, 100.0),
            benchmarkEquityCurve = listOf(100.0, 100.0),
            rationale = "Insufficient intraday/historical bar count for full walk-forward Q-learning; select 3M or 1Y horizon for full RL backtesting."
        )
    }
}
