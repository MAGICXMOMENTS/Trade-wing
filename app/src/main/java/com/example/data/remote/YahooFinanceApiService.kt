package com.example.data.remote

import com.example.data.model.ChartTimeframe
import com.example.data.model.OhlcvBar
import com.example.data.model.TradingViewQuote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder

data class HistoricalChartPayload(
    val symbol: String,
    val regularMarketPrice: Double,
    val previousClose: Double,
    val companyName: String,
    val exchangeName: String,
    val bars: List<OhlcvBar>,
    val marketSessionStartSec: Long = 0L,
    val marketSessionEndSec: Long = 0L,
    val exchangeTimezoneName: String = ""
)

class YahooFinanceApiService(private val client: OkHttpClient) {

    suspend fun fetchHistoricalChart(
        symbol: String,
        exchange: String = "",
        timeframe: ChartTimeframe
    ): HistoricalChartPayload = withContext(Dispatchers.IO) {
        val primaryYahooSymbol = toYahooSymbol(symbol, exchange)
        val candidates = buildList {
            add(primaryYahooSymbol)
            val clean = symbol.trim().uppercase()
            if (exchange.isBlank() && !clean.contains('.')) {
                val nse = "$clean.NS"
                val bse = "$clean.BO"
                if (nse != primaryYahooSymbol) add(nse)
                if (bse != primaryYahooSymbol) add(bse)
            }
        }

        var lastError: Exception? = null
        for ((index, candidate) in candidates.withIndex()) {
            try {
                var payload = when (timeframe) {
                    ChartTimeframe.D1, ChartTimeframe.MIN1 -> {
                        var best: HistoricalChartPayload? = null
                        var firstErr: Exception? = null
                        for (candidateRange in listOf("1d", "2d", "5d")) {
                            try {
                                val attempt = executeChartRequest(
                                    yahooSymbol = candidate,
                                    displaySymbol = symbol,
                                    exchange = exchange,
                                    timeframe = timeframe,
                                    rangeOverride = candidateRange
                                )
                                if (best == null || attempt.bars.size > best.bars.size) {
                                    best = attempt
                                }
                                if (attempt.bars.size >= 6) {
                                    best = attempt
                                    break
                                }
                            } catch (e: Exception) {
                                if (firstErr == null) firstErr = e
                                val isEmptyBars = e.message.orEmpty().contains("Historical bars empty", ignoreCase = true)
                                if (!isEmptyBars || candidateRange == "5d") {
                                    if (best == null) throw (if (isEmptyBars) firstErr else e)
                                }
                            }
                        }
                        val resolved = best ?: throw (firstErr ?: IllegalStateException("Historical bars empty for $candidate"))
                        resolved.copy(bars = sliceLatestTradingSession(resolved.bars, timeframe))
                    }
                    ChartTimeframe.YTD -> {
                        val primary = try {
                            executeChartRequest(
                                yahooSymbol = candidate,
                                displaySymbol = symbol,
                                exchange = exchange,
                                timeframe = timeframe
                            )
                        } catch (e: Exception) {
                            if (e.message.orEmpty().contains("Historical bars empty", ignoreCase = true)) null else throw e
                        }
                        if (primary != null && primary.bars.size >= 2) {
                            primary
                        } else {
                            val oneMo = runCatching {
                                executeChartRequest(
                                    yahooSymbol = candidate,
                                    displaySymbol = symbol,
                                    exchange = exchange,
                                    timeframe = timeframe,
                                    rangeOverride = "1mo"
                                )
                            }.getOrNull()
                            when {
                                oneMo != null && oneMo.bars.size > (primary?.bars?.size ?: 0) -> oneMo
                                primary != null -> primary
                                else -> throw IllegalStateException("Historical bars empty for $candidate")
                            }
                        }
                    }
                    ChartTimeframe.MAX -> {
                        var best = executeChartRequest(
                            yahooSymbol = candidate,
                            displaySymbol = symbol,
                            exchange = exchange,
                            timeframe = timeframe
                        )
                        if (best.bars.size < 18) {
                            val weekly = runCatching {
                                executeChartRequest(
                                    yahooSymbol = candidate,
                                    displaySymbol = symbol,
                                    exchange = exchange,
                                    timeframe = timeframe,
                                    rangeOverride = "max",
                                    intervalOverride = "1wk"
                                )
                            }.getOrNull()
                            if (weekly != null && weekly.bars.size > best.bars.size) {
                                best = weekly
                            }
                        }
                        if (best.bars.size < 8) {
                            val daily = runCatching {
                                executeChartRequest(
                                    yahooSymbol = candidate,
                                    displaySymbol = symbol,
                                    exchange = exchange,
                                    timeframe = timeframe,
                                    rangeOverride = "max",
                                    intervalOverride = "1d"
                                )
                            }.getOrNull()
                            if (daily != null && daily.bars.size > best.bars.size) {
                                best = daily
                            }
                        }
                        best
                    }
                    else -> executeChartRequest(
                        yahooSymbol = candidate,
                        displaySymbol = symbol,
                        exchange = exchange,
                        timeframe = timeframe
                    )
                }
                if (timeframe.aggregateGroupSize > 1) {
                    payload = payload.copy(bars = aggregateBars(payload.bars, timeframe.aggregateGroupSize))
                }
                val assetClass = com.example.data.model.detectAssetClass(payload.symbol, payload.exchangeName)
                payload = payload.copy(
                    bars = RealtimeMarketStreamService.filterBarsForTimeframe(
                        bars = payload.bars,
                        timeframe = timeframe,
                        assetClass = assetClass
                    )
                )
                return@withContext payload
            } catch (e: Exception) {
                lastError = e
                val isLast = index == candidates.lastIndex
                val msg = e.message.orEmpty()
                val retryableNotFound = msg.contains("HTTP 404") ||
                    msg.contains("No historical OHLCV data", ignoreCase = true) ||
                    msg.contains("Historical bars empty", ignoreCase = true) ||
                    msg.contains("No data found", ignoreCase = true)
                if (isLast || !retryableNotFound) {
                    throw e
                }
            }
        }
        throw lastError ?: IllegalStateException("Historical market data request failed for $symbol")
    }

    private fun executeChartRequest(
        yahooSymbol: String,
        displaySymbol: String,
        exchange: String,
        timeframe: ChartTimeframe,
        rangeOverride: String? = null,
        intervalOverride: String? = null
    ): HistoricalChartPayload {
        val encoded = URLEncoder.encode(yahooSymbol, "UTF-8")
        val range = rangeOverride ?: timeframe.yahooRange
        val interval = intervalOverride ?: timeframe.yahooInterval
        val cacheBust = if (timeframe.isIntraday) "&_=${System.currentTimeMillis() / 1000L}" else ""
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?range=$range&interval=$interval&includePrePost=false$cacheBust"

        val request = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Historical market data request failed (HTTP ${response.code}) for $yahooSymbol")
            }
            val raw = response.body?.string()
                ?: throw IllegalStateException("Empty historical data response for $yahooSymbol")
            val root = JSONObject(raw)
            val chart = root.optJSONObject("chart")
                ?: throw IllegalStateException("Invalid chart payload for $yahooSymbol")
            val errorObj = chart.optJSONObject("error")
            if (errorObj != null) {
                throw IllegalStateException(errorObj.optString("description", "Symbol lookup error"))
            }
            val resultArr = chart.optJSONArray("result")
            if (resultArr == null || resultArr.length() == 0) {
                throw IllegalStateException("No historical OHLCV data available for $yahooSymbol")
            }

            val result = resultArr.getJSONObject(0)
            val meta = result.getJSONObject("meta")
            val regularPrice = meta.optDouble("regularMarketPrice", 0.0)
            val prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", regularPrice))
            val longName = meta.optString("longName", meta.optString("shortName", displaySymbol))
            val regularPeriod = meta.optJSONObject("currentTradingPeriod")?.optJSONObject("regular")
            val marketSessionStartSec = regularPeriod?.optLong("start", 0L)?.takeIf { it > 0L } ?: 0L
            val marketSessionEndSec = regularPeriod?.optLong("end", 0L)?.takeIf { it > 0L } ?: 0L
            val exchangeTimezoneName = meta.optString("exchangeTimezoneName", "").trim()
            val rawExchange = meta.optString("exchangeName", exchange).trim()
            val exchangeName = when (rawExchange.uppercase()) {
                "NSI" -> "NSE"
                "BOM" -> "BSE"
                else -> rawExchange.ifBlank {
                    when {
                        yahooSymbol.endsWith(".NS", ignoreCase = true) -> "NSE"
                        yahooSymbol.endsWith(".BO", ignoreCase = true) -> "BSE"
                        else -> exchange
                    }
                }
            }

            val timestamps = result.optJSONArray("timestamp")
            val indicators = result.optJSONObject("indicators")
            val quoteArr = indicators?.optJSONArray("quote")
            val quoteObj = if (quoteArr != null && quoteArr.length() > 0) quoteArr.getJSONObject(0) else null

            val opens = quoteObj?.optJSONArray("open")
            val highs = quoteObj?.optJSONArray("high")
            val lows = quoteObj?.optJSONArray("low")
            val closes = quoteObj?.optJSONArray("close")
            val volumes = quoteObj?.optJSONArray("volume")

            val dedupedBars = LinkedHashMap<Long, OhlcvBar>()
            if (timestamps != null && opens != null && highs != null && lows != null && closes != null) {
                for (i in 0 until timestamps.length()) {
                    if (closes.isNull(i) || opens.isNull(i) || highs.isNull(i) || lows.isNull(i)) continue
                    val close = closes.optDouble(i)
                    val open = opens.optDouble(i)
                    val high = highs.optDouble(i)
                    val low = lows.optDouble(i)
                    if (!close.isFinite() || !open.isFinite() || !high.isFinite() || !low.isFinite()) continue
                    if (close <= 0.0 || open <= 0.0 || high <= 0.0 || low <= 0.0) continue
                    val ts = timestamps.optLong(i, 0L)
                    if (ts <= 0L) continue
                    val vol = if (volumes != null && !volumes.isNull(i)) volumes.optLong(i, 0L).coerceAtLeast(0L) else 0L
                    val validHigh = maxOf(high, open, close)
                    val validLow = minOf(low, open, close)
                    dedupedBars[ts] = OhlcvBar(
                        timestampSec = ts,
                        open = open,
                        high = validHigh,
                        low = validLow,
                        close = close,
                        volume = vol
                    )
                }
            }
            val rawBars = dedupedBars.values.sortedBy { it.timestampSec }

            if (rawBars.isEmpty()) {
                throw IllegalStateException("Historical bars empty for $yahooSymbol")
            }

            val resolvedPrice = if (regularPrice.isFinite() && regularPrice > 0.0) regularPrice else rawBars.last().close
            val bars = if (timeframe.isIntraday && rawBars.isNotEmpty() && resolvedPrice > 0.0) {
                val last = rawBars.last()
                val drift = kotlin.math.abs(resolvedPrice - last.close) / last.close.coerceAtLeast(1e-7)
                if (drift in 0.000001..0.05) {
                    rawBars.dropLast(1) + last.copy(
                        close = resolvedPrice,
                        high = maxOf(last.high, resolvedPrice),
                        low = minOf(last.low, resolvedPrice)
                    )
                } else {
                    rawBars
                }
            } else {
                rawBars
            }

            HistoricalChartPayload(
                symbol = displaySymbol.uppercase().substringAfter(':'),
                regularMarketPrice = resolvedPrice,
                previousClose = if (prevClose.isFinite() && prevClose > 0.0) prevClose else bars.first().open,
                companyName = longName.ifBlank { displaySymbol },
                exchangeName = exchangeName,
                bars = bars,
                marketSessionStartSec = marketSessionStartSec,
                marketSessionEndSec = marketSessionEndSec,
                exchangeTimezoneName = exchangeTimezoneName
            )
        }
    }

    fun fallbackQuoteFromChart(payload: HistoricalChartPayload): TradingViewQuote {
        val last = payload.bars.last()
        val changePct = if (payload.previousClose > 0.0) {
            ((payload.regularMarketPrice - payload.previousClose) / payload.previousClose) * 100.0
        } else 0.0
        val ac = com.example.data.model.detectAssetClass(payload.symbol, payload.exchangeName)
        return TradingViewQuote(
            symbol = payload.symbol,
            exchange = payload.exchangeName,
            companyName = payload.companyName,
            sector = ac.label,
            price = payload.regularMarketPrice,
            changePct = changePct,
            volume = last.volume,
            avgVolume10d = payload.bars.takeLast(10).map { it.volume }.average().toLong(),
            marketCap = 0.0,
            tvRecommendAll = 0.0,
            tvRecommendMa = 0.0,
            tvRecommendOsc = 0.0,
            tvRsi = null,
            tvMacd = null,
            tvMacdSignal = null,
            tvEma20 = null,
            tvSma50 = null,
            tvSma200 = null,
            tvAdx = null,
            tvAtr = null,
            high52w = payload.bars.maxOfOrNull { it.high },
            low52w = payload.bars.minOfOrNull { it.low },
            sentimentScore = (changePct * 5.0).toInt().coerceIn(-100, 100),
            sentimentLabel = if (changePct >= 0.5) "Bullish" else if (changePct <= -0.5) "Bearish" else "Neutral",
            assetClass = ac,
            tvTicker = com.example.data.model.toCanonicalTvTicker(payload.symbol, payload.exchangeName, ac),
            marketSessionStartSec = payload.marketSessionStartSec,
            marketSessionEndSec = payload.marketSessionEndSec,
            exchangeTimezoneName = payload.exchangeTimezoneName
        )
    }

    companion object {
        private val KNOWN_NSE_SYMBOLS = setOf(
            "RELIANCE", "TCS", "HDFCBANK", "INFY", "ICICIBANK", "SBIN", "TATAMOTORS",
            "BHARTIARTL", "ITC", "LT", "AXISBANK", "KOTAKBANK", "WIPRO", "MARUTI",
            "SUNPHARMA", "TITAN", "BAJFINANCE", "ASIANPAINT", "ADANIENT", "NTPC",
            "ONGC", "POWERGRID", "ULTRACEMCO", "HINDUNILVR", "HCLTECH", "TECHM",
            "JSWSTEEL", "TATASTEEL", "BAJAJFINSV", "NESTLEIND", "DRREDDY", "COALINDIA",
            "GRASIM", "INDUSINDBK", "CIPLA", "EICHERMOT", "APOLLOHOSP", "DIVISLAB", "BPCL"
        )

        private val TV_TO_YAHOO_DIRECT = mapOf(
            // Equity & Index Futures
            "ES1!" to "ES=F", "NQ1!" to "NQ=F", "YM1!" to "YM=F", "RTY1!" to "RTY=F",
            "VX1!" to "^VIX", "ZB1!" to "ZB=F", "ZN1!" to "ZN=F", "ZF1!" to "ZF=F",
            // Commodities & Spot Metals/Energy
            "GC1!" to "GC=F", "GOLD1!" to "GC=F", "XAUUSD" to "GC=F", "GOLD" to "GC=F",
            "SI1!" to "SI=F", "SILVER1!" to "SI=F", "XAGUSD" to "SI=F", "SILVER" to "SI=F",
            "CL1!" to "CL=F", "CRUDEOIL1!" to "CL=F", "CRUDEOIL" to "CL=F", "USOIL" to "CL=F", "WTICOUSD" to "CL=F",
            "BZ1!" to "BZ=F", "UKOIL" to "BZ=F", "BCOUSD" to "BZ=F", "BRENT" to "BZ=F",
            "NG1!" to "NG=F", "NATURALGAS1!" to "NG=F", "NGAS" to "NG=F", "NATGASUSD" to "NG=F",
            "HG1!" to "HG=F", "COPPER" to "HG=F", "XCUUSD" to "HG=F",
            "PL1!" to "PL=F", "PLATINUM" to "PL=F", "PA1!" to "PA=F", "PALLADIUM" to "PA=F",
            "ZC1!" to "ZC=F", "CORN" to "ZC=F", "ZW1!" to "ZW=F", "WHEAT" to "ZW=F",
            "ZS1!" to "ZS=F", "SOYBEAN" to "ZS=F", "KC1!" to "KC=F", "SB1!" to "SB=F", "CC1!" to "CC=F",
            // Indices
            "SPX" to "^GSPC", "US500" to "^GSPC", "SP500" to "^GSPC",
            "NDX" to "^NDX", "NAS100" to "^NDX", "IXIC" to "^IXIC",
            "DJI" to "^DJI", "US30" to "^DJI", "RUT" to "^RUT", "US2000" to "^RUT",
            "VIX" to "^VIX", "DXY" to "DX-Y.NYB",
            "NIFTY" to "^NSEI", "NIFTY50" to "^NSEI", "BANKNIFTY" to "^NSEBANK",
            "SENSEX" to "^BSESN", "INDIAVIX" to "^INDIAVIX", "CNX500" to "^CRSLDX",
            "UKX" to "^FTSE", "FTSE" to "^FTSE", "DAX" to "^GDAXI", "GER40" to "^GDAXI",
            "NI225" to "^N225", "JP225" to "^N225", "HSI" to "^HSI"
        )

        fun toYahooSymbol(symbol: String, exchange: String = ""): String {
            val raw = symbol.trim().uppercase()
            val ex = (if (raw.contains(':') && exchange.isBlank()) raw.substringBefore(':') else exchange).trim().uppercase()
            val clean = raw.substringAfter(':')

            TV_TO_YAHOO_DIRECT[clean]?.let { return it }

            if (clean.contains('.') && (
                    clean.endsWith(".NS") || clean.endsWith(".BO") || clean.endsWith(".L") ||
                        clean.endsWith(".TO") || clean.endsWith(".AX") || clean.endsWith(".DE") ||
                        clean.endsWith(".PA") || clean.endsWith(".T") || clean.endsWith(".HK")
                    )
            ) {
                return clean
            }

            // Generic continuous futures like CL1!, GC2!, ES1!
            if (clean.matches(Regex("[A-Z0-9]{1,5}[12]!"))) {
                val root = clean.dropLast(2)
                return "$root=F"
            }

            // Asset-class aware mapping
            val ac = com.example.data.model.detectAssetClass(clean, ex)
            if (ac == com.example.data.model.AssetClass.CRYPTO) {
                return when {
                    clean.endsWith("-USD") || clean.endsWith("-INR") -> clean
                    clean.endsWith("USDT") -> "${clean.removeSuffix("USDT")}-USD"
                    clean.endsWith("USDC") -> "${clean.removeSuffix("USDC")}-USD"
                    clean.endsWith("BUSD") -> "${clean.removeSuffix("BUSD")}-USD"
                    clean.endsWith("USD") -> "${clean.removeSuffix("USD")}-USD"
                    clean.endsWith("INR") -> "${clean.removeSuffix("INR")}-INR"
                    else -> "$clean-USD"
                }
            }
            if (ac == com.example.data.model.AssetClass.FOREX) {
                val pair = clean.removeSuffix("=X")
                return "$pair=X"
            }

            val base = clean.replace('.', '-')
            return when {
                ex == "NSE" || ex == "NSI" -> "$clean.NS"
                ex == "BSE" || ex == "BOM" -> "$clean.BO"
                ex == "LSE" -> "$clean.L"
                ex == "TSX" -> "$clean.TO"
                ex == "ASX" -> "$clean.AX"
                ex == "XETR" || ex == "FWB" -> "$clean.DE"
                ex == "EURONEXT" -> "$clean.PA"
                ex == "MIL" -> "$clean.MI"
                ex == "BME" -> "$clean.MC"
                ex == "SIX" -> "$clean.SW"
                ex == "TSE" -> "$clean.T"
                ex == "HKEX" -> "$clean.HK"
                ex == "SGX" -> "$clean.SI"
                ex == "KRX" -> "$clean.KS"
                ex == "BCS" -> "$clean.SN"
                ex == "BMV" || ex == "BIVA" -> "$clean.MX"
                ex.isBlank() && clean in KNOWN_NSE_SYMBOLS -> "$clean.NS"
                else -> base
            }
        }

        fun sliceLatestTradingSession(bars: List<OhlcvBar>, timeframe: ChartTimeframe): List<OhlcvBar> {
            if (bars.size <= 1) return bars
            val cap = if (timeframe == ChartTimeframe.MIN1) 960 else 288
            for (i in bars.lastIndex downTo 1) {
                if ((bars[i].timestampSec - bars[i - 1].timestampSec) >= 14_400L) {
                    return bars.subList(i, bars.size).takeLast(cap)
                }
            }
            val firstTs = bars.first().timestampSec
            val lastTs = bars.last().timestampSec
            if ((lastTs - firstTs) > 86_400L) {
                val maxWindowSec = if (timeframe == ChartTimeframe.MIN1) 36_000L else 86_400L
                val windowed = bars.filter { it.timestampSec >= lastTs - maxWindowSec }
                if (windowed.size >= 6) return windowed.takeLast(cap)
            }
            return bars.takeLast(cap)
        }

        fun aggregateBars(bars: List<OhlcvBar>, groupSize: Int): List<OhlcvBar> {
            if (groupSize <= 1 || bars.size <= 1) return bars
            val result = mutableListOf<OhlcvBar>()
            val bucket = mutableListOf<OhlcvBar>()
            for (bar in bars) {
                val sessionBreak = bucket.isNotEmpty() && (bar.timestampSec - bucket.last().timestampSec) >= 18_000L
                if (sessionBreak || bucket.size >= groupSize) {
                    result.add(
                        OhlcvBar(
                            timestampSec = bucket.first().timestampSec,
                            open = bucket.first().open,
                            high = bucket.maxOf { it.high },
                            low = bucket.minOf { it.low },
                            close = bucket.last().close,
                            volume = bucket.sumOf { it.volume }
                        )
                    )
                    bucket.clear()
                }
                bucket.add(bar)
            }
            if (bucket.isNotEmpty()) {
                result.add(
                    OhlcvBar(
                        timestampSec = bucket.first().timestampSec,
                        open = bucket.first().open,
                        high = bucket.maxOf { it.high },
                        low = bucket.minOf { it.low },
                        close = bucket.last().close,
                        volume = bucket.sumOf { it.volume }
                    )
                )
            }
            return result
        }
    }
}
