package com.example.data.firebase

import android.util.Log
import com.example.data.model.AiForecastResult
import com.example.data.model.AssetClass
import com.example.data.model.Position
import com.example.data.model.PredictionDirectionVote
import com.example.data.model.RiskProfile
import com.example.data.model.RlPolicyResult
import com.example.data.model.TechnicalAnalysisResult
import com.example.data.model.TradingViewQuote
import com.example.data.model.findMatchingQuote
import com.example.data.model.formatAssetNumber
import com.example.data.remote.currencyFor
import com.example.data.remote.isIndianStock
import com.example.quant.AiPredictorOutput
import com.example.quant.EnsemblePredictionAggregator
import com.example.quant.PredictionEngine
import com.example.quant.StrongPredictionResult
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

class AiForecastRepository {

    private val appCheckRecoveryMutex = Mutex()
    @Volatile
    private var lastCallFailedAppCheck = false

    private val agentForecastSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "directionVote" to Schema.enumeration(
                    values = listOf("BULLISH", "NEUTRAL", "BEARISH"),
                    description = "Primary directional vote"
                ),
                "shortTermBias" to Schema.string(description = "Short-term (1-2 weeks) directional market bias"),
                "mediumTermBias" to Schema.string(description = "Medium-term (1-3 months) directional trend outlook"),
                "upProbabilityPct" to Schema.integer(description = "Estimated upside probability percentage from 5 to 95"),
                "confidencePercent" to Schema.integer(description = "Predictor conviction from 10 to 98"),
                "sentimentScore" to Schema.integer(description = "Sentiment score from -100 to 100"),
                "projectedTargetLow" to Schema.double(description = "Conservative bear-case price target in asset currency"),
                "projectedTargetBase" to Schema.double(description = "Base-case 3-6 month price target in asset currency"),
                "projectedTargetHigh" to Schema.double(description = "Bull-case upside price target in asset currency"),
                "keySignal" to Schema.string(description = "One crisp 3-6 word headline signal from this specialist lens"),
                "thesis" to Schema.string(description = "Concise 2-sentence institutional thesis from this specialist perspective"),
                "keyCatalysts" to Schema.array(
                    items = Schema.string(),
                    description = "2 concise catalysts or setups supporting the view"
                ),
                "keyRiskFactors" to Schema.array(
                    items = Schema.string(),
                    description = "2 concise risk factors or price invalidation levels"
                ),
                "entryExitGuidance" to Schema.string(description = "Concrete entry zone, stop-loss, and scaling profit plan"),
                "riskManagementAdvice" to Schema.string(description = "Sizing and capital preservation guidance tailored to user risk limits")
            )
        )
    }

    private fun structuredConfig(temp: Float, level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = agentForecastSchema
        temperature = temp
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    // Specialist Predictor 1: Technical & Market Structure AI
    private val technicalStrategistPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_HYDROGEN,
            generationConfig = structuredConfig(temp = 0.15f, level = ThinkingLevel.LOW)
        )
    }
    private val technicalStrategistFallback by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_FLASH_LITE,
            generationConfig = structuredConfig(temp = 0.15f, level = ThinkingLevel.MINIMAL)
        )
    }

    // Specialist Predictor 2: Fast Quantitative & RL Probability AI
    private val quantAnalystPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_FLASH_LITE,
            generationConfig = structuredConfig(temp = 0.15f, level = ThinkingLevel.MINIMAL)
        )
    }
    private val quantAnalystFallback by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_HYDROGEN,
            generationConfig = structuredConfig(temp = 0.15f, level = ThinkingLevel.LOW)
        )
    }

    // Specialist Predictor 3: Econometric, Signal Processing & Causal Tail-Risk AI
    private val econometricTailRiskPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_FLASH_LITE,
            generationConfig = structuredConfig(temp = 0.20f, level = ThinkingLevel.MINIMAL)
        )
    }
    private val econometricTailRiskFallback by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_HYDROGEN,
            generationConfig = structuredConfig(temp = 0.20f, level = ThinkingLevel.LOW)
        )
    }

    // Specialist Predictor 4: Institutional Macro & Risk Sentinel AI
    private val riskSentinelPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_HYDROGEN,
            generationConfig = structuredConfig(temp = 0.25f, level = ThinkingLevel.LOW)
        )
    }
    private val riskSentinelFallback by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_FLASH_LITE,
            generationConfig = structuredConfig(temp = 0.25f, level = ThinkingLevel.MINIMAL)
        )
    }

    private val streamingPrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_HYDROGEN,
            generationConfig = generationConfig {
                temperature = 0.3f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val streamingFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_FLASH_LITE,
            generationConfig = generationConfig {
                temperature = 0.3f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        val message = e.message.orEmpty().lowercase(Locale.US)
        if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
            return false
        }
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }

    private fun wrapFinalAiError(e: Exception): Exception {
        val raw = e.localizedMessage ?: e.message.orEmpty()
        return if (raw.contains("internal error", ignoreCase = true)) {
            IllegalStateException(
                "AI service returned a temporary internal error across primary and fallback models. Please retry in a moment.",
                e
            )
        } else {
            e
        }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error (${e.message}); falling back", e)
        }
        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw wrapFinalAiError(e)
        }
    }

    suspend fun generatePredictiveForecast(
        quote: TradingViewQuote,
        technicals: TechnicalAnalysisResult,
        rlPolicy: RlPolicyResult,
        riskProfile: RiskProfile,
        quantPrediction: StrongPredictionResult? = null
    ): AiForecastResult {
        forceRefreshAppCheckIfNeeded()
        val curr = currencyFor(quote.exchange, quote.symbol)
        val currCode = when (curr) {
            "₹" -> "INR"
            "€" -> "EUR"
            "£" -> "GBP"
            "¥" -> "JPY"
            "" -> if (quote.assetClass == AssetClass.FOREX && quote.symbol.length >= 6) {
                quote.symbol.takeLast(3)
            } else {
                "POINTS"
            }
            else -> "USD"
        }
        val telemetryBlock = buildSharedTelemetry(
            quote = quote,
            technicals = technicals,
            rlPolicy = rlPolicy,
            riskProfile = riskProfile,
            quantPrediction = quantPrediction,
            curr = curr,
            currCode = currCode
        )

        val techPrompt = buildString {
            appendLine("ROLE: AI Technical & Price-Action Strategist.")
            appendLine("Focus heavily on chart structure, Supertrend, Ichimoku Cloud, TTM Squeeze, Smart Money FVG/Order Blocks, VWAP, Kalman fair-value z-score, Fourier cycle phase, and Fibonacci pivots.")
            appendLine(telemetryBlock)
            appendLine("Keep projectedTargetLow < projectedTargetBase < projectedTargetHigh in $currCode, anchored strictly to ATR, pivots, conformal bounds, and 52W range.")
        }

        val quantPrompt = buildString {
            appendLine("ROLE: AI Quantitative, Reservoir & Reinforcement-Learning Analyst.")
            appendLine("Focus heavily on 4-family stack (Boosted Stumps, Sequence Attention, L2 Ridge, Echo State Reservoir), Triple-Barrier odds, Meta-Labeling, CPCV OOS accuracy, Q-Learning Q-values, and Sharpe ratio.")
            appendLine(telemetryBlock)
            appendLine("Keep projectedTargetLow < projectedTargetBase < projectedTargetHigh in $currCode calibrated to statistical volatility.")
        }

        val econometricPrompt = buildString {
            appendLine("ROLE: AI Econometric, Causal Inference & Tail-Risk Analyst.")
            appendLine("Focus heavily on Kalman Filter fair value, Hurst Exponent regime persistence, Sample Entropy, Haar Wavelet trend energy, GARCH(1,1) vol expansion, Jump-Diffusion VaR/CVaR, Hawkes burst clusters, 1-Wasserstein shift, Granger causality lead score, cointegration spread Z, and Split-Conformal 80% intervals.")
            appendLine(telemetryBlock)
            appendLine("Keep projectedTargetLow < projectedTargetBase < projectedTargetHigh in $currCode tightly grounded in conformal quantile bounds and tail-risk symmetry.")
        }

        val riskPrompt = buildString {
            appendLine("ROLE: AI Macro Sentiment & Risk Sentinel.")
            appendLine("Focus heavily on TradingView institutional rating consensus, cross-asset macro beta, Wasserstein drift, MC 95% CVaR downside tail, OBV accumulation/distribution, and strict adherence to user risk limits.")
            appendLine(telemetryBlock)
            appendLine("Keep projectedTargetLow < projectedTargetBase < projectedTargetHigh in $currCode with disciplined capital protection.")
        }

        suspend fun runAllPredictors(): List<Result<AiPredictorOutput>> = coroutineScope {
            val dTech = async {
                runAgentPrediction(
                    primaryModel = technicalStrategistPrimary,
                    fallbackModel = technicalStrategistFallback,
                    agentId = "tech_strategist",
                    agentName = "AI Technical Strategist",
                    specialty = "Chart Structure, SMC & Cycles",
                    weight = 0.26,
                    prompt = techPrompt,
                    referencePrice = quote.price
                )
            }
            val dQuant = async {
                runAgentPrediction(
                    primaryModel = quantAnalystPrimary,
                    fallbackModel = quantAnalystFallback,
                    agentId = "quant_rl_analyst",
                    agentName = "AI Quant, Reservoir & RL",
                    specialty = "4-Model Stack, Q-Policy & CPCV",
                    weight = 0.22,
                    prompt = quantPrompt,
                    referencePrice = quote.price
                )
            }
            val dEcon = async {
                runAgentPrediction(
                    primaryModel = econometricTailRiskPrimary,
                    fallbackModel = econometricTailRiskFallback,
                    agentId = "econometric_causal_analyst",
                    agentName = "AI Econometric & Causal",
                    specialty = "Kalman, Hurst, GARCH, Granger & CVaR",
                    weight = 0.18,
                    prompt = econometricPrompt,
                    referencePrice = quote.price
                )
            }
            val dRisk = async {
                runAgentPrediction(
                    primaryModel = riskSentinelPrimary,
                    fallbackModel = riskSentinelFallback,
                    agentId = "risk_sentinel",
                    agentName = "AI Macro & Risk Sentinel",
                    specialty = "Tail-Risk, Drift & Downside Guard",
                    weight = 0.18,
                    prompt = riskPrompt,
                    referencePrice = quote.price
                )
            }
            listOf(dTech.await(), dQuant.await(), dEcon.await(), dRisk.await())
        }

        var outcomes = runAllPredictors()
        var successes = outcomes.mapNotNull { it.getOrNull() }
        if (successes.isEmpty()) {
            val firstErr = outcomes.firstNotNullOfOrNull { it.exceptionOrNull() }
            if (firstErr != null && isAppCheckError(firstErr)) {
                lastCallFailedAppCheck = true
                val recovery = tryRecoverWithRecaptchaFallback()
                if (recovery.isSuccess) {
                    val retryOutcomes = runAllPredictors()
                    val retrySuccesses = retryOutcomes.mapNotNull { it.getOrNull() }
                    if (retrySuccesses.isNotEmpty()) {
                        lastCallFailedAppCheck = false
                        successes = retrySuccesses
                    } else {
                        val retryErr = retryOutcomes.firstNotNullOfOrNull { it.exceptionOrNull() } ?: firstErr
                        if (isAppCheckError(retryErr)) {
                            restoreDebugAppCheckProvider()
                            throw IllegalStateException(
                                formatAppCheckFailureMessage(firstErr, retryErr.message),
                                firstErr
                            )
                        }
                        throw retryErr
                    }
                } else {
                    val recMsg = recovery.exceptionOrNull()?.message
                    Log.w(TAG, "reCAPTCHA fallback skipped/failed: $recMsg")
                    throw IllegalStateException(
                        formatAppCheckFailureMessage(firstErr, recMsg),
                        firstErr
                    )
                }
            } else {
                throw firstErr ?: IllegalStateException("All AI predictors returned empty responses.")
            }
        } else {
            lastCallFailedAppCheck = false
        }

        val anchorQuant = quantPrediction ?: PredictionEngine.predict(
            symbol = quote.symbol,
            bars = emptyList(),
            tech = technicals,
            rl = rlPolicy,
            quote = quote,
            currencySymbol = curr
        )

        return EnsemblePredictionAggregator.synthesizeEnsemble(
            quote = quote,
            technicals = technicals,
            rlPolicy = rlPolicy,
            riskProfile = riskProfile,
            cloudPredictions = successes,
            quantPrediction = anchorQuant,
            currencySymbol = curr
        )
    }

    private suspend fun runAgentPrediction(
        primaryModel: GenerativeModel,
        fallbackModel: GenerativeModel,
        agentId: String,
        agentName: String,
        specialty: String,
        weight: Double,
        prompt: String,
        referencePrice: Double
    ): Result<AiPredictorOutput> {
        return try {
            val jsonText = runWithFallback(primaryModel, fallbackModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                val text = buffer.toString()
                if (text.isBlank()) {
                    throw IllegalStateException("$agentName returned empty response.")
                }
                text
            }
            val json = JSONObject(jsonText)

            val catalystsArr = json.optJSONArray("keyCatalysts")
            val risksArr = json.optJSONArray("keyRiskFactors")
            val catalysts = if (catalystsArr != null) {
                (0 until catalystsArr.length()).map { catalystsArr.optString(it).trim() }.filter { it.isNotEmpty() }
            } else emptyList()
            val risks = if (risksArr != null) {
                (0 until risksArr.length()).map { risksArr.optString(it).trim() }.filter { it.isNotEmpty() }
            } else emptyList()

            val rawLow = json.optDouble("projectedTargetLow", referencePrice * 0.92)
                .takeIf { it.isFinite() && it > 0.0 } ?: (referencePrice * 0.92)
            val rawBase = json.optDouble("projectedTargetBase", referencePrice * 1.06)
                .takeIf { it.isFinite() && it > 0.0 } ?: (referencePrice * 1.06)
            val rawHigh = json.optDouble("projectedTargetHigh", referencePrice * 1.18)
                .takeIf { it.isFinite() && it > 0.0 } ?: (referencePrice * 1.18)
            val ordered = listOf(rawLow, rawBase, rawHigh).sorted()

            val voteRaw = json.optString("directionVote", "NEUTRAL").trim().uppercase(Locale.US)
            val vote = when (voteRaw) {
                "BULLISH" -> PredictionDirectionVote.BULLISH
                "BEARISH" -> PredictionDirectionVote.BEARISH
                else -> PredictionDirectionVote.NEUTRAL
            }

            Result.success(
                AiPredictorOutput(
                    agentId = agentId,
                    agentName = agentName,
                    specialty = specialty,
                    weight = weight,
                    shortTermBias = json.optString("shortTermBias", "Neutral"),
                    mediumTermBias = json.optString("mediumTermBias", "Constructive"),
                    directionVote = vote,
                    upProbabilityPct = json.optInt("upProbabilityPct", 50).coerceIn(1, 99),
                    confidencePercent = json.optInt("confidencePercent", 65).coerceIn(1, 99),
                    sentimentScore = json.optInt("sentimentScore", 0).coerceIn(-100, 100),
                    targetLow = ordered[0],
                    targetBase = ordered[1],
                    targetHigh = ordered[2],
                    keySignal = json.optString("keySignal", vote.label),
                    thesis = json.optString("thesis", ""),
                    catalysts = catalysts,
                    riskFactors = risks,
                    entryExitGuidance = json.optString("entryExitGuidance", ""),
                    riskManagementAdvice = json.optString("riskManagementAdvice", "")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$agentName inference error: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun buildSharedTelemetry(
        quote: TradingViewQuote,
        technicals: TechnicalAnalysisResult,
        rlPolicy: RlPolicyResult,
        riskProfile: RiskProfile,
        quantPrediction: StrongPredictionResult?,
        curr: String,
        currCode: String
    ): String {
        val tenkan = technicals.ichimokuTenkanSeries.lastOrNull { it != null }
        val kijun = technicals.ichimokuKijunSeries.lastOrNull { it != null }
        val squeezeMom = technicals.squeezeMomentumSeries.lastOrNull { it != null }
        val squeezeOn = technicals.squeezeOnSeries.lastOrNull { it != null }
        val inst = quantPrediction?.institutionalReport

        val ex = quote.exchange
        val sym = quote.symbol

        return buildString {
            appendLine("ASSET: ${quote.symbol} (${quote.companyName}) | Currency: $currCode ($curr)")
            appendLine("=== LIVE MARKET DATA (TradingView) ===")
            appendLine("Price: $curr${fmtPrice(quote.price, ex, sym)} (${String.format(Locale.US, "%+.2f", quote.changePct)}%)")
            appendLine("Sector: ${quote.sector} | Exchange: ${quote.exchange}")
            appendLine("52W Range: $curr${fmtPrice(quote.low52w ?: quote.price * 0.8, ex, sym)} - $curr${fmtPrice(quote.high52w ?: quote.price * 1.2, ex, sym)}")
            appendLine("TV Consensus (All / MA / Osc): ${fmt(quote.tvRecommendAll)} / ${fmt(quote.tvRecommendMa)} / ${fmt(quote.tvRecommendOsc)}")
            appendLine("TV Sentiment Score: ${quote.sentimentScore} (${quote.sentimentLabel})")
            appendLine()
            if (inst != null) {
                appendLine("=== INSTITUTIONAL QUANT & VALIDATION ARCHITECTURE ===")
                appendLine("Market Regime: ${inst.regime.label} (${inst.regimeConfidencePct}% conf)")
                appendLine("Triple-Barrier Odds: ${inst.probabilityHeadline} | TP=${inst.tripleBarrier.tpFirstProbPct}%, Timeout=${inst.tripleBarrier.timeExpiryProbPct}%, SL=${inst.tripleBarrier.slFirstProbPct}% | Exp R=${fmt(inst.tripleBarrier.expectedPayoffR)}")
                appendLine("Meta-Labeling Gate: ${inst.metaLabel.primarySignalLabel} -> ${if (inst.metaLabel.passedFilter) "PASSED" else "FILTERED"} (${inst.metaLabel.metaPassProbabilityPct}% pass prob) | ${inst.metaLabel.falsePositiveReductionNote}")
                appendLine("Calibrated Stack Up-Prob: ${inst.calibratedUpProbPct}% (Raw ${inst.rawStackedUpProbPct}%) across [${inst.stackedModels.joinToString { "${it.modelFamily}: ${it.calibratedProbPct}%" }}]")
                appendLine("CPCV Purged OOS Validation (${inst.cpcv.numSplits} folds, purge=${inst.cpcv.purgeBars}, embargo=${inst.cpcv.embargoBars}): Hit Rate=${inst.cpcv.outOfSampleHitRatePct}% | Brier Skill=${fmt(inst.cpcv.brierSkillScore)} | Pruned Decayed Features=${inst.cpcv.prunedDecayingFeatures.ifEmpty { listOf("None") }.joinToString()}")
                appendLine("Stationarity & Microstructure: FracDiff(d=0.40) z=${fmt(inst.features.fracDiffZScore)} (${inst.features.stationarityScore}% stat) | Vol-Norm Move=${fmt(inst.features.volatilityNormalizedMove)} ATR | Order-Flow Imbalance=${fmt(inst.features.orderFlowImbalancePct)}% | Spread Ratio=${fmt(inst.features.spreadExpansionRatio)}x | Flow Toxicity=${inst.features.liquidityToxicityScore}/100")
                appendLine("Cross-Asset Macro: ${inst.crossAsset.macroSummary}")
                inst.signalProcessing?.let { sp ->
                    appendLine("Signal Processing: Kalman Fair=$curr${fmtPrice(sp.kalmanFairValue, ex, sym)} (z=${String.format(Locale.US, "%+.2f", sp.kalmanZScore)}) | Hurst=${fmt(sp.hurstExponent)} (${sp.hurstRegimeLabel}) | SampleEntropy=${fmt(sp.sampleEntropy)} | Haar Wavelet Trend Energy=${sp.waveletTrendEnergyPct}% | Fourier Cycle=${sp.dominantCyclePeriodBars} bars (${sp.cyclePhaseLabel})")
                }
                inst.stochasticAndCausal?.let { sc ->
                    appendLine("Stochastic, Causal & Conformal: GARCH(1,1) AnnVol=${fmt(sc.garchAnnualizedVolPct)}% (${fmt(sc.volExpansionRatio)}x) | JumpIntensity=${sc.jumpIntensityPct}% | HawkesBurst=${sc.hawkesBurstScore}/100 | Wasserstein-1 Shift=${fmt(sc.wassersteinShiftScore)}σ | GrangerLead=${sc.grangerBenchmarkLeadScore}/100 | CointZ=${String.format(Locale.US, "%+.2f", sc.cointegrationSpreadZ)} | Split-Conformal 80%=[$curr${fmtPrice(sc.conformalLowPrice, ex, sym)}..$curr${fmtPrice(sc.conformalHighPrice, ex, sym)}] | MC 95% VaR=-${fmt(sc.mcVar95Pct)}% / CVaR=-${fmt(sc.mcCvar95Pct)}%")
                }
                appendLine("Drift & Human Escalation: Drift=${inst.driftAndEscalation.driftScorePct}% (Detected=${inst.driftAndEscalation.driftDetected}) | EscalateToHuman=${inst.driftAndEscalation.escalateToHuman} (${inst.driftAndEscalation.escalationReasons.joinToString().ifBlank { "No anomalies" }})")
                appendLine()
            }
            appendLine("=== TECHNICAL & PRO INDICATORS (OHLCV) ===")
            appendLine("Composite Score: ${technicals.compositeScore}/100 (${technicals.signalTier.label})")
            appendLine("RSI(14): ${fmt(technicals.rsi14)} | Stochastic %K/%D: ${fmt(technicals.stochK)}/${fmt(technicals.stochD)} | MFI(14): ${fmt(technicals.mfi14)}")
            appendLine("MACD(12,26,9): ${fmtPrice(technicals.macd, ex, sym)} | Signal: ${fmtPrice(technicals.macdSignal, ex, sym)} | Hist: ${fmtPrice(technicals.macdHistogram, ex, sym)}")
            appendLine("Supertrend(10,3): $curr${fmtPrice(technicals.supertrend, ex, sym)} (${if (technicals.supertrendBullish) "Bullish" else "Bearish"}) | VWAP: $curr${fmtPrice(technicals.vwap, ex, sym)}")
            if (tenkan != null && kijun != null) {
                appendLine("Ichimoku Tenkan/Kijun: $curr${fmtPrice(tenkan, ex, sym)} / $curr${fmtPrice(kijun, ex, sym)}")
            }
            if (squeezeMom != null) {
                appendLine("TTM Squeeze: ${if (squeezeOn == true) "COMPRESSION ON" else "FIRED"} | Momentum: ${fmtPrice(squeezeMom, ex, sym)}")
            }
            appendLine("Smart Money Zones Detected: ${technicals.smartMoneyZones.size} (Bullish=${technicals.smartMoneyZones.count { it.isBullish }}, Bearish=${technicals.smartMoneyZones.count { !it.isBullish }})")
            appendLine("EMA9/21/50/200: ${fmtPrice(technicals.ema9, ex, sym)} / ${fmtPrice(technicals.ema21, ex, sym)} / ${fmtPrice(technicals.ema50, ex, sym)} / ${fmtPrice(technicals.ema200, ex, sym)}")
            appendLine("Bollinger %B: ${fmt(technicals.bollingerPercentB * 100)}% | ATR(14): $curr${fmtPrice(technicals.atr14, ex, sym)} | ADX(14): ${fmt(technicals.adx14)}")
            appendLine("Volume Ratio vs 20d Avg: ${fmt(technicals.volumeRatio)}x | CCI(20): ${fmt(technicals.cci20)} | OBV Flow: ${if (technicals.obvTrendBullish) "Accumulation" else "Distribution"}")
            appendLine("ATR Trade Levels -> Entry: $curr${fmtPrice(technicals.entryZoneLow, ex, sym)}-$curr${fmtPrice(technicals.entryZoneHigh, ex, sym)}, SL: $curr${fmtPrice(technicals.stopLossLevel, ex, sym)}, TP1: $curr${fmtPrice(technicals.takeProfit1, ex, sym)}, TP2: $curr${fmtPrice(technicals.takeProfit2, ex, sym)} (R:R ${fmt(technicals.riskRewardRatio)})")
            appendLine()
            appendLine("=== REINFORCEMENT LEARNING (Q-LEARNING) TELEMETRY ===")
            appendLine("State: ${rlPolicy.currentStateDescription}")
            appendLine("Optimal Action: ${rlPolicy.optimalAction.label} (${rlPolicy.confidencePct}% policy confidence)")
            appendLine("Q-Values -> Long: ${fmt(rlPolicy.qLong)}, Flat: ${fmt(rlPolicy.qFlat)}, Reduce: ${fmt(rlPolicy.qReduce)}")
            appendLine("Walk-Forward Backtest -> Strategy Return: ${fmt(rlPolicy.strategyReturnPct)}% vs Buy&Hold: ${fmt(rlPolicy.buyAndHoldReturnPct)}% | Win Rate: ${fmt(rlPolicy.historicalWinRatePct)}% | Sharpe: ${fmt(rlPolicy.sharpeRatio)} | Max DD: ${fmt(rlPolicy.maxDrawdownPct)}%")
            appendLine()
            appendLine("=== USER RISK PROFILE ===")
            appendLine("Tolerance: ${riskProfile.riskTolerance} | Capital: ${fmt(riskProfile.accountCapital)} | Risk/Trade: ${riskProfile.defaultRiskPerTradePct}% | Max DD Limit: ${riskProfile.maxPortfolioDrawdownPct}%")
        }
    }

    fun streamPortfolioRiskAudit(
        positions: List<Position>,
        liveQuotes: Map<String, TradingViewQuote>,
        riskProfile: RiskProfile
    ): Flow<String> = flow {
        val portCurr = if (positions.isNotEmpty() && positions.all { isIndianStock(it.exchange, it.symbol) }) "₹" else "$"
        val prompt = buildString {
            appendLine("You are an institutional portfolio risk manager. Provide a concise, actionable portfolio risk & exit-timing briefing in plain structured sections (1. Portfolio Risk Score & Concentration, 2. Stop-Loss & Drawdown Alerts, 3. Tactical Rebalancing Guidance).")
            appendLine("User Risk Profile: ${riskProfile.riskTolerance}, Capital $portCurr${fmt(riskProfile.accountCapital)}, Max Risk/Trade ${riskProfile.defaultRiskPerTradePct}%, Max Drawdown ${riskProfile.maxPortfolioDrawdownPct}%.")
            appendLine("Active Positions:")
            if (positions.isEmpty()) {
                appendLine("- No open positions yet. Advise on disciplined watchlist screening and position sizing.")
            } else {
                positions.forEach { pos ->
                    val quote = findMatchingQuote(liveQuotes, pos.symbol, pos.exchange)
                    val posEx = quote?.exchange?.ifBlank { pos.exchange } ?: pos.exchange
                    val posCurr = currencyFor(posEx, pos.symbol)
                    val curPrice = quote?.price ?: pos.avgEntryPrice
                    val pnlPct = if (pos.avgEntryPrice > 0.0) {
                        ((curPrice - pos.avgEntryPrice) / pos.avgEntryPrice) * 100.0
                    } else 0.0
                    val value = curPrice * pos.shares
                    appendLine("- ${pos.symbol}: ${pos.shares} sh @ avg $posCurr${fmtPrice(pos.avgEntryPrice, posEx, pos.symbol)} | Live $posCurr${fmtPrice(curPrice, posEx, pos.symbol)} (${String.format(Locale.US, "%+.2f", pnlPct)}%) | Value $posCurr${fmt(value)} | SL $posCurr${fmtPrice(pos.stopLossPrice, posEx, pos.symbol)} | TP $posCurr${fmtPrice(pos.takeProfitPrice, posEx, pos.symbol)} | TV RSI: ${quote?.tvRsi?.let { fmt(it) } ?: "N/A"} | TV Sentiment: ${quote?.sentimentLabel ?: "N/A"}")
                }
            }
            appendLine("Be concise, specific to the tickers and levels above, and end with a one-line informational research disclaimer.")
        }

        val accumulated = StringBuilder()
        suspend fun streamFrom(model: GenerativeModel) {
            accumulated.setLength(0)
            model.generateContentStream(prompt).collect { chunk ->
                val piece = chunk.text.orEmpty()
                if (piece.isNotEmpty()) {
                    accumulated.append(piece)
                    emit(accumulated.toString())
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("AI risk audit returned an empty stream.")
            }
        }

        suspend fun executeStream() {
            var shouldFallback = false
            try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    streamFrom(streamingPrimaryModel)
                }
                return
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                if (accumulated.isNotBlank()) throw e
                Log.w(TAG, "Streaming primary timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
                shouldFallback = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (accumulated.isNotBlank() || !isTransientAiFailure(e)) throw e
                Log.w(TAG, "Streaming primary hit transient error; falling back", e)
                shouldFallback = true
            }
            if (shouldFallback) {
                try {
                    withTimeout(FALLBACK_TIMEOUT_MS) {
                        streamFrom(streamingFallbackModel)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw wrapFinalAiError(e)
                }
            }
        }

        try {
            forceRefreshAppCheckIfNeeded()
            executeStream()
            lastCallFailedAppCheck = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isBlank() && isAppCheckError(e)) {
                lastCallFailedAppCheck = true
                val recovery = tryRecoverWithRecaptchaFallback()
                if (recovery.isSuccess) {
                    try {
                        executeStream()
                        lastCallFailedAppCheck = false
                        return@flow
                    } catch (retryErr: CancellationException) {
                        throw retryErr
                    } catch (retryErr: Exception) {
                        if (isAppCheckError(retryErr)) {
                            restoreDebugAppCheckProvider()
                            Log.e(TAG, "Portfolio risk audit failed after reCAPTCHA fallback", retryErr)
                            throw IllegalStateException(
                                formatAppCheckFailureMessage(e, retryErr.message),
                                e
                            )
                        }
                        Log.e(TAG, "Portfolio risk audit failed after reCAPTCHA fallback", retryErr)
                        throw retryErr
                    }
                } else {
                    val fallbackMsg = recovery.exceptionOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
                    Log.e(TAG, "Portfolio risk audit failed (App Check fallback: $fallbackMsg)", e)
                    throw IllegalStateException(
                        formatAppCheckFailureMessage(e, fallbackMsg),
                        e
                    )
                }
            }
            Log.e(TAG, "Portfolio risk audit failed", e)
            throw e
        }
    }

    private suspend fun forceRefreshAppCheckIfNeeded() {
        if (!lastCallFailedAppCheck) return
        try {
            FirebaseAppCheck.getInstance().getAppCheckToken(true).await()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Pre-retry App Check token refresh warning: ${t.message}")
        }
    }

    private suspend fun tryRecoverWithRecaptchaFallback(): Result<Unit> = appCheckRecoveryMutex.withLock {
        val appContext = try {
            FirebaseApp.getInstance().applicationContext
        } catch (t: Throwable) {
            return Result.failure(t)
        }
        val activation = withContext(Dispatchers.Main) {
            activateRecaptchaFallback(appContext)
        }
        if (activation.isFailure) return activation
        return try {
            FirebaseAppCheck.getInstance().getAppCheckToken(true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "reCAPTCHA App Check fallback token refresh failed: ${t.message}")
            withContext(Dispatchers.Main) {
                restoreDebugAppCheckProvider(appContext)
            }
            Result.failure(t)
        }
    }

    private fun formatAppCheckFailureMessage(primaryErr: Throwable, fallbackDetail: String?): String {
        val base = primaryErr.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Firebase App Check token is invalid."
        val cleanFallback = fallbackDetail?.trim()?.takeIf {
            it.isNotBlank() && !it.equals(base, ignoreCase = true)
        }
        return if (cleanFallback != null) {
            "$base (Fallback: $cleanFallback)"
        } else {
            base
        }
    }

    private fun isAppCheckError(error: Throwable): Boolean {
        val chain = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" | ")
        return chain.contains("App Check", ignoreCase = true) ||
            chain.contains("attestation", ignoreCase = true) ||
            chain.contains("403", ignoreCase = true)
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)
    private fun fmtPrice(v: Double, exchange: String = "", symbol: String = ""): String =
        formatAssetNumber(v, exchange = exchange, symbol = symbol)

    companion object {
        private const val TAG = "AiForecastRepo"
        private const val MODEL_HYDROGEN = "gemini-4-hydrogen"
        private const val MODEL_FLASH_LITE = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|500|502|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "internal error",
            "internal_error",
            "server error",
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
