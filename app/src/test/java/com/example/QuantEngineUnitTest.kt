package com.example

import com.example.data.model.AlertSeverity
import com.example.data.model.AlertType
import com.example.data.model.AutoTrendline
import com.example.data.model.OhlcvBar
import com.example.data.model.RiskAlertRule
import com.example.data.model.RiskProfile
import com.example.data.model.TradingViewQuote
import com.example.data.model.TrendlinePoint
import com.example.quant.ChartPatternAndTrendEngine
import com.example.quant.PredictionEngine
import com.example.quant.RiskAlertEvaluator
import com.example.quant.RlTradingAgent
import com.example.quant.TechnicalIndicatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class QuantEngineUnitTest {

    private fun generateDeterministicUptrendBars(count: Int = 120): List<OhlcvBar> {
        var price = 100.0
        return (0 until count).map { i ->
            val drift = 0.45 + 1.2 * sin(i / 6.0)
            val open = price
            val close = (price + drift).coerceAtLeast(10.0)
            val high = maxOf(open, close) + 1.1
            val low = minOf(open, close) - 0.9
            price = close
            OhlcvBar(
                timestampSec = 1_700_000_000L + i * 86_400L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_500_000L + (i * 10_000L)
            )
        }
    }

    @Test
    fun technicalIndicatorsAndTradeLevelsAreValid() {
        val bars = generateDeterministicUptrendBars()
        val res = TechnicalIndicatorEngine.analyze("NVDA", bars)

        assertEquals("NVDA", res.symbol)
        assertTrue(res.rsi14 in 0.0..100.0)
        assertTrue(res.mfi14 in 0.0..100.0)
        assertTrue(res.williamsR14 in -100.0..0.0)
        assertTrue(res.vwap > 0.0)
        assertTrue(res.supertrend > 0.0)
        assertTrue(res.atr14 > 0.0)
        assertTrue(res.stopLossLevel < res.currentPrice)
        assertTrue(res.takeProfit1 > res.currentPrice)
        assertTrue(res.takeProfit2 > res.takeProfit1)
        assertTrue(res.pivotLevels.r1 > res.pivotLevels.s1)
        assertTrue(res.fibLevels.swingHigh > res.fibLevels.swingLow)
        assertTrue(res.riskRewardRatio > 0.0)
        assertTrue(res.breakdown.size >= 10)
        assertTrue(
            res.tradeMarkers.all {
                it.barIndex in bars.indices &&
                    it.price > 0.0 &&
                    it.reason.isNotBlank() &&
                    it.score in 40..99 &&
                    (it.stopLossPrice == null || it.stopLossPrice > 0.0) &&
                    (it.targetPrice == null || it.targetPrice > 0.0)
            }
        )
    }

    @Test
    fun confluenceBuySellMarkers_detectTrendReversalsWithValidLevels() {
        // Construct a synthetic 90-bar regime: downtrend -> strong volume accumulation reversal -> uptrend -> distribution drop
        var price = 140.0
        val bars = (0 until 90).map { i ->
            val drift = when {
                i < 30 -> -1.1
                i < 60 -> +1.55
                else -> -1.35
            }
            val open = price
            val close = (price + drift).coerceAtLeast(20.0)
            val high = maxOf(open, close) + 1.2
            val low = minOf(open, close) - 1.0
            val vol = if (i in 29..36 || i in 59..66) 3_500_000L else 1_200_000L
            price = close
            OhlcvBar(
                timestampSec = 1_700_000_000L + i * 86_400L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = vol
            )
        }
        val res = TechnicalIndicatorEngine.analyze("REV", bars)
        assertTrue(res.tradeMarkers.isNotEmpty())
        assertTrue(res.tradeMarkers.any { it.isBuy })
        assertTrue(res.tradeMarkers.any { !it.isBuy })
        res.tradeMarkers.forEach { m ->
            val sl = m.stopLossPrice!!
            val tp = m.targetPrice!!
            if (m.isBuy) {
                assertTrue(sl < m.price)
                assertTrue(tp > m.price)
            } else {
                assertTrue(sl > m.price)
                assertTrue(tp < m.price)
            }
        }
    }

    @Test
    fun rlTradingAgentAndPredictionEngineProduceValidOutputs() {
        val bars = generateDeterministicUptrendBars()
        val tech = TechnicalIndicatorEngine.analyze("RELIANCE", bars, currencySymbol = "₹")
        val policy = RlTradingAgent.evaluatePolicy("RELIANCE", bars, tech)
        val prediction = PredictionEngine.predict("RELIANCE", bars, tech, policy, currencySymbol = "₹")

        assertEquals("RELIANCE", policy.symbol)
        assertTrue(policy.confidencePct in 1..100)
        assertTrue(policy.strategyEquityCurve.size >= 8)
        assertEquals(policy.strategyEquityCurve.size, policy.benchmarkEquityCurve.size)
        assertTrue(policy.historicalWinRatePct in 0.0..100.0)
        assertTrue(policy.maxDrawdownPct >= 0.0)

        assertEquals("RELIANCE", prediction.symbol)
        assertTrue(prediction.upProbabilityPct in 1..99)
        assertTrue(prediction.convictionScore in 1..100)
        assertTrue(prediction.stopLossPrice < tech.currentPrice)
        assertTrue(prediction.whenToBuy.isNotBlank())
        assertTrue(prediction.whenToSell.isNotBlank())
        assertTrue(prediction.suggestions.isNotEmpty())
    }

    private fun sampleQuote(
        symbol: String,
        exchange: String,
        price: Double,
        tvRecommendAll: Double,
        tvRsi: Double?
    ) = com.example.data.model.TradingViewQuote(
        symbol = symbol,
        exchange = exchange,
        companyName = symbol,
        sector = "Equities",
        price = price,
        changePct = 1.0,
        volume = 10_000_000L,
        avgVolume10d = 9_000_000L,
        marketCap = 100_000_000_000.0,
        tvRecommendAll = tvRecommendAll,
        tvRecommendMa = tvRecommendAll,
        tvRecommendOsc = tvRecommendAll,
        tvRsi = tvRsi,
        tvMacd = null,
        tvMacdSignal = null,
        tvEma20 = null,
        tvSma50 = null,
        tvSma200 = null,
        tvAdx = 24.0,
        tvAtr = 2.5,
        high52w = price * 1.15,
        low52w = price * 0.75,
        sentimentScore = 50,
        sentimentLabel = "Neutral"
    )

    @Test
    fun riskAlertEvaluatorDetectsThresholdBreachesAndFormatsCurrency() {
        val quotes = mapOf(
            "NVDA" to sampleQuote("NVDA", "NASDAQ", price = 112.0, tvRecommendAll = -0.45, tvRsi = 74.5),
            "RELIANCE" to sampleQuote("RELIANCE", "NSE", price = 2980.0, tvRecommendAll = 0.55, tvRsi = 62.0)
        )
        val positions = listOf(
            com.example.data.model.Position(
                id = "p1",
                symbol = "NVDA",
                exchange = "NASDAQ",
                shares = 10.0,
                avgEntryPrice = 125.0,
                stopLossPrice = 115.0,
                takeProfitPrice = 150.0,
                maxRiskPercent = 4.0
            )
        )
        val rules = listOf(
            com.example.data.model.RiskAlertRule(
                id = "r1",
                symbol = "NVDA",
                alertType = com.example.data.model.AlertType.RSI_OVERBOUGHT.name,
                thresholdValue = 70.0,
                active = true
            ),
            com.example.data.model.RiskAlertRule(
                id = "r2",
                symbol = "RELIANCE",
                alertType = com.example.data.model.AlertType.TAKE_PROFIT.name,
                thresholdValue = 2950.0,
                active = true
            )
        )

        val triggered = com.example.quant.RiskAlertEvaluator.evaluate(
            positions = positions,
            rules = rules,
            quotes = quotes,
            profile = com.example.data.model.RiskProfile()
        )

        assertTrue(triggered.any { it.symbol == "NVDA" && it.title.contains("Stop-Loss Breached") })
        assertTrue(triggered.any { it.symbol == "NVDA" && it.title.contains("RSI Overbought") })
        val relianceTp = triggered.firstOrNull { it.symbol == "RELIANCE" && it.id == "rule_r2" }
        assertTrue(relianceTp != null && relianceTp.title.contains("₹"))

        val zeroQuotes = mapOf(
            "NVDA" to sampleQuote("NVDA", "NASDAQ", price = 0.0, tvRecommendAll = -0.5, tvRsi = 80.0)
        )
        val zeroTriggered = com.example.quant.RiskAlertEvaluator.evaluate(
            positions = positions,
            rules = rules,
            quotes = zeroQuotes,
            profile = com.example.data.model.RiskProfile()
        )
        assertTrue(zeroTriggered.isEmpty())
    }

    @Test
    fun autoTrendlinesFibonacciPatternsAndBotsProduceValidStructure() {
        // Double-bottom + rising support + breakout regime
        val bars = (0 until 95).map { i ->
            val base = when {
                i < 25 -> 130.0 - i * 0.85
                i < 42 -> 109.0 + (i - 25) * 0.9
                i < 58 -> 124.0 - (i - 42) * 0.92
                i < 78 -> 109.5 + (i - 58) * 0.78
                else -> 125.0 + (i - 78) * 1.1
            }
            val open = base
            val close = base + (if (i >= 58) 0.65 else -0.25)
            val high = maxOf(open, close) + 1.15
            val low = minOf(open, close) - 1.05
            OhlcvBar(
                timestampSec = 1_700_000_000L + i * 900L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = if (i > 76) 3_200_000L else 1_400_000L
            )
        }

        val tech = TechnicalIndicatorEngine.analyze("TCS", bars, currencySymbol = "₹", isIntraday = true)
        val structure = tech.structureAnalysis
        assertTrue(structure != null)
        structure!!

        // Auto Trendlines
        assertTrue(structure.trendlines.isNotEmpty())
        structure.trendlines.forEach { tl ->
            assertTrue(tl.start.barIndex in bars.indices)
            assertTrue(tl.end.barIndex in bars.indices)
            assertTrue(tl.end.barIndex > tl.start.barIndex)
            assertTrue(tl.projectedCurrentPrice > 0.0)
            assertTrue(tl.touches >= 1)
        }

        // Auto-Anchored Fibonacci
        val autoFib = structure.autoFibonacci
        assertTrue(autoFib != null)
        autoFib!!
        assertTrue(autoFib.swingHigh > autoFib.swingLow)
        assertTrue(autoFib.level500 in autoFib.swingLow..autoFib.swingHigh)
        assertTrue(autoFib.level618 in autoFib.swingLow..autoFib.swingHigh)
        assertTrue(autoFib.activeZoneLabel.isNotBlank())

        // Pattern Recognition with Historical Odds + Pattern Bots
        assertTrue(structure.patterns.isNotEmpty())
        structure.patterns.forEach { pat ->
            assertTrue(pat.name.isNotBlank())
            assertTrue(pat.historicalWinRatePct in 1..99)
            assertTrue(pat.confidencePct in 1..99)
            assertTrue(pat.historicalMatches >= pat.historicalWins)
        }
        assertTrue(structure.patternBots.isNotEmpty())
        structure.patternBots.forEach { bot ->
            assertTrue(bot.entryPrice > 0.0)
            assertTrue(bot.stopLossPrice > 0.0)
            assertTrue(bot.targetPrice > 0.0)
            assertTrue(bot.confidencePct in 1..99)
        }
    }

    @Test
    fun intradayScannerEvaluatesValidEntryStopAndRiskReward() {
        val bars = generateDeterministicUptrendBars(80).mapIndexed { idx, b ->
            b.copy(timestampSec = 1_710_000_000L + idx * 300L)
        }
        val quote = sampleQuote("RELIANCE", "NSE", price = bars.last().close, tvRecommendAll = 0.52, tvRsi = 58.0)

        val setup = com.example.quant.IntradayScannerEngine.evaluateTicker(
            symbol = "RELIANCE",
            exchange = "NSE",
            companyName = "Reliance Industries",
            timeframe = com.example.data.model.ChartTimeframe.MIN5,
            bars = bars,
            quote = quote
        )

        assertTrue(setup != null)
        setup!!
        assertEquals("RELIANCE", setup.symbol)
        assertEquals("₹", setup.currencySymbol)
        assertTrue(setup.entryLow <= setup.entryHigh)
        assertTrue(setup.riskRewardRatio > 0.0)
        assertTrue(setup.confluenceScore in 0..100)
        if (setup.isBullishSetup) {
            assertTrue(setup.stopLossPrice < setup.currentPrice)
            assertTrue(setup.takeProfit1 > setup.currentPrice)
        } else {
            assertTrue(setup.stopLossPrice > setup.currentPrice)
            assertTrue(setup.takeProfit1 < setup.currentPrice)
        }
    }

    @Test
    fun institutionalQuantEngineValidatesAllModulesAndCalibration() {
        val bars = generateDeterministicUptrendBars(130)
        val benchBars = generateDeterministicUptrendBars(130).map { b ->
            b.copy(close = b.close * 18.5, open = b.open * 18.5, high = b.high * 18.5, low = b.low * 18.5)
        }
        val tech = TechnicalIndicatorEngine.analyze("NVDA", bars, currencySymbol = "$")
        val rl = RlTradingAgent.evaluatePolicy("NVDA", bars, tech)
        val pred = PredictionEngine.predict(
            symbol = "NVDA",
            bars = bars,
            tech = tech,
            rl = rl,
            currencySymbol = "$",
            benchmark = com.example.quant.BenchmarkSnapshot(
                benchmarkSymbol = "^GSPC",
                benchmarkBars = benchBars,
                benchmarkChangePct = 0.85,
                vixSymbol = "^VIX",
                vixLevel = 16.4,
                vixChangePct = -3.2
            )
        )

        val inst = pred.institutionalReport
        assertTrue(inst != null)
        inst!!

        // 1. Triple-Barrier probabilities & barrier ordering
        val tb = inst.tripleBarrier
        assertEquals(100, tb.tpFirstProbPct + tb.timeExpiryProbPct + tb.slFirstProbPct)
        assertTrue(tb.stopLossPrice < tech.currentPrice)
        assertTrue(tb.takeProfitPrice > tech.currentPrice)
        assertTrue(tb.historicalSampleCount >= 20)

        // 2. Meta-Labeling & Calibrated Probabilities
        assertTrue(inst.metaLabel.metaPassProbabilityPct in 10..95)
        assertTrue(inst.calibratedUpProbPct in 14..86)
        assertEquals(4, inst.stackedModels.size)
        assertTrue(inst.stackedModels.any { it.modelFamily == "Echo State Reservoir" })

        // 3. Fractional Diff & Volume-Clock Microstructure
        assertEquals(0.40, inst.features.fractionalDiffD, 0.001)
        assertTrue(inst.features.stationarityScore in 40..99)
        assertTrue(inst.features.volumeClockBarCount >= 1)
        assertTrue(inst.features.liquidityToxicityScore in 5..98)

        // 4. CPCV + Purging + Embargo + MDA
        assertEquals(5, inst.cpcv.numSplits)
        assertTrue(inst.cpcv.purgeBars >= 2)
        assertTrue(inst.cpcv.embargoBars >= 2)
        assertTrue(inst.cpcv.outOfSampleHitRatePct in 30..90)

        // 5. Cross-Asset Correlation & XAI
        assertEquals("^GSPC", inst.crossAsset.benchmarkSymbol)
        assertTrue(inst.crossAsset.correlationToBenchmark > 0.5)
        assertTrue(inst.xaiAttributions.isNotEmpty())
        assertTrue(inst.probabilityHeadline.isNotBlank())

        // 6. Signal Processing (Kalman, Hurst, Sample Entropy, Wavelets, Fourier Cycle)
        val sp = inst.signalProcessing
        assertTrue(sp != null)
        sp!!
        assertTrue(sp.kalmanFairValue > 0.0)
        assertTrue(sp.hurstExponent in 0.20..0.85)
        assertTrue(sp.waveletTrendEnergyPct in 10..92)
        assertTrue(sp.dominantCyclePeriodBars >= 5)

        // 7. Stochastic Tail-Risk, Granger Lead, Wasserstein Shift & Split-Conformal Interval
        val sc = inst.stochasticAndCausal
        assertTrue(sc != null)
        sc!!
        assertTrue(sc.garchAnnualizedVolPct > 0.0)
        assertTrue(sc.conformalLowPrice < tech.currentPrice)
        assertTrue(sc.conformalHighPrice > tech.currentPrice)
        assertTrue(sc.mcCvar95Pct >= sc.mcVar95Pct)
        assertTrue(sc.grangerBenchmarkLeadScore in 0..99)
        assertTrue(sc.wassersteinShiftScore > 0.0)
    }

    @Test
    fun flatShortAndZeroVolumeBarsDoNotCrashOrProduceNaN() {
        val flatBars = (0 until 12).map { i ->
            OhlcvBar(
                timestampSec = 1_710_000_000L + i * 300L,
                open = 100.0,
                high = 100.0,
                low = 100.0,
                close = 100.0,
                volume = 0L
            )
        }
        val tech = TechnicalIndicatorEngine.analyze("FLAT", flatBars, currencySymbol = "$", isIntraday = true)
        assertTrue(tech.currentPrice.isFinite() && tech.currentPrice > 0.0)
        assertTrue(tech.rsi14.isFinite() && tech.atr14.isFinite() && tech.atr14 > 0.0)
        assertTrue(tech.stopLossLevel.isFinite() && tech.takeProfit1.isFinite())

        val policy = RlTradingAgent.evaluatePolicy("FLAT", flatBars, tech)
        assertTrue(policy.confidencePct in 1..100)

        val pred = PredictionEngine.predict("FLAT", flatBars, tech, policy, currencySymbol = "$")
        assertTrue(pred.target7d.isFinite() && pred.stopLossPrice.isFinite())

        val scanSetup = com.example.quant.IntradayScannerEngine.evaluateTicker(
            symbol = "FLAT",
            exchange = "NASDAQ",
            companyName = "Flat Test",
            timeframe = com.example.data.model.ChartTimeframe.MIN5,
            bars = flatBars,
            quote = null
        )
        assertTrue(scanSetup != null)
        assertTrue(scanSetup!!.entryLow > 0.0 && scanSetup.riskRewardRatio.isFinite())
    }

    @Test
    fun microCapSubCentAndForexPrecisionProduceValidSignalsAndTargets() {
        // 1. Sub-cent crypto ($0.000024 range, e.g. PEPE/SHIB)
        var subPrice = 0.000020
        val subBars = (0 until 90).map { i ->
            val drift = 0.00000008 + 0.0000004 * sin(i / 5.0)
            val open = subPrice
            val close = (subPrice + drift).coerceAtLeast(0.000005)
            val high = maxOf(open, close) + 0.0000006
            val low = minOf(open, close) - 0.0000005
            subPrice = close
            OhlcvBar(
                timestampSec = 1_710_000_000L + i * 86_400L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 500_000_000L
            )
        }
        val subTech = TechnicalIndicatorEngine.analyze("PEPEUSDT", subBars, currencySymbol = "$")
        assertTrue(subTech.bollingerPercentB in -0.5..1.5)
        assertTrue(subTech.stochK in 0.0..100.0)
        assertTrue(subTech.williamsR14 in -100.0..0.0)
        assertTrue(subTech.atr14 > 0.0 && subTech.atr14 < subTech.currentPrice * 0.25)
        assertTrue(subTech.stopLossLevel in (subTech.currentPrice * 0.4)..subTech.currentPrice)

        val subRl = RlTradingAgent.evaluatePolicy("PEPEUSDT", subBars, subTech)
        val subPred = PredictionEngine.predict("PEPEUSDT", subBars, subTech, subRl, currencySymbol = "$")
        assertTrue(subPred.target7d in (subTech.currentPrice * 0.5)..(subTech.currentPrice * 1.8))
        assertTrue(subPred.target30d in (subTech.currentPrice * 0.4)..(subTech.currentPrice * 2.5))

        // 2. Tight Forex 5m bars (EURUSD ~ 1.08420)
        var fxPrice = 1.08400
        val fxBars = (0 until 90).map { i ->
            val drift = 0.00003 * sin(i / 4.0)
            val open = fxPrice
            val close = fxPrice + drift
            val high = maxOf(open, close) + 0.00018
            val low = minOf(open, close) - 0.00016
            fxPrice = close
            OhlcvBar(
                timestampSec = 1_710_000_000L + i * 300L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 12_000L
            )
        }
        val fxTech = TechnicalIndicatorEngine.analyze("EURUSD", fxBars, currencySymbol = "$", isIntraday = true)
        assertTrue(fxTech.atr14 in 0.00025..0.005)
        assertTrue(fxTech.bollingerPercentB in -0.5..1.5)
        val fxRl = RlTradingAgent.evaluatePolicy("EURUSD", fxBars, fxTech)
        val fxPred = PredictionEngine.predict("EURUSD", fxBars, fxTech, fxRl, currencySymbol = "$")
        assertTrue(fxPred.target7d in 0.90..1.25)
        assertTrue(fxPred.target30d in 0.85..1.35)
    }

    @Test
    fun rlTradingAgentHandlesBearishCrashRegimeWithoutDefaultingToLong() {
        var price = 200.0
        val bars = (0 until 100).map { i ->
            val drift = if (i < 70) -0.4 else -2.8
            val open = price
            val close = (price + drift).coerceAtLeast(35.0)
            val high = maxOf(open, close) + 0.8
            val low = minOf(open, close) - 1.2
            price = close
            OhlcvBar(
                timestampSec = 1_700_000_000L + i * 86_400L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 2_000_000L
            )
        }
        val tech = TechnicalIndicatorEngine.analyze("CRASH", bars)
        val policy = RlTradingAgent.evaluatePolicy("CRASH", bars, tech)
        assertTrue(policy.optimalAction != com.example.data.model.RlAction.ENTER_LONG)
        assertTrue(policy.sharpeRatio.isFinite())
    }

    @Test
    fun advancedQuantSignalsVerifyFourierPhaseGrangerLeadAndTimestampAlignment() {
        val t0 = 1_710_000_000L
        val driverReturns = (0 until 80).map { i -> 0.015 * sin(2.0 * kotlin.math.PI * i / 16.0) }
        var bPrice = 1000.0
        val benchBars = mutableListOf<OhlcvBar>()
        for (i in 0 until 80) {
            val open = bPrice
            val close = if (i == 0) open else bPrice * kotlin.math.exp(driverReturns[i])
            bPrice = close
            benchBars.add(
                OhlcvBar(
                    timestampSec = t0 + i * 86_400L,
                    open = open,
                    high = maxOf(open, close) * 1.004,
                    low = minOf(open, close) * 0.996,
                    close = close,
                    volume = 1_000_000L
                )
            )
        }

        // Asset follows driver at 1-bar lag + sinusoidal wave ending near trough
        var aPrice = 100.0
        val assetBars = mutableListOf<OhlcvBar>()
        for (i in 0 until 80) {
            val laggedRet = if (i >= 1) 0.85 * driverReturns[i - 1] else 0.0
            val open = aPrice
            val close = if (i == 0) open else aPrice * kotlin.math.exp(laggedRet)
            aPrice = close
            assetBars.add(
                OhlcvBar(
                    timestampSec = t0 + i * 86_400L + 120L, // slight offset within same bar bucket
                    open = open,
                    high = maxOf(open, close) * 1.005,
                    low = minOf(open, close) * 0.995,
                    close = close,
                    volume = 800_000L
                )
            )
        }

        val aligned = com.example.quant.AdvancedQuantSignalsEngine.alignBarsByTimestamp(assetBars, benchBars, maxPairs = 60)
        assertTrue(aligned.size >= 50)

        val sp = com.example.quant.AdvancedQuantSignalsEngine.computeSignalProcessing(assetBars, atr = 1.5)
        assertTrue(sp.dominantCyclePeriodBars in 10..22)

        val sc = com.example.quant.AdvancedQuantSignalsEngine.computeStochasticAndCausal(
            bars = assetBars,
            benchmark = com.example.quant.BenchmarkSnapshot(
                benchmarkSymbol = "^GSPC",
                benchmarkBars = benchBars,
                benchmarkChangePct = 0.5,
                vixSymbol = "^VIX",
                vixLevel = 15.0,
                vixChangePct = -1.0
            ),
            horizonBars = 5,
            calibratedUpProbPct = 55,
            historicalResidualRatios = listOf(0.01, 0.02, 0.015, 0.025, 0.018, 0.022, 0.014, 0.019, 0.03),
            atr = 1.5
        )
        assertTrue(sc.grangerBenchmarkLeadScore >= 20)
        assertTrue(sc.mcCvar95Pct >= sc.mcVar95Pct)
        assertTrue(sc.conformalLowPrice < assetBars.last().close)
        assertTrue(sc.conformalHighPrice > assetBars.last().close)
    }

    @Test
    fun ensembleAggregatorSynthesizesCloudAndQuantWithSubCentPrecision() {
        val subBars = generateDeterministicUptrendBars(90).map { b ->
            b.copy(open = b.open * 0.00001, high = b.high * 0.00001, low = b.low * 0.00001, close = b.close * 0.00001)
        }
        val price = subBars.last().close
        val quote = sampleQuote("BONKUSDT", "BINANCE", price = price, tvRecommendAll = 0.45, tvRsi = 58.0)
        val tech = TechnicalIndicatorEngine.analyze("BONKUSDT", subBars, quote, currencySymbol = "$")
        val rl = RlTradingAgent.evaluatePolicy("BONKUSDT", subBars, tech)
        val quantPred = PredictionEngine.predict("BONKUSDT", subBars, tech, rl, quote, currencySymbol = "$")

        val agentOutputs = listOf(
            com.example.quant.AiPredictorOutput(
                agentId = "tech_strategist",
                agentName = "AI Technical Strategist",
                specialty = "Structure",
                weight = 0.26,
                shortTermBias = "Bullish",
                mediumTermBias = "Upward",
                directionVote = com.example.data.model.PredictionDirectionVote.BULLISH,
                upProbabilityPct = 66,
                confidencePercent = 78,
                sentimentScore = 42,
                targetLow = price * 0.91,
                targetBase = price * 1.12,
                targetHigh = price * 1.28,
                keySignal = "Supertrend Breakout",
                thesis = "Aligned uptrend",
                catalysts = listOf("Volume expansion"),
                riskFactors = listOf("Support retest"),
                entryExitGuidance = "Scale on dip",
                riskManagementAdvice = "Stop below EMA21"
            )
        )

        val result = com.example.quant.EnsemblePredictionAggregator.synthesizeEnsemble(
            quote = quote,
            technicals = tech,
            rlPolicy = rl,
            riskProfile = com.example.data.model.RiskProfile(),
            cloudPredictions = agentOutputs,
            quantPrediction = quantPred,
            currencySymbol = "$"
        )

        assertTrue(result.projectedTargetLow <= result.projectedTargetBase)
        assertTrue(result.projectedTargetBase <= result.projectedTargetHigh)
        assertTrue(result.projectedTargetBase in (price * 0.5)..(price * 2.5))
        assertTrue(result.agreementPercent in 25..99)
        assertEquals(2, result.agentPredictions.size)
    }

    @Test
    fun multiAssetRoutingAndPrecisionFormattingHandleAllTradingViewClasses() {
        assertEquals(com.example.data.model.AssetClass.CRYPTO, com.example.data.model.detectAssetClass("BTCUSDT"))
        assertEquals(com.example.data.model.AssetClass.FOREX, com.example.data.model.detectAssetClass("EURUSD"))
        assertEquals(com.example.data.model.AssetClass.COMMODITIES, com.example.data.model.detectAssetClass("XAUUSD"))
        assertEquals(com.example.data.model.AssetClass.FUTURES, com.example.data.model.detectAssetClass("ES1!"))
        assertEquals(com.example.data.model.AssetClass.INDICES, com.example.data.model.detectAssetClass("NIFTY", "NSE"))
        assertEquals(com.example.data.model.AssetClass.STOCKS, com.example.data.model.detectAssetClass("RELIANCE", "NSE"))

        assertEquals("BINANCE:BTCUSDT", com.example.data.model.toCanonicalTvTicker("BTC"))
        assertEquals("FX:EURUSD", com.example.data.model.toCanonicalTvTicker("EURUSD"))
        assertEquals("FX_IDC:USDINR", com.example.data.model.toCanonicalTvTicker("USDINR"))
        assertEquals("OANDA:XAUUSD", com.example.data.model.toCanonicalTvTicker("XAUUSD"))
        assertEquals("CME_MINI:ES1!", com.example.data.model.toCanonicalTvTicker("ES1!"))
        assertEquals("NSE:RELIANCE", com.example.data.model.toCanonicalTvTicker("RELIANCE.NS"))

        // Sub-cent crypto keeps 8 decimals, FX keeps 5/3 decimals
        assertEquals("0.00001234", com.example.data.model.formatAssetNumber(0.00001234, "BINANCE", "PEPEUSDT"))
        assertEquals("1.08420", com.example.data.model.formatAssetNumber(1.0842, "FX", "EURUSD"))
        assertEquals("152.340", com.example.data.model.formatAssetNumber(152.34, "FX", "USDJPY"))
        assertEquals("₹", com.example.data.model.resolveCurrencySymbol("NSE", "RELIANCE"))
        assertEquals("", com.example.data.model.resolveCurrencySymbol("FX", "EURUSD"))
        assertEquals("$", com.example.data.model.resolveCurrencySymbol("OANDA", "XAUUSD"))
    }

    @Test
    fun candleCountdownAndRealtimePatchHandleRolloversAndClosedMarkets() {
        val barOpenSec = 1_700_000_100L // exact 5m boundary + 15m offset test
        val min5 = com.example.data.model.ChartTimeframe.MIN5
        val state1 = com.example.data.model.computeCandleCountdown(
            lastBarTimestampSec = barOpenSec,
            timeframe = min5,
            nowMs = (barOpenSec + 42L) * 1000L,
            assetClass = com.example.data.model.AssetClass.STOCKS
        )
        assertEquals(258L, state1.remainingSec)
        assertEquals("04:18", state1.formattedTimer)
        assertFalse(state1.isMarketClosed)

        val h1 = com.example.data.model.ChartTimeframe.H1
        val nseOpenSec = 1_700_018_100L // :15 offset like NSE 09:15 IST
        val stateNse = com.example.data.model.computeCandleCountdown(
            lastBarTimestampSec = nseOpenSec,
            timeframe = h1,
            nowMs = (nseOpenSec + 3_700L) * 1000L, // 100s into the next hour while awaiting feed
            assetClass = com.example.data.model.AssetClass.STOCKS
        )
        assertEquals(3_500L, stateNse.remainingSec)
        assertEquals("58:20", stateNse.formattedTimer)
        assertFalse(stateNse.isMarketClosed)

        val h4 = com.example.data.model.ChartTimeframe.H4
        val state4h = com.example.data.model.computeCandleCountdown(
            lastBarTimestampSec = barOpenSec,
            timeframe = h4,
            nowMs = (barOpenSec + 6_950L) * 1000L,
            assetClass = com.example.data.model.AssetClass.CRYPTO
        )
        assertEquals("02:04:10", state4h.formattedTimer)

        // Weekend closed equity detection vs 24/7 crypto
        val weekendEquity = com.example.data.model.computeCandleCountdown(
            lastBarTimestampSec = barOpenSec,
            timeframe = min5,
            nowMs = (barOpenSec + 20_000L) * 1000L,
            assetClass = com.example.data.model.AssetClass.STOCKS
        )
        assertTrue(weekendEquity.isMarketClosed)
        assertEquals("CLOSED", weekendEquity.formattedTimer)

        val cryptoOpen = com.example.data.model.computeCandleCountdown(
            lastBarTimestampSec = barOpenSec,
            timeframe = com.example.data.model.ChartTimeframe.MIN1,
            nowMs = (barOpenSec + 125L) * 1000L,
            assetClass = com.example.data.model.AssetClass.CRYPTO
        )
        assertFalse(cryptoOpen.isMarketClosed)
        assertEquals("00:55", cryptoOpen.formattedTimer)

        // Real-time tick patching: same bar patch, multi-bucket catchup, and new exchange bar
        val baseBars = listOf(
            OhlcvBar(timestampSec = 1_700_000_100L, open = 100.0, high = 101.0, low = 99.5, close = 100.5, volume = 500L)
        )
        val sameTick = com.example.data.model.RealtimeTickUpdate(
            symbol = "BTCUSDT",
            exchange = "BINANCE",
            tvTicker = "BINANCE:BTCUSDT",
            price = 102.0,
            bar = null,
            timestampMs = 1_700_000_130L * 1000L
        )
        val (patchedSame, openedSame) = com.example.data.remote.RealtimeMarketStreamService.patchBarsWithRealtimeTick(
            bars = baseBars,
            tick = sameTick,
            timeframe = min5
        )
        assertFalse(openedSame)
        assertEquals(1, patchedSame.size)
        assertEquals(102.0, patchedSame.last().close, 1e-6)
        assertEquals(102.0, patchedSame.last().high, 1e-6)

        // Quote-only rollover during regular US market hours (14:15 EST = 19:15 UTC) catches up 4 buckets cleanly
        val usRegularOpenBars = listOf(
            OhlcvBar(timestampSec = 1_699_989_300L, open = 100.0, high = 102.0, low = 99.5, close = 102.0, volume = 500L)
        )
        val catchupTick = com.example.data.model.RealtimeTickUpdate(
            symbol = "NVDA",
            exchange = "NASDAQ",
            tvTicker = "NASDAQ:NVDA",
            price = 103.5,
            bar = null,
            timestampMs = (1_699_989_300L + 1_205L) * 1000L
        )
        val (patchedCatchup, openedCatchup) = com.example.data.remote.RealtimeMarketStreamService.patchBarsWithRealtimeTick(
            bars = usRegularOpenBars,
            tick = catchupTick,
            timeframe = min5
        )
        assertTrue(openedCatchup)
        assertEquals(2, patchedCatchup.size)
        assertEquals(1_699_989_300L + 1_200L, patchedCatchup.last().timestampSec)
        assertEquals(103.5, patchedCatchup.last().close, 1e-6)

        // After-hours quote-only tick (17:35 EST) does NOT fabricate fake regular-session candles
        val afterHoursTick = catchupTick.copy(timestampMs = (1_700_000_100L + 1_205L) * 1000L)
        val (_, openedAfterHours) = com.example.data.remote.RealtimeMarketStreamService.patchBarsWithRealtimeTick(
            bars = patchedSame,
            tick = afterHoursTick,
            timeframe = min5
        )
        assertFalse(openedAfterHours)
    }

    @Test
    fun fractionalPositionSizingWatchlistNormalizationAndFxFormattingWorkAccurately() {
        // 1. High-priced crypto fractional position sizing (must not clamp to 1 full BTC)
        val btcShares = com.example.data.model.computePositionShares(maxRiskCash = 150.0, riskPerShare = 3000.0)
        assertEquals(0.05, btcShares, 1e-6)
        assertEquals("0.05", com.example.data.model.formatPositionShares(btcShares))

        val eqShares = com.example.data.model.computePositionShares(maxRiskCash = 250.0, riskPerShare = 17.50)
        assertEquals(14.0, eqShares, 1e-6)
        assertEquals("14", com.example.data.model.formatPositionShares(eqShares))

        assertEquals(0.0, com.example.data.model.computePositionShares(0.0, 10.0), 1e-6)

        // 2. Watchlist .NS/.BO suffix normalization
        assertTrue(com.example.data.model.watchlistSymbolsMatch("RELIANCE.NS", "NSE", "RELIANCE", "NSE"))
        assertTrue(com.example.data.model.watchlistSymbolsMatch("TCS", "", "TCS.NS", "NSE"))
        assertFalse(com.example.data.model.watchlistSymbolsMatch("RELIANCE", "NSE", "TCS", "NSE"))
        assertFalse(com.example.data.model.watchlistSymbolsMatch("AAPL", "NASDAQ", "AAPL", "NSE"))

        // 3. FX 5-dec / JPY 3-dec propagation + clean ratio/RSI/percentage formatting
        var fxPrice = 152.100
        val jpyBars = (0 until 70).map { i ->
            val open = fxPrice
            val close = fxPrice + 0.04 * sin(i / 4.0) + 0.02
            fxPrice = close
            OhlcvBar(
                timestampSec = 1_710_000_000L + i * 3_600L,
                open = open,
                high = maxOf(open, close) + 0.12,
                low = minOf(open, close) - 0.10,
                close = close,
                volume = 50_000L
            )
        }
        val jpyQuote = sampleQuote("USDJPY", "FX", price = jpyBars.last().close, tvRecommendAll = 0.40, tvRsi = 73.5)
        val jpyTech = TechnicalIndicatorEngine.analyze(
            symbol = "USDJPY",
            bars = jpyBars,
            tvQuote = jpyQuote,
            currencySymbol = "",
            isIntraday = true,
            exchange = "FX"
        )
        val supertrendItem = jpyTech.breakdown.first { it.name.startsWith("Supertrend") }
        assertTrue(
            "Expected 3-decimal JPY Supertrend formatting, got ${supertrendItem.valueFormatted}",
            supertrendItem.valueFormatted.substringAfter('.').length == 3
        )

        val jpyRl = RlTradingAgent.evaluatePolicy("USDJPY", jpyBars, jpyTech)
        val jpyPred = PredictionEngine.predict("USDJPY", jpyBars, jpyTech, jpyRl, quote = jpyQuote, currencySymbol = "")
        val rrSuggestion = jpyPred.suggestions.firstOrNull { it.actionLabel.startsWith("1:") }
        if (rrSuggestion != null) {
            val rrDecimals = rrSuggestion.actionLabel.removePrefix("1:").removeSuffix(" R:R").substringAfter('.')
            assertEquals(2, rrDecimals.length)
        }

        val triggered = com.example.quant.RiskAlertEvaluator.evaluate(
            positions = emptyList(),
            rules = listOf(
                com.example.data.model.RiskAlertRule(
                    id = "r_jpy_tp",
                    symbol = "USDJPY",
                    alertType = com.example.data.model.AlertType.TAKE_PROFIT.name,
                    thresholdValue = 150.0,
                    active = true
                ),
                com.example.data.model.RiskAlertRule(
                    id = "r_jpy_rsi",
                    symbol = "USDJPY",
                    alertType = com.example.data.model.AlertType.RSI_OVERBOUGHT.name,
                    thresholdValue = 70.0,
                    active = true
                )
            ),
            quotes = mapOf("USDJPY" to jpyQuote),
            profile = com.example.data.model.RiskProfile()
        )
        val tpAlert = triggered.first { it.id == "rule_r_jpy_tp" }
        assertTrue(tpAlert.title.contains("150.000"))
        val rsiAlert = triggered.first { it.id == "rule_r_jpy_rsi" }
        assertTrue(rsiAlert.title.contains("(73.5)"))
    }

    @Test
    fun symbolNormalizationMatchesSuffixedAndCryptoAliasesInQuotesAndAlerts() {
        val quotes = mapOf(
            "RELIANCE" to sampleQuote("RELIANCE", "NSE", price = 3050.0, tvRecommendAll = 0.45, tvRsi = 72.0),
            "BTCUSDT" to sampleQuote("BTCUSDT", "BINANCE", price = 94500.0, tvRecommendAll = -0.35, tvRsi = 28.0),
            "AAPL" to sampleQuote("AAPL", "NASDAQ", price = 228.0, tvRecommendAll = 0.25, tvRsi = 55.0)
        )

        val relMatch = com.example.data.model.findMatchingQuote(quotes, "RELIANCE.NS", "")
        assertTrue(relMatch != null && relMatch.symbol == "RELIANCE" && relMatch.exchange == "NSE")

        val btcMatch = com.example.data.model.findMatchingQuote(quotes, "BTC-USD", "")
        assertTrue(btcMatch != null && btcMatch.symbol == "BTCUSDT")

        val wrongExMatch = com.example.data.model.findMatchingQuote(quotes, "AAPL", "NSE")
        assertTrue(wrongExMatch == null)

        val positions = listOf(
            com.example.data.model.Position(
                id = "p_rel_ns",
                symbol = "RELIANCE.NS",
                exchange = "NSE",
                shares = 5.0,
                avgEntryPrice = 2800.0,
                stopLossPrice = 2700.0,
                takeProfitPrice = 3000.0,
                maxRiskPercent = 3.0
            ),
            com.example.data.model.Position(
                id = "p_btc_usd",
                symbol = "BTC-USD",
                exchange = "",
                shares = 0.1,
                avgEntryPrice = 98000.0,
                stopLossPrice = 95000.0,
                takeProfitPrice = 105000.0,
                maxRiskPercent = 2.0
            )
        )
        val rules = listOf(
            com.example.data.model.RiskAlertRule(
                id = "r_rel_rsi",
                symbol = "RELIANCE.NS",
                alertType = com.example.data.model.AlertType.RSI_OVERBOUGHT.name,
                thresholdValue = 70.0,
                active = true
            ),
            com.example.data.model.RiskAlertRule(
                id = "r_btc_sl",
                symbol = "BTC-USD",
                alertType = com.example.data.model.AlertType.STOP_LOSS.name,
                thresholdValue = 95000.0,
                active = true
            )
        )

        val alerts = com.example.quant.RiskAlertEvaluator.evaluate(
            positions = positions,
            rules = rules,
            quotes = quotes,
            profile = com.example.data.model.RiskProfile()
        )
        assertTrue(alerts.any { it.id == "pos_tp_p_rel_ns" })
        assertTrue(alerts.any { it.id == "pos_sl_p_btc_usd" })
        assertTrue(alerts.any { it.id == "rule_r_rel_rsi" })
        assertTrue(alerts.any { it.id == "rule_r_btc_sl" })
    }

    @Test
    fun intradayScannerMaintainsDirectionalConsistencyBetweenSetupAndReason() {
        // Construct bars with an earlier bearish breakdown followed by strong bullish reversal momentum
        var price = 150.0
        val bars = (0 until 70).map { i ->
            val drift = if (i < 55) -0.45 else +2.10
            val open = price
            val close = (price + drift).coerceAtLeast(40.0)
            val high = maxOf(open, close) + 0.9
            val low = minOf(open, close) - 0.7
            price = close
            OhlcvBar(
                timestampSec = 1_710_000_000L + i * 300L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = if (i >= 55) 4_000_000L else 1_100_000L
            )
        }
        val quote = sampleQuote("NVDA", "NASDAQ", price = bars.last().close, tvRecommendAll = 0.65, tvRsi = 64.0)
        val setup = com.example.quant.IntradayScannerEngine.evaluateTicker(
            symbol = "NVDA",
            exchange = "NASDAQ",
            companyName = "NVIDIA",
            timeframe = com.example.data.model.ChartTimeframe.MIN5,
            bars = bars,
            quote = quote
        )!!
        assertTrue(setup.isBullishSetup)
        assertFalse(setup.signalLabel.contains("SELL"))
        assertFalse(setup.setupReason.contains("Bearish", ignoreCase = true))
        assertFalse(setup.setupReason.contains("Short", ignoreCase = true))
    }

    @Test
    fun closedStockMarketSuppressesCountdownTimerAndFakeBars() {
        // 1. NSE closed after 15:30 IST (2026-12-11T11:20:20-08:00 = 2026-12-12 00:50:20 IST)
        val nseClosedCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, java.util.Calendar.DECEMBER, 11, 16, 15, 0) // Friday 16:15 IST (45 min after close)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nseFridayOpenCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, java.util.Calendar.DECEMBER, 11, 9, 15, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nseDailyClosed = com.example.data.model.computeCandleCountdown(
            lastBarTimestampSec = nseFridayOpenCal.timeInMillis / 1000L,
            timeframe = com.example.data.model.ChartTimeframe.M3,
            nowMs = nseClosedCal.timeInMillis,
            assetClass = com.example.data.model.AssetClass.STOCKS,
            exchange = "NSE",
            symbol = "RELIANCE"
        )
        assertTrue(nseDailyClosed.isMarketClosed)
        assertEquals("CLOSED", nseDailyClosed.formattedTimer)

        val nse4hClosed = com.example.data.model.computeCandleCountdown(
            lastBarTimestampSec = (nseClosedCal.timeInMillis / 1000L) - 5_400L,
            timeframe = com.example.data.model.ChartTimeframe.H4,
            nowMs = nseClosedCal.timeInMillis,
            assetClass = com.example.data.model.AssetClass.STOCKS,
            exchange = "NSE",
            symbol = "RELIANCE"
        )
        assertTrue(nse4hClosed.isMarketClosed)
        assertEquals("CLOSED", nse4hClosed.formattedTimer)

        // 2. NSE open during regular hours (Friday 11:00 IST) shows active timer
        val nseOpenCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, java.util.Calendar.DECEMBER, 11, 11, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nse5mBarSec = (nseOpenCal.timeInMillis / 1000L) - 120L
        val nseOpenState = com.example.data.model.computeCandleCountdown(
            lastBarTimestampSec = nse5mBarSec,
            timeframe = com.example.data.model.ChartTimeframe.MIN5,
            nowMs = nseOpenCal.timeInMillis,
            assetClass = com.example.data.model.AssetClass.STOCKS,
            exchange = "NSE",
            symbol = "RELIANCE"
        )
        assertFalse(nseOpenState.isMarketClosed)
        assertEquals("03:00", nseOpenState.formattedTimer)

        // 3. US stock during regular hours (Friday 14:20 EST) vs holiday session override
        val usOpenCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("America/New_York")).apply {
            set(2026, java.util.Calendar.DECEMBER, 11, 14, 20, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val usOpenSec = usOpenCal.timeInMillis / 1000L
        val usActive = com.example.data.model.computeCandleCountdown(
            lastBarTimestampSec = usOpenSec - 60L,
            timeframe = com.example.data.model.ChartTimeframe.MIN5,
            nowMs = usOpenCal.timeInMillis,
            assetClass = com.example.data.model.AssetClass.STOCKS,
            exchange = "NASDAQ",
            symbol = "NVDA",
            sessionStartSec = usOpenSec - 17_400L,
            sessionEndSec = usOpenSec + 6_000L
        )
        assertFalse(usActive.isMarketClosed)
        assertEquals("04:00", usActive.formattedTimer)

        // Holiday override (sessionEndSec already elapsed yesterday)
        val usHoliday = com.example.data.model.computeCandleCountdown(
            lastBarTimestampSec = usOpenSec - 60L,
            timeframe = com.example.data.model.ChartTimeframe.MIN5,
            nowMs = usOpenCal.timeInMillis,
            assetClass = com.example.data.model.AssetClass.STOCKS,
            exchange = "NASDAQ",
            symbol = "NVDA",
            sessionStartSec = usOpenSec - 90_000L,
            sessionEndSec = usOpenSec - 60_000L
        )
        assertTrue(usHoliday.isMarketClosed)
        assertEquals("CLOSED", usHoliday.formattedTimer)

        // 4. Quote-only poll after NSE close does NOT fabricate new fake candles
        val nseBars = listOf(
            OhlcvBar(
                timestampSec = (nseClosedCal.timeInMillis / 1000L) - 3_000L, // 15:25 IST
                open = 2975.0,
                high = 2982.0,
                low = 2974.0,
                close = 2980.0,
                volume = 50_000L
            )
        )
        val staleClosedTick = com.example.data.model.RealtimeTickUpdate(
            symbol = "RELIANCE",
            exchange = "NSE",
            tvTicker = "NSE:RELIANCE",
            price = 2980.0,
            bar = null,
            timestampMs = nseClosedCal.timeInMillis
        )
        val (patchedClosed, openedClosed) = com.example.data.remote.RealtimeMarketStreamService.patchBarsWithRealtimeTick(
            bars = nseBars,
            tick = staleClosedTick,
            timeframe = com.example.data.model.ChartTimeframe.MIN5
        )
        assertFalse(openedClosed)
        assertEquals(1, patchedClosed.size)
    }

    @Test
    fun riskAlertEvaluator_drawdownRuleEvaluatesWithoutOpenPosition() {
        val rule = RiskAlertRule(
            id = "r_dd_watch",
            symbol = "NVDA",
            alertType = AlertType.DRAWDOWN_LIMIT.name,
            thresholdValue = 5.0,
            active = true
        )
        val profile = RiskProfile(maxPortfolioDrawdownPct = 15.0)

        // Watchlist drop >= 5% triggers WARNING alert even without an active PortfolioPosition
        val dropQuote = TradingViewQuote(
            symbol = "NVDA",
            exchange = "NASDAQ",
            companyName = "NVIDIA Corp",
            sector = "Semiconductors",
            price = 120.0,
            changePct = -6.4,
            volume = 50_000_000L,
            avgVolume10d = 40_000_000L,
            marketCap = 2_900_000_000_000.0,
            tvRecommendAll = -0.35,
            tvRecommendMa = -0.4,
            tvRecommendOsc = -0.3,
            tvRsi = 38.0,
            tvMacd = -1.2,
            tvMacdSignal = -0.5,
            tvEma20 = 126.0,
            tvSma50 = 128.0,
            tvSma200 = 115.0,
            tvAdx = 24.0,
            tvAtr = 3.2,
            high52w = 152.0,
            low52w = 75.0,
            sentimentScore = 40,
            sentimentLabel = "Bearish"
        )
        val triggered = RiskAlertEvaluator.evaluate(
            positions = emptyList(),
            rules = listOf(rule),
            quotes = mapOf("NVDA_NASDAQ" to dropQuote),
            profile = profile
        )
        assertEquals(1, triggered.size)
        assertEquals(AlertSeverity.WARNING, triggered.first().severity)
        assertTrue(triggered.first().title.contains("Drop >= 5.0%"))

        // Smaller intraday decline (< threshold) does not trigger
        val mildQuote = dropQuote.copy(changePct = -2.1)
        val silent = RiskAlertEvaluator.evaluate(
            positions = emptyList(),
            rules = listOf(rule),
            quotes = mapOf("NVDA_NASDAQ" to mildQuote),
            profile = profile
        )
        assertTrue(silent.isEmpty())
    }

    @Test
    fun patternEngine_staggeredStartTrendlinesDetectConvergingWedgeAtCommonStart() {
        val bars = (0 until 30).map { i ->
            val mid = 100.0 + i * 0.25
            OhlcvBar(
                timestampSec = 1_700_000_000L + i * 86_400L,
                open = mid - 0.3,
                high = mid + (2.5 - i * 0.04).coerceAtLeast(0.5),
                low = mid - (2.5 - i * 0.04).coerceAtLeast(0.5),
                close = mid,
                volume = 1_000_000L
            )
        }
        val atrSeries = List(30) { 1.5 }
        val resLine = AutoTrendline(
            isSupport = false,
            start = TrendlinePoint(barIndex = 2, price = 112.0),
            end = TrendlinePoint(barIndex = 28, price = 109.4),
            projectedCurrentPrice = 109.3,
            slopePerBar = -0.10,
            touches = 3,
            status = "Resistance Cap",
            breakoutTriggered = false
        )
        val supLine = AutoTrendline(
            isSupport = true,
            start = TrendlinePoint(barIndex = 14, price = 101.0),
            end = TrendlinePoint(barIndex = 28, price = 104.5),
            projectedCurrentPrice = 104.75,
            slopePerBar = 0.25,
            touches = 3,
            status = "Rising Support",
            breakoutTriggered = false
        )

        val patterns = ChartPatternAndTrendEngine.detectPatternsWithHistoricalOdds(
            bars = bars,
            atrSeries = atrSeries,
            atr = 1.5,
            trendlines = listOf(resLine, supLine),
            currencySymbol = "$",
            exchange = "NASDAQ",
            symbol = "NVDA"
        )
        assertTrue(patterns.any { it.name == "Symmetrical Coil" })
    }

    @Test
    fun marketDateFormatting_isAccurateAcrossAll15TimeframesAndDeviceTimeZones() {
        val originalDefaultTz = java.util.TimeZone.getDefault()
        val deviceTimeZones = listOf("Asia/Kolkata", "America/Los_Angeles", "Europe/London", "UTC")

        fun utcSec(year: Int, month: Int, day: Int, hour: Int, min: Int): Long {
            return java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                set(year, month, day, hour, min, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis / 1000L
        }

        // Key reference timestamps:
        // US Dec 11, 2026 15:55 EST = 20:55 UTC (02:25 Dec 12 IST -> must NOT roll to Dec 12!)
        val aaplIntradayCloseSec = utcSec(2026, java.util.Calendar.DECEMBER, 11, 20, 55)
        // US Dec 11, 2026 09:30 EST = 14:30 UTC (Yahoo 1d bar)
        val aaplYahooDailySec = utcSec(2026, java.util.Calendar.DECEMBER, 11, 14, 30)
        // US Dec 1, 2026 00:00 EST = 05:00 UTC (Yahoo 1mo bar)
        val aaplYahooMonthlySec = utcSec(2026, java.util.Calendar.DECEMBER, 1, 5, 0)
        // TradingView WS / Binance daily & monthly midnight-UTC anchors
        val tvWsDailyDec11Sec = utcSec(2026, java.util.Calendar.DECEMBER, 11, 0, 0)
        val tvWsMonthlyDec1Sec = utcSec(2026, java.util.Calendar.DECEMBER, 1, 0, 0)
        // NSE Dec 11, 2026 15:25 IST = 09:55 UTC
        val nseIntradayCloseSec = utcSec(2026, java.util.Calendar.DECEMBER, 11, 9, 55)
        // NSE Dec 11, 2026 09:15 IST = 03:45 UTC (Yahoo 1d bar)
        val nseYahooDailySec = utcSec(2026, java.util.Calendar.DECEMBER, 11, 3, 45)
        // NSE Dec 1, 2026 00:00 IST = Nov 30, 2026 18:30 UTC (Yahoo 1mo bar)
        val nseYahooMonthlySec = utcSec(2026, java.util.Calendar.NOVEMBER, 30, 18, 30)
        // ASX Dec 11, 2026 10:00 AEDT (UTC+11) = Dec 10, 2026 23:00 UTC
        val asxDailySec = utcSec(2026, java.util.Calendar.DECEMBER, 10, 23, 0)
        // Crypto Dec 11, 2026 23:55 UTC
        val cryptoIntradaySec = utcSec(2026, java.util.Calendar.DECEMBER, 11, 23, 55)

        try {
            for (deviceTz in deviceTimeZones) {
                java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(deviceTz))

                // Verify ALL 15 ChartTimeframes produce consistent header, axis, crosshair & signal dates
                com.example.data.model.ChartTimeframe.entries.forEach { tf ->
                    val tsUs = when {
                        tf.isIntraday -> aaplIntradayCloseSec
                        tf == com.example.data.model.ChartTimeframe.MAX -> aaplYahooMonthlySec
                        else -> aaplYahooDailySec
                    }
                    val spanSec = when (tf) {
                        com.example.data.model.ChartTimeframe.MIN1, com.example.data.model.ChartTimeframe.D1 -> 23_400L
                        com.example.data.model.ChartTimeframe.MIN5, com.example.data.model.ChartTimeframe.MIN15, com.example.data.model.ChartTimeframe.W1 -> 5L * 86_400L
                        com.example.data.model.ChartTimeframe.MIN30, com.example.data.model.ChartTimeframe.H1, com.example.data.model.ChartTimeframe.M1 -> 30L * 86_400L
                        com.example.data.model.ChartTimeframe.H4, com.example.data.model.ChartTimeframe.M3 -> 90L * 86_400L
                        com.example.data.model.ChartTimeframe.M6 -> 180L * 86_400L
                        com.example.data.model.ChartTimeframe.YTD, com.example.data.model.ChartTimeframe.Y1 -> 365L * 86_400L
                        com.example.data.model.ChartTimeframe.Y5 -> 1_825L * 86_400L
                        com.example.data.model.ChartTimeframe.MAX -> 7_300L * 86_400L
                    }
                    val medianSpacing = when {
                        tf == com.example.data.model.ChartTimeframe.MAX -> 30L * 86_400L
                        tf == com.example.data.model.ChartTimeframe.Y5 -> 7L * 86_400L
                        tf.isIntraday -> 300L
                        else -> 86_400L
                    }

                    val header = com.example.data.model.formatChartHeaderDate(
                        timestampSec = tsUs,
                        timeframe = tf,
                        medianSpacingSec = medianSpacing,
                        exchange = "NASDAQ",
                        symbol = "AAPL",
                        exchangeTimezoneName = "America/New_York"
                    )
                    val expectedHeader = when {
                        tf.isIntraday -> "Dec 11, 15:55 EST"
                        tf == com.example.data.model.ChartTimeframe.MAX -> "Dec 2026"
                        else -> "Dec 11, 2026"
                    }
                    assertEquals("TF=${tf.label} deviceTz=$deviceTz header", expectedHeader, header)

                    val axis = com.example.data.model.formatChartAxisDate(
                        timestampSec = tsUs,
                        timeframe = tf,
                        spanSec = spanSec,
                        medianSpacingSec = medianSpacing,
                        crossesMultipleYears = tf == com.example.data.model.ChartTimeframe.MAX || tf == com.example.data.model.ChartTimeframe.Y5,
                        exchange = "NASDAQ",
                        symbol = "AAPL"
                    )
                    assertTrue("TF=${tf.label} deviceTz=$deviceTz axis blank", axis.isNotBlank())
                    if (tf == com.example.data.model.ChartTimeframe.MIN1 || tf == com.example.data.model.ChartTimeframe.D1) {
                        assertEquals("15:55", axis)
                    } else if (tf.isIntraday && spanSec <= 21L * 86_400L) {
                        assertEquals("12/11 15:55", axis)
                    } else if (tf == com.example.data.model.ChartTimeframe.MAX) {
                        assertEquals("2026", axis)
                    } else if (tf == com.example.data.model.ChartTimeframe.Y5 || tf == com.example.data.model.ChartTimeframe.Y1) {
                        assertEquals("Dec '26", axis)
                    }

                    val crosshair = com.example.data.model.formatChartCrosshairAxisDate(
                        timestampSec = tsUs,
                        timeframe = tf,
                        spanSec = spanSec,
                        medianSpacingSec = medianSpacing,
                        exchange = "NASDAQ",
                        symbol = "AAPL"
                    )
                    val expectedCrosshair = when {
                        tf.isIntraday && spanSec <= 90_000L -> "15:55"
                        tf.isIntraday -> "12/11 15:55"
                        tf == com.example.data.model.ChartTimeframe.MAX -> "Dec '26"
                        else -> "Dec 11, '26"
                    }
                    assertEquals("TF=${tf.label} deviceTz=$deviceTz crosshair", expectedCrosshair, crosshair)
                }

                // TradingView WS 00:00 UTC daily & monthly bars must stay Dec 11 / Dec 2026 even in PST
                assertEquals(
                    "Dec 11, 2026",
                    com.example.data.model.formatChartHeaderDate(
                        timestampSec = tvWsDailyDec11Sec,
                        timeframe = com.example.data.model.ChartTimeframe.M3,
                        exchange = "NASDAQ",
                        symbol = "AAPL"
                    )
                )
                assertEquals(
                    "Dec 2026",
                    com.example.data.model.formatChartHeaderDate(
                        timestampSec = tvWsMonthlyDec1Sec,
                        timeframe = com.example.data.model.ChartTimeframe.MAX,
                        medianSpacingSec = 30L * 86_400L,
                        exchange = "CME_MINI",
                        symbol = "ES1!"
                    )
                )

                // Indian NSE Yahoo daily, intraday & 1mo bars stay IST Dec 11 / Dec 2026 even in PST or UTC
                assertEquals(
                    "Dec 11, 15:25 IST",
                    com.example.data.model.formatSignalTimestamp(
                        timestampSec = nseIntradayCloseSec,
                        isIntraday = true,
                        exchange = "NSE",
                        symbol = "RELIANCE"
                    )
                )
                assertEquals(
                    "Dec 11, 2026",
                    com.example.data.model.formatChartHeaderDate(
                        timestampSec = nseYahooDailySec,
                        timeframe = com.example.data.model.ChartTimeframe.M3,
                        exchange = "NSE",
                        symbol = "RELIANCE"
                    )
                )
                assertEquals(
                    "Dec 2026",
                    com.example.data.model.formatChartHeaderDate(
                        timestampSec = nseYahooMonthlySec,
                        timeframe = com.example.data.model.ChartTimeframe.MAX,
                        medianSpacingSec = 30L * 86_400L,
                        exchange = "NSE",
                        symbol = "RELIANCE.NS"
                    )
                )

                // ASX 23:00 UTC Dec 10 = Dec 11 AEDT
                assertEquals(
                    "Dec 11, 2026",
                    com.example.data.model.formatChartHeaderDate(
                        timestampSec = asxDailySec,
                        timeframe = com.example.data.model.ChartTimeframe.Y1,
                        exchange = "ASX",
                        symbol = "BHP.AX"
                    )
                )

                // Crypto & FX UTC consistency
                assertEquals(
                    "Dec 11, 23:55 UTC",
                    com.example.data.model.formatChartHeaderDate(
                        timestampSec = cryptoIntradaySec,
                        timeframe = com.example.data.model.ChartTimeframe.MIN5,
                        exchange = "BINANCE",
                        symbol = "BTCUSDT"
                    )
                )
                assertEquals(
                    "Dec 11, 23:55 UTC",
                    com.example.data.model.formatSignalTimestamp(
                        timestampSec = cryptoIntradaySec,
                        isIntraday = true,
                        exchange = "FX",
                        symbol = "EURUSD"
                    )
                )

                // Explicit exchangeTimezoneName overrides unknown exchange suffix
                assertEquals(
                    "Dec 11, 15:25 JST",
                    com.example.data.model.formatSignalTimestamp(
                        timestampSec = utcSec(2026, java.util.Calendar.DECEMBER, 11, 6, 25),
                        isIntraday = true,
                        exchange = "",
                        symbol = "7203",
                        exchangeTimezoneName = "Asia/Tokyo"
                    )
                )
            }
        } finally {
            java.util.TimeZone.setDefault(originalDefaultTz)
        }

        // Primary US/India/Crypto/FX exchanges must strictly outrank cross-listings like BCS
        assertTrue(
            com.example.data.remote.TradingViewApiService.exchangePriorityTier("NASDAQ") >
                com.example.data.remote.TradingViewApiService.exchangePriorityTier("BCS")
        )
        assertTrue(
            com.example.data.remote.TradingViewApiService.exchangePriorityTier("NSE") >
                com.example.data.remote.TradingViewApiService.exchangePriorityTier("LSE")
        )
        assertTrue(
            com.example.data.remote.TradingViewApiService.exchangePriorityTier("LSE") >
                com.example.data.remote.TradingViewApiService.exchangePriorityTier("BCS")
        )
    }

    @Test
    fun crossDay24hAxisAndRlEquityTimestamps_alignPrecisely() {
        fun utcSec(year: Int, month: Int, day: Int, hour: Int, min: Int): Long {
            return java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                set(year, month, day, hour, min, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis / 1000L
        }

        // 24h Crypto 1D spanning Dec 10 23:00 -> Dec 11 22:55 (crossesMultipleDays = true, span <= 90_000s)
        val btcStart = utcSec(2026, java.util.Calendar.DECEMBER, 10, 23, 0)
        val btcEnd = utcSec(2026, java.util.Calendar.DECEMBER, 11, 22, 55)
        val btcAxis = com.example.data.model.formatChartAxisDate(
            timestampSec = btcEnd,
            timeframe = com.example.data.model.ChartTimeframe.D1,
            spanSec = btcEnd - btcStart,
            medianSpacingSec = 300L,
            crossesMultipleDays = true,
            exchange = "BINANCE",
            symbol = "BTCUSDT"
        )
        assertEquals("12/11 22:55", btcAxis)
        val btcCrosshair = com.example.data.model.formatChartCrosshairAxisDate(
            timestampSec = btcStart,
            timeframe = com.example.data.model.ChartTimeframe.D1,
            spanSec = btcEnd - btcStart,
            medianSpacingSec = 300L,
            crossesMultipleDays = true,
            exchange = "BINANCE",
            symbol = "BTCUSDT"
        )
        assertEquals("12/10 23:00", btcCrosshair)

        // Single-day Stock 1D keeps clean HH:mm ticks (crossesMultipleDays = false)
        val usOpen = utcSec(2026, java.util.Calendar.DECEMBER, 11, 14, 30) // 09:30 EST
        val usClose = utcSec(2026, java.util.Calendar.DECEMBER, 11, 20, 55) // 15:55 EST
        assertEquals(
            "15:55",
            com.example.data.model.formatChartAxisDate(
                timestampSec = usClose,
                timeframe = com.example.data.model.ChartTimeframe.D1,
                spanSec = usClose - usOpen,
                medianSpacingSec = 300L,
                crossesMultipleDays = false,
                exchange = "NASDAQ",
                symbol = "AAPL"
            )
        )

        // RL policy backtestTimestampsSec aligns 1:1 with strategy & benchmark equity curves
        val bars = generateDeterministicUptrendBars(80)
        val tech = TechnicalIndicatorEngine.analyze("NVDA", bars)
        val rl = RlTradingAgent.evaluatePolicy("NVDA", bars, tech)
        assertEquals(rl.strategyEquityCurve.size, rl.benchmarkEquityCurve.size)
        assertEquals(rl.strategyEquityCurve.size, rl.backtestTimestampsSec.size)
        assertEquals(bars.last().timestampSec, rl.backtestTimestampsSec.last())
        for (i in 1 until rl.backtestTimestampsSec.size) {
            assertTrue(rl.backtestTimestampsSec[i] > rl.backtestTimestampsSec[i - 1])
        }
    }

    @Test
    fun tradingViewTimeframes_enforceExactBarCountsSessionWindowsAndPacketFraming() {
        val svc = com.example.data.remote.RealtimeMarketStreamService

        // 1. Requested bar counts cover complete TradingView sessions for all 15 timeframes
        assertTrue(svc.requestedBarCount(com.example.data.model.ChartTimeframe.MIN1) >= 390)
        assertTrue(svc.requestedBarCount(com.example.data.model.ChartTimeframe.MIN5) >= 390)
        assertTrue(svc.requestedBarCount(com.example.data.model.ChartTimeframe.MIN15) >= 480)
        assertTrue(svc.requestedBarCount(com.example.data.model.ChartTimeframe.H1) >= 720)
        assertTrue(svc.requestedBarCount(com.example.data.model.ChartTimeframe.H4) >= 540)
        assertTrue(svc.requestedBarCount(com.example.data.model.ChartTimeframe.D1) >= 288)
        assertTrue(svc.requestedBarCount(com.example.data.model.ChartTimeframe.MAX) >= 480)

        // 2. Equities session slicing: build 10 US trading sessions (each 09:30..16:00 ET, 15m bars = 26 bars/day -> 260 bars total)
        val usCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("America/New_York")).apply {
            set(2026, java.util.Calendar.DECEMBER, 1, 9, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val eq15mBars = mutableListOf<OhlcvBar>()
        var sessionsAdded = 0
        while (sessionsAdded < 10) {
            val dow = usCal.get(java.util.Calendar.DAY_OF_WEEK)
            if (dow != java.util.Calendar.SATURDAY && dow != java.util.Calendar.SUNDAY) {
                val dayStartSec = usCal.timeInMillis / 1000L
                for (b in 0 until 26) {
                    eq15mBars.add(
                        OhlcvBar(
                            timestampSec = dayStartSec + b * 900L,
                            open = 220.0 + b * 0.1,
                            high = 221.0 + b * 0.1,
                            low = 219.5 + b * 0.1,
                            close = 220.2 + b * 0.1,
                            volume = 100_000L
                        )
                    )
                }
                sessionsAdded++
            }
            usCal.add(java.util.Calendar.DAY_OF_MONTH, 1)
        }
        // MIN15 on equities slices to exact 5 sessions = 130 bars (not 10 sessions / 260 bars)
        val filteredMin15Eq = svc.filterBarsForTimeframe(
            eq15mBars,
            com.example.data.model.ChartTimeframe.MIN15,
            com.example.data.model.AssetClass.STOCKS
        )
        assertEquals(130, filteredMin15Eq.size)

        // MIN1 / D1 slices strictly to 1 latest trading session (26 bars from last session)
        val filteredD1Eq = svc.filterBarsForTimeframe(
            eq15mBars,
            com.example.data.model.ChartTimeframe.D1,
            com.example.data.model.AssetClass.STOCKS
        )
        assertEquals(26, filteredD1Eq.size)

        // H4 over 200 days (2 bars/day = 400 bars) slices strictly to 3 months (~92 days)
        val h4Bars = (0 until 400).map { i ->
            val dayOffset = i / 2L
            val intradayOffset = (i % 2L) * 14_400L
            OhlcvBar(
                timestampSec = 1_750_000_000L + dayOffset * 86_400L + intradayOffset,
                open = 100.0,
                high = 101.0,
                low = 99.0,
                close = 100.5,
                volume = 50_000L
            )
        }
        val filteredH4 = svc.filterBarsForTimeframe(
            h4Bars,
            com.example.data.model.ChartTimeframe.H4,
            com.example.data.model.AssetClass.STOCKS
        )
        val h4SpanDays = (filteredH4.last().timestampSec - filteredH4.first().timestampSec) / 86_400L
        assertTrue("Expected H4 span <= 92 days, got $h4SpanDays", h4SpanDays in 85..92)

        // 24h Crypto H1 (1,200 hourly bars = 50 days) slices cleanly to 31 days (745 bars)
        val crypto1h = (0 until 1_200).map { i ->
            OhlcvBar(
                timestampSec = 1_750_000_000L + i * 3_600L,
                open = 90_000.0,
                high = 90_200.0,
                low = 89_800.0,
                close = 90_100.0,
                volume = 250L
            )
        }
        val filteredCryptoH1 = svc.filterBarsForTimeframe(
            crypto1h,
            com.example.data.model.ChartTimeframe.H1,
            com.example.data.model.AssetClass.CRYPTO
        )
        assertEquals(745, filteredCryptoH1.size)

        // 3. Canonical TV tickers & packet framing
        assertEquals("SP:SPX", com.example.data.model.toCanonicalTvTicker("^GSPC"))
        assertEquals("NSE:NIFTY", com.example.data.model.toCanonicalTvTicker("^NSEI"))
        assertEquals("TVC:VIX", com.example.data.model.toCanonicalTvTicker("^VIX"))

        val p1 = "{\"m\":\"symbol_resolved\",\"p\":[\"cs_1\",\"sds_sym_1\",{\"timezone\":\"America/New_York\"}]}"
        val p2 = "~h~42"
        val framed = svc.frameRawTvPacket(p1) + svc.frameRawTvPacket(p2)
        val parsed = svc.parseTvPackets(framed)
        assertEquals(listOf(p1, p2), parsed)
    }
}
