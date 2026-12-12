package com.example.quant

import com.example.data.model.AutoFibonacciSetup
import com.example.data.model.AutoTrendline
import com.example.data.model.ChartStructureAnalysis
import com.example.data.model.OhlcvBar
import com.example.data.model.PatternBotStatus
import com.example.data.model.PatternLineSegment
import com.example.data.model.RecognizedPattern
import com.example.data.model.TrendlinePoint
import com.example.data.model.formatAssetNumber
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object ChartPatternAndTrendEngine {

    fun analyze(
        bars: List<OhlcvBar>,
        atrSeries: List<Double?>,
        squeezeMomentumSeries: List<Double?> = emptyList(),
        squeezeOnSeries: List<Boolean?> = emptyList(),
        currencySymbol: String = "$",
        exchange: String = "",
        symbol: String = ""
    ): ChartStructureAnalysis {
        if (bars.size < 12) return ChartStructureAnalysis()

        val lastPrice = bars.last().close.coerceAtLeast(1e-8)
        val fallbackAtr = ((bars.takeLast(14).maxOf { it.high } - bars.takeLast(14).minOf { it.low }) / 6.0)
            .coerceAtLeast(lastPrice * 0.0004)
        val atr = (atrSeries.lastOrNull { it != null } ?: fallbackAtr).coerceAtLeast((lastPrice * 0.0003).coerceAtLeast(1e-8))

        val trendlines = computeAutoTrendlines(bars, atr)
        val autoFib = computeAutoFibonacci(bars)
        val patterns = detectPatternsWithHistoricalOdds(
            bars = bars,
            atrSeries = atrSeries,
            atr = atr,
            trendlines = trendlines,
            currencySymbol = currencySymbol,
            exchange = exchange,
            symbol = symbol
        )
        val bots = buildPatternBots(
            bars = bars,
            atr = atr,
            trendlines = trendlines,
            autoFib = autoFib,
            patterns = patterns,
            squeezeMomentumSeries = squeezeMomentumSeries,
            squeezeOnSeries = squeezeOnSeries,
            exchange = exchange,
            symbol = symbol
        )

        return ChartStructureAnalysis(
            trendlines = trendlines,
            autoFibonacci = autoFib,
            patterns = patterns,
            patternBots = bots
        )
    }

    fun computeAutoTrendlines(bars: List<OhlcvBar>, atr: Double): List<AutoTrendline> {
        val n = bars.size
        if (n < 12) return emptyList()

        val startWindow = max(0, n - 85)
        val pivotRad = when {
            n >= 80 -> 3
            n >= 35 -> 2
            else -> 1
        }

        val swingHighs = mutableListOf<TrendlinePoint>()
        val swingLows = mutableListOf<TrendlinePoint>()
        for (i in (startWindow + pivotRad)..(n - 1 - pivotRad)) {
            var isHigh = true
            var isLow = true
            for (k in (i - pivotRad)..(i + pivotRad)) {
                if (k == i) continue
                if (bars[k].high > bars[i].high) isHigh = false
                if (bars[k].low < bars[i].low) isLow = false
            }
            if (isHigh) swingHighs += TrendlinePoint(i, bars[i].high)
            if (isLow) swingLows += TrendlinePoint(i, bars[i].low)
        }

        // Always include the absolute window extrema as fallback anchors if sparse
        if (swingHighs.size < 2) {
            val mid = (startWindow + n - 1) / 2
            val h1 = (startWindow..mid).maxByOrNull { bars[it].high }
            val h2 = (mid until n).maxByOrNull { bars[it].high }
            if (h1 != null && swingHighs.none { it.barIndex == h1 }) swingHighs += TrendlinePoint(h1, bars[h1].high)
            if (h2 != null && h2 != h1 && swingHighs.none { it.barIndex == h2 }) swingHighs += TrendlinePoint(h2, bars[h2].high)
            swingHighs.sortBy { it.barIndex }
        }
        if (swingLows.size < 2) {
            val mid = (startWindow + n - 1) / 2
            val l1 = (startWindow..mid).minByOrNull { bars[it].low }
            val l2 = (mid until n).minByOrNull { bars[it].low }
            if (l1 != null && swingLows.none { it.barIndex == l1 }) swingLows += TrendlinePoint(l1, bars[l1].low)
            if (l2 != null && l2 != l1 && swingLows.none { it.barIndex == l2 }) swingLows += TrendlinePoint(l2, bars[l2].low)
            swingLows.sortBy { it.barIndex }
        }

        val out = mutableListOf<AutoTrendline>()
        val lastIdx = n - 1
        val lastClose = bars[lastIdx].close
        val prevClose = bars[max(0, lastIdx - 1)].close

        bestTrendlineCandidate(
            points = swingHighs,
            bars = bars,
            atr = atr,
            isSupport = false,
            lastIdx = lastIdx
        )?.let { best ->
            val proj = best.projectedCurrentPrice
            val breakout = lastClose > proj + atr * 0.12 && prevClose <= proj + atr * 0.15
            val status = when {
                breakout -> "Breakout Above"
                lastClose >= proj - atr * 0.35 && lastClose <= proj + atr * 0.25 -> "Testing Resistance"
                best.slopePerBar < -atr * 0.02 -> "Falling Resistance"
                else -> "Resistance Cap"
            }
            out += best.copy(status = status, breakoutTriggered = breakout)
        }

        bestTrendlineCandidate(
            points = swingLows,
            bars = bars,
            atr = atr,
            isSupport = true,
            lastIdx = lastIdx
        )?.let { best ->
            val proj = best.projectedCurrentPrice
            val breakdown = lastClose < proj - atr * 0.12 && prevClose >= proj - atr * 0.15
            val status = when {
                breakdown -> "Breakdown Below"
                lastClose <= proj + atr * 0.35 && lastClose >= proj - atr * 0.25 -> "Testing Support"
                best.slopePerBar > atr * 0.02 -> "Rising Support"
                else -> "Support Floor"
            }
            out += best.copy(status = status, breakoutTriggered = breakdown)
        }

        return out
    }

    private fun bestTrendlineCandidate(
        points: List<TrendlinePoint>,
        bars: List<OhlcvBar>,
        atr: Double,
        isSupport: Boolean,
        lastIdx: Int
    ): AutoTrendline? {
        if (points.size < 2) return null
        var bestLine: AutoTrendline? = null
        var bestScore = Double.NEGATIVE_INFINITY
        val tol = atr * 0.45

        for (i in 0 until points.lastIndex) {
            for (j in (i + 1) until points.size) {
                val p1 = points[i]
                val p2 = points[j]
                val dx = (p2.barIndex - p1.barIndex)
                if (dx < 4) continue
                val slope = (p2.price - p1.price) / dx.toDouble()

                var touches = 0
                var violations = 0
                val checkEnd = max(p2.barIndex, lastIdx - 2)
                for (b in p1.barIndex..checkEnd) {
                    val lineY = p1.price + slope * (b - p1.barIndex)
                    if (isSupport) {
                        if (abs(bars[b].low - lineY) <= tol) touches++
                        if (bars[b].close < lineY - atr * 0.65) violations++
                    } else {
                        if (abs(bars[b].high - lineY) <= tol) touches++
                        if (bars[b].close > lineY + atr * 0.65) violations++
                    }
                }

                val projLast = (p1.price + slope * (lastIdx - p1.barIndex)).coerceAtLeast(1e-7)
                val spanWeight = dx.toDouble() * 0.35
                val recencyWeight = p2.barIndex.toDouble() * 0.20
                val score = touches * 14.0 + spanWeight + recencyWeight - violations * 22.0

                if (score > bestScore) {
                    bestScore = score
                    bestLine = AutoTrendline(
                        isSupport = isSupport,
                        start = p1,
                        end = TrendlinePoint(lastIdx, projLast),
                        projectedCurrentPrice = projLast,
                        slopePerBar = slope,
                        touches = max(2, touches),
                        status = if (isSupport) "Support" else "Resistance"
                    )
                }
            }
        }
        return bestLine
    }

    fun computeAutoFibonacci(bars: List<OhlcvBar>): AutoFibonacciSetup? {
        if (bars.size < 10) return null
        val start = max(0, bars.size - 90)
        var lowIdx = start
        var highIdx = start
        for (i in start until bars.size) {
            if (bars[i].low < bars[lowIdx].low) lowIdx = i
            if (bars[i].high > bars[highIdx].high) highIdx = i
        }
        val swingLow = bars[lowIdx].low
        val swingHigh = bars[highIdx].high
        val range = (swingHigh - swingLow).coerceAtLeast((swingHigh * 1e-6).coerceAtLeast(1e-9))
        val isBullishImpulse = lowIdx <= highIdx

        val l236: Double
        val l382: Double
        val l500: Double
        val l618: Double
        val l786: Double
        val ext1272: Double
        val ext1618: Double

        if (isBullishImpulse) {
            l236 = swingHigh - 0.236 * range
            l382 = swingHigh - 0.382 * range
            l500 = swingHigh - 0.500 * range
            l618 = swingHigh - 0.618 * range
            l786 = swingHigh - 0.786 * range
            ext1272 = swingLow + 1.272 * range
            ext1618 = swingLow + 1.618 * range
        } else {
            l236 = swingLow + 0.236 * range
            l382 = swingLow + 0.382 * range
            l500 = swingLow + 0.500 * range
            l618 = swingLow + 0.618 * range
            l786 = swingLow + 0.786 * range
            ext1272 = (swingHigh - 1.272 * range).coerceAtLeast(1e-7)
            ext1618 = (swingHigh - 1.618 * range).coerceAtLeast(1e-7)
        }

        val lastClose = bars.last().close
        val pocketMin = min(l500, l618)
        val pocketMax = max(l500, l618)
        val activeZone = when {
            isBullishImpulse && lastClose >= swingHigh -> "Extension Breakout (>100%)"
            !isBullishImpulse && lastClose <= swingLow -> "Bear Extension (<0%)"
            lastClose in pocketMin..pocketMax -> "Golden Pocket (50%–61.8%)"
            isBullishImpulse && lastClose >= l382 -> "Shallow Retrace (23.6%–38.2%)"
            !isBullishImpulse && lastClose <= l382 -> "Shallow Bounce (23.6%–38.2%)"
            else -> "Deep Fib Zone (61.8%–78.6%)"
        }

        return AutoFibonacciSetup(
            anchorLowBar = lowIdx,
            anchorHighBar = highIdx,
            swingLow = swingLow,
            swingHigh = swingHigh,
            isBullishImpulse = isBullishImpulse,
            level236 = l236,
            level382 = l382,
            level500 = l500,
            level618 = l618,
            level786 = l786,
            ext1272 = ext1272,
            ext1618 = ext1618,
            activeZoneLabel = activeZone
        )
    }

    private enum class PatternBacktestKey {
        ASCENDING_BREAKOUT,
        DESCENDING_BREAKDOWN,
        CONVERGING_COIL,
        DOUBLE_BOTTOM,
        DOUBLE_TOP,
        BULL_FLAG,
        BEAR_FLAG,
        UPTREND_CHANNEL,
        DOWNTREND_CHANNEL,
        BULL_ENGULFING,
        BEAR_ENGULFING,
        HAMMER_REVERSAL,
        SHOOTING_STAR
    }

    fun detectPatternsWithHistoricalOdds(
        bars: List<OhlcvBar>,
        atrSeries: List<Double?>,
        atr: Double,
        trendlines: List<AutoTrendline>,
        currencySymbol: String,
        exchange: String = "",
        symbol: String = ""
    ): List<RecognizedPattern> {
        if (bars.size < 14) return emptyList()

        val n = bars.size
        val last = bars.last()
        val prev = bars[n - 2]
        val resLine = trendlines.firstOrNull { !it.isSupport }
        val supLine = trendlines.firstOrNull { it.isSupport }
        val patterns = mutableListOf<RecognizedPattern>()

        // 1. Trendline Structural Patterns (Triangles, Wedges, Channels)
        if (resLine != null && supLine != null) {
            val resSlopeNorm = resLine.slopePerBar / atr
            val supSlopeNorm = supLine.slopePerBar / atr
            val commonStartBar = maxOf(resLine.start.barIndex, supLine.start.barIndex)
            val resStartProj = resLine.start.price + resLine.slopePerBar * (commonStartBar - resLine.start.barIndex)
            val supStartProj = supLine.start.price + supLine.slopePerBar * (commonStartBar - supLine.start.barIndex)
            val startGap = abs(resStartProj - supStartProj)
            val endGap = abs(resLine.projectedCurrentPrice - supLine.projectedCurrentPrice)
            val isConverging = endGap < startGap * 0.86

            val resSeg = PatternLineSegment(
                resLine.start.barIndex, resLine.start.price,
                resLine.end.barIndex, resLine.end.price,
                isBullishColor = false
            )
            val supSeg = PatternLineSegment(
                supLine.start.barIndex, supLine.start.price,
                supLine.end.barIndex, supLine.end.price,
                isBullishColor = true
            )

            when {
                abs(resSlopeNorm) <= 0.05 && supSlopeNorm >= 0.035 && isConverging -> {
                    val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.ASCENDING_BREAKOUT, isBullish = true)
                    val height = (resLine.projectedCurrentPrice - supLine.start.price).coerceAtLeast(atr * 1.5)
                    val target = resLine.projectedCurrentPrice + height * 0.85
                    val inv = supLine.projectedCurrentPrice - atr * 0.6
                    patterns += buildPattern(
                        name = "Ascending Triangle",
                        category = "Chart Structure",
                        isBullish = true,
                        geometryFit = 80,
                        backtest = bt,
                        target = target,
                        invalidation = inv,
                        summary = "Higher lows pressuring horizontal ceiling (${fmtP(currencySymbol, resLine.projectedCurrentPrice, exchange, symbol)}).",
                        lines = listOf(resSeg, supSeg)
                    )
                }
                abs(supSlopeNorm) <= 0.05 && resSlopeNorm <= -0.035 && isConverging -> {
                    val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.DESCENDING_BREAKDOWN, isBullish = false)
                    val height = (resLine.start.price - supLine.projectedCurrentPrice).coerceAtLeast(atr * 1.5)
                    val target = (supLine.projectedCurrentPrice - height * 0.85).coerceAtLeast(1e-7)
                    val inv = resLine.projectedCurrentPrice + atr * 0.6
                    patterns += buildPattern(
                        name = "Descending Triangle",
                        category = "Chart Structure",
                        isBullish = false,
                        geometryFit = 78,
                        backtest = bt,
                        target = target,
                        invalidation = inv,
                        summary = "Lower highs compressing into flat floor (${fmtP(currencySymbol, supLine.projectedCurrentPrice, exchange, symbol)}).",
                        lines = listOf(resSeg, supSeg)
                    )
                }
                resSlopeNorm <= -0.03 && supSlopeNorm >= 0.03 && isConverging -> {
                    val bullishBreak = last.close >= resLine.projectedCurrentPrice - atr * 0.2
                    val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.CONVERGING_COIL, isBullish = bullishBreak)
                    patterns += buildPattern(
                        name = "Symmetrical Coil",
                        category = "Chart Structure",
                        isBullish = if (resLine.breakoutTriggered) true else if (supLine.breakoutTriggered) false else null,
                        geometryFit = 74,
                        backtest = bt,
                        target = if (bullishBreak) last.close + atr * 2.8 else (last.close - atr * 2.8).coerceAtLeast(1e-7),
                        invalidation = if (bullishBreak) supLine.projectedCurrentPrice else resLine.projectedCurrentPrice,
                        summary = "Volatility apex forming between converging support & resistance.",
                        lines = listOf(resSeg, supSeg)
                    )
                }
                resSlopeNorm > 0.02 && supSlopeNorm > 0.02 && isConverging -> {
                    val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.DESCENDING_BREAKDOWN, isBullish = false)
                    patterns += buildPattern(
                        name = "Rising Wedge",
                        category = "Chart Structure",
                        isBullish = false,
                        geometryFit = 72,
                        backtest = bt,
                        target = (supLine.projectedCurrentPrice - atr * 2.2).coerceAtLeast(1e-7),
                        invalidation = resLine.projectedCurrentPrice + atr * 0.5,
                        summary = "Upside slope narrowing; watch for support breakdown below ${fmtP(currencySymbol, supLine.projectedCurrentPrice, exchange, symbol)}.",
                        lines = listOf(resSeg, supSeg)
                    )
                }
                resSlopeNorm < -0.02 && supSlopeNorm < -0.02 && isConverging -> {
                    val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.ASCENDING_BREAKOUT, isBullish = true)
                    patterns += buildPattern(
                        name = "Falling Wedge",
                        category = "Chart Structure",
                        isBullish = true,
                        geometryFit = 75,
                        backtest = bt,
                        target = resLine.projectedCurrentPrice + atr * 2.4,
                        invalidation = (supLine.projectedCurrentPrice - atr * 0.5).coerceAtLeast(1e-7),
                        summary = "Selling pressure decelerating inside narrowing falling channel.",
                        lines = listOf(resSeg, supSeg)
                    )
                }
                resSlopeNorm > 0.02 && supSlopeNorm > 0.02 -> {
                    val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.UPTREND_CHANNEL, isBullish = true)
                    patterns += buildPattern(
                        name = "Ascending Channel",
                        category = "Chart Structure",
                        isBullish = true,
                        geometryFit = 74,
                        backtest = bt,
                        target = resLine.projectedCurrentPrice,
                        invalidation = supLine.projectedCurrentPrice - atr * 0.5,
                        summary = "Orderly bullish swing channel with rising support floor.",
                        lines = listOf(resSeg, supSeg)
                    )
                }
                resSlopeNorm < -0.02 && supSlopeNorm < -0.02 -> {
                    val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.DOWNTREND_CHANNEL, isBullish = false)
                    patterns += buildPattern(
                        name = "Descending Channel",
                        category = "Chart Structure",
                        isBullish = false,
                        geometryFit = 73,
                        backtest = bt,
                        target = supLine.projectedCurrentPrice,
                        invalidation = resLine.projectedCurrentPrice + atr * 0.5,
                        summary = "Lower-highs bearish channel capped by falling resistance.",
                        lines = listOf(resSeg, supSeg)
                    )
                }
            }
        }

        // 2. Double Bottom ("W") & Double Top ("M") across recent 75 bars
        val dbStart = max(0, n - 75)
        val swingLows = mutableListOf<TrendlinePoint>()
        val swingHighs = mutableListOf<TrendlinePoint>()
        for (i in (dbStart + 2)..(n - 3)) {
            if (bars[i].low <= bars[i - 1].low && bars[i].low <= bars[i - 2].low &&
                bars[i].low <= bars[i + 1].low && bars[i].low <= bars[i + 2].low
            ) {
                swingLows += TrendlinePoint(i, bars[i].low)
            }
            if (bars[i].high >= bars[i - 1].high && bars[i].high >= bars[i - 2].high &&
                bars[i].high >= bars[i + 1].high && bars[i].high >= bars[i + 2].high
            ) {
                swingHighs += TrendlinePoint(i, bars[i].high)
            }
        }
        if (swingLows.size >= 2) {
            val l2 = swingLows.last()
            val l1 = swingLows[swingLows.lastIndex - 1]
            if (l2.barIndex - l1.barIndex >= 5 && abs(l2.price - l1.price) <= atr * 0.95) {
                val necklineIdx = (l1.barIndex..l2.barIndex).maxByOrNull { bars[it].high } ?: l1.barIndex
                val neckline = bars[necklineIdx].high
                if (neckline - min(l1.price, l2.price) >= atr * 1.4 && last.close >= min(l1.price, l2.price) + atr * 0.3) {
                    val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.DOUBLE_BOTTOM, isBullish = true)
                    val wLines = listOf(
                        PatternLineSegment(l1.barIndex, l1.price, necklineIdx, neckline, true),
                        PatternLineSegment(necklineIdx, neckline, l2.barIndex, l2.price, true),
                        PatternLineSegment(l2.barIndex, l2.price, n - 1, last.close, true)
                    )
                    patterns += buildPattern(
                        name = "Double Bottom (W)",
                        category = "Chart Structure",
                        isBullish = true,
                        geometryFit = 79,
                        backtest = bt,
                        target = neckline + (neckline - min(l1.price, l2.price)) * 0.75,
                        invalidation = (min(l1.price, l2.price) - atr * 0.5).coerceAtLeast(1e-7),
                        summary = "Dual support retest around ${fmtP(currencySymbol, (l1.price + l2.price) / 2.0, exchange, symbol)} targeting neckline ${fmtP(currencySymbol, neckline, exchange, symbol)}.",
                        lines = wLines
                    )
                }
            }
        }
        if (swingHighs.size >= 2) {
            val h2 = swingHighs.last()
            val h1 = swingHighs[swingHighs.lastIndex - 1]
            if (h2.barIndex - h1.barIndex >= 5 && abs(h2.price - h1.price) <= atr * 0.95) {
                val necklineIdx = (h1.barIndex..h2.barIndex).minByOrNull { bars[it].low } ?: h1.barIndex
                val neckline = bars[necklineIdx].low
                if (max(h1.price, h2.price) - neckline >= atr * 1.4 && last.close <= max(h1.price, h2.price) - atr * 0.3) {
                    val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.DOUBLE_TOP, isBullish = false)
                    val mLines = listOf(
                        PatternLineSegment(h1.barIndex, h1.price, necklineIdx, neckline, false),
                        PatternLineSegment(necklineIdx, neckline, h2.barIndex, h2.price, false),
                        PatternLineSegment(h2.barIndex, h2.price, n - 1, last.close, false)
                    )
                    patterns += buildPattern(
                        name = "Double Top (M)",
                        category = "Chart Structure",
                        isBullish = false,
                        geometryFit = 77,
                        backtest = bt,
                        target = (neckline - (max(h1.price, h2.price) - neckline) * 0.75).coerceAtLeast(1e-7),
                        invalidation = max(h1.price, h2.price) + atr * 0.5,
                        summary = "Dual supply rejection around ${fmtP(currencySymbol, (h1.price + h2.price) / 2.0, exchange, symbol)} watching ${fmtP(currencySymbol, neckline, exchange, symbol)} neckline.",
                        lines = mLines
                    )
                }
            }
        }

        // 3. Bull Flag / Bear Flag
        if (n >= 18) {
            val poleStart = n - 15
            val poleEnd = n - 7
            val poleMove = bars[poleEnd].close - bars[poleStart].open
            val flagSlice = bars.subList(poleEnd, n)
            val flagRange = (flagSlice.maxOf { it.high } - flagSlice.minOf { it.low })
            if (poleMove >= atr * 2.5 && flagRange <= poleMove * 0.65 && last.close >= bars[poleEnd].close - poleMove * 0.45) {
                val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.BULL_FLAG, isBullish = true)
                val flagHigh = flagSlice.maxOf { it.high }
                val flagLow = flagSlice.minOf { it.low }
                patterns += buildPattern(
                    name = "Bull Flag Continuation",
                    category = "Chart Structure",
                    isBullish = true,
                    geometryFit = 78,
                    backtest = bt,
                    target = last.close + poleMove * 0.75,
                    invalidation = (flagLow - atr * 0.4).coerceAtLeast(1e-7),
                    summary = "Tight consolidation holding upper half of ${fmtP(currencySymbol, poleMove, exchange, symbol)} impulse pole.",
                    lines = listOf(
                        PatternLineSegment(poleStart, bars[poleStart].open, poleEnd, bars[poleEnd].close, true),
                        PatternLineSegment(poleEnd, flagHigh, n - 1, last.high, true)
                    )
                )
            } else if (-poleMove >= atr * 2.5 && flagRange <= abs(poleMove) * 0.65 && last.close <= bars[poleEnd].close + abs(poleMove) * 0.45) {
                val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.BEAR_FLAG, isBullish = false)
                val flagHigh = flagSlice.maxOf { it.high }
                patterns += buildPattern(
                    name = "Bear Flag Continuation",
                    category = "Chart Structure",
                    isBullish = false,
                    geometryFit = 76,
                    backtest = bt,
                    target = (last.close - abs(poleMove) * 0.75).coerceAtLeast(1e-7),
                    invalidation = flagHigh + atr * 0.4,
                    summary = "Weak counter-trend flag after sharp selloff impulse.",
                    lines = listOf(
                        PatternLineSegment(poleStart, bars[poleStart].open, poleEnd, bars[poleEnd].close, false),
                        PatternLineSegment(poleEnd, flagHigh, n - 1, last.high, false)
                    )
                )
            }
        }

        // 4. Recent Candlestick Reversal Triggers (last 2 bars)
        val rangeLast = (last.high - last.low).coerceAtLeast(1e-6)
        val bodyLast = abs(last.close - last.open)
        val lowerWick = min(last.open, last.close) - last.low
        val upperWick = last.high - max(last.open, last.close)

        val bullEngulf = prev.close < prev.open && last.close > last.open &&
            last.open <= prev.close && last.close >= prev.open && bodyLast >= atr * 0.45
        val bearEngulf = prev.close > prev.open && last.close < last.open &&
            last.open >= prev.close && last.close <= prev.open && bodyLast >= atr * 0.45
        val hammer = lowerWick >= bodyLast * 2.0 && upperWick <= rangeLast * 0.2 && last.close >= last.open * 0.998
        val shootingStar = upperWick >= bodyLast * 2.0 && lowerWick <= rangeLast * 0.2 && last.close <= last.open * 1.002

        if (bullEngulf) {
            val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.BULL_ENGULFING, isBullish = true)
            patterns += buildPattern(
                name = "Bullish Engulfing",
                category = "Candlestick",
                isBullish = true,
                geometryFit = 75,
                backtest = bt,
                target = last.close + atr * 2.2,
                invalidation = (last.low - atr * 0.4).coerceAtLeast(1e-7),
                summary = "Buyers engulfed prior red bar with decisive momentum close."
            )
        } else if (bearEngulf) {
            val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.BEAR_ENGULFING, isBullish = false)
            patterns += buildPattern(
                name = "Bearish Engulfing",
                category = "Candlestick",
                isBullish = false,
                geometryFit = 75,
                backtest = bt,
                target = (last.close - atr * 2.2).coerceAtLeast(1e-7),
                invalidation = last.high + atr * 0.4,
                summary = "Sellers engulfed prior green bar near session highs."
            )
        }
        if (hammer) {
            val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.HAMMER_REVERSAL, isBullish = true)
            patterns += buildPattern(
                name = "Hammer Liquidity Rejection",
                category = "Candlestick",
                isBullish = true,
                geometryFit = 72,
                backtest = bt,
                target = last.close + atr * 2.0,
                invalidation = (last.low - atr * 0.35).coerceAtLeast(1e-7),
                summary = "Long lower wick swept stops and snapped back above open."
            )
        } else if (shootingStar) {
            val bt = backtestPatternOdds(bars, atrSeries, PatternBacktestKey.SHOOTING_STAR, isBullish = false)
            patterns += buildPattern(
                name = "Shooting Star Rejection",
                category = "Candlestick",
                isBullish = false,
                geometryFit = 72,
                backtest = bt,
                target = (last.close - atr * 2.0).coerceAtLeast(1e-7),
                invalidation = last.high + atr * 0.35,
                summary = "Long upper wick shows supply rejection above intraday highs."
            )
        }

        return patterns
            .sortedByDescending { it.confidencePct * 0.6 + it.historicalWinRatePct * 0.4 }
            .take(4)
    }

    private data class BacktestOutcome(
        val matches: Int,
        val wins: Int,
        val winRatePct: Int,
        val avgMovePct: Double
    )

    private fun backtestPatternOdds(
        bars: List<OhlcvBar>,
        atrSeries: List<Double?>,
        key: PatternBacktestKey,
        isBullish: Boolean
    ): BacktestOutcome {
        val n = bars.size
        val horizon = min(10, max(4, n / 14))
        if (n < horizon + 12) return BacktestOutcome(0, 0, if (isBullish) 58 else 56, 0.0)

        var matches = 0
        var wins = 0
        var moveSum = 0.0
        var lastMatchIdx = -10

        for (j in 8 until (n - horizon)) {
            if (j - lastMatchIdx < 3) continue
            val b = bars[j]
            val p = bars[j - 1]
            val atrJ = (atrSeries.getOrNull(j) ?: ((b.high - b.low).coerceAtLeast(b.close * 0.001)))
                .coerceAtLeast((b.close * 0.0003).coerceAtLeast(1e-8))
            val rangeJ = (b.high - b.low).coerceAtLeast((b.close * 1e-6).coerceAtLeast(1e-9))
            val bodyJ = abs(b.close - b.open)
            val prevHigh5 = (max(0, j - 6) until j).maxOf { bars[it].high }
            val prevLow5 = (max(0, j - 6) until j).minOf { bars[it].low }

            val matched = when (key) {
                PatternBacktestKey.ASCENDING_BREAKOUT,
                PatternBacktestKey.UPTREND_CHANNEL -> b.close > prevHigh5 && b.close > b.open
                PatternBacktestKey.DESCENDING_BREAKDOWN,
                PatternBacktestKey.DOWNTREND_CHANNEL -> b.close < prevLow5 && b.close < b.open
                PatternBacktestKey.CONVERGING_COIL -> {
                    val narrow = (b.high - b.low) < atrJ * 0.9
                    if (isBullish) narrow && b.close > p.close else narrow && b.close < p.close
                }
                PatternBacktestKey.DOUBLE_BOTTOM -> b.low <= prevLow5 * 1.003 && b.close > b.open
                PatternBacktestKey.DOUBLE_TOP -> b.high >= prevHigh5 * 0.997 && b.close < b.open
                PatternBacktestKey.BULL_FLAG -> b.close > p.high && b.close > bars[max(0, j - 5)].close
                PatternBacktestKey.BEAR_FLAG -> b.close < p.low && b.close < bars[max(0, j - 5)].close
                PatternBacktestKey.BULL_ENGULFING -> p.close < p.open && b.close > b.open && b.close >= p.open && b.open <= p.close
                PatternBacktestKey.BEAR_ENGULFING -> p.close > p.open && b.close < b.open && b.close <= p.open && b.open >= p.close
                PatternBacktestKey.HAMMER_REVERSAL -> (min(b.open, b.close) - b.low) >= bodyJ * 1.8 && (b.high - max(b.open, b.close)) <= rangeJ * 0.25
                PatternBacktestKey.SHOOTING_STAR -> (b.high - max(b.open, b.close)) >= bodyJ * 1.8 && (min(b.open, b.close) - b.low) <= rangeJ * 0.25
            }

            if (matched) {
                matches++
                lastMatchIdx = j
                val entry = b.close.coerceAtLeast(1e-7)
                var hitTargetFirst: Boolean? = null
                for (f in (j + 1)..(j + horizon)) {
                    val fb = bars[f]
                    if (isBullish) {
                        if (fb.low <= entry - 1.1 * atrJ) {
                            hitTargetFirst = false
                            break
                        }
                        if (fb.high >= entry + 1.35 * atrJ) {
                            hitTargetFirst = true
                            break
                        }
                    } else {
                        if (fb.high >= entry + 1.1 * atrJ) {
                            hitTargetFirst = false
                            break
                        }
                        if (fb.low <= entry - 1.35 * atrJ) {
                            hitTargetFirst = true
                            break
                        }
                    }
                }
                val endMove = if (isBullish) {
                    (bars[j + horizon].close - entry) / entry * 100.0
                } else {
                    (entry - bars[j + horizon].close) / entry * 100.0
                }
                moveSum += endMove
                val won = hitTargetFirst ?: (endMove > 0.35)
                if (won) wins++
            }
        }

        if (matches == 0) return BacktestOutcome(0, 0, 56, 0.0)
        val rawRate = (wins.toDouble() / matches.toDouble()) * 100.0
        // Sample-size stabilized win rate (Bayesian shrinkage toward 55% prior when samples < 5)
        val priorWeight = 2.0
        val shrunkRate = ((wins + priorWeight * 0.55) / (matches + priorWeight)) * 100.0
        val displayedRate = (if (matches >= 4) rawRate else shrunkRate).toInt().coerceIn(20, 95)
        return BacktestOutcome(
            matches = matches,
            wins = wins,
            winRatePct = displayedRate,
            avgMovePct = moveSum / matches.toDouble()
        )
    }

    private fun buildPattern(
        name: String,
        category: String,
        isBullish: Boolean?,
        geometryFit: Int,
        backtest: BacktestOutcome,
        target: Double?,
        invalidation: Double?,
        summary: String,
        lines: List<PatternLineSegment> = emptyList()
    ): RecognizedPattern {
        val sampleTrust = (backtest.matches * 5).coerceAtMost(25)
        val confidence = ((geometryFit * 0.45) + (backtest.winRatePct * 0.45) + sampleTrust * 0.4)
            .toInt()
            .coerceIn(35, 96)
        return RecognizedPattern(
            name = name,
            category = category,
            isBullish = isBullish,
            historicalWinRatePct = backtest.winRatePct,
            historicalMatches = backtest.matches,
            historicalWins = backtest.wins,
            avgForwardMovePct = backtest.avgMovePct,
            confidencePct = confidence,
            targetPrice = target,
            invalidationPrice = invalidation,
            summary = summary,
            lines = lines
        )
    }

    private fun buildPatternBots(
        bars: List<OhlcvBar>,
        atr: Double,
        trendlines: List<AutoTrendline>,
        autoFib: AutoFibonacciSetup?,
        patterns: List<RecognizedPattern>,
        squeezeMomentumSeries: List<Double?>,
        squeezeOnSeries: List<Boolean?>,
        exchange: String = "",
        symbol: String = ""
    ): List<PatternBotStatus> {
        val last = bars.last()
        val price = last.close
        val bots = mutableListOf<PatternBotStatus>()

        val resLine = trendlines.firstOrNull { !it.isSupport }
        val supLine = trendlines.firstOrNull { it.isSupport }

        // Bot 1: Auto-Trendline Breakout Bot
        if (resLine != null && supLine != null) {
            val resPrice = resLine.projectedCurrentPrice
            val supPrice = supLine.projectedCurrentPrice
            when {
                resLine.breakoutTriggered -> bots += PatternBotStatus(
                    botName = "Trendline Breakout Bot",
                    stateLabel = "LONG TRIGGERED",
                    isBullish = true,
                    triggerCondition = "Broke resistance trendline (${resLine.touches} touches)",
                    entryPrice = price,
                    stopLossPrice = (resPrice - 0.9 * atr).coerceAtLeast(1e-7),
                    targetPrice = price + 2.6 * atr,
                    confidencePct = 81
                )
                supLine.breakoutTriggered -> bots += PatternBotStatus(
                    botName = "Trendline Breakout Bot",
                    stateLabel = "SHORT TRIGGERED",
                    isBullish = false,
                    triggerCondition = "Broke support trendline (${supLine.touches} touches)",
                    entryPrice = price,
                    stopLossPrice = supPrice + 0.9 * atr,
                    targetPrice = (price - 2.6 * atr).coerceAtLeast(1e-7),
                    confidencePct = 79
                )
                abs(price - supPrice) <= atr * 0.7 -> bots += PatternBotStatus(
                    botName = "Trendline Breakout Bot",
                    stateLabel = "ARMED LONG",
                    isBullish = true,
                    triggerCondition = "Holding rising support bounce zone",
                    entryPrice = supPrice + atr * 0.1,
                    stopLossPrice = (supPrice - atr * 1.1).coerceAtLeast(1e-7),
                    targetPrice = resPrice,
                    confidencePct = 70
                )
                else -> bots += PatternBotStatus(
                    botName = "Trendline Breakout Bot",
                    stateLabel = "WATCHING",
                    isBullish = null,
                    triggerCondition = "Alerts on break above R or below S",
                    entryPrice = resPrice,
                    stopLossPrice = supPrice,
                    targetPrice = resPrice + 2.2 * atr,
                    confidencePct = 60
                )
            }
        }

        // Bot 2: Auto-Fibonacci Golden Pocket Bot
        if (autoFib != null) {
            val pocketLo = min(autoFib.level500, autoFib.level618)
            val pocketHi = max(autoFib.level500, autoFib.level618)
            val inPocket = price in (pocketLo - atr * 0.25)..(pocketHi + atr * 0.25)
            val bullSignal = autoFib.isBullishImpulse
            bots += PatternBotStatus(
                botName = "Golden Pocket Fib Bot",
                stateLabel = if (inPocket) (if (bullSignal) "ARMED LONG" else "ARMED SHORT") else "WATCHING",
                isBullish = if (inPocket) bullSignal else null,
                triggerCondition = autoFib.activeZoneLabel,
                entryPrice = (pocketLo + pocketHi) / 2.0,
                stopLossPrice = if (bullSignal) (autoFib.level786 - atr * 0.4).coerceAtLeast(1e-7) else autoFib.level786 + atr * 0.4,
                targetPrice = autoFib.ext1272,
                confidencePct = if (inPocket) 76 else 58
            )
        }

        // Bot 3: Historical-Odds Pattern Bot
        val topPattern = patterns.firstOrNull()
        if (topPattern != null) {
            val patBull = topPattern.isBullish != false
            bots += PatternBotStatus(
                botName = "Pattern Odds Bot",
                stateLabel = when {
                    topPattern.isBullish == true && topPattern.confidencePct >= 68 -> "LONG TRIGGERED"
                    topPattern.isBullish == false && topPattern.confidencePct >= 68 -> "SHORT TRIGGERED"
                    else -> "WATCHING"
                },
                isBullish = topPattern.isBullish,
                triggerCondition = "${topPattern.name} (${topPattern.historicalWinRatePct}% historical odds)",
                entryPrice = price,
                stopLossPrice = topPattern.invalidationPrice ?: if (patBull) (price - 1.6 * atr).coerceAtLeast(1e-9) else price + 1.6 * atr,
                targetPrice = topPattern.targetPrice ?: if (patBull) price + 2.4 * atr else (price - 2.4 * atr).coerceAtLeast(1e-9),
                confidencePct = topPattern.confidencePct
            )
        }

        // Bot 4: Squeeze Momentum Bot
        val sqzCur = squeezeMomentumSeries.lastOrNull { it != null }
        val sqzOn = squeezeOnSeries.lastOrNull { it != null }
        if (sqzCur != null) {
            val firedBull = sqzOn == false && sqzCur > 0.0
            val firedBear = sqzOn == false && sqzCur < 0.0
            bots += PatternBotStatus(
                botName = "TTM Squeeze Bot",
                stateLabel = when {
                    firedBull -> "LONG TRIGGERED"
                    firedBear -> "SHORT TRIGGERED"
                    sqzOn == true -> "COILING"
                    else -> "WATCHING"
                },
                isBullish = if (firedBull) true else if (firedBear) false else null,
                triggerCondition = if (sqzOn == true) "Volatility squeeze compressed — breakout imminent" else "Squeeze momentum ${if (sqzCur >= 0) "+" else ""}${formatAssetNumber(sqzCur, exchange = exchange, symbol = symbol)}",
                entryPrice = price,
                stopLossPrice = if (sqzCur >= 0) (price - 1.5 * atr).coerceAtLeast(1e-7) else price + 1.5 * atr,
                targetPrice = if (sqzCur >= 0) price + 2.5 * atr else (price - 2.5 * atr).coerceAtLeast(1e-7),
                confidencePct = if (firedBull || firedBear) 74 else 62
            )
        }

        return bots
    }

    private fun fmtP(currency: String, v: Double, exchange: String = "", symbol: String = ""): String =
        "$currency${formatAssetNumber(v, exchange = exchange, symbol = symbol)}"
}
