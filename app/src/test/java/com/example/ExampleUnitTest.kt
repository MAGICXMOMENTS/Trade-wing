package com.example

import com.example.data.firebase.isPlaceholderFirebaseValue
import com.example.data.model.AssetClass
import com.example.data.model.ChartTimeframe
import com.example.data.model.OhlcvBar
import com.example.data.model.RealtimeTickUpdate
import com.example.data.model.detectAssetClass
import com.example.data.model.formatAssetNumber
import com.example.data.model.resolveCurrencySymbol
import com.example.data.model.toCanonicalTvTicker
import com.example.data.remote.RealtimeMarketStreamService
import com.example.data.remote.YahooFinanceApiService
import org.junit.Assert.*
import org.junit.Test

/**
 * Local JVM unit tests for TradePulse configuration guards and utilities.
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun placeholderFirebaseValues_areRejected() {
    assertTrue(isPlaceholderFirebaseValue(null))
    assertTrue(isPlaceholderFirebaseValue(""))
    assertTrue(isPlaceholderFirebaseValue("   "))
    assertTrue(isPlaceholderFirebaseValue("remixed-project-id"))
    assertTrue(isPlaceholderFirebaseValue("YOUR_API_KEY_HERE"))
    assertTrue(isPlaceholderFirebaseValue("placeholder-client-id"))
    assertTrue(isPlaceholderFirebaseValue("default"))
  }

  @Test
  fun validFirebaseValues_areAccepted() {
    assertFalse(isPlaceholderFirebaseValue("1:439496533950:android:a6483eac4cbf57bf08bbef"))
    assertFalse(isPlaceholderFirebaseValue("ai-studio-android-tradepul-3243eaa1-2106-450c-ac8a-d21995dab803"))
    assertFalse(isPlaceholderFirebaseValue("439496533950-9nbk4daot16qgqlbgo7l7ipri5oqcsr1.apps.googleusercontent.com"))
  }

  @Test
  fun chartTimeframes_includeAllUseCasesAndIntervals() {
    assertEquals(15, ChartTimeframe.entries.size)

    val tf1m = ChartTimeframe.fromLabel("1m")
    assertEquals(ChartTimeframe.MIN1, tf1m)
    assertEquals("1m", tf1m.yahooInterval)
    assertTrue(tf1m.isIntraday)

    val tf15m = ChartTimeframe.fromLabel("15m")
    assertEquals(ChartTimeframe.MIN15, tf15m)
    assertEquals("15m", tf15m.yahooInterval)
    assertTrue(tf15m.isIntraday)

    val tf1h = ChartTimeframe.fromLabel("1h")
    assertEquals(ChartTimeframe.H1, tf1h)
    assertEquals("60m", tf1h.yahooInterval)
    assertTrue(tf1h.isIntraday)

    val tf4h = ChartTimeframe.fromLabel("4h")
    assertEquals(ChartTimeframe.H4, tf4h)
    assertEquals(4, tf4h.aggregateGroupSize)
    assertTrue(tf4h.useCase.isNotBlank())

    assertEquals(ChartTimeframe.YTD, ChartTimeframe.fromLabel("YTD"))
    assertEquals(ChartTimeframe.MAX, ChartTimeframe.fromLabel("MAX"))
    assertFalse(ChartTimeframe.M3.isIntraday)
  }

  @Test
  fun aggregateBars_builds4hCandlesWithoutCrossingSessionGaps() {
    val base = 1_700_000_000L
    val hourBars = listOf(
      com.example.data.model.OhlcvBar(base, 100.0, 102.0, 99.0, 101.0, 100L),
      com.example.data.model.OhlcvBar(base + 3600L, 101.0, 105.0, 100.0, 104.0, 200L),
      com.example.data.model.OhlcvBar(base + 7200L, 104.0, 106.0, 103.0, 105.0, 150L),
      com.example.data.model.OhlcvBar(base + 10_800L, 105.0, 107.0, 102.0, 106.0, 250L),
      // Overnight 14h session gap -> starts new aggregated bar
      com.example.data.model.OhlcvBar(base + 61_200L, 110.0, 112.0, 109.0, 111.0, 300L)
    )
    val aggregated = YahooFinanceApiService.aggregateBars(hourBars, 4)
    assertEquals(2, aggregated.size)
    assertEquals(100.0, aggregated[0].open, 0.001)
    assertEquals(107.0, aggregated[0].high, 0.001)
    assertEquals(99.0, aggregated[0].low, 0.001)
    assertEquals(106.0, aggregated[0].close, 0.001)
    assertEquals(700L, aggregated[0].volume)
    assertEquals(110.0, aggregated[1].open, 0.001)
    assertEquals(300L, aggregated[1].volume)
  }

  @Test
  fun proIndicators_computeValidSeriesAndVolumeProfile() {
    val bars = (0 until 70).map { i ->
      val p = 100.0 + i * 0.6 + if (i % 5 == 0) 2.2 else -0.4
      com.example.data.model.OhlcvBar(
        timestampSec = 1_700_000_000L + i * 86_400L,
        open = p - 0.8,
        high = p + 1.5,
        low = p - 1.4,
        close = p + 0.5,
        volume = 1_000_000L + i * 10_000L
      )
    }
    val result = com.example.quant.TechnicalIndicatorEngine.analyze("TEST", bars)
    assertEquals(bars.size, result.ichimokuTenkanSeries.size)
    assertEquals(bars.size, result.ichimokuKijunSeries.size)
    assertEquals(bars.size, result.ichimokuSenkouASeries.size)
    assertEquals(bars.size, result.ichimokuSenkouBSeries.size)
    assertNotNull(result.ichimokuTenkanSeries.last())
    assertNotNull(result.ichimokuKijunSeries.last())
    assertNotNull(result.squeezeMomentumSeries.last())

    val vp = com.example.quant.TechnicalIndicatorEngine.computeVolumeProfile(bars, 20)
    assertNotNull(vp)
    val nonNullVp = vp!!
    assertEquals(20, nonNullVp.bins.size)
    assertTrue(nonNullVp.pocPrice in nonNullVp.valPrice..nonNullVp.vahPrice || nonNullVp.vahPrice >= nonNullVp.valPrice)
    assertTrue(nonNullVp.maxBucketVolume > 0.0)
  }

  @Test
  fun yahooSymbol_resolvesIndianStocksWithoutExchange() {
    assertEquals("RELIANCE.NS", YahooFinanceApiService.toYahooSymbol("RELIANCE", ""))
    assertEquals("TCS.NS", YahooFinanceApiService.toYahooSymbol("TCS", ""))
    assertEquals("HDFCBANK.NS", YahooFinanceApiService.toYahooSymbol("HDFCBANK", ""))
    assertEquals("NVDA", YahooFinanceApiService.toYahooSymbol("NVDA", ""))
    assertEquals("RELIANCE.BO", YahooFinanceApiService.toYahooSymbol("RELIANCE", "BSE"))
  }

  @Test
  fun intradayVwap_resetsAcrossTradingSessions() {
    val bars = listOf(
      com.example.data.model.OhlcvBar(1_700_000_000L, 100.0, 100.0, 100.0, 100.0, 1000L),
      com.example.data.model.OhlcvBar(1_700_000_900L, 110.0, 110.0, 110.0, 110.0, 1000L),
      // 16 hours later -> new session should reset VWAP to 200.0
      com.example.data.model.OhlcvBar(1_700_058_500L, 200.0, 200.0, 200.0, 200.0, 1000L)
    )
    val intradayVwap = com.example.quant.TechnicalIndicatorEngine.vwapSeries(bars, isIntraday = true)
    assertEquals(100.0, intradayVwap[0]!!, 0.001)
    assertEquals(105.0, intradayVwap[1]!!, 0.001)
    assertEquals(200.0, intradayVwap[2]!!, 0.001)
  }

  @Test
  fun multiAiEnsemble_comparesPredictorsAndProducesUnifiedConsensus() {
    val bars = (0 until 70).map { i ->
      val p = 100.0 + i * 0.5
      com.example.data.model.OhlcvBar(
        timestampSec = 1_700_000_000L + i * 86_400L,
        open = p - 0.6,
        high = p + 1.2,
        low = p - 1.1,
        close = p + 0.4,
        volume = 1_200_000L
      )
    }
    val quote = com.example.data.model.TradingViewQuote(
      symbol = "NVDA",
      exchange = "NASDAQ",
      companyName = "NVIDIA Corp",
      sector = "Technology",
      price = 135.0,
      changePct = 1.4,
      volume = 2_000_000L,
      avgVolume10d = 1_800_000L,
      marketCap = 3_000_000_000_000.0,
      tvRecommendAll = 0.55,
      tvRecommendMa = 0.7,
      tvRecommendOsc = 0.3,
      tvRsi = 61.0,
      tvMacd = 1.5,
      tvMacdSignal = 1.1,
      tvEma20 = 130.0,
      tvSma50 = 122.0,
      tvSma200 = 110.0,
      tvAdx = 28.0,
      tvAtr = 2.6,
      high52w = 142.0,
      low52w = 90.0,
      sentimentScore = 62,
      sentimentLabel = "Bullish"
    )
    val tech = com.example.quant.TechnicalIndicatorEngine.analyze("NVDA", bars, quote)
    val rl = com.example.quant.RlTradingAgent.evaluatePolicy("NVDA", bars, tech)
    val quantPred = com.example.quant.PredictionEngine.predict("NVDA", bars, tech, rl, quote)

    val cloudOutputs = listOf(
      com.example.quant.AiPredictorOutput(
        agentId = "tech_strategist",
        agentName = "AI Technical Strategist",
        specialty = "Chart Structure",
        weight = 0.26,
        shortTermBias = "Bullish",
        mediumTermBias = "Uptrend",
        directionVote = com.example.data.model.PredictionDirectionVote.BULLISH,
        upProbabilityPct = 72,
        confidencePercent = 82,
        sentimentScore = 65,
        targetLow = 128.0,
        targetBase = 148.0,
        targetHigh = 160.0,
        keySignal = "Supertrend & FVG Bullish",
        thesis = "Clean higher lows above VWAP.",
        catalysts = listOf("Volume expansion", "Squeeze firing up"),
        riskFactors = listOf("Lose 128 support"),
        entryExitGuidance = "Accumulate 133-135.",
        riskManagementAdvice = "Keep stop at 128."
      ),
      com.example.quant.AiPredictorOutput(
        agentId = "quant_rl_analyst",
        agentName = "AI Quant, Reservoir & RL",
        specialty = "4-Model Stack & RL",
        weight = 0.22,
        shortTermBias = "Constructive",
        mediumTermBias = "Positive Edge",
        directionVote = com.example.data.model.PredictionDirectionVote.BULLISH,
        upProbabilityPct = 66,
        confidencePercent = 76,
        sentimentScore = 50,
        targetLow = 126.0,
        targetBase = 144.0,
        targetHigh = 155.0,
        keySignal = "Positive Sharpe & Reservoir Up",
        thesis = "Walk-forward expectancy & ESN readout remain positive.",
        catalysts = listOf("Strong Sharpe > 1.0"),
        riskFactors = listOf("ATR volatility spike"),
        entryExitGuidance = "Scale with ATR stops.",
        riskManagementAdvice = "Risk 1.5% max."
      ),
      com.example.quant.AiPredictorOutput(
        agentId = "econometric_causal_analyst",
        agentName = "AI Econometric & Causal",
        specialty = "Kalman, Hurst, GARCH & CVaR",
        weight = 0.18,
        shortTermBias = "Persistent Up",
        mediumTermBias = "Constructive",
        directionVote = com.example.data.model.PredictionDirectionVote.BULLISH,
        upProbabilityPct = 63,
        confidencePercent = 74,
        sentimentScore = 44,
        targetLow = 127.0,
        targetBase = 142.5,
        targetHigh = 152.0,
        keySignal = "Hurst > 0.57 Persistent Trend",
        thesis = "Kalman innovation stays positive inside conformal envelope.",
        catalysts = listOf("Low Wasserstein drift"),
        riskFactors = listOf("Hawkes burst spike"),
        entryExitGuidance = "Track Kalman fair-value slope.",
        riskManagementAdvice = "Monitor 95% CVaR tail limit."
      ),
      com.example.quant.AiPredictorOutput(
        agentId = "risk_sentinel",
        agentName = "AI Macro & Risk Sentinel",
        specialty = "Downside Guard",
        weight = 0.18,
        shortTermBias = "Cautious",
        mediumTermBias = "Range",
        directionVote = com.example.data.model.PredictionDirectionVote.NEUTRAL,
        upProbabilityPct = 52,
        confidencePercent = 68,
        sentimentScore = 15,
        targetLow = 124.0,
        targetBase = 138.0,
        targetHigh = 149.0,
        keySignal = "Near 52W High Resistance",
        thesis = "Approaching 52W highs; tighten trailing stop.",
        catalysts = listOf("Institutional inflow"),
        riskFactors = listOf("52W resistance rejection"),
        entryExitGuidance = "Wait pullback to EMA21.",
        riskManagementAdvice = "Respect 10% portfolio DD cap."
      )
    )

    val result = com.example.quant.EnsemblePredictionAggregator.synthesizeEnsemble(
      quote = quote,
      technicals = tech,
      rlPolicy = rl,
      riskProfile = com.example.data.model.RiskProfile(),
      cloudPredictions = cloudOutputs,
      quantPrediction = quantPred,
      currencySymbol = "$"
    )

    assertEquals(5, result.agentPredictions.size)
    assertEquals(1.0, result.agentPredictions.sumOf { it.weight }, 0.001)
    assertTrue(result.projectedTargetLow <= result.projectedTargetBase)
    assertTrue(result.projectedTargetBase <= result.projectedTargetHigh)
    assertTrue(result.consensusVerdict.contains("BULLISH"))
    assertTrue(result.agreementPercent in 25..99)
    assertTrue(result.bullishVotes >= 3)
    assertTrue(result.ensembleSpreadPct >= 0.0)
    assertTrue(result.comparisonSummary.contains("spread"))
    assertNotNull(result.conformalLowPrice)
    assertNotNull(result.conformalHighPrice)
    assertTrue(result.conformalLowPrice!! < quote.price)
    assertTrue(result.conformalHighPrice!! > quote.price)
    assertTrue(result.tailRiskCvarNote.contains("CVaR"))
  }

  @Test
  fun multiAssetDetectionCurrencyAndPrecision_coverAllTradingViewClasses() {
    assertEquals(AssetClass.CRYPTO, detectAssetClass("BTCUSDT", "BINANCE"))
    assertEquals(AssetClass.CRYPTO, detectAssetClass("PEPEUSDT", ""))
    assertEquals(AssetClass.FOREX, detectAssetClass("EURUSD", "FX"))
    assertEquals(AssetClass.COMMODITIES, detectAssetClass("XAUUSD", "OANDA"))
    assertEquals(AssetClass.FUTURES, detectAssetClass("ES1!", "CME_MINI"))
    assertEquals(AssetClass.INDICES, detectAssetClass("SPX", "SP"))
    assertEquals(AssetClass.STOCKS, detectAssetClass("RELIANCE", "NSE"))

    assertEquals("₹", resolveCurrencySymbol("NSE", "RELIANCE"))
    assertEquals("$", resolveCurrencySymbol("NASDAQ", "NVDA"))
    assertEquals("€", resolveCurrencySymbol("XETR", "SAP"))
    assertEquals("£", resolveCurrencySymbol("LSE", "HSBA"))
    assertEquals("¥", resolveCurrencySymbol("TSE", "7203"))
    assertEquals("", resolveCurrencySymbol("FX", "EURUSD", AssetClass.FOREX))
    assertEquals("₹", resolveCurrencySymbol("FX_IDC", "USDINR", AssetClass.FOREX))
    assertEquals("", resolveCurrencySymbol("SP", "SPX", AssetClass.INDICES))

    assertEquals("1.05420", formatAssetNumber(1.0542, "FX", "EURUSD"))
    assertEquals("149.850", formatAssetNumber(149.85, "FX", "USDJPY"))
    assertEquals("0.00001842", formatAssetNumber(0.00001842, "BINANCE", "PEPEUSDT"))
    assertEquals("3.425", formatAssetNumber(3.425, "NYMEX", "NG1!"))
    assertEquals("2,654.30", formatAssetNumber(2654.3, "OANDA", "XAUUSD", withThousands = true))
  }

  @Test
  fun symbolMapping_handlesYahooAndCanonicalTradingViewTickers() {
    assertEquals("GC=F", YahooFinanceApiService.toYahooSymbol("GC1!", "COMEX"))
    assertEquals("ES=F", YahooFinanceApiService.toYahooSymbol("ES1!", "CME_MINI"))
    assertEquals("BTC-USD", YahooFinanceApiService.toYahooSymbol("BTCUSDT", "BINANCE"))
    assertEquals("EURUSD=X", YahooFinanceApiService.toYahooSymbol("EURUSD", "FX"))
    assertEquals("^NSEI", YahooFinanceApiService.toYahooSymbol("NIFTY", "NSE"))

    assertEquals("BINANCE:BTCUSDT", toCanonicalTvTicker("BTCUSDT"))
    assertEquals("FX:EURUSD", toCanonicalTvTicker("EURUSD"))
    assertEquals("CME_MINI:ES1!", toCanonicalTvTicker("ES1!"))
    assertEquals("COMEX:GC1!", toCanonicalTvTicker("GC1!"))
    assertEquals("NSE:RELIANCE", toCanonicalTvTicker("RELIANCE", "NSE"))
  }

  @Test
  fun realtimeStream_parsesTvPacketsAndPatchesCandlesZeroDelay() {
    val packet1 = RealtimeMarketStreamService.frameRawTvPacket("""{"m":"set_auth_token","p":["unauthorized_user_token"]}""")
    val packet2 = RealtimeMarketStreamService.frameRawTvPacket("~h~42")
    val parsed = RealtimeMarketStreamService.parseTvPackets(packet1 + packet2)
    assertEquals(2, parsed.size)
    assertTrue(parsed[0].contains("set_auth_token"))
    assertEquals("~h~42", parsed[1])

    assertEquals("BTCUSDT", RealtimeMarketStreamService.toBinancePair("BTC-USD", ""))
    assertEquals("ETHUSDT", RealtimeMarketStreamService.toBinancePair("ETH", "BINANCE"))
    assertNull(RealtimeMarketStreamService.toBinancePair("NVDA", "NASDAQ"))

    val baseBars = listOf(
      OhlcvBar(1_700_000_100L, 1.0500, 1.0520, 1.0490, 1.0510, 100L),
      OhlcvBar(1_700_000_160L, 1.0510, 1.0530, 1.0505, 1.0522, 120L)
    )
    // Intra-candle bar tick updates high/low/close in place without appending a new bar
    val sameCandleTick = RealtimeTickUpdate(
      symbol = "EURUSD",
      exchange = "FX",
      tvTicker = "FX:EURUSD",
      price = 1.0545,
      bar = OhlcvBar(1_700_000_160L, 1.0510, 1.0548, 1.0505, 1.0545, 155L)
    )
    val (patchedSame, openedSame) = RealtimeMarketStreamService.patchBarsWithRealtimeTick(
      bars = baseBars,
      tick = sameCandleTick,
      timeframe = ChartTimeframe.MIN1
    )
    assertFalse(openedSame)
    assertEquals(2, patchedSame.size)
    assertEquals(1.0548, patchedSame.last().high, 1e-6)
    assertEquals(1.0545, patchedSame.last().close, 1e-6)
    assertEquals(155L, patchedSame.last().volume)

    // New 1m candle timestamp rolls cleanly onto the end of bars
    val nextCandleTick = RealtimeTickUpdate(
      symbol = "EURUSD",
      exchange = "FX",
      tvTicker = "FX:EURUSD",
      price = 1.0550,
      bar = OhlcvBar(1_700_000_220L, 1.0545, 1.0552, 1.0543, 1.0550, 20L)
    )
    val (patchedNew, openedNew) = RealtimeMarketStreamService.patchBarsWithRealtimeTick(
      bars = patchedSame,
      tick = nextCandleTick,
      timeframe = ChartTimeframe.MIN1
    )
    assertTrue(openedNew)
    assertEquals(3, patchedNew.size)
    assertEquals(1_700_000_220L, patchedNew.last().timestampSec)
    assertEquals(1.0550, patchedNew.last().close, 1e-6)
  }

  @Test
  fun allFifteenTimeframes_haveAccurateIntervalsAndDateWindows() {
    val expected = listOf(
      ChartTimeframe.MIN1 to Triple("1d", "1m", "1"),
      ChartTimeframe.MIN5 to Triple("5d", "5m", "5"),
      ChartTimeframe.MIN15 to Triple("5d", "15m", "15"),
      ChartTimeframe.MIN30 to Triple("1mo", "30m", "30"),
      ChartTimeframe.H1 to Triple("1mo", "60m", "60"),
      ChartTimeframe.H4 to Triple("3mo", "60m", "240"),
      ChartTimeframe.D1 to Triple("1d", "5m", "5"),
      ChartTimeframe.W1 to Triple("5d", "30m", "30"),
      ChartTimeframe.M1 to Triple("1mo", "1d", "1D"),
      ChartTimeframe.M3 to Triple("3mo", "1d", "1D"),
      ChartTimeframe.M6 to Triple("6mo", "1d", "1D"),
      ChartTimeframe.YTD to Triple("ytd", "1d", "1D"),
      ChartTimeframe.Y1 to Triple("1y", "1d", "1D"),
      ChartTimeframe.Y5 to Triple("5y", "1wk", "1W"),
      ChartTimeframe.MAX to Triple("max", "1mo", "1M")
    )
    assertEquals(ChartTimeframe.entries.size, expected.size)
    expected.forEach { (tf, spec) ->
      assertEquals(spec.first, tf.yahooRange)
      assertEquals(spec.second, tf.yahooInterval)
      assertEquals(spec.third, RealtimeMarketStreamService.tvResolution(tf))
    }

    assertTrue(RealtimeMarketStreamService.requestedBarCount(ChartTimeframe.D1) >= 288)
    assertTrue(RealtimeMarketStreamService.requestedBarCount(ChartTimeframe.W1) >= 336)
    assertTrue(RealtimeMarketStreamService.requestedBarCount(ChartTimeframe.M3) >= 92)
    assertTrue(RealtimeMarketStreamService.requestedBarCount(ChartTimeframe.M6) >= 184)
    assertTrue(RealtimeMarketStreamService.requestedBarCount(ChartTimeframe.YTD) >= 366)
    assertTrue(RealtimeMarketStreamService.requestedBarCount(ChartTimeframe.Y1) >= 366)

    // Multi-day equity session slicing keeps only the latest session after an overnight >= 4h gap
    val day1Start = 1_700_000_000L
    val day1Bars = (0 until 10).map { i ->
      OhlcvBar(day1Start + i * 300L, 100.0, 101.0, 99.0, 100.5, 100L)
    }
    val day2Start = day1Start + 18L * 3600L
    val day2Bars = (0 until 8).map { i ->
      OhlcvBar(day2Start + i * 300L, 102.0, 103.0, 101.0, 102.5, 120L)
    }
    val equitySliced = YahooFinanceApiService.sliceLatestTradingSession(day1Bars + day2Bars, ChartTimeframe.D1)
    assertEquals(8, equitySliced.size)
    assertEquals(day2Start, equitySliced.first().timestampSec)

    // Continuous 24h asset D1 slicing keeps the latest 24h window (<= 289 5m bars)
    val continuousBars = (0 until 600).map { i ->
      OhlcvBar(day1Start + i * 300L, 50_000.0, 50_100.0, 49_900.0, 50_050.0, 10L)
    }
    val cryptoD1Sliced = YahooFinanceApiService.sliceLatestTradingSession(continuousBars, ChartTimeframe.D1)
    assertTrue(cryptoD1Sliced.size in 288..289)
    assertEquals(continuousBars.last().timestampSec, cryptoD1Sliced.last().timestampSec)

    // YTD filtering cuts off prior-year bars while preserving Jan 1 onward
    val jan1_2026Utc = 1_767_225_600L // 2026-01-01T00:00:00Z
    val prevYearBars = (-10..-1).map { d ->
      OhlcvBar(jan1_2026Utc + d * 86_400L, 100.0, 102.0, 99.0, 101.0, 1000L)
    }
    val thisYearBars = (0..14).map { d ->
      OhlcvBar(jan1_2026Utc + d * 86_400L, 105.0, 107.0, 104.0, 106.0, 1200L)
    }
    val ytdFiltered = RealtimeMarketStreamService.filterBarsForTimeframe(prevYearBars + thisYearBars, ChartTimeframe.YTD)
    assertEquals(15, ytdFiltered.size)
    assertTrue(ytdFiltered.all { it.timestampSec >= jan1_2026Utc })

    // 1M / 3M / 1W window filters keep exact calendar windows
    val dailyYearBars = (0 until 400).map { d ->
      OhlcvBar(day1Start + d * 86_400L, 100.0, 101.0, 99.0, 100.5, 500L)
    }
    val m1Filtered = RealtimeMarketStreamService.filterBarsForTimeframe(dailyYearBars, ChartTimeframe.M1)
    val m3Filtered = RealtimeMarketStreamService.filterBarsForTimeframe(dailyYearBars, ChartTimeframe.M3)
    assertEquals(32, m1Filtered.size)
    assertEquals(93, m3Filtered.size)

    // Daily bar rollover ignores 1h exchange-timezone offset between Yahoo and TradingView timestamps
    val sydneyYahooBar = OhlcvBar(jan1_2026Utc - 3600L, 100.0, 101.0, 99.0, 100.5, 1000L) // 23:00 UTC
    val tvMidnightTick = RealtimeTickUpdate(
      symbol = "BHP",
      exchange = "ASX",
      tvTicker = "ASX:BHP",
      price = 101.2,
      bar = OhlcvBar(jan1_2026Utc, 100.0, 101.5, 99.0, 101.2, 1100L)
    )
    val (patchedDaily, openedDaily) = RealtimeMarketStreamService.patchBarsWithRealtimeTick(
      bars = listOf(sydneyYahooBar),
      tick = tvMidnightTick,
      timeframe = ChartTimeframe.M3
    )
    assertFalse(openedDaily)
    assertEquals(1, patchedDaily.size)
    assertEquals(101.2, patchedDaily.last().close, 1e-6)
  }
}
