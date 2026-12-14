package com.example.data.remote

import android.util.Log
import com.example.data.model.AssetClass
import com.example.data.model.SymbolSearchResult
import com.example.data.model.TradingViewQuote
import com.example.data.model.detectAssetClass
import com.example.data.model.toCanonicalTvTicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

class TradingViewApiService(private val client: OkHttpClient) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val requestedColumns = listOf(
        "name",
        "exchange",
        "description",
        "sector",
        "close",
        "change",
        "volume",
        "average_volume_10d_calc",
        "market_cap_basic",
        "Recommend.All",
        "Recommend.MA",
        "Recommend.Other",
        "RSI",
        "MACD.macd",
        "MACD.signal",
        "EMA20",
        "SMA50",
        "SMA200",
        "ADX",
        "ATR",
        "price_52_week_high",
        "price_52_week_low",
        "type"
    )

    suspend fun fetchQuotes(
        symbols: List<String>,
        preferredExchanges: Map<String, String> = emptyMap()
    ): List<TradingViewQuote> = withContext(Dispatchers.IO) {
        if (symbols.isEmpty()) return@withContext emptyList()

        val cleanEntries = symbols.map { raw ->
            val trimmed = raw.trim().uppercase()
            val exFromSym = if (trimmed.contains(':')) trimmed.substringBefore(':') else ""
            val bare = trimmed.substringAfter(':').removeSuffix(".NS").removeSuffix(".BO")
            val prefEx = preferredExchanges[trimmed].orEmpty()
                .ifBlank { preferredExchanges[bare].orEmpty() }
                .ifBlank { exFromSym }
                .uppercase()
            Triple(trimmed, bare, prefEx)
        }.distinctBy { "${it.third}:${it.second}" }

        val exactTickers = cleanEntries.mapNotNull { (raw, bare, prefEx) ->
            when {
                raw.contains(':') -> raw
                prefEx.isNotBlank() -> toCanonicalTvTicker(bare, prefEx)
                else -> {
                    val ac = detectAssetClass(bare, prefEx)
                    if (ac != AssetClass.STOCKS) toCanonicalTvTicker(bare, prefEx, ac) else null
                }
            }
        }.distinct()

        val collected = linkedMapOf<String, TradingViewQuote>()

        // 1. Direct exact EXCHANGE:SYMBOL resolution via /global/scan (works across Stocks, Crypto, FX, Futures, Commodities, Indices)
        if (exactTickers.isNotEmpty()) {
            val tickerMatches = fetchExactTickers("global", exactTickers)
            for (q in tickerMatches) {
                collected["${q.exchange.uppercase()}:${q.symbol.uppercase()}"] = q
                collected.putIfAbsent(q.symbol.uppercase(), q)
            }
        }

        // 2. Fallback regional/asset-class name scans for any unresolved bare symbols
        val unresolvedBare = cleanEntries.filter { (_, bare, prefEx) ->
            val exactKey = if (prefEx.isNotBlank()) "$prefEx:$bare" else bare
            exactKey !in collected && bare !in collected
        }

        if (unresolvedBare.isNotEmpty()) {
            val bareNames = unresolvedBare.map { it.second }.distinct()
            val normExchanges = cleanEntries.associate { (_, bare, prefEx) -> bare to prefEx }
            val anyWantsIndia = bareNames.any { sym ->
                val p = normExchanges[sym].orEmpty()
                p == "NSE" || p == "BSE" || p == "MCX"
            }
            val anyNonIndia = bareNames.any { sym ->
                val p = normExchanges[sym].orEmpty()
                p != "NSE" && p != "BSE" && p != "MCX"
            }
            val candidateRegions = buildList {
                if (anyNonIndia) add("america")
                if (anyWantsIndia || anyNonIndia) add("india")
                add("global")
                if (unresolvedBare.any { it.third in setOf("BINANCE", "COINBASE", "BYBIT", "OKX") || detectAssetClass(it.second, it.third) == AssetClass.CRYPTO }) {
                    add("crypto")
                }
                if (unresolvedBare.any { it.third in setOf("FX", "FX_IDC", "OANDA") || detectAssetClass(it.second, it.third) == AssetClass.FOREX }) {
                    add("forex")
                }
                if (unresolvedBare.any { detectAssetClass(it.second, it.third) == AssetClass.FUTURES }) {
                    add("futures")
                }
                if (unresolvedBare.any { detectAssetClass(it.second, it.third) == AssetClass.COMMODITIES }) {
                    add("cfd")
                }
            }.distinct()

            val regionResults = coroutineScope {
                candidateRegions.map { region ->
                    async {
                        val regionSyms = bareNames.filter { sym ->
                            val prefEx = normExchanges[sym].orEmpty()
                            val wantsIndia = prefEx == "NSE" || prefEx == "BSE" || prefEx == "MCX"
                            !(region == "america" && wantsIndia)
                        }
                        if (regionSyms.isEmpty()) return@async region to emptyList<TradingViewQuote>()

                        val payload = JSONObject().apply {
                            put("filter", JSONArray().apply {
                                put(JSONObject().apply {
                                    put("left", "name")
                                    put("operation", "in_range")
                                    put("right", JSONArray(regionSyms))
                                })
                            })
                            put("options", JSONObject().apply { put("lang", "en") })
                            put("columns", JSONArray(requestedColumns))
                            if (region in setOf("america", "india")) {
                                put("sort", JSONObject().apply {
                                    put("sortBy", "market_cap_basic")
                                    put("sortOrder", "desc")
                                })
                            }
                            put("range", JSONArray(listOf(0, regionSyms.size * 5)))
                        }

                        val parsed = try {
                            postScanner(region, payload)
                        } catch (e: Exception) {
                            Log.w(TAG, "TradingView $region scan error: ${e.message}")
                            emptyList()
                        }
                        region to parsed
                    }
                }.map { it.await() }
            }

            for ((region, parsed) in regionResults) {
                for (quote in parsed) {
                    val symUpper = quote.symbol.uppercase()
                    val exUpper = quote.exchange.uppercase()
                    collected["$exUpper:$symUpper"] = quote
                    val existing = collected[symUpper]
                    val prefEx = normExchanges[symUpper].orEmpty()
                    val matchesPref = prefEx.isNotBlank() && exUpper == prefEx
                    val existingMatchesPref = prefEx.isNotBlank() && existing?.exchange?.equals(prefEx, true) == true
                    val preferIndia = region == "india" && exUpper == "NSE"
                    val preferBinance = region == "crypto" && exUpper == "BINANCE"
                    val existingTier = existing?.let { exchangePriorityTier(it.exchange) } ?: -1
                    val candidateTier = exchangePriorityTier(exUpper)
                    val sameTierHigherCap = candidateTier == existingTier && quote.marketCap > (existing?.marketCap ?: 0.0)
                    if (existing == null ||
                        (matchesPref && !existingMatchesPref) ||
                        (!existingMatchesPref && (preferIndia || preferBinance)) ||
                        (!existingMatchesPref && !matchesPref && (candidateTier > existingTier || sameTierHigherCap))
                    ) {
                        collected[symUpper] = quote
                    }
                }
            }
        }

        collected.values
            .distinctBy { "${it.exchange.uppercase()}:${it.symbol.uppercase()}" }
    }

    suspend fun fetchTopMarketLeaders(limit: Int = 14): List<TradingViewQuote> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("filter", JSONArray().apply {
                put(JSONObject().apply {
                    put("left", "type")
                    put("operation", "in_range")
                    put("right", JSONArray(listOf("stock", "dr", "fund")))
                })
                put(JSONObject().apply {
                    put("left", "market_cap_basic")
                    put("operation", "greater")
                    put("right", 25_000_000_000.0)
                })
            })
            put("options", JSONObject().apply { put("lang", "en") })
            put("columns", JSONArray(requestedColumns))
            put("sort", JSONObject().apply {
                put("sortBy", "volume")
                put("sortOrder", "desc")
            })
            put("range", JSONArray(listOf(0, limit)))
        }
        postScanner("america", payload, forcedAssetClass = AssetClass.STOCKS)
    }

    suspend fun fetchIndiaMarketLeaders(limit: Int = 14): List<TradingViewQuote> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("filter", JSONArray().apply {
                put(JSONObject().apply {
                    put("left", "exchange")
                    put("operation", "equal")
                    put("right", "NSE")
                })
                put(JSONObject().apply {
                    put("left", "type")
                    put("operation", "in_range")
                    put("right", JSONArray(listOf("stock", "dr")))
                })
                put(JSONObject().apply {
                    put("left", "market_cap_basic")
                    put("operation", "greater")
                    put("right", 50_000_000_000.0)
                })
            })
            put("options", JSONObject().apply { put("lang", "en") })
            put("columns", JSONArray(requestedColumns))
            put("sort", JSONObject().apply {
                put("sortBy", "volume")
                put("sortOrder", "desc")
            })
            put("range", JSONArray(listOf(0, limit)))
        }
        postScanner("india", payload, forcedAssetClass = AssetClass.STOCKS)
    }

    suspend fun fetchCryptoLeaders(): List<TradingViewQuote> = withContext(Dispatchers.IO) {
        val tickers = listOf(
            "BINANCE:BTCUSDT", "BINANCE:ETHUSDT", "BINANCE:SOLUSDT", "BINANCE:XRPUSDT",
            "BINANCE:BNBUSDT", "BINANCE:DOGEUSDT", "BINANCE:ADAUSDT", "BINANCE:AVAXUSDT",
            "BINANCE:LINKUSDT", "BINANCE:SUIUSDT", "BINANCE:TONUSDT", "BINANCE:LTCUSDT"
        )
        fetchExactTickers("crypto", tickers, forcedAssetClass = AssetClass.CRYPTO)
            .ifEmpty { fetchExactTickers("global", tickers, forcedAssetClass = AssetClass.CRYPTO) }
    }

    suspend fun fetchForexLeaders(): List<TradingViewQuote> = withContext(Dispatchers.IO) {
        val tickers = listOf(
            "FX:EURUSD", "FX:GBPUSD", "FX:USDJPY", "FX_IDC:USDINR",
            "FX:AUDUSD", "FX:USDCAD", "FX:USDCHF", "FX:NZDUSD",
            "FX:EURJPY", "FX:GBPJPY", "FX:EURGBP"
        )
        fetchExactTickers("forex", tickers, forcedAssetClass = AssetClass.FOREX)
            .ifEmpty { fetchExactTickers("global", tickers, forcedAssetClass = AssetClass.FOREX) }
    }

    suspend fun fetchCommodityLeaders(): List<TradingViewQuote> = withContext(Dispatchers.IO) {
        val tickers = listOf(
            "OANDA:XAUUSD", "OANDA:XAGUSD", "TVC:USOIL", "TVC:UKOIL",
            "OANDA:NATGASUSD", "TVC:GOLD", "TVC:SILVER", "OANDA:XCUUSD"
        )
        fetchExactTickers("cfd", tickers, forcedAssetClass = AssetClass.COMMODITIES)
            .ifEmpty { fetchExactTickers("global", tickers, forcedAssetClass = AssetClass.COMMODITIES) }
            .distinctBy { it.symbol.uppercase() }
    }

    suspend fun fetchFuturesLeaders(): List<TradingViewQuote> = withContext(Dispatchers.IO) {
        val tickers = listOf(
            "CME_MINI:ES1!", "CME_MINI:NQ1!", "CBOT_MINI:YM1!", "CME_MINI:RTY1!",
            "COMEX:GC1!", "COMEX:SI1!", "NYMEX:CL1!", "NYMEX:NG1!",
            "COMEX:HG1!", "CBOT:ZB1!", "CBOT:ZC1!", "MCX:GOLD1!"
        )
        fetchExactTickers("futures", tickers, forcedAssetClass = AssetClass.FUTURES)
            .ifEmpty { fetchExactTickers("global", tickers, forcedAssetClass = AssetClass.FUTURES) }
    }

    suspend fun fetchIndicesLeaders(): List<TradingViewQuote> = withContext(Dispatchers.IO) {
        val cfdTickers = listOf(
            "SP:SPX", "NASDAQ:NDX", "DJ:DJI", "TVC:VIX", "TVC:DXY",
            "TVC:UKX", "XETR:DAX", "TVC:NI225"
        )
        val indiaTickers = listOf("NSE:NIFTY", "NSE:BANKNIFTY", "BSE:SENSEX")
        coroutineScope {
            val gDef = async {
                runCatching { fetchExactTickers("global", cfdTickers, forcedAssetClass = AssetClass.INDICES) }
                    .getOrDefault(emptyList())
            }
            val iDef = async {
                runCatching { fetchExactTickers("india", indiaTickers, forcedAssetClass = AssetClass.INDICES) }
                    .getOrDefault(emptyList())
            }
            (iDef.await() + gDef.await()).distinctBy { "${it.exchange}:${it.symbol}" }
        }
    }

    suspend fun searchSymbols(
        query: String,
        assetFilter: AssetClass? = null
    ): List<SymbolSearchResult> = withContext(Dispatchers.IO) {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        val searchTypeParam = when (assetFilter) {
            AssetClass.STOCKS -> "&search_type=stocks"
            AssetClass.CRYPTO -> "&search_type=crypto"
            AssetClass.FOREX -> "&search_type=forex"
            AssetClass.FUTURES -> "&search_type=futures"
            AssetClass.COMMODITIES -> "&search_type=cfd"
            AssetClass.INDICES -> "&search_type=index"
            null -> "" // Universal search across Stocks, Crypto, Forex, Futures, Commodities, Indices, Funds, Bonds
        }
        val url = "https://symbol-search.tradingview.com/symbol_search/v3/?text=$encoded&hl=1&exchange=&lang=en${searchTypeParam}&domain=production"

        val request = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) TradeWing/1.0")
            .header("Origin", "https://www.tradingview.com")
            .header("Referer", "https://www.tradingview.com/")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("TradingView symbol search HTTP ${response.code}")
            }
            val body = response.body?.string() ?: return@withContext emptyList()
            val root = JSONObject(body)
            val symbolsArray = root.optJSONArray("symbols") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until symbolsArray.length()) {
                    val obj = symbolsArray.optJSONObject(i) ?: continue
                    val rawSym = obj.optString("symbol").replace(Regex("<[^>]*>"), "").trim()
                    val exchange = obj.optString("exchange").replace(Regex("<[^>]*>"), "").trim()
                    val desc = obj.optString("description").replace(Regex("<[^>]*>"), "").trim()
                    val type = obj.optString("type").trim()
                    if (rawSym.isNotBlank()) {
                        val ac = detectAssetClass(rawSym, exchange, tvType = type, sector = desc)
                        val ticker = if (exchange.isNotBlank()) "$exchange:$rawSym" else rawSym
                        add(
                            SymbolSearchResult(
                                symbol = rawSym,
                                exchange = exchange,
                                description = desc.ifBlank { rawSym },
                                type = type.ifBlank { ac.shortBadge.lowercase() },
                                assetClass = ac,
                                tvTicker = ticker
                            )
                        )
                    }
                }
            }
                .filter { hit -> assetFilter == null || hit.assetClass == assetFilter }
                .sortedWith(
                    compareByDescending<SymbolSearchResult> { exchangePriorityTier(it.exchange) }
                        .thenByDescending { it.symbol.equals(query.trim(), ignoreCase = true) }
                )
                .distinctBy { "${it.exchange}:${it.symbol}" }
                .take(32)
        }
    }

    private fun fetchExactTickers(
        region: String,
        tickers: List<String>,
        forcedAssetClass: AssetClass? = null
    ): List<TradingViewQuote> {
        if (tickers.isEmpty()) return emptyList()
        val payload = JSONObject().apply {
            put("symbols", JSONObject().apply {
                put("tickers", JSONArray(tickers))
                put("query", JSONObject().apply { put("types", JSONArray()) })
            })
            put("columns", JSONArray(requestedColumns))
        }
        return postScanner(region, payload, forcedAssetClass)
    }

    private fun postScanner(
        region: String,
        payload: JSONObject,
        forcedAssetClass: AssetClass? = null
    ): List<TradingViewQuote> {
        val request = Request.Builder()
            .url("https://scanner.tradingview.com/$region/scan")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) TradeWing/1.0")
            .header("Origin", "https://www.tradingview.com")
            .header("Referer", "https://www.tradingview.com/")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("TradingView $region scanner returned HTTP ${response.code}")
            }
            val body = response.body?.string()
                ?: throw IllegalStateException("Empty TradingView $region scanner response")
            return parseScannerResponse(body, forcedAssetClass)
        }
    }

    private fun parseScannerResponse(
        rawJson: String,
        forcedAssetClass: AssetClass? = null
    ): List<TradingViewQuote> {
        val root = JSONObject(rawJson)
        val dataArray = root.optJSONArray("data") ?: return emptyList()
        val quotes = mutableListOf<TradingViewQuote>()

        for (i in 0 until dataArray.length()) {
            val item = dataArray.optJSONObject(i) ?: continue
            val itemTicker = item.optString("s").trim()
            val d = item.optJSONArray("d") ?: continue
            if (d.length() < 10) continue

            val symbol = d.optString(0).trim().ifBlank { itemTicker.substringAfter(':') }
            val exchange = d.optString(1).trim().ifBlank { itemTicker.substringBefore(':', "") }
            val description = d.optString(2).trim().ifBlank { symbol }
            val rawSector = d.optString(3).trim()
            val close = d.optDoubleOrNull(4) ?: continue
            val changePct = d.optDoubleOrNull(5) ?: 0.0
            val volume = d.optDoubleOrNull(6)?.toLong() ?: 0L
            val avgVol = d.optDoubleOrNull(7)?.toLong() ?: 0L
            val marketCap = d.optDoubleOrNull(8) ?: 0.0
            val recAll = d.optDoubleOrNull(9) ?: 0.0
            val recMa = d.optDoubleOrNull(10) ?: 0.0
            val recOsc = d.optDoubleOrNull(11) ?: 0.0
            val rsi = d.optDoubleOrNull(12)
            val macd = d.optDoubleOrNull(13)
            val macdSig = d.optDoubleOrNull(14)
            val ema20 = d.optDoubleOrNull(15)
            val sma50 = d.optDoubleOrNull(16)
            val sma200 = d.optDoubleOrNull(17)
            val adx = d.optDoubleOrNull(18)
            val atr = d.optDoubleOrNull(19)
            val high52w = d.optDoubleOrNull(20)
            val low52w = d.optDoubleOrNull(21)
            val tvType = if (d.length() > 22) d.optString(22).trim() else ""

            val resolvedClass = forcedAssetClass ?: detectAssetClass(symbol, exchange, tvType, rawSector)
            val sector = rawSector.ifBlank { resolvedClass.label }
            val canonicalTicker = itemTicker.ifBlank { toCanonicalTvTicker(symbol, exchange, resolvedClass) }

            val volBoost = if (avgVol > 0 && volume > avgVol * 1.25) (if (changePct >= 0) 8.0 else -8.0) else 0.0
            val rawSentiment = (recAll * 60.0 + changePct * 4.5 + volBoost).coerceIn(-100.0, 100.0)
            val sentimentScore = rawSentiment.roundToInt()
            val sentimentLabel = when {
                sentimentScore >= 45 -> "Strongly Bullish"
                sentimentScore >= 15 -> "Bullish"
                sentimentScore <= -45 -> "Strongly Bearish"
                sentimentScore <= -15 -> "Bearish"
                else -> "Neutral"
            }

            quotes.add(
                TradingViewQuote(
                    symbol = symbol,
                    exchange = exchange,
                    companyName = description,
                    sector = sector,
                    price = close,
                    changePct = changePct,
                    volume = volume,
                    avgVolume10d = avgVol,
                    marketCap = marketCap,
                    tvRecommendAll = recAll,
                    tvRecommendMa = recMa,
                    tvRecommendOsc = recOsc,
                    tvRsi = rsi,
                    tvMacd = macd,
                    tvMacdSignal = macdSig,
                    tvEma20 = ema20,
                    tvSma50 = sma50,
                    tvSma200 = sma200,
                    tvAdx = adx,
                    tvAtr = atr,
                    high52w = high52w,
                    low52w = low52w,
                    sentimentScore = sentimentScore,
                    sentimentLabel = sentimentLabel,
                    assetClass = resolvedClass,
                    tvTicker = canonicalTicker
                )
            )
        }
        return quotes
    }

    private fun JSONArray.optDoubleOrNull(index: Int): Double? {
        if (index >= length() || isNull(index)) return null
        val value = optDouble(index)
        return if (value.isNaN() || value.isInfinite()) null else value
    }

    companion object {
        private const val TAG = "TradingViewApi"

        private val PRIMARY_EXCHANGES = setOf(
            "NASDAQ", "NYSE", "AMEX", "NSE", "BSE", "BINANCE", "FX", "FX_IDC", "OANDA",
            "CME_MINI", "COMEX", "NYMEX", "CBOT", "TVC", "MCX", "SP", "DJ"
        )
        private val SECONDARY_MAJOR_EXCHANGES = setOf(
            "LSE", "XETR", "EURONEXT", "TSX", "ASX", "TSE", "HKEX", "COINBASE",
            "BYBIT", "OKX", "SIX", "SGX", "KRX"
        )

        fun exchangePriorityTier(exchange: String): Int = when (exchange.trim().uppercase()) {
            in PRIMARY_EXCHANGES -> 2
            in SECONDARY_MAJOR_EXCHANGES -> 1
            else -> 0
        }
    }
}
