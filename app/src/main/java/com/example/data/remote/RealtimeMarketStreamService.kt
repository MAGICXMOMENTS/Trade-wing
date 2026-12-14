package com.example.data.remote

import android.util.Log
import com.example.data.model.AssetClass
import com.example.data.model.ChartTimeframe
import com.example.data.model.OhlcvBar
import com.example.data.model.RealtimeTickUpdate
import com.example.data.model.candleDurationSeconds
import com.example.data.model.detectAssetClass
import com.example.data.model.isExchangeMarketOpen
import com.example.data.model.toCanonicalTvTicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class RealtimeMarketStreamService(private val client: OkHttpClient) {

    suspend fun fetchBinanceHistorical(
        symbol: String,
        exchange: String = "",
        timeframe: ChartTimeframe
    ): HistoricalChartPayload? = withContext(Dispatchers.IO) {
        val pair = toBinancePair(symbol, exchange) ?: return@withContext null
        val interval = binanceInterval(timeframe)
        val limit = requestedBarCount(timeframe).coerceIn(40, 500)

        val klineUrl = "https://api.binance.com/api/v3/klines?symbol=$pair&interval=$interval&limit=$limit"
        val tickerUrl = "https://api.binance.com/api/v3/ticker/24hr?symbol=$pair"

        val klineReq = Request.Builder().url(klineUrl).get().build()
        val rawBars = client.newCall(klineReq).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val body = resp.body?.string() ?: return@withContext null
            val arr = JSONArray(body)
            buildList {
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONArray(i) ?: continue
                    if (row.length() < 6) continue
                    val tsSec = row.optLong(0, 0L) / 1000L
                    val open = row.optString(1).toDoubleOrNull() ?: continue
                    val high = row.optString(2).toDoubleOrNull() ?: continue
                    val low = row.optString(3).toDoubleOrNull() ?: continue
                    val close = row.optString(4).toDoubleOrNull() ?: continue
                    val vol = row.optString(5).toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
                    if (tsSec > 0L && open > 0.0 && close > 0.0) {
                        add(
                            OhlcvBar(
                                timestampSec = tsSec,
                                open = open,
                                high = maxOf(high, open, close),
                                low = minOf(low, open, close),
                                close = close,
                                volume = vol
                            )
                        )
                    }
                }
            }
        }

        if (rawBars.size < 5) return@withContext null

        val assetClass = detectAssetClass(symbol, exchange)
        val filteredBars = filterBarsForTimeframe(rawBars, timeframe, assetClass)
        if (filteredBars.isEmpty()) return@withContext null

        var livePrice = filteredBars.last().close
        var prevClose = if (filteredBars.size >= 2) filteredBars[filteredBars.lastIndex - 1].close else filteredBars.first().open
        try {
            val tickerReq = Request.Builder().url(tickerUrl).get().build()
            client.newCall(tickerReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val lastP = json.optString("lastPrice").toDoubleOrNull()
                    val openP = json.optString("openPrice").toDoubleOrNull()
                    val chgPct = json.optString("priceChangePercent").toDoubleOrNull()
                    if (lastP != null && lastP > 0.0) livePrice = lastP
                    if (chgPct != null && abs(chgPct) < 99.0) {
                        prevClose = livePrice / (1.0 + chgPct / 100.0)
                    } else if (openP != null && openP > 0.0) {
                        prevClose = openP
                    }
                }
            }
        } catch (_: Exception) {
        }

        HistoricalChartPayload(
            symbol = symbol.trim().uppercase().substringAfter(':'),
            regularMarketPrice = livePrice,
            previousClose = prevClose,
            companyName = "${pair.removeSuffix("USDT").removeSuffix("USDC")} / Tether",
            exchangeName = exchange.ifBlank { "BINANCE" }.uppercase(),
            bars = filteredBars,
            exchangeTimezoneName = "UTC"
        )
    }

    suspend fun fetchTradingViewHistorical(
        tvTicker: String,
        displaySymbol: String,
        exchange: String,
        timeframe: ChartTimeframe,
        timeoutMs: Long = 4_200L,
        resolutionOverride: String? = null
    ): HistoricalChartPayload? = withContext(Dispatchers.IO) {
        if (tvTicker.isBlank() || !tvTicker.contains(':')) return@withContext null

        val resolution = resolutionOverride ?: tvResolution(timeframe)
        val barCount = if (resolutionOverride != null) 480 else requestedBarCount(timeframe)
        val assetClass = detectAssetClass(displaySymbol, exchange.ifBlank { tvTicker.substringBefore(':') })

        val primary = fetchTradingViewSingleResolution(
            tvTicker = tvTicker,
            displaySymbol = displaySymbol,
            exchange = exchange,
            assetClass = assetClass,
            timeframe = timeframe,
            resolution = resolution,
            barCount = barCount,
            timeoutMs = timeoutMs
        )

        if (resolutionOverride == null && timeframe == ChartTimeframe.MAX && primary != null && primary.bars.size < 12) {
            val weekly = fetchTradingViewSingleResolution(
                tvTicker = tvTicker,
                displaySymbol = displaySymbol,
                exchange = exchange,
                assetClass = assetClass,
                timeframe = timeframe,
                resolution = "1W",
                barCount = 480,
                timeoutMs = timeoutMs
            )
            if (weekly != null && weekly.bars.size > primary.bars.size) {
                if (weekly.bars.size >= 8) return@withContext weekly
                val daily = fetchTradingViewSingleResolution(
                    tvTicker = tvTicker,
                    displaySymbol = displaySymbol,
                    exchange = exchange,
                    assetClass = assetClass,
                    timeframe = timeframe,
                    resolution = "1D",
                    barCount = 480,
                    timeoutMs = timeoutMs
                )
                return@withContext if (daily != null && daily.bars.size > weekly.bars.size) daily else weekly
            }
        }
        primary
    }

    private suspend fun fetchTradingViewSingleResolution(
        tvTicker: String,
        displaySymbol: String,
        exchange: String,
        assetClass: AssetClass,
        timeframe: ChartTimeframe,
        resolution: String,
        barCount: Int,
        timeoutMs: Long
    ): HistoricalChartPayload? = coroutineScope {
        val wsRef = AtomicReference<WebSocket?>(null)
        val barsMap = LinkedHashMap<Long, OhlcvBar>()
        val quoteLastPrice = AtomicReference<Double?>(null)
        val quotePrevClose = AtomicReference<Double?>(null)
        val quoteChangePct = AtomicReference<Double?>(null)
        val quoteDesc = AtomicReference<String?>(null)
        val quoteEx = AtomicReference<String?>(null)
        val resolvedTimezone = AtomicReference("")
        val resolvedExchange = AtomicReference("")
        val resolvedDesc = AtomicReference("")
        val done = AtomicBoolean(false)

        val result = suspendCancellableCoroutine<HistoricalChartPayload?> { cont ->
            val sessionSuffix = UUID.randomUUID().toString().replace("-", "").take(10)
            val chartSession = "cs_$sessionSuffix"
            val quoteSession = "qs_$sessionSuffix"
            val retriedPlainSpec = AtomicBoolean(false)
            val currentSymbolRef = AtomicReference("sds_sym_1")
            val currentSeriesRef = AtomicReference("sds_1")

            fun finish(payload: HistoricalChartPayload?, wsToClose: WebSocket? = wsRef.get()) {
                if (done.compareAndSet(false, true)) {
                    runCatching { wsToClose?.close(1000, "done") }
                    if (cont.isActive) cont.resume(payload)
                }
            }

            fun completeFromBars(wsToClose: WebSocket? = wsRef.get()) {
                val sorted = synchronized(barsMap) {
                    if (barsMap.isEmpty()) emptyList() else barsMap.values.sortedBy { it.timestampSec }
                }
                if (sorted.isEmpty()) {
                    finish(null, wsToClose)
                    return
                }
                val liveP = quoteLastPrice.get() ?: sorted.last().close
                val prevC = quotePrevClose.get()
                    ?: quoteChangePct.get()?.let { chg ->
                        if (abs(chg) < 95.0) liveP / (1.0 + chg / 100.0) else null
                    }
                    ?: sorted.first().open
                val aggregated = if (timeframe.aggregateGroupSize > 1 && resolution != "240") {
                    YahooFinanceApiService.aggregateBars(sorted, timeframe.aggregateGroupSize)
                } else {
                    sorted
                }
                val cleanBars = filterBarsForTimeframe(aggregated, timeframe, assetClass)
                val resolvedEx = (resolvedExchange.get().ifBlank { quoteEx.get().orEmpty() }
                    .ifBlank { exchange }
                    .ifBlank { tvTicker.substringBefore(':') }).uppercase()
                val resolvedName = resolvedDesc.get().ifBlank { quoteDesc.get().orEmpty() }.ifBlank { displaySymbol }
                finish(
                    HistoricalChartPayload(
                        symbol = displaySymbol.trim().uppercase().substringAfter(':'),
                        regularMarketPrice = liveP,
                        previousClose = prevC,
                        companyName = resolvedName,
                        exchangeName = resolvedEx,
                        bars = cleanBars,
                        exchangeTimezoneName = resolvedTimezone.get()
                    ),
                    wsToClose
                )
            }

            val timeoutJob = launch {
                delay(timeoutMs)
                if (!done.get()) {
                    val hasEnough = synchronized(barsMap) { barsMap.size >= 2 }
                    if (hasEnough) {
                        completeFromBars(wsRef.get())
                    } else {
                        finish(null, wsRef.get())
                    }
                }
            }

            val request = Request.Builder()
                .url(TV_WS_URL)
                .header("Origin", "https://www.tradingview.com")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                .build()

            val ws = client.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (done.get()) return
                    webSocket.send(frameTvMethod("set_auth_token", JSONArray().put("unauthorized_user_token")))
                    webSocket.send(frameTvMethod("chart_create_session", JSONArray().put(chartSession).put("")))
                    webSocket.send(frameTvMethod("quote_create_session", JSONArray().put(quoteSession)))
                    webSocket.send(frameTvMethod("quote_add_symbols", JSONArray().put(quoteSession).put(tvTicker)))
                    // Use TradingView's standard primary regular trading session (splits adjusted, no extended-hours distortion)
                    val resolveSpec = "={\"symbol\":\"$tvTicker\",\"adjustment\":\"splits\"}"
                    webSocket.send(
                        frameTvMethod(
                            "resolve_symbol",
                            JSONArray().put(chartSession).put(currentSymbolRef.get()).put(resolveSpec)
                        )
                    )
                    webSocket.send(
                        frameTvMethod(
                            "create_series",
                            JSONArray()
                                .put(chartSession)
                                .put(currentSeriesRef.get())
                                .put("s1")
                                .put(currentSymbolRef.get())
                                .put(resolution)
                                .put(barCount)
                        )
                    )
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (done.get()) return
                    for (packet in parseTvPackets(text)) {
                        if (packet.startsWith("~h~")) {
                            webSocket.send(frameRawTvPacket(packet))
                            continue
                        }
                        if (!packet.startsWith("{")) continue
                        val json = try {
                            JSONObject(packet)
                        } catch (_: Exception) {
                            continue
                        }
                        val m = json.optString("m")
                        val p = json.optJSONArray("p") ?: continue
                        when (m) {
                            "symbol_resolved" -> {
                                val meta = p.optJSONObject(2) ?: continue
                                meta.optString("timezone").takeIf { it.isNotBlank() }?.let { tz ->
                                    resolvedTimezone.set(if (tz.equals("Etc/UTC", ignoreCase = true)) "UTC" else tz)
                                }
                                meta.optString("exchange").takeIf { it.isNotBlank() }?.let { resolvedExchange.set(it) }
                                meta.optString("description").takeIf { it.isNotBlank() }?.let { resolvedDesc.set(it) }
                            }
                            "qsd" -> {
                                val data = p.optJSONObject(1) ?: continue
                                val v = data.optJSONObject("v") ?: continue
                                v.optDouble("lp").takeIf { it.isFinite() && it > 0.0 }?.let { quoteLastPrice.set(it) }
                                v.optDouble("prev_close_price").takeIf { it.isFinite() && it > 0.0 }?.let { quotePrevClose.set(it) }
                                v.optDouble("chp").takeIf { it.isFinite() }?.let { quoteChangePct.set(it) }
                                v.optString("description").takeIf { it.isNotBlank() }?.let { quoteDesc.set(it) }
                                v.optString("exchange").takeIf { it.isNotBlank() }?.let { quoteEx.set(it) }
                            }
                            "timescale_update", "du" -> {
                                val obj = p.optJSONObject(1) ?: continue
                                val series = obj.optJSONObject(currentSeriesRef.get())
                                    ?: obj.optJSONObject("sds_1")
                                    ?: continue
                                val sArr = series.optJSONArray("s") ?: continue
                                synchronized(barsMap) {
                                    extractTvBarsInto(sArr, barsMap)
                                }
                            }
                            "series_completed" -> {
                                timeoutJob.cancel()
                                val hasAny = synchronized(barsMap) { barsMap.isNotEmpty() }
                                if (hasAny) {
                                    completeFromBars(webSocket)
                                } else {
                                    finish(null, webSocket)
                                }
                            }
                            "symbol_error", "series_error" -> {
                                if (retriedPlainSpec.compareAndSet(false, true)) {
                                    val nextSymRef = "sds_sym_2"
                                    val nextSeriesRef = "sds_2"
                                    currentSymbolRef.set(nextSymRef)
                                    currentSeriesRef.set(nextSeriesRef)
                                    webSocket.send(
                                        frameTvMethod(
                                            "resolve_symbol",
                                            JSONArray().put(chartSession).put(nextSymRef).put(tvTicker)
                                        )
                                    )
                                    webSocket.send(
                                        frameTvMethod(
                                            "create_series",
                                            JSONArray()
                                                .put(chartSession)
                                                .put(nextSeriesRef)
                                                .put("s2")
                                                .put(nextSymRef)
                                                .put(resolution)
                                                .put(barCount)
                                        )
                                    )
                                } else {
                                    timeoutJob.cancel()
                                    val hasFallbackBars = synchronized(barsMap) { barsMap.size >= 2 }
                                    if (hasFallbackBars) {
                                        completeFromBars(webSocket)
                                    } else {
                                        finish(null, webSocket)
                                    }
                                }
                            }
                        }
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    Log.d(TAG, "TV historical WS failure ($tvTicker): ${t.message}")
                    timeoutJob.cancel()
                    val hasEnough = synchronized(barsMap) { barsMap.size >= 2 }
                    if (hasEnough) completeFromBars(webSocket) else finish(null, webSocket)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    timeoutJob.cancel()
                    val hasEnough = synchronized(barsMap) { barsMap.size >= 2 }
                    if (hasEnough) completeFromBars(webSocket) else finish(null, webSocket)
                }
            })
            wsRef.set(ws)

            cont.invokeOnCancellation {
                timeoutJob.cancel()
                ws.cancel()
            }
        }
        result
    }

    fun observeRealtimeTicks(
        symbol: String,
        exchange: String,
        tvTicker: String,
        timeframe: ChartTimeframe,
        fallbackQuotePoll: suspend (symbol: String, exchange: String) -> RealtimeTickUpdate?
    ): Flow<RealtimeTickUpdate> = callbackFlow {
        val assetClass = detectAssetClass(symbol, exchange)
        val resolvedTvTicker = tvTicker.ifBlank { toCanonicalTvTicker(symbol, exchange, assetClass) }
        val binancePair = if (assetClass == AssetClass.CRYPTO) toBinancePair(symbol, exchange) else null

        val activeWsRef = AtomicReference<WebSocket?>(null)
        val closedByCollector = AtomicBoolean(false)
        val isWsOpen = AtomicBoolean(false)
        val needsReconnect = AtomicBoolean(false)
        val preferTvFallback = AtomicBoolean(false)
        val lastWsDataMs = AtomicLong(0L)
        val lastWsInboundMs = AtomicLong(0L)
        val lastConnectAttemptMs = AtomicLong(0L)
        val reconnectAttempts = AtomicInteger(0)

        fun closeCurrentWs() {
            isWsOpen.set(false)
            activeWsRef.getAndSet(null)?.let { old ->
                runCatching { old.close(1000, "recycle") }
                runCatching { old.cancel() }
            }
        }

        fun openTradingViewWs() {
            if (closedByCollector.get() || resolvedTvTicker.isBlank() || !resolvedTvTicker.contains(':')) return
            closeCurrentWs()
            lastConnectAttemptMs.set(System.currentTimeMillis())

            val suffix = UUID.randomUUID().toString().replace("-", "").take(10)
            val csId = "cs_$suffix"
            val qsId = "qs_$suffix"
            val tvRes = tvResolution(timeframe)
            val useSplitSpecFirst = assetClass == AssetClass.STOCKS || assetClass == AssetClass.INDICES

            val req = Request.Builder()
                .url(TV_WS_URL)
                .header("Origin", "https://www.tradingview.com")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                .build()

            var latestPrice = 0.0
            var latestChg: Double? = null
            var latestVol: Long? = null
            var retriedPlainSymbol = false
            var currentSymbolRef = "sds_sym_1"
            var currentSeriesRef = "sds_1"

            val createdWs = client.newWebSocket(req, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (closedByCollector.get() || activeWsRef.get() !== webSocket) return
                    isWsOpen.set(true)
                    needsReconnect.set(false)
                    reconnectAttempts.set(0)
                    lastWsInboundMs.set(System.currentTimeMillis())

                    webSocket.send(frameTvMethod("set_auth_token", JSONArray().put("unauthorized_user_token")))
                    webSocket.send(frameTvMethod("quote_create_session", JSONArray().put(qsId)))
                    webSocket.send(frameTvMethod("quote_add_symbols", JSONArray().put(qsId).put(resolvedTvTicker)))
                    webSocket.send(frameTvMethod("chart_create_session", JSONArray().put(csId).put("")))
                    val resolveSpec = if (useSplitSpecFirst) {
                        "={\"symbol\":\"$resolvedTvTicker\",\"adjustment\":\"splits\"}"
                    } else {
                        resolvedTvTicker
                    }
                    webSocket.send(
                        frameTvMethod(
                            "resolve_symbol",
                            JSONArray().put(csId).put(currentSymbolRef).put(resolveSpec)
                        )
                    )
                    webSocket.send(
                        frameTvMethod(
                            "create_series",
                            JSONArray().put(csId).put(currentSeriesRef).put("s1").put(currentSymbolRef).put(tvRes).put(5)
                        )
                    )
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (closedByCollector.get() || activeWsRef.get() !== webSocket) return
                    val nowMsg = System.currentTimeMillis()
                    lastWsInboundMs.set(nowMsg)

                    for (packet in parseTvPackets(text)) {
                        if (packet.startsWith("~h~")) {
                            webSocket.send(frameRawTvPacket(packet))
                            continue
                        }
                        if (!packet.startsWith("{")) continue
                        val json = try {
                            JSONObject(packet)
                        } catch (_: Exception) {
                            continue
                        }
                        val m = json.optString("m")
                        val p = json.optJSONArray("p") ?: continue
                        when (m) {
                            "qsd" -> {
                                val data = p.optJSONObject(1) ?: continue
                                val v = data.optJSONObject("v") ?: continue
                                val lp = v.optDouble("lp").takeIf { it.isFinite() && it > 0.0 }
                                val chp = v.optDouble("chp").takeIf { it.isFinite() }
                                val vol = v.optDouble("volume").takeIf { it.isFinite() && it >= 0.0 }?.toLong()
                                if (lp != null) latestPrice = lp
                                if (chp != null) latestChg = chp
                                if (vol != null) latestVol = vol
                                if (lp != null) {
                                    val emitTs = System.currentTimeMillis()
                                    lastWsDataMs.set(emitTs)
                                    trySend(
                                        RealtimeTickUpdate(
                                            symbol = symbol,
                                            exchange = exchange,
                                            tvTicker = resolvedTvTicker,
                                            price = lp,
                                            changePct = latestChg,
                                            bar = null,
                                            volume = latestVol,
                                            timestampMs = emitTs,
                                            source = "TV-WS"
                                        )
                                    )
                                }
                            }
                            "du", "timescale_update" -> {
                                val obj = p.optJSONObject(1) ?: continue
                                val sds = obj.optJSONObject(currentSeriesRef)
                                    ?: obj.optJSONObject("sds_1")
                                    ?: continue
                                val arr = sds.optJSONArray("s") ?: continue
                                val bars = LinkedHashMap<Long, OhlcvBar>()
                                extractTvBarsInto(arr, bars)
                                val lastBar = bars.values.maxByOrNull { it.timestampSec } ?: continue
                                latestPrice = lastBar.close
                                val emitTs = System.currentTimeMillis()
                                lastWsDataMs.set(emitTs)
                                trySend(
                                    RealtimeTickUpdate(
                                        symbol = symbol,
                                        exchange = exchange,
                                        tvTicker = resolvedTvTicker,
                                        price = lastBar.close,
                                        changePct = latestChg,
                                        bar = lastBar,
                                        volume = latestVol ?: lastBar.volume,
                                        timestampMs = emitTs,
                                        source = "TV-WS"
                                    )
                                )
                            }
                            "symbol_error", "series_error" -> {
                                if (!retriedPlainSymbol && useSplitSpecFirst) {
                                    retriedPlainSymbol = true
                                    currentSymbolRef = "sds_sym_2"
                                    currentSeriesRef = "sds_2"
                                    webSocket.send(
                                        frameTvMethod(
                                            "resolve_symbol",
                                            JSONArray().put(csId).put(currentSymbolRef).put(resolvedTvTicker)
                                        )
                                    )
                                    webSocket.send(
                                        frameTvMethod(
                                            "create_series",
                                            JSONArray().put(csId).put(currentSeriesRef).put("s2").put(currentSymbolRef).put(tvRes).put(5)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    if (activeWsRef.get() !== webSocket) return
                    isWsOpen.set(false)
                    runCatching { webSocket.close(1000, null) }
                    if (!closedByCollector.get()) needsReconnect.set(true)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (activeWsRef.get() !== webSocket) return
                    isWsOpen.set(false)
                    if (!closedByCollector.get()) needsReconnect.set(true)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (activeWsRef.get() !== webSocket) return
                    Log.d(TAG, "TV realtime WS failure ($resolvedTvTicker): ${t.message}")
                    isWsOpen.set(false)
                    if (!closedByCollector.get()) needsReconnect.set(true)
                }
            })
            activeWsRef.set(createdWs)
        }

        fun openBinanceWs() {
            val pair = binancePair ?: return
            if (closedByCollector.get()) return
            closeCurrentWs()
            lastConnectAttemptMs.set(System.currentTimeMillis())

            val interval = binanceInterval(timeframe)
            val wsUrl = "wss://stream.binance.com:9443/ws/${pair.lowercase(Locale.US)}@kline_$interval"
            val req = Request.Builder().url(wsUrl).build()

            val createdWs = client.newWebSocket(req, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (closedByCollector.get() || activeWsRef.get() !== webSocket) return
                    isWsOpen.set(true)
                    needsReconnect.set(false)
                    reconnectAttempts.set(0)
                    lastWsInboundMs.set(System.currentTimeMillis())
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (closedByCollector.get() || activeWsRef.get() !== webSocket) return
                    try {
                        val root = JSONObject(text)
                        val k = root.optJSONObject("k") ?: return
                        val tsSec = k.optLong("t", 0L) / 1000L
                        val o = k.optString("o").toDoubleOrNull() ?: return
                        val h = k.optString("h").toDoubleOrNull() ?: return
                        val l = k.optString("l").toDoubleOrNull() ?: return
                        val c = k.optString("c").toDoubleOrNull() ?: return
                        val v = k.optString("v").toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
                        if (tsSec > 0L && c > 0.0) {
                            val emitTs = System.currentTimeMillis()
                            lastWsInboundMs.set(emitTs)
                            lastWsDataMs.set(emitTs)
                            reconnectAttempts.set(0)
                            trySend(
                                RealtimeTickUpdate(
                                    symbol = symbol,
                                    exchange = exchange.ifBlank { "BINANCE" },
                                    tvTicker = resolvedTvTicker,
                                    price = c,
                                    changePct = null,
                                    bar = OhlcvBar(tsSec, o, maxOf(h, o, c), minOf(l, o, c), c, v),
                                    volume = v,
                                    timestampMs = emitTs,
                                    source = "BINANCE-WS"
                                )
                            )
                        }
                    } catch (_: Exception) {
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    if (activeWsRef.get() !== webSocket) return
                    isWsOpen.set(false)
                    runCatching { webSocket.close(1000, null) }
                    if (!closedByCollector.get()) needsReconnect.set(true)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (activeWsRef.get() !== webSocket) return
                    isWsOpen.set(false)
                    if (!closedByCollector.get()) needsReconnect.set(true)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (activeWsRef.get() !== webSocket) return
                    Log.d(TAG, "Binance WS error ($pair): ${t.message}")
                    isWsOpen.set(false)
                    if (!closedByCollector.get()) {
                        if (reconnectAttempts.get() >= 1) {
                            preferTvFallback.set(true)
                        }
                        needsReconnect.set(true)
                    }
                }
            })
            activeWsRef.set(createdWs)
        }

        fun connectPrimaryStream() {
            if (closedByCollector.get()) return
            if (binancePair != null && !preferTvFallback.get()) {
                openBinanceWs()
            } else {
                openTradingViewWs()
            }
        }

        connectPrimaryStream()

        // Responsive supervisor: handles WebSocket reconnects/watchdog + seamless REST micro-poll fallback
        val pollDelayMs = when {
            assetClass == AssetClass.CRYPTO || assetClass == AssetClass.FOREX -> 1_100L
            timeframe.isIntraday -> 1_400L
            else -> 3_000L
        }
        try {
            while (!closedByCollector.get()) {
                delay(pollDelayMs)
                if (closedByCollector.get()) break
                val now = System.currentTimeMillis()
                val attempt = reconnectAttempts.get()
                val backoffMs = (1_500L * (1 shl attempt.coerceAtMost(3))).coerceAtMost(12_000L)
                val silentSocketStalled = isWsOpen.get() &&
                    (now - lastWsInboundMs.get() >= 25_000L) &&
                    (now - lastConnectAttemptMs.get() >= 25_000L)
                val disconnectedReady = !isWsOpen.get() &&
                    (needsReconnect.get() || (now - lastConnectAttemptMs.get() >= backoffMs))

                if (silentSocketStalled || (disconnectedReady && (now - lastConnectAttemptMs.get() >= backoffMs))) {
                    needsReconnect.set(false)
                    val nextAttempt = reconnectAttempts.incrementAndGet()
                    if (binancePair != null && nextAttempt % 4 == 0) {
                        preferTvFallback.set(!preferTvFallback.get())
                    }
                    connectPrimaryStream()
                }

                // Poll lightweight quote/bar fallback whenever WS is disconnected or quiet across pollDelayMs
                if (!isWsOpen.get() || (now - lastWsDataMs.get() >= pollDelayMs)) {
                    try {
                        val polled = fallbackQuotePoll(symbol, exchange)
                        if (polled != null) {
                            lastWsDataMs.set(System.currentTimeMillis())
                            trySend(polled)
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                    }
                }
            }
        } finally {
            closedByCollector.set(true)
            closeCurrentWs()
        }

        awaitClose {
            closedByCollector.set(true)
            closeCurrentWs()
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        private const val TAG = "RealtimeStream"
        private const val TV_WS_URL = "wss://data.tradingview.com/socket.io/websocket?from=chart%2F"

        fun toBinancePair(symbol: String, exchange: String = ""): String? {
            val raw = symbol.trim().uppercase()
            val ex = if (raw.contains(':') && exchange.isBlank()) raw.substringBefore(':') else exchange.trim().uppercase()
            val clean = raw.substringAfter(':')
            val assetClass = detectAssetClass(clean, ex)
            if (assetClass != AssetClass.CRYPTO && ex != "BINANCE") return null

            val normalized = when {
                clean.endsWith("-USD") -> "${clean.removeSuffix("-USD")}USDT"
                clean.endsWith("-USDT") -> clean.replace("-", "")
                clean.endsWith("USDT") || clean.endsWith("USDC") || clean.endsWith("BUSD") -> clean
                clean.endsWith("USD") -> "${clean.removeSuffix("USD")}USDT"
                clean.endsWith("INR") -> return null
                else -> "${clean}USDT"
            }
            return if (normalized.matches(Regex("[A-Z0-9]{4,16}"))) normalized else null
        }

        fun binanceInterval(tf: ChartTimeframe): String = when (tf) {
            ChartTimeframe.MIN1 -> "1m"
            ChartTimeframe.MIN5 -> "5m"
            ChartTimeframe.MIN15 -> "15m"
            ChartTimeframe.MIN30 -> "30m"
            ChartTimeframe.H1 -> "1h"
            ChartTimeframe.H4 -> "4h"
            ChartTimeframe.D1 -> "5m"
            ChartTimeframe.W1 -> "30m"
            ChartTimeframe.M1, ChartTimeframe.M3, ChartTimeframe.M6, ChartTimeframe.YTD, ChartTimeframe.Y1 -> "1d"
            ChartTimeframe.Y5 -> "1w"
            ChartTimeframe.MAX -> "1M"
        }

        fun tvResolution(tf: ChartTimeframe): String = when (tf) {
            ChartTimeframe.MIN1 -> "1"
            ChartTimeframe.MIN5 -> "5"
            ChartTimeframe.MIN15 -> "15"
            ChartTimeframe.MIN30 -> "30"
            ChartTimeframe.H1 -> "60"
            ChartTimeframe.H4 -> "240"
            ChartTimeframe.D1 -> "5"
            ChartTimeframe.W1 -> "30"
            ChartTimeframe.M1, ChartTimeframe.M3, ChartTimeframe.M6, ChartTimeframe.YTD, ChartTimeframe.Y1 -> "1D"
            ChartTimeframe.Y5 -> "1W"
            ChartTimeframe.MAX -> "1M"
        }

        fun bucketSecondsFor(tf: ChartTimeframe): Long = candleDurationSeconds(tf)

        fun requestedBarCount(tf: ChartTimeframe): Int = when (tf) {
            ChartTimeframe.MIN1 -> 450
            ChartTimeframe.MIN5 -> 480
            ChartTimeframe.MIN15 -> 480
            ChartTimeframe.MIN30 -> 500
            ChartTimeframe.H1 -> 744
            ChartTimeframe.H4 -> 560
            ChartTimeframe.D1 -> 320
            ChartTimeframe.W1 -> 336
            ChartTimeframe.M1 -> 45
            ChartTimeframe.M3 -> 105
            ChartTimeframe.M6 -> 200
            ChartTimeframe.YTD -> 380
            ChartTimeframe.Y1 -> 380
            ChartTimeframe.Y5 -> 270
            ChartTimeframe.MAX -> 480
        }

        private fun sliceTradingSessionsOrWindow(
            bars: List<OhlcvBar>,
            targetSessions: Int,
            continuousWindowSec: Long,
            assetClass: AssetClass?
        ): List<OhlcvBar> {
            if (bars.size <= 1) return bars
            val lastTs = bars.last().timestampSec
            val isContinuousAsset = assetClass == AssetClass.CRYPTO || assetClass == AssetClass.FOREX ||
                assetClass == AssetClass.COMMODITIES || assetClass == AssetClass.FUTURES

            // Count >=4h breaks between trading sessions in recent history
            val recentThreshold = lastTs - 14L * 86_400L
            var recentSessionBreaks = 0
            for (i in bars.lastIndex downTo 1) {
                if (bars[i].timestampSec < recentThreshold) break
                if ((bars[i].timestampSec - bars[i - 1].timestampSec) >= 14_400L) {
                    recentSessionBreaks++
                }
            }

            if (!isContinuousAsset && recentSessionBreaks >= 2) {
                var breaksFound = 0
                for (i in bars.lastIndex downTo 1) {
                    if ((bars[i].timestampSec - bars[i - 1].timestampSec) >= 14_400L) {
                        breaksFound++
                        if (breaksFound >= targetSessions) {
                            return bars.subList(i, bars.size)
                        }
                    }
                }
            }
            return bars.filter { it.timestampSec >= lastTs - continuousWindowSec }.ifEmpty { bars }
        }

        fun filterBarsForTimeframe(
            bars: List<OhlcvBar>,
            timeframe: ChartTimeframe,
            assetClass: AssetClass? = null
        ): List<OhlcvBar> {
            if (bars.size <= 1) return bars
            val lastTs = bars.last().timestampSec
            return when (timeframe) {
                ChartTimeframe.MIN1, ChartTimeframe.D1 ->
                    YahooFinanceApiService.sliceLatestTradingSession(bars, timeframe)
                ChartTimeframe.MIN5, ChartTimeframe.MIN15 ->
                    sliceTradingSessionsOrWindow(bars, targetSessions = 5, continuousWindowSec = 5L * 86_400L, assetClass = assetClass)
                ChartTimeframe.MIN30, ChartTimeframe.H1 ->
                    bars.filter { it.timestampSec >= lastTs - 31L * 86_400L }.takeIf { it.size >= 5 } ?: bars
                ChartTimeframe.H4 ->
                    bars.filter { it.timestampSec >= lastTs - 92L * 86_400L }.takeIf { it.size >= 5 } ?: bars
                ChartTimeframe.W1 ->
                    sliceTradingSessionsOrWindow(bars, targetSessions = 5, continuousWindowSec = 7L * 86_400L, assetClass = assetClass)
                ChartTimeframe.M1 ->
                    bars.filter { it.timestampSec >= lastTs - 31L * 86_400L }.takeIf { it.size >= 5 } ?: bars
                ChartTimeframe.M3 ->
                    bars.filter { it.timestampSec >= lastTs - 92L * 86_400L }.takeIf { it.size >= 5 } ?: bars
                ChartTimeframe.M6 ->
                    bars.filter { it.timestampSec >= lastTs - 184L * 86_400L }.takeIf { it.size >= 5 } ?: bars
                ChartTimeframe.YTD -> {
                    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                        timeInMillis = lastTs * 1000L
                        val year = get(Calendar.YEAR)
                        clear()
                        set(Calendar.YEAR, year)
                        set(Calendar.MONTH, Calendar.JANUARY)
                        set(Calendar.DAY_OF_MONTH, 1)
                    }
                    val jan1Sec = cal.timeInMillis / 1000L
                    bars.filter { it.timestampSec >= jan1Sec }.takeIf { it.isNotEmpty() } ?: bars.takeLast(5)
                }
                ChartTimeframe.Y1 ->
                    bars.filter { it.timestampSec >= lastTs - 366L * 86_400L }.takeIf { it.size >= 5 } ?: bars
                ChartTimeframe.Y5 ->
                    bars.filter { it.timestampSec >= lastTs - 5L * 366L * 86_400L }.takeIf { it.size >= 5 } ?: bars
                ChartTimeframe.MAX -> bars
            }
        }

        fun patchBarsWithRealtimeTick(
            bars: List<OhlcvBar>,
            tick: RealtimeTickUpdate,
            timeframe: ChartTimeframe
        ): Pair<List<OhlcvBar>, Boolean> {
            if (bars.isEmpty()) {
                val b = tick.bar ?: return bars to false
                return listOf(b) to true
            }
            val price = tick.price
            if (!price.isFinite() || price <= 0.0) return bars to false

            val last = bars.last()
            val bucketSec = bucketSecondsFor(timeframe)
            val lastBucket = (last.timestampSec / bucketSec) * bucketSec
            val tickBar = tick.bar

            if (tickBar != null) {
                val tickBarBucket = (tickBar.timestampSec / bucketSec) * bucketSec
                val minGapForNewBar = when {
                    timeframe.isIntraday -> bucketSec / 2L
                    timeframe == ChartTimeframe.MAX -> 20L * 86_400L
                    timeframe == ChartTimeframe.Y5 -> 4L * 86_400L
                    else -> 43_200L
                }
                val isNewCandle = if (timeframe.isIntraday) {
                    tickBarBucket > lastBucket || tickBar.timestampSec > last.timestampSec + minGapForNewBar
                } else {
                    tickBarBucket > lastBucket && tickBar.timestampSec > last.timestampSec + minGapForNewBar
                }
                if (isNewCandle) {
                    // New live candle opened
                    val normalized = OhlcvBar(
                        timestampSec = tickBar.timestampSec,
                        open = tickBar.open.takeIf { it > 0.0 } ?: last.close,
                        high = maxOf(tickBar.high, tickBar.open, price),
                        low = minOf(tickBar.low, tickBar.open, price),
                        close = price,
                        volume = tickBar.volume.coerceAtLeast(0L)
                    )
                    return (bars + normalized).takeLast(520) to true
                }

                if (tickBarBucket == lastBucket || abs(tickBar.timestampSec - last.timestampSec) <= bucketSec) {
                    // Patch current active candle with exact streaming OHLCV
                    val updated = last.copy(
                        high = maxOf(last.high, tickBar.high, price),
                        low = minOf(last.low, tickBar.low, price),
                        close = price,
                        volume = max(last.volume, tickBar.volume)
                    )
                    if (updated == last) return bars to false
                    val copy = bars.toMutableList()
                    copy[copy.lastIndex] = updated
                    return copy to false
                }
            }

            // Quote-only tick (e.g., TV qsd or fast quote micro-poll): align to bucket only during active market hours when price/volume advances
            val tickSec = (tick.timestampMs / 1000L)
            val alignedBucket = (tickSec / bucketSec) * bucketSec
            val maxIntraSessionGap = maxOf(bucketSec * 8L, 1_800L)
            val tickAssetClass = detectAssetClass(tick.symbol, tick.exchange)
            val marketActiveForQuoteRollover = isExchangeMarketOpen(tick.exchange, tick.symbol, tickAssetClass, tick.timestampMs)
            val quoteMoved = abs(price - last.close) > 1e-12 || (tick.volume != null && tick.volume > last.volume)
            if (timeframe.isIntraday &&
                marketActiveForQuoteRollover &&
                quoteMoved &&
                alignedBucket > lastBucket &&
                (alignedBucket - lastBucket) <= maxIntraSessionGap
            ) {
                val newBar = OhlcvBar(
                    timestampSec = alignedBucket,
                    open = last.close,
                    high = max(last.close, price),
                    low = min(last.close, price),
                    close = price,
                    volume = 0L
                )
                return (bars + newBar).takeLast(520) to true
            }

            val updatedLast = last.copy(
                high = max(last.high, price),
                low = min(last.low, price),
                close = price,
                volume = tick.volume?.let { max(last.volume, it) } ?: last.volume
            )
            if (updatedLast == last) return bars to false
            val copy = bars.toMutableList()
            copy[copy.lastIndex] = updatedLast
            return copy to false
        }

        fun frameRawTvPacket(payload: String): String = "~m~${payload.length}~m~$payload"

        fun frameTvMethod(method: String, params: JSONArray): String {
            val obj = JSONObject().apply {
                put("m", method)
                put("p", params)
            }
            return frameRawTvPacket(obj.toString())
        }

        fun parseTvPackets(raw: String): List<String> {
            val result = mutableListOf<String>()
            var idx = 0
            while (idx < raw.length) {
                if (!raw.startsWith("~m~", idx)) break
                val lenStart = idx + 3
                val lenEnd = raw.indexOf("~m~", lenStart)
                if (lenEnd < 0) break
                val len = raw.substring(lenStart, lenEnd).toIntOrNull() ?: break
                val bodyStart = lenEnd + 3
                val bodyEnd = (bodyStart + len).coerceAtMost(raw.length)
                result.add(raw.substring(bodyStart, bodyEnd))
                idx = bodyEnd
            }
            return result
        }

        private fun extractTvBarsInto(sArr: JSONArray, out: LinkedHashMap<Long, OhlcvBar>) {
            for (i in 0 until sArr.length()) {
                val item = sArr.optJSONObject(i) ?: continue
                val v = item.optJSONArray("v") ?: continue
                if (v.length() < 5) continue
                val ts = v.optDouble(0).toLong()
                val o = v.optDouble(1)
                val h = v.optDouble(2)
                val l = v.optDouble(3)
                val c = v.optDouble(4)
                val vol = if (v.length() >= 6) v.optDouble(5, 0.0).let { if (it.isFinite() && it >= 0.0) it.toLong() else 0L } else 0L
                if (ts > 0L && o.isFinite() && h.isFinite() && l.isFinite() && c.isFinite() && o > 0.0 && c > 0.0) {
                    out[ts] = OhlcvBar(
                        timestampSec = ts,
                        open = o,
                        high = maxOf(h, o, c),
                        low = minOf(l, o, c),
                        close = c,
                        volume = vol
                    )
                }
            }
        }
    }
}
