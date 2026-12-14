package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor

enum class AssetClass(val label: String, val shortBadge: String) {
    STOCKS("Stocks", "STOCK"),
    CRYPTO("Crypto", "CRYPTO"),
    FOREX("Forex", "FX"),
    COMMODITIES("Commodities", "CMDTY"),
    FUTURES("Futures", "FUT"),
    INDICES("Indices", "INDEX")
}

data class RealtimeTickUpdate(
    val symbol: String,
    val exchange: String,
    val tvTicker: String,
    val price: Double,
    val changePct: Double? = null,
    val bar: OhlcvBar? = null,
    val volume: Long? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val source: String = "LIVE"
)

private val KNOWN_CRYPTO_EXCHANGES = setOf(
    "BINANCE", "COINBASE", "BYBIT", "OKX", "KRAKEN", "BITSTAMP",
    "BITFINEX", "KUCOIN", "GATEIO", "HUOBI", "HTX", "CRYPTO", "GEMINI"
)

private val KNOWN_FX_EXCHANGES = setOf(
    "FX", "FX_IDC", "OANDA", "FOREXCOM", "SAXO", "PEPPERSTONE", "ICMARKETS", "ICEFX"
)

private val KNOWN_FUTURES_EXCHANGES = setOf(
    "CME_MINI", "CME", "COMEX", "NYMEX", "CBOT", "CBOT_MINI", "NYBOT", "ICEUS", "ICEEUR",
    "MCX", "NCDEX", "EUREX", "OSE", "SGX"
)

private val KNOWN_CRYPTO_BASES = setOf(
    "BTC", "ETH", "SOL", "XRP", "BNB", "ADA", "DOGE", "AVAX", "DOT", "LINK", "LTC",
    "BCH", "SUI", "TON", "SHIB", "PEPE", "TRX", "NEAR", "UNI", "APT", "ARB", "OP",
    "ATOM", "FIL", "AAVE", "MATIC", "POL", "ICP", "INJ", "RNDR", "RENDER", "WIF", "BONK"
)

private val KNOWN_COMMODITY_TOKENS = setOf(
    "XAUUSD", "XAGUSD", "XPTUSD", "XPDUSD", "USOIL", "UKOIL", "WTICOUSD", "BCOUSD",
    "NATGASUSD", "NGAS", "GOLD", "SILVER", "COPPER", "PLATINUM", "PALLADIUM",
    "GC1!", "SI1!", "CL1!", "BZ1!", "NG1!", "HG1!", "PL1!", "PA1!",
    "GOLD1!", "SILVER1!", "CRUDEOIL1!", "NATURALGAS1!", "CRUDEOIL", "NATURALGAS"
)

private val KNOWN_INDEX_TOKENS = setOf(
    "SPX", "NDX", "IXIC", "DJI", "RUT", "VIX", "DXY", "NIFTY", "NIFTY50",
    "BANKNIFTY", "CNX500", "CNXFINANCE", "INDIAVIX", "SENSEX", "UKX", "FTSE",
    "DAX", "NI225", "HSI", "US500", "NAS100", "US30", "US2000", "GER40", "JP225"
)

private val KNOWN_FX_CODES = setOf(
    "USD", "EUR", "GBP", "JPY", "INR", "AUD", "NZD", "CAD", "CHF", "CNH", "CNY",
    "HKD", "SGD", "SEK", "NOK", "MXN", "ZAR", "TRY", "KRW", "BRL"
)

fun isPureFxPair(symbol: String, exchange: String = ""): Boolean {
    val clean = symbol.trim().uppercase()
        .substringAfter(':')
        .removeSuffix("=X")
    if (clean in KNOWN_COMMODITY_TOKENS) return false
    if (clean.length == 6) {
        val base = clean.substring(0, 3)
        val quote = clean.substring(3, 6)
        if (base in KNOWN_FX_CODES && quote in KNOWN_FX_CODES && base != quote) return true
    }
    val ex = exchange.trim().uppercase()
    return ex in KNOWN_FX_EXCHANGES && !clean.startsWith("XAU") && !clean.startsWith("XAG") &&
        !clean.contains("OIL") && !clean.contains("GAS") && !clean.contains("US30") && !clean.contains("SPX")
}

fun detectAssetClass(
    symbol: String,
    exchange: String = "",
    tvType: String = "",
    sector: String = ""
): AssetClass {
    val rawSym = symbol.trim().uppercase()
    val rawEx = if (rawSym.contains(':') && exchange.isBlank()) rawSym.substringBefore(':') else exchange.trim().uppercase()
    val sym = rawSym.substringAfter(':')
    val type = tvType.trim().lowercase()
    val sec = sector.trim().lowercase()

    return when {
        type == "crypto" || rawEx in KNOWN_CRYPTO_EXCHANGES ||
            sym.endsWith("USDT") || sym.endsWith("USDC") || sym.endsWith("BUSD") ||
            sym.endsWith("-USD") || sym.endsWith("-USDT") || sym in KNOWN_CRYPTO_BASES ||
            (sym.endsWith("USD") && sym.removeSuffix("USD") in KNOWN_CRYPTO_BASES) -> AssetClass.CRYPTO

        sym in KNOWN_COMMODITY_TOKENS || sym.startsWith("XAU") || sym.startsWith("XAG") ||
            sym.endsWith("OIL") || sym.contains("GOLD") || sym.contains("SILVER") ||
            sym.contains("CRUDE") || sym.contains("NATGAS") || sec.contains("commodit") ||
            type == "commodity" -> AssetClass.COMMODITIES

        type == "forex" || isPureFxPair(sym, rawEx) -> AssetClass.FOREX

        type == "futures" || sym.endsWith("!") || sym.endsWith("=F") || rawEx in KNOWN_FUTURES_EXCHANGES ->
            AssetClass.FUTURES

        type == "index" || sym.startsWith("^") || sym in KNOWN_INDEX_TOKENS ||
            rawEx == "TVC" && sym in KNOWN_INDEX_TOKENS -> AssetClass.INDICES

        else -> AssetClass.STOCKS
    }
}

fun isIndianSymbol(exchange: String, symbol: String = ""): Boolean {
    val ex = exchange.trim().uppercase()
    val sym = symbol.trim().uppercase().substringAfter(':')
    return ex == "NSE" || ex == "BSE" || ex == "NSI" || ex == "BOM" || ex == "MCX" ||
        sym.endsWith(".NS") || sym.endsWith(".BO") ||
        sym == "NIFTY" || sym == "BANKNIFTY" || sym == "SENSEX" || sym == "INDIAVIX"
}

fun normalizeBaseTicker(symbol: String): String =
    symbol.trim().uppercase().substringAfter(':').removeSuffix(".NS").removeSuffix(".BO")

fun watchlistSymbolsMatch(
    symA: String,
    exA: String,
    symB: String,
    exB: String
): Boolean {
    val cleanA = symA.trim().uppercase().substringAfter(':')
    val cleanB = symB.trim().uppercase().substringAfter(':')
    if (cleanA.isBlank() || cleanB.isBlank()) return false
    val normExA = exA.trim().uppercase()
    val normExB = exB.trim().uppercase()
    val sameOrCompatibleExchange = normExA.isBlank() || normExB.isBlank() || normExA == normExB ||
        (isIndianSymbol(normExA, cleanA) && isIndianSymbol(normExB, cleanB))
    if (!sameOrCompatibleExchange) return false
    return cleanA == cleanB || normalizeBaseTicker(cleanA) == normalizeBaseTicker(cleanB)
}

fun symbolsMatchLoose(
    symA: String,
    exA: String = "",
    symB: String,
    exB: String = ""
): Boolean {
    val rawA = symA.trim().uppercase()
    val rawB = symB.trim().uppercase()
    val cleanA = rawA.substringAfter(':')
    val cleanB = rawB.substringAfter(':')
    if (cleanA.isBlank() || cleanB.isBlank()) return false

    val normExA = if (rawA.contains(':') && exA.isBlank()) rawA.substringBefore(':') else exA.trim().uppercase()
    val normExB = if (rawB.contains(':') && exB.isBlank()) rawB.substringBefore(':') else exB.trim().uppercase()
    val compatibleExchange = normExA.isBlank() || normExB.isBlank() || normExA == normExB ||
        (isIndianSymbol(normExA, rawA) && isIndianSymbol(normExB, rawB))
    if (!compatibleExchange) return false

    if (cleanA == cleanB) return true
    val baseA = normalizeBaseTicker(cleanA)
    val baseB = normalizeBaseTicker(cleanB)
    if (baseA == baseB) return true

    val cryptoEquivA = baseA.removeSuffix("-USD").removeSuffix("USDT").removeSuffix("USDC").removeSuffix("USD")
    val cryptoEquivB = baseB.removeSuffix("-USD").removeSuffix("USDT").removeSuffix("USDC").removeSuffix("USD")
    val looksCryptoA = cleanA.endsWith("USDT") || cleanA.endsWith("-USD") || cleanA in KNOWN_CRYPTO_BASES ||
        normExA in KNOWN_CRYPTO_EXCHANGES
    val looksCryptoB = cleanB.endsWith("USDT") || cleanB.endsWith("-USD") || cleanB in KNOWN_CRYPTO_BASES ||
        normExB in KNOWN_CRYPTO_EXCHANGES
    return looksCryptoA && looksCryptoB && cryptoEquivA.isNotBlank() && cryptoEquivA == cryptoEquivB
}

fun findMatchingQuote(
    quotes: Map<String, TradingViewQuote>,
    symbol: String,
    exchange: String = ""
): TradingViewQuote? {
    if (quotes.isEmpty() || symbol.isBlank()) return null
    val raw = symbol.trim().uppercase()
    val parsedEx = if (raw.contains(':') && exchange.isBlank()) raw.substringBefore(':') else exchange.trim().uppercase()
    val clean = raw.substringAfter(':')
    val base = normalizeBaseTicker(clean)
    val inferredEx = parsedEx.ifBlank {
        when {
            clean.endsWith(".NS") -> "NSE"
            clean.endsWith(".BO") -> "BSE"
            else -> ""
        }
    }

    val candidates = buildList {
        if (inferredEx.isNotBlank()) {
            add("${base}_$inferredEx")
            add("${clean}_$inferredEx")
        }
        add(raw)
        add(clean)
        add(base)
        when {
            clean.endsWith("-USD") -> {
                val c = clean.removeSuffix("-USD")
                add("${c}USDT")
                add("${c}USD")
                add(c)
            }
            clean.endsWith("USDT") -> {
                val c = clean.removeSuffix("USDT")
                add("$c-USD")
                add(c)
            }
            clean in KNOWN_CRYPTO_BASES -> {
                add("${clean}USDT")
                add("$clean-USD")
            }
        }
    }.distinct()

    if (inferredEx.isNotBlank()) {
        for (key in candidates) {
            val hit = quotes[key]
            if (hit != null &&
                hit.exchange.equals(inferredEx, ignoreCase = true) &&
                symbolsMatchLoose(hit.symbol, hit.exchange, raw, inferredEx)
            ) {
                return hit
            }
        }
    }
    for (key in candidates) {
        val hit = quotes[key]
        if (hit != null && symbolsMatchLoose(hit.symbol, hit.exchange, raw, parsedEx)) {
            return hit
        }
    }
    return quotes.values.firstOrNull {
        symbolsMatchLoose(it.symbol, it.exchange, raw, inferredEx)
    } ?: quotes.values.firstOrNull {
        symbolsMatchLoose(it.symbol, it.exchange, raw, parsedEx)
    }
}

fun resolveCurrencySymbol(
    exchange: String,
    symbol: String = "",
    assetClass: AssetClass? = null
): String {
    val rawEx = if (symbol.contains(':') && exchange.isBlank()) symbol.substringBefore(':').trim().uppercase() else exchange.trim().uppercase()
    val clean = symbol.trim().uppercase().substringAfter(':')
    val resolvedClass = assetClass ?: detectAssetClass(clean, rawEx)

    if (resolvedClass == AssetClass.INDICES) return ""
    if (resolvedClass == AssetClass.FOREX) {
        return when {
            clean.endsWith("INR") || clean.endsWith("INR=X") -> "₹"
            else -> ""
        }
    }
    if (isIndianSymbol(rawEx, clean)) return "₹"
    return when {
        rawEx in setOf("XETR", "FWB", "EURONEXT", "MIL", "BME") || clean.endsWith(".DE") || clean.endsWith(".PA") -> "€"
        rawEx == "LSE" || clean.endsWith(".L") -> "£"
        rawEx == "TSE" || clean.endsWith(".T") -> "¥"
        clean.endsWith("INR") -> "₹"
        else -> "$"
    }
}

fun decimalPlacesForAsset(value: Double, exchange: String = "", symbol: String = ""): Int {
    val clean = symbol.trim().uppercase().substringAfter(':').removeSuffix("=X")
    if (isPureFxPair(clean, exchange)) {
        return if (clean.endsWith("JPY") || clean.endsWith("INR")) 3 else 5
    }
    val mag = abs(value)
    return when {
        mag == 0.0 -> 2
        mag < 0.001 -> 8
        mag < 0.05 -> 6
        mag < 2.0 -> 4
        mag < 20.0 -> 3
        else -> 2
    }
}

fun formatAssetNumber(
    value: Double,
    exchange: String = "",
    symbol: String = "",
    isAxis: Boolean = false,
    withThousands: Boolean = false
): String {
    if (!value.isFinite()) return "0.00"
    val clean = symbol.trim().uppercase().substringAfter(':').removeSuffix("=X")
    val isFx = isPureFxPair(clean, exchange)
    val decimals = when {
        isFx -> if (clean.endsWith("JPY") || clean.endsWith("INR")) 3 else if (isAxis) 4 else 5
        isAxis && abs(value) >= 10_000.0 -> 0
        isAxis && abs(value) >= 1_000.0 -> 1
        else -> decimalPlacesForAsset(value, exchange, symbol)
    }
    val pattern = if (withThousands) "%,.${decimals}f" else "%.${decimals}f"
    return String.format(Locale.US, pattern, value)
}

fun formatAssetPrice(
    value: Double,
    currencySymbol: String,
    exchange: String = "",
    symbol: String = "",
    isAxis: Boolean = false,
    withThousands: Boolean = false
): String = "$currencySymbol${formatAssetNumber(value, exchange, symbol, isAxis, withThousands)}"

fun computePositionShares(maxRiskCash: Double, riskPerShare: Double): Double {
    if (!maxRiskCash.isFinite() || !riskPerShare.isFinite() || maxRiskCash <= 0.0 || riskPerShare <= 0.0) {
        return 0.0
    }
    val raw = maxRiskCash / riskPerShare
    if (!raw.isFinite() || raw <= 0.0) return 0.0
    return if (raw >= 1.0) {
        floor(raw)
    } else {
        (floor(raw * 10_000.0) / 10_000.0).coerceAtLeast(0.0001)
    }
}

fun formatPositionShares(shares: Double): String {
    if (!shares.isFinite() || shares <= 0.0) return "0"
    val roundedInt = kotlin.math.round(shares)
    if (abs(shares - roundedInt) < 1e-6) {
        return String.format(Locale.US, "%.0f", roundedInt)
    }
    return String.format(Locale.US, "%.4f", shares)
        .trimEnd('0')
        .trimEnd('.')
}

fun toCanonicalTvTicker(
    symbol: String,
    exchange: String = "",
    assetClass: AssetClass? = null
): String {
    val raw = symbol.trim().uppercase()
    if (raw.contains(':')) return raw
    val clean = raw.removeSuffix(".NS").removeSuffix(".BO")
    val ex = exchange.trim().uppercase()
    if (ex.isNotBlank() && ex !in setOf(
            "NMS", "NYQ", "NGM", "PCX", "ASE", "CCC", "CCY", "CMX", "NYM",
            "CBT", "CME", "XCME", "NSI", "BOM", "SNP", "NIM", "DJI",
            "CRYPTO", "FOREX", "FUTURES", "COMMODITIES", "INDICES", "INDEX"
        )
    ) {
        return "$ex:$clean"
    }
    val mappedEx = when (ex) {
        "NMS", "NGM" -> "NASDAQ"
        "NYQ" -> "NYSE"
        "PCX", "ASE" -> "AMEX"
        "NSI" -> "NSE"
        "BOM" -> "BSE"
        else -> ""
    }
    if (mappedEx.isNotBlank()) return "$mappedEx:$clean"

    val resolvedClass = assetClass ?: detectAssetClass(clean, ex)
    return when {
        raw.endsWith(".NS") -> "NSE:$clean"
        raw.endsWith(".BO") -> "BSE:$clean"
        clean == "GOLD" || clean == "XAUUSD" -> "OANDA:XAUUSD"
        clean == "SILVER" || clean == "XAGUSD" -> "OANDA:XAGUSD"
        clean == "USOIL" || clean == "WTICOUSD" -> "TVC:USOIL"
        clean == "UKOIL" || clean == "BCOUSD" -> "TVC:UKOIL"
        clean == "NGAS" || clean == "NATGASUSD" -> "OANDA:NATGASUSD"
        clean == "ES1!" -> "CME_MINI:ES1!"
        clean == "NQ1!" -> "CME_MINI:NQ1!"
        clean == "YM1!" -> "CBOT_MINI:YM1!"
        clean == "RTY1!" -> "CME_MINI:RTY1!"
        clean == "GC1!" -> "COMEX:GC1!"
        clean == "SI1!" -> "COMEX:SI1!"
        clean == "HG1!" -> "COMEX:HG1!"
        clean == "CL1!" -> "NYMEX:CL1!"
        clean == "NG1!" -> "NYMEX:NG1!"
        clean == "ZB1!" -> "CBOT:ZB1!"
        clean == "ZC1!" || clean == "ZW1!" || clean == "ZS1!" -> "CBOT:$clean"
        clean == "SPX" || clean == "^GSPC" -> "SP:SPX"
        clean == "NDX" || clean == "^NDX" -> "NASDAQ:NDX"
        clean == "IXIC" || clean == "^IXIC" -> "NASDAQ:IXIC"
        clean == "DJI" || clean == "^DJI" -> "DJ:DJI"
        clean == "VIX" || clean == "^VIX" -> "TVC:VIX"
        clean == "DXY" || clean == "DX-Y.NYB" -> "TVC:DXY"
        clean == "NIFTY" || clean == "NIFTY50" || clean == "^NSEI" -> "NSE:NIFTY"
        clean == "BANKNIFTY" || clean == "^NSEBANK" -> "NSE:BANKNIFTY"
        clean == "INDIAVIX" || clean == "^INDIAVIX" -> "NSE:INDIAVIX"
        clean == "SENSEX" || clean == "^BSESN" -> "BSE:SENSEX"
        resolvedClass == AssetClass.CRYPTO -> {
            val pair = when {
                clean.endsWith("USDT") || clean.endsWith("USDC") || clean.endsWith("BUSD") -> clean
                clean.endsWith("-USD") -> "${clean.removeSuffix("-USD")}USDT"
                clean.endsWith("USD") -> "${clean.removeSuffix("USD")}USDT"
                else -> "${clean}USDT"
            }
            "BINANCE:$pair"
        }
        resolvedClass == AssetClass.FOREX -> {
            val pair = clean.removeSuffix("=X")
            if (pair.endsWith("INR")) "FX_IDC:$pair" else "FX:$pair"
        }
        else -> clean
    }
}

enum class TimeframeCategory(val label: String) {
    ALL("All"),
    SCALP("Scalp"),
    INTRADAY("Intraday"),
    SWING("Swing"),
    MACRO("Position / Macro")
}

enum class ChartTimeframe(
    val label: String,
    val yahooRange: String,
    val yahooInterval: String,
    val isIntraday: Boolean = false,
    val category: TimeframeCategory = TimeframeCategory.SWING,
    val useCase: String = "",
    val aggregateGroupSize: Int = 1,
    val refreshIntervalMs: Long = 20_000L
) {
    MIN1(
        label = "1m",
        yahooRange = "1d",
        yahooInterval = "1m",
        isIntraday = true,
        category = TimeframeCategory.SCALP,
        useCase = "Scalping & micro tick entries (1d live)",
        refreshIntervalMs = 5_000L
    ),
    MIN5(
        label = "5m",
        yahooRange = "5d",
        yahooInterval = "5m",
        isIntraday = true,
        category = TimeframeCategory.SCALP,
        useCase = "Opening range & fast momentum (5d)",
        refreshIntervalMs = 5_000L
    ),
    MIN15(
        label = "15m",
        yahooRange = "5d",
        yahooInterval = "15m",
        isIntraday = true,
        category = TimeframeCategory.INTRADAY,
        useCase = "Intraday trend & VWAP setups (5d)",
        refreshIntervalMs = 8_000L
    ),
    MIN30(
        label = "30m",
        yahooRange = "1mo",
        yahooInterval = "30m",
        isIntraday = true,
        category = TimeframeCategory.INTRADAY,
        useCase = "Multi-session intraday structure (1mo)",
        refreshIntervalMs = 10_000L
    ),
    H1(
        label = "1h",
        yahooRange = "1mo",
        yahooInterval = "60m",
        isIntraday = true,
        category = TimeframeCategory.INTRADAY,
        useCase = "Intraday-to-swing transitions (1mo)",
        refreshIntervalMs = 12_000L
    ),
    H4(
        label = "4h",
        yahooRange = "3mo",
        yahooInterval = "60m",
        isIntraday = true,
        category = TimeframeCategory.SWING,
        useCase = "Clean multi-day swing structure (3mo)",
        aggregateGroupSize = 4,
        refreshIntervalMs = 15_000L
    ),
    D1(
        label = "1D",
        yahooRange = "1d",
        yahooInterval = "5m",
        isIntraday = true,
        category = TimeframeCategory.INTRADAY,
        useCase = "Today's live session tape (5m feed)",
        refreshIntervalMs = 5_000L
    ),
    W1(
        label = "1W",
        yahooRange = "5d",
        yahooInterval = "30m",
        isIntraday = true,
        category = TimeframeCategory.SWING,
        useCase = "This week's 30m price progression",
        refreshIntervalMs = 15_000L
    ),
    M1(
        label = "1M",
        yahooRange = "1mo",
        yahooInterval = "1d",
        category = TimeframeCategory.SWING,
        useCase = "1-month daily swing momentum",
        refreshIntervalMs = 20_000L
    ),
    M3(
        label = "3M",
        yahooRange = "3mo",
        yahooInterval = "1d",
        category = TimeframeCategory.SWING,
        useCase = "Quarterly technical & RL setups",
        refreshIntervalMs = 20_000L
    ),
    M6(
        label = "6M",
        yahooRange = "6mo",
        yahooInterval = "1d",
        category = TimeframeCategory.MACRO,
        useCase = "Half-year intermediate trend",
        refreshIntervalMs = 30_000L
    ),
    YTD(
        label = "YTD",
        yahooRange = "ytd",
        yahooInterval = "1d",
        category = TimeframeCategory.MACRO,
        useCase = "Year-to-date institutional benchmark",
        refreshIntervalMs = 30_000L
    ),
    Y1(
        label = "1Y",
        yahooRange = "1y",
        yahooInterval = "1d",
        category = TimeframeCategory.MACRO,
        useCase = "1-year primary trend & SMA200",
        refreshIntervalMs = 30_000L
    ),
    Y5(
        label = "5Y",
        yahooRange = "5y",
        yahooInterval = "1wk",
        category = TimeframeCategory.MACRO,
        useCase = "5-year weekly macro cycle",
        refreshIntervalMs = 60_000L
    ),
    MAX(
        label = "MAX",
        yahooRange = "max",
        yahooInterval = "1mo",
        category = TimeframeCategory.MACRO,
        useCase = "All-time secular market structure",
        refreshIntervalMs = 60_000L
    );

    companion object {
        val ALL_LABELS: Set<String> = entries.map { it.label }.toSet()

        fun fromLabel(label: String): ChartTimeframe =
            entries.firstOrNull { it.label == label } ?: M3
    }
}

data class CandleCountdownState(
    val remainingSec: Long,
    val bucketSec: Long,
    val formattedTimer: String,
    val isMarketClosed: Boolean,
    val progressFraction: Float
)

fun candleDurationSeconds(tf: ChartTimeframe): Long = when (tf) {
    ChartTimeframe.MIN1 -> 60L
    ChartTimeframe.MIN5, ChartTimeframe.D1 -> 300L
    ChartTimeframe.MIN15 -> 900L
    ChartTimeframe.MIN30, ChartTimeframe.W1 -> 1_800L
    ChartTimeframe.H1 -> 3_600L
    ChartTimeframe.H4 -> 14_400L
    ChartTimeframe.M1, ChartTimeframe.M3, ChartTimeframe.M6, ChartTimeframe.YTD, ChartTimeframe.Y1 -> 86_400L
    ChartTimeframe.Y5 -> 604_800L
    ChartTimeframe.MAX -> 2_592_000L
}

fun formatCandleCountdown(remainingSec: Long): String {
    val safe = remainingSec.coerceAtLeast(0L)
    if (safe >= 86_400L) {
        val days = safe / 86_400L
        val hours = (safe % 86_400L) / 3_600L
        return String.format(Locale.US, "%dd %02dh", days, hours)
    }
    if (safe >= 3_600L) {
        val h = safe / 3_600L
        val m = (safe % 3_600L) / 60L
        val s = safe % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }
    val m = safe / 60L
    val s = safe % 60L
    return String.format(Locale.US, "%02d:%02d", m, s)
}

private fun resolveStockMarketSchedule(exchange: String, symbol: String): Pair<String, IntRange> {
    val ex = exchange.trim().uppercase()
    val sym = symbol.trim().uppercase().substringAfter(':')
    return when {
        ex in setOf("NSE", "BSE", "NSI", "BOM") || sym.endsWith(".NS") || sym.endsWith(".BO") ||
            sym in setOf("NIFTY", "BANKNIFTY", "SENSEX", "INDIAVIX") ->
            "Asia/Kolkata" to (9 * 60 + 15 until 15 * 60 + 30)

        ex == "LSE" || sym.endsWith(".L") || sym in setOf("UKX", "FTSE") ->
            "Europe/London" to (8 * 60 until 16 * 60 + 30)

        ex in setOf("XETR", "FWB", "EURONEXT", "MIL", "BME") ||
            sym.endsWith(".DE") || sym.endsWith(".PA") || sym.endsWith(".MI") || sym.endsWith(".MC") ||
            sym in setOf("DAX", "GER40") ->
            "Europe/Berlin" to (9 * 60 until 17 * 60 + 30)

        ex == "SIX" || sym.endsWith(".SW") ->
            "Europe/Zurich" to (9 * 60 until 17 * 60 + 30)

        ex == "TSE" || sym.endsWith(".T") || sym in setOf("NI225", "JP225") ->
            "Asia/Tokyo" to (9 * 60 until 15 * 60 + 30)

        ex == "HKEX" || sym.endsWith(".HK") || sym == "HSI" ->
            "Asia/Hong_Kong" to (9 * 60 + 30 until 16 * 60)

        ex == "SGX" || sym.endsWith(".SI") ->
            "Asia/Singapore" to (9 * 60 until 17 * 60)

        ex == "KRX" || sym.endsWith(".KS") || sym.endsWith(".KQ") ->
            "Asia/Seoul" to (9 * 60 until 15 * 60 + 30)

        ex == "ASX" || sym.endsWith(".AX") ->
            "Australia/Sydney" to (10 * 60 until 16 * 60)

        ex == "BCS" || sym.endsWith(".SN") ->
            "America/Santiago" to (9 * 60 + 30 until 16 * 60)

        ex in setOf("BMV", "BIVA") || sym.endsWith(".MX") ->
            "America/Mexico_City" to (8 * 60 + 30 until 15 * 60)

        ex in setOf("BMFBOVESPA", "B3") || sym.endsWith(".SA") ->
            "America/Sao_Paulo" to (10 * 60 until 17 * 60)

        ex == "TSX" || sym.endsWith(".TO") ->
            "America/Toronto" to (9 * 60 + 30 until 16 * 60)

        else ->
            "America/New_York" to (9 * 60 + 30 until 16 * 60)
    }
}

fun resolveMarketTimeZoneId(
    exchange: String = "",
    symbol: String = "",
    assetClass: AssetClass = detectAssetClass(symbol, exchange),
    exchangeTimezoneName: String = ""
): String {
    val explicitTz = exchangeTimezoneName.trim()
    if (explicitTz.isNotBlank()) {
        if (explicitTz.equals("UTC", ignoreCase = true) ||
            explicitTz.equals("GMT", ignoreCase = true) ||
            explicitTz.equals("Etc/UTC", ignoreCase = true)
        ) {
            return "UTC"
        }
        val parsed = TimeZone.getTimeZone(explicitTz)
        if (parsed.id != "GMT") {
            return parsed.id
        }
    }
    return when (assetClass) {
        AssetClass.CRYPTO -> "UTC"
        AssetClass.FOREX -> if (isIndianSymbol(exchange, symbol)) "Asia/Kolkata" else "UTC"
        AssetClass.COMMODITIES, AssetClass.FUTURES -> {
            val ex = exchange.trim().uppercase()
            when {
                ex == "MCX" || ex == "NCDEX" -> "Asia/Kolkata"
                ex == "EUREX" -> "Europe/Berlin"
                ex == "OSE" -> "Asia/Tokyo"
                ex == "SGX" -> "Asia/Singapore"
                else -> "America/New_York"
            }
        }
        AssetClass.STOCKS, AssetClass.INDICES -> resolveStockMarketSchedule(exchange, symbol).first
    }
}

fun resolveEffectiveBarTimeZoneId(
    timestampSec: Long,
    isIntraday: Boolean,
    exchange: String = "",
    symbol: String = "",
    assetClass: AssetClass = detectAssetClass(symbol, exchange),
    exchangeTimezoneName: String = ""
): String {
    if (!isIntraday && timestampSec > 0L && (timestampSec % 86_400L) == 0L) {
        // Daily/weekly/monthly midnight-UTC anchors (TradingView WS, Binance, UTC feeds)
        // must stay in UTC so negative offsets never shift calendar dates backward 1 day.
        return "UTC"
    }
    return resolveMarketTimeZoneId(exchange, symbol, assetClass, exchangeTimezoneName)
}

fun formatMarketTimeZoneShort(timeZoneId: String, timestampSec: Long): String {
    if (timeZoneId == "UTC" || timeZoneId == "GMT" || timeZoneId == "Etc/UTC") return "UTC"
    val tz = TimeZone.getTimeZone(timeZoneId)
    val inDst = if (timestampSec > 0L) tz.inDaylightTime(Date(timestampSec * 1000L)) else false
    return when (tz.id) {
        "America/New_York", "America/Toronto" -> if (inDst) "EDT" else "EST"
        "Asia/Kolkata" -> "IST"
        "Europe/London" -> if (inDst) "BST" else "GMT"
        "Europe/Berlin", "Europe/Paris", "Europe/Zurich", "Europe/Madrid", "Europe/Rome" ->
            if (inDst) "CEST" else "CET"
        "Asia/Tokyo" -> "JST"
        "Asia/Hong_Kong" -> "HKT"
        "Asia/Singapore" -> "SGT"
        "Asia/Seoul" -> "KST"
        "Australia/Sydney" -> if (inDst) "AEDT" else "AEST"
        "America/Santiago" -> if (inDst) "CLST" else "CLT"
        "America/Sao_Paulo" -> "BRT"
        "America/Mexico_City" -> if (inDst) "CDT" else "CST"
        else -> tz.getDisplayName(inDst, TimeZone.SHORT, Locale.US)
    }
}

fun formatWithZone(pattern: String, timestampSec: Long, timeZoneId: String): String {
    val fmt = SimpleDateFormat(pattern, Locale.US).apply {
        timeZone = TimeZone.getTimeZone(timeZoneId)
    }
    return fmt.format(Date(timestampSec * 1000L))
}

fun formatChartHeaderDate(
    timestampSec: Long,
    timeframe: ChartTimeframe? = null,
    isIntraday: Boolean = timeframe?.isIntraday ?: false,
    medianSpacingSec: Long = 86_400L,
    exchange: String = "",
    symbol: String = "",
    assetClass: AssetClass = detectAssetClass(symbol, exchange),
    exchangeTimezoneName: String = ""
): String {
    val tzId = resolveEffectiveBarTimeZoneId(
        timestampSec = timestampSec,
        isIntraday = isIntraday,
        exchange = exchange,
        symbol = symbol,
        assetClass = assetClass,
        exchangeTimezoneName = exchangeTimezoneName
    )
    return when {
        !isIntraday && timeframe == ChartTimeframe.MAX && medianSpacingSec >= 20L * 86_400L ->
            formatWithZone("MMM yyyy", timestampSec, tzId)
        isIntraday -> {
            val base = formatWithZone("MMM d, HH:mm", timestampSec, tzId)
            val tzShort = formatMarketTimeZoneShort(tzId, timestampSec)
            "$base $tzShort"
        }
        else -> formatWithZone("MMM d, yyyy", timestampSec, tzId)
    }
}

fun formatChartAxisDate(
    timestampSec: Long,
    timeframe: ChartTimeframe? = null,
    isIntraday: Boolean = timeframe?.isIntraday ?: false,
    spanSec: Long = 0L,
    medianSpacingSec: Long = 86_400L,
    crossesMultipleYears: Boolean = false,
    crossesMultipleDays: Boolean = false,
    exchange: String = "",
    symbol: String = "",
    assetClass: AssetClass = detectAssetClass(symbol, exchange),
    exchangeTimezoneName: String = ""
): String {
    val tzId = resolveEffectiveBarTimeZoneId(
        timestampSec = timestampSec,
        isIntraday = isIntraday,
        exchange = exchange,
        symbol = symbol,
        assetClass = assetClass,
        exchangeTimezoneName = exchangeTimezoneName
    )
    val pattern = when {
        isIntraday -> when {
            spanSec <= 90_000L && !crossesMultipleDays -> "HH:mm"
            spanSec <= 21L * 86_400L -> "M/d HH:mm"
            else -> "MMM d"
        }
        timeframe == ChartTimeframe.MAX && medianSpacingSec >= 20L * 86_400L -> when {
            spanSec <= 180L * 86_400L -> "MMM d"
            spanSec <= 1_850L * 86_400L || !crossesMultipleYears -> "MMM ''yy"
            else -> "yyyy"
        }
        else -> when {
            spanSec <= 150L * 86_400L -> "MMM d"
            spanSec <= 2_100L * 86_400L || timeframe == ChartTimeframe.Y5 || timeframe == ChartTimeframe.Y1 -> "MMM ''yy"
            else -> "yyyy"
        }
    }
    return formatWithZone(pattern, timestampSec, tzId)
}

fun formatChartCrosshairAxisDate(
    timestampSec: Long,
    timeframe: ChartTimeframe? = null,
    isIntraday: Boolean = timeframe?.isIntraday ?: false,
    spanSec: Long = 0L,
    medianSpacingSec: Long = 86_400L,
    crossesMultipleDays: Boolean = false,
    exchange: String = "",
    symbol: String = "",
    assetClass: AssetClass = detectAssetClass(symbol, exchange),
    exchangeTimezoneName: String = ""
): String {
    val tzId = resolveEffectiveBarTimeZoneId(
        timestampSec = timestampSec,
        isIntraday = isIntraday,
        exchange = exchange,
        symbol = symbol,
        assetClass = assetClass,
        exchangeTimezoneName = exchangeTimezoneName
    )
    val pattern = when {
        !isIntraday && timeframe == ChartTimeframe.MAX && medianSpacingSec >= 20L * 86_400L -> "MMM ''yy"
        isIntraday && spanSec <= 90_000L && !crossesMultipleDays -> "HH:mm"
        isIntraday -> "M/d HH:mm"
        else -> "MMM d, ''yy"
    }
    return formatWithZone(pattern, timestampSec, tzId)
}

fun formatSignalTimestamp(
    timestampSec: Long,
    isIntraday: Boolean,
    exchange: String = "",
    symbol: String = "",
    assetClass: AssetClass = detectAssetClass(symbol, exchange),
    exchangeTimezoneName: String = ""
): String {
    val tzId = resolveEffectiveBarTimeZoneId(
        timestampSec = timestampSec,
        isIntraday = isIntraday,
        exchange = exchange,
        symbol = symbol,
        assetClass = assetClass,
        exchangeTimezoneName = exchangeTimezoneName
    )
    return if (isIntraday) {
        "${formatWithZone("MMM d, HH:mm", timestampSec, tzId)} ${formatMarketTimeZoneShort(tzId, timestampSec)}"
    } else {
        formatWithZone("MMM d, yyyy", timestampSec, tzId)
    }
}

fun isExchangeMarketOpen(
    exchange: String = "",
    symbol: String = "",
    assetClass: AssetClass = AssetClass.STOCKS,
    nowMs: Long = System.currentTimeMillis(),
    sessionStartSec: Long = 0L,
    sessionEndSec: Long = 0L
): Boolean {
    if (assetClass == AssetClass.CRYPTO) return true

    if (assetClass == AssetClass.FOREX) {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply { timeInMillis = nowMs }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return when (dow) {
            Calendar.SATURDAY -> false
            Calendar.SUNDAY -> hour >= 17
            Calendar.FRIDAY -> hour < 17
            else -> true
        }
    }

    if (assetClass == AssetClass.COMMODITIES || assetClass == AssetClass.FUTURES) {
        val ex = exchange.trim().uppercase()
        if (ex == "MCX" || ex == "NCDEX") {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply { timeInMillis = nowMs }
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return false
            val min = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            return min in (9 * 60) until (23 * 60 + 30)
        }
        val cal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply { timeInMillis = nowMs }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return when (dow) {
            Calendar.SATURDAY -> false
            Calendar.SUNDAY -> hour >= 18
            Calendar.FRIDAY -> hour < 17
            else -> hour != 17
        }
    }

    // Equities & Indices
    if (sessionStartSec > 0L && sessionEndSec > sessionStartSec) {
        val nowSec = nowMs / 1000L
        return nowSec in sessionStartSec until sessionEndSec
    }

    if (exchange.isBlank() && symbol.isBlank()) {
        // Generic synthetic fallback when caller has no symbol/exchange metadata
        return true
    }

    val (tzId, openMinutes) = resolveStockMarketSchedule(exchange, symbol)
    val cal = Calendar.getInstance(TimeZone.getTimeZone(tzId)).apply { timeInMillis = nowMs }
    val dow = cal.get(Calendar.DAY_OF_WEEK)
    if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return false
    val minOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    return minOfDay in openMinutes
}

fun isExtendedHoursOrOpen(
    exchange: String = "",
    symbol: String = "",
    assetClass: AssetClass = AssetClass.STOCKS,
    nowMs: Long = System.currentTimeMillis()
): Boolean {
    if (isExchangeMarketOpen(exchange, symbol, assetClass, nowMs)) return true
    if (assetClass != AssetClass.STOCKS && assetClass != AssetClass.INDICES) return false
    val (tzId, _) = resolveStockMarketSchedule(exchange, symbol)
    if (tzId != "America/New_York") return false
    val cal = Calendar.getInstance(TimeZone.getTimeZone(tzId)).apply { timeInMillis = nowMs }
    val dow = cal.get(Calendar.DAY_OF_WEEK)
    if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return false
    val minOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    return minOfDay in (4 * 60) until (20 * 60)
}

fun computeCandleCountdown(
    lastBarTimestampSec: Long,
    timeframe: ChartTimeframe,
    nowMs: Long = System.currentTimeMillis(),
    assetClass: AssetClass = AssetClass.STOCKS,
    exchange: String = "",
    symbol: String = "",
    sessionStartSec: Long = 0L,
    sessionEndSec: Long = 0L
): CandleCountdownState {
    val bucketSec = candleDurationSeconds(timeframe).coerceAtLeast(60L)
    if (!isExchangeMarketOpen(exchange, symbol, assetClass, nowMs, sessionStartSec, sessionEndSec)) {
        return CandleCountdownState(
            remainingSec = 0L,
            bucketSec = bucketSec,
            formattedTimer = "CLOSED",
            isMarketClosed = true,
            progressFraction = 1f
        )
    }

    val nowSec = nowMs / 1000L
    val anchorSec = if (lastBarTimestampSec > 0L) lastBarTimestampSec else (nowSec / bucketSec) * bucketSec
    val elapsedSinceOpen = (nowSec - anchorSec).coerceAtLeast(0L)

    val closedThresholdSec = when {
        assetClass == AssetClass.CRYPTO -> Long.MAX_VALUE
        timeframe.isIntraday -> maxOf(bucketSec * 2L, 600L)
        timeframe == ChartTimeframe.Y5 || timeframe == ChartTimeframe.MAX -> maxOf(bucketSec + 172_800L, 172_800L)
        else -> bucketSec + 14_400L
    }

    if (elapsedSinceOpen > closedThresholdSec) {
        return CandleCountdownState(
            remainingSec = 0L,
            bucketSec = bucketSec,
            formattedTimer = "CLOSED",
            isMarketClosed = true,
            progressFraction = 1f
        )
    }

    val isDailyBar = timeframe in setOf(
        ChartTimeframe.M1,
        ChartTimeframe.M3,
        ChartTimeframe.M6,
        ChartTimeframe.YTD,
        ChartTimeframe.Y1
    )
    val rem = if (assetClass != AssetClass.CRYPTO && isDailyBar && sessionEndSec > nowSec) {
        (sessionEndSec - nowSec).coerceAtLeast(1L)
    } else if (elapsedSinceOpen < bucketSec) {
        bucketSec - elapsedSinceOpen
    } else {
        val mod = elapsedSinceOpen % bucketSec
        if (mod == 0L) bucketSec else bucketSec - mod
    }
    val progress = ((bucketSec - rem).toFloat() / bucketSec.toFloat()).coerceIn(0f, 1f)
    return CandleCountdownState(
        remainingSec = rem,
        bucketSec = bucketSec,
        formattedTimer = formatCandleCountdown(rem),
        isMarketClosed = false,
        progressFraction = progress
    )
}

enum class SignalTier(val label: String) {
    STRONG_BUY("STRONG BUY"),
    BUY("BUY"),
    HOLD("HOLD"),
    SELL("SELL"),
    STRONG_SELL("STRONG SELL")
}

enum class RlAction(val label: String, val guidance: String) {
    ENTER_LONG("ENTER / ACCUMULATE", "Q-policy favors long exposure on trend & momentum edge."),
    HOLD_POSITION("HOLD POSITION", "Maintain current allocation; trend intact with controlled risk."),
    TRIM_REDUCE("TRIM / PARTIAL EXIT", "Take partial profits; elevated overbought or volatility risk."),
    STAY_FLAT("EXIT / STAY FLAT", "Capital preservation mode; unfavorable risk-adjusted reward.")
}

data class OhlcvBar(
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

data class TradingViewQuote(
    val symbol: String,
    val exchange: String,
    val companyName: String,
    val sector: String,
    val price: Double,
    val changePct: Double,
    val volume: Long,
    val avgVolume10d: Long,
    val marketCap: Double,
    val tvRecommendAll: Double,
    val tvRecommendMa: Double,
    val tvRecommendOsc: Double,
    val tvRsi: Double?,
    val tvMacd: Double?,
    val tvMacdSignal: Double?,
    val tvEma20: Double?,
    val tvSma50: Double?,
    val tvSma200: Double?,
    val tvAdx: Double?,
    val tvAtr: Double?,
    val high52w: Double?,
    val low52w: Double?,
    val sentimentScore: Int,
    val sentimentLabel: String,
    val fetchedAtMs: Long = System.currentTimeMillis(),
    val assetClass: AssetClass = AssetClass.STOCKS,
    val tvTicker: String = "",
    val marketSessionStartSec: Long = 0L,
    val marketSessionEndSec: Long = 0L,
    val exchangeTimezoneName: String = ""
)

data class SymbolSearchResult(
    val symbol: String,
    val exchange: String,
    val description: String,
    val type: String,
    val assetClass: AssetClass = AssetClass.STOCKS,
    val tvTicker: String = ""
)

enum class OscillatorType(val label: String, val isPremium: Boolean = false) {
    RSI("RSI (14)"),
    MACD("MACD (12,26,9)"),
    STOCHASTIC("Stochastic"),
    MFI("MFI (14)"),
    SQUEEZE_MOMENTUM("PRO: Squeeze", isPremium = true)
}

enum class ChartCandleStyle(val label: String, val shortLabel: String) {
    CANDLES("Candlesticks", "Candles"),
    HEIKIN_ASHI("PRO: Heikin-Ashi", "Heikin-Ashi"),
    AREA_LINE("Area Line", "Line")
}

enum class ChartDrawingTool(val label: String) {
    CURSOR_PAN("Pan / Zoom"),
    CROSSHAIR("Crosshair"),
    RULER_MEASURE("Measure"),
    HORIZONTAL_LINE("H-Line"),
    TRENDLINE("Trendline"),
    LONG_POSITION("Long R:R"),
    SHORT_POSITION("Short R:R")
}

data class ChartHorizontalDrawing(
    val id: Long,
    val price: Double,
    val label: String = "Level"
)

data class ChartTrendDrawing(
    val id: Long,
    val startBarIndex: Int,
    val startPrice: Double,
    val endBarIndex: Int,
    val endPrice: Double
)

data class ChartPositionOverlay(
    val isLong: Boolean,
    val entryPrice: Double,
    val stopLossPrice: Double,
    val targetPrice: Double,
    val shares: Double = 0.0,
    val riskCash: Double = 0.0,
    val rewardCash: Double = 0.0
)

data class PivotLevels(
    val pivot: Double,
    val r1: Double,
    val r2: Double,
    val s1: Double,
    val s2: Double
)

data class FibonacciLevels(
    val swingHigh: Double,
    val swingLow: Double,
    val level236: Double,
    val level382: Double,
    val level500: Double,
    val level618: Double,
    val level786: Double
)

data class IndicatorSignalItem(
    val name: String,
    val valueFormatted: String,
    val stance: String,
    val bullish: Boolean?
)

data class ChartTradeMarker(
    val barIndex: Int,
    val timestampSec: Long,
    val isBuy: Boolean,
    val price: Double,
    val reason: String,
    val score: Int = 70,
    val isStrong: Boolean = false,
    val stopLossPrice: Double? = null,
    val targetPrice: Double? = null
)

enum class SmartMoneyZoneType(val tag: String) {
    BULLISH_FVG("FVG+"),
    BEARISH_FVG("FVG-"),
    BULLISH_OB("OB+"),
    BEARISH_OB("OB-")
}

data class SmartMoneyZone(
    val startBarIndex: Int,
    val endBarIndex: Int,
    val lowPrice: Double,
    val highPrice: Double,
    val isBullish: Boolean,
    val type: SmartMoneyZoneType
)

data class VolumeProfileBin(
    val lowPrice: Double,
    val highPrice: Double,
    val bullVolume: Double,
    val bearVolume: Double
) {
    val totalVolume: Double get() = bullVolume + bearVolume
}

data class VolumeProfileResult(
    val bins: List<VolumeProfileBin>,
    val pocPrice: Double,
    val vahPrice: Double,
    val valPrice: Double,
    val maxBucketVolume: Double
)

data class TrendlinePoint(
    val barIndex: Int,
    val price: Double
)

data class AutoTrendline(
    val isSupport: Boolean,
    val start: TrendlinePoint,
    val end: TrendlinePoint,
    val projectedCurrentPrice: Double,
    val slopePerBar: Double,
    val touches: Int,
    val status: String, // e.g., "Rising Support", "Breakout Above", "Resistance Cap"
    val breakoutTriggered: Boolean = false
)

data class AutoFibonacciSetup(
    val anchorLowBar: Int,
    val anchorHighBar: Int,
    val swingLow: Double,
    val swingHigh: Double,
    val isBullishImpulse: Boolean,
    val level236: Double,
    val level382: Double,
    val level500: Double,
    val level618: Double,
    val level786: Double,
    val ext1272: Double,
    val ext1618: Double,
    val activeZoneLabel: String
)

data class PatternLineSegment(
    val startBar: Int,
    val startPrice: Double,
    val endBar: Int,
    val endPrice: Double,
    val isBullishColor: Boolean
)

data class RecognizedPattern(
    val name: String,
    val category: String, // "Chart Structure" or "Candlestick"
    val isBullish: Boolean?,
    val historicalWinRatePct: Int,
    val historicalMatches: Int,
    val historicalWins: Int,
    val avgForwardMovePct: Double,
    val confidencePct: Int,
    val targetPrice: Double?,
    val invalidationPrice: Double?,
    val summary: String,
    val lines: List<PatternLineSegment> = emptyList()
)

data class PatternBotStatus(
    val botName: String,
    val stateLabel: String, // "LONG TRIGGERED", "SHORT TRIGGERED", "ARMED", "WATCHING"
    val isBullish: Boolean?,
    val triggerCondition: String,
    val entryPrice: Double,
    val stopLossPrice: Double,
    val targetPrice: Double,
    val confidencePct: Int
)

data class ChartStructureAnalysis(
    val trendlines: List<AutoTrendline> = emptyList(),
    val autoFibonacci: AutoFibonacciSetup? = null,
    val patterns: List<RecognizedPattern> = emptyList(),
    val patternBots: List<PatternBotStatus> = emptyList()
)

data class IntradayScanSetup(
    val symbol: String,
    val exchange: String,
    val companyName: String,
    val currencySymbol: String,
    val timeframe: ChartTimeframe,
    val currentPrice: Double,
    val changePct: Double,
    val isBullishSetup: Boolean,
    val signalLabel: String, // "STRONG BUY", "BUY", "STRONG SELL", "SELL", "WATCH"
    val confluenceScore: Int,
    val setupReason: String,
    val patternName: String?,
    val patternOddsPct: Int?,
    val entryLow: Double,
    val entryHigh: Double,
    val stopLossPrice: Double,
    val takeProfit1: Double,
    val riskRewardRatio: Double,
    val volumeRatio: Double,
    val rsi14: Double,
    val lastBarTimestampSec: Long,
    val assetClass: AssetClass = AssetClass.STOCKS,
    val tvTicker: String = ""
)

data class TechnicalAnalysisResult(
    val symbol: String,
    val currentPrice: Double,
    val rsi14: Double,
    val macd: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val ema9: Double,
    val ema21: Double,
    val ema50: Double,
    val ema200: Double,
    val sma20: Double,
    val sma50: Double,
    val sma200: Double,
    val bollingerUpper: Double,
    val bollingerMiddle: Double,
    val bollingerLower: Double,
    val bollingerPercentB: Double,
    val atr14: Double,
    val stochK: Double,
    val stochD: Double,
    val adx14: Double,
    val volumeRatio: Double,
    val vwap: Double,
    val supertrend: Double,
    val supertrendBullish: Boolean,
    val mfi14: Double,
    val cci20: Double,
    val williamsR14: Double,
    val obvTrendBullish: Boolean,
    val obvChangePct: Double,
    val pivotLevels: PivotLevels,
    val fibLevels: FibonacciLevels,
    val ema21Series: List<Double?>,
    val ema50Series: List<Double?>,
    val ema9Series: List<Double?> = emptyList(),
    val sma200Series: List<Double?> = emptyList(),
    val bollingerUpperSeries: List<Double?>,
    val bollingerLowerSeries: List<Double?>,
    val vwapSeries: List<Double?>,
    val supertrendSeries: List<Double?>,
    val supertrendBullSeries: List<Boolean?>,
    val rsiSeries: List<Double?>,
    val macdSeries: List<Double?>,
    val macdSignalSeries: List<Double?>,
    val macdHistSeries: List<Double?>,
    val stochKSeries: List<Double?>,
    val stochDSeries: List<Double?>,
    val mfiSeries: List<Double?>,
    val ichimokuTenkanSeries: List<Double?> = emptyList(),
    val ichimokuKijunSeries: List<Double?> = emptyList(),
    val ichimokuSenkouASeries: List<Double?> = emptyList(),
    val ichimokuSenkouBSeries: List<Double?> = emptyList(),
    val squeezeMomentumSeries: List<Double?> = emptyList(),
    val squeezeOnSeries: List<Boolean?> = emptyList(),
    val smartMoneyZones: List<SmartMoneyZone> = emptyList(),
    val tradeMarkers: List<ChartTradeMarker>,
    val entryZoneLow: Double,
    val entryZoneHigh: Double,
    val stopLossLevel: Double,
    val takeProfit1: Double,
    val takeProfit2: Double,
    val riskRewardRatio: Double,
    val compositeScore: Int,
    val signalTier: SignalTier,
    val breakdown: List<IndicatorSignalItem>,
    val structureAnalysis: ChartStructureAnalysis? = null
)

data class RlPolicyResult(
    val symbol: String,
    val optimalAction: RlAction,
    val confidencePct: Int,
    val qLong: Double,
    val qFlat: Double,
    val qReduce: Double,
    val currentStateDescription: String,
    val historicalWinRatePct: Double,
    val strategyReturnPct: Double,
    val buyAndHoldReturnPct: Double,
    val sharpeRatio: Double,
    val maxDrawdownPct: Double,
    val episodesTrained: Int,
    val strategyEquityCurve: List<Double>,
    val benchmarkEquityCurve: List<Double>,
    val rationale: String,
    val backtestTimestampsSec: List<Long> = emptyList()
)

enum class PredictionDirectionVote(val label: String) {
    BULLISH("BULLISH"),
    NEUTRAL("NEUTRAL"),
    BEARISH("BEARISH")
}

data class AiAgentPrediction(
    val agentId: String,
    val agentName: String,
    val specialty: String,
    val direction: PredictionDirectionVote,
    val upProbabilityPct: Int,
    val confidencePercent: Int,
    val targetLow: Double,
    val targetBase: Double,
    val targetHigh: Double,
    val keySignal: String,
    val horizonNote: String,
    val weight: Double
)

data class AiForecastResult(
    val symbol: String,
    val shortTermBias: String,
    val mediumTermBias: String,
    val longTermThesis: String,
    val projectedTargetLow: Double,
    val projectedTargetBase: Double,
    val projectedTargetHigh: Double,
    val confidencePercent: Int,
    val sentimentScore: Int,
    val sentimentLabel: String,
    val keyCatalysts: List<String>,
    val keyRiskFactors: List<String>,
    val entryExitGuidance: String,
    val riskManagementAdvice: String,
    val agentPredictions: List<AiAgentPrediction> = emptyList(),
    val consensusVerdict: String = "",
    val agreementPercent: Int = 0,
    val bullishVotes: Int = 0,
    val neutralVotes: Int = 0,
    val bearishVotes: Int = 0,
    val ensembleSpreadPct: Double = 0.0,
    val comparisonSummary: String = "",
    val recommendedAction: String = "",
    val conformalLowPrice: Double? = null,
    val conformalHighPrice: Double? = null,
    val tailRiskCvarNote: String = "",
    val generatedAtMs: Long = System.currentTimeMillis()
)

enum class AlertSeverity {
    CRITICAL,
    WARNING,
    INFO
}

data class TriggeredRiskAlert(
    val id: String,
    val symbol: String,
    val title: String,
    val detail: String,
    val severity: AlertSeverity
)

enum class MarketRegime(val label: String) {
    BULL_TREND("Bullish Trend"),
    BEAR_TREND("Bearish Trend"),
    LOW_VOL_RANGE("Low-Vol Mean Reversion"),
    HIGH_VOL_CHOP("High-Vol Chop"),
    PANIC_STRESS("Volatility Stress")
}

data class TripleBarrierSummary(
    val takeProfitPrice: Double,
    val stopLossPrice: Double,
    val verticalHorizonBars: Int,
    val tpFirstProbPct: Int,
    val slFirstProbPct: Int,
    val timeExpiryProbPct: Int,
    val historicalSampleCount: Int,
    val historicalTpHitRatePct: Int,
    val expectedPayoffR: Double
)

data class MetaLabelDecision(
    val primarySignalLabel: String,
    val metaPassProbabilityPct: Int,
    val passedFilter: Boolean,
    val falsePositiveReductionNote: String
)

data class FeatureStationarityStats(
    val fractionalDiffD: Double,
    val fracDiffZScore: Double,
    val stationarityScore: Int,
    val volatilityNormalizedMove: Double,
    val atrPct: Double,
    val volumeClockBarCount: Int,
    val orderFlowImbalancePct: Double,
    val spreadExpansionRatio: Double,
    val vwapDivergenceAtr: Double,
    val liquidityToxicityScore: Int
)

data class CpcvValidationReport(
    val numSplits: Int,
    val purgeBars: Int,
    val embargoBars: Int,
    val outOfSampleHitRatePct: Int,
    val brierSkillScore: Double,
    val overfitRiskLabel: String,
    val prunedDecayingFeatures: List<String>,
    val activeFeatureMda: List<Pair<String, Int>>
)

data class BaseLearnerVote(
    val modelFamily: String,
    val rawProbPct: Int,
    val calibratedProbPct: Int,
    val weightPct: Int,
    val signalLabel: String
)

data class CrossAssetContext(
    val benchmarkSymbol: String,
    val benchmarkChangePct: Double,
    val correlationToBenchmark: Double,
    val volatilityIndexSymbol: String?,
    val volatilityIndexLevel: Double?,
    val volatilityIndexChangePct: Double?,
    val macroSummary: String
)

data class ExplainableFeatureContribution(
    val featureName: String,
    val contributionPoints: Double,
    val detail: String
)

data class DriftAndEscalationStatus(
    val driftDetected: Boolean,
    val driftScorePct: Int,
    val rollingHitRatePct: Int,
    val calibrationAdjustmentNote: String,
    val escalateToHuman: Boolean,
    val escalationReasons: List<String>
)

data class SignalProcessingProfile(
    val kalmanFairValue: Double,
    val kalmanZScore: Double,
    val hurstExponent: Double,
    val hurstRegimeLabel: String,
    val sampleEntropy: Double,
    val waveletTrendEnergyPct: Int,
    val dominantCyclePeriodBars: Int,
    val cyclePhaseLabel: String
)

data class StochasticAndCausalProfile(
    val garchAnnualizedVolPct: Double,
    val volExpansionRatio: Double,
    val jumpIntensityPct: Int,
    val hawkesBurstScore: Int,
    val wassersteinShiftScore: Double,
    val grangerBenchmarkLeadScore: Int,
    val cointegrationSpreadZ: Double,
    val mcVar95Pct: Double,
    val mcCvar95Pct: Double,
    val conformalLowPrice: Double,
    val conformalHighPrice: Double
)

data class InstitutionalQuantReport(
    val regime: MarketRegime,
    val regimeConfidencePct: Int,
    val tripleBarrier: TripleBarrierSummary,
    val metaLabel: MetaLabelDecision,
    val features: FeatureStationarityStats,
    val cpcv: CpcvValidationReport,
    val stackedModels: List<BaseLearnerVote>,
    val rawStackedUpProbPct: Int,
    val calibratedUpProbPct: Int,
    val crossAsset: CrossAssetContext,
    val xaiAttributions: List<ExplainableFeatureContribution>,
    val driftAndEscalation: DriftAndEscalationStatus,
    val probabilityHeadline: String,
    val signalProcessing: SignalProcessingProfile? = null,
    val stochasticAndCausal: StochasticAndCausalProfile? = null
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Streaming(val partialText: String) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
