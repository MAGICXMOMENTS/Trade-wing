package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.firebase.getAppCheckDebugToken
import com.example.data.firebase.readStringResourceSafely
import com.example.data.firebase.setCustomAppCheckDebugToken
import com.example.data.model.AlertType
import com.example.data.model.AssetClass
import com.example.data.model.Position
import com.example.data.model.RlAction
import com.example.data.model.SignalTier
import com.example.data.model.detectAssetClass
import com.example.data.model.formatAssetNumber
import com.example.data.model.formatPositionShares
import com.example.data.model.toCanonicalTvTicker
import com.example.data.remote.currencyFor
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AiCyanDim
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralDim
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldDim
import com.example.ui.theme.MonoNumericSmall
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RiskAmber
import com.example.ui.theme.RiskAmberDim
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TerminalSurfaceHighest
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun SignalBadge(
    tier: SignalTier,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (tier) {
        SignalTier.STRONG_BUY -> BullEmeraldDim to BullEmerald
        SignalTier.BUY -> BullEmeraldDim.copy(alpha = 0.7f) to BullEmerald
        SignalTier.HOLD -> RiskAmberDim to RiskAmber
        SignalTier.SELL -> BearCoralDim.copy(alpha = 0.7f) to BearCoral
        SignalTier.STRONG_SELL -> BearCoralDim to BearCoral
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Text(
            text = tier.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun RlActionBadge(
    action: RlAction,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (action) {
        RlAction.ENTER_LONG -> BullEmeraldDim to BullEmerald
        RlAction.HOLD_POSITION -> AiCyanDim to AiCyan
        RlAction.TRIM_REDUCE -> RiskAmberDim to RiskAmber
        RlAction.STAY_FLAT -> BearCoralDim to BearCoral
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Text(
            text = "RL: ${action.label}",
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SentimentBar(
    score: Int,
    label: String,
    modifier: Modifier = Modifier
) {
    val normalized = ((score + 100) / 200f).coerceIn(0.05f, 1f)
    val barColor = when {
        score >= 15 -> BullEmerald
        score <= -15 -> BearCoral
        else -> RiskAmber
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Sentiment: $label",
                style = MaterialTheme.typography.labelMedium,
                color = barColor
            )
            Text(
                text = "${if (score > 0) "+" else ""}$score / 100",
                style = MonoNumericSmall,
                color = TextSecondary
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(TerminalSurfaceElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(normalized)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun LoadingCard(
    message: String = "Syncing live market telemetry...",
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalSurface),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = AiCyan,
                strokeWidth = 2.5.dp
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
    }
}

@Composable
fun ErrorCard(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val isAppCheckError = remember(message) {
        message.contains("App Check", ignoreCase = true) ||
            message.contains("attestation", ignoreCase = true)
    }
    var debugToken by remember(message, isAppCheckError) {
        mutableStateOf(
            if (BuildConfig.DEBUG && isAppCheckError) getAppCheckDebugToken(context) else null
        )
    }
    var copiedToken by remember(debugToken) { mutableStateOf(false) }
    var showTokenEditor by remember(message) { mutableStateOf(false) }
    var customTokenInput by remember(message) { mutableStateOf("") }

    Card(
        colors = CardDefaults.cardColors(containerColor = BearCoralDim.copy(alpha = 0.55f)),
        border = BorderStroke(1.dp, BearCoral.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = "Error",
                    tint = BearCoral
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (isAppCheckError && BuildConfig.DEBUG && debugToken != null) {
                val projectId = remember(context) {
                    readStringResourceSafely(context, "project_id") ?: "your Firebase project"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianBg.copy(alpha = 0.7f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Debug Build App Check Token ($projectId • ${context.packageName}):",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = debugToken.orEmpty(),
                        style = MonoNumericSmall,
                        color = AiCyan
                    )
                    Text(
                        text = "Sideloaded Debug APKs generate a per-device token. Whitelist it once under Firebase Console → App Check → Apps → Manage debug tokens (then tap Retry), install a Release APK, or test in AI Studio preview.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    if (showTokenEditor) {
                        OutlinedTextField(
                            value = customTokenInput,
                            onValueChange = { customTokenInput = it },
                            label = { Text("Registered Debug Token UUID") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("appcheck_custom_token_input")
                        )
                        Button(
                            onClick = {
                                if (setCustomAppCheckDebugToken(context, customTokenInput)) {
                                    debugToken = getAppCheckDebugToken(context)
                                    showTokenEditor = false
                                    onRetry?.invoke()
                                }
                            },
                            enabled = customTokenInput.trim().length >= 8,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AiCyan,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("apply_custom_appcheck_token_button")
                        ) {
                            Text("Apply Token & Retry", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onRetry != null) {
                    OutlinedButton(
                        onClick = onRetry,
                        border = BorderStroke(1.dp, BearCoral)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = BearCoral,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Retry", color = BearCoral)
                    }
                }
                if (debugToken != null) {
                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(debugToken.orEmpty()))
                            copiedToken = true
                        },
                        border = BorderStroke(1.dp, AiCyan)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            tint = AiCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (copiedToken) "Copied" else "Copy Token", color = AiCyan)
                    }
                    OutlinedButton(
                        onClick = { showTokenEditor = !showTokenEditor },
                        border = BorderStroke(1.dp, TerminalBorder),
                        modifier = Modifier.testTag("toggle_custom_token_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(if (showTokenEditor) "Hide" else "Set", color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
fun PositionEditorDialog(
    existingPosition: Position? = null,
    prefillSymbol: String = "",
    prefillExchange: String = "",
    prefillCompanyName: String = "",
    prefillPrice: Double? = null,
    prefillStopLoss: Double? = null,
    prefillTakeProfit: Double? = null,
    onDismiss: () -> Unit,
    onSave: (
        symbol: String,
        exchange: String,
        companyName: String,
        shares: Double,
        avgEntryPrice: Double,
        stopLossPrice: Double,
        takeProfitPrice: Double,
        maxRiskPercent: Double,
        notes: String
    ) -> Unit
) {
    var symbol by remember(existingPosition?.id, prefillSymbol) {
        mutableStateOf(existingPosition?.symbol ?: prefillSymbol)
    }
    var exchange by remember(existingPosition?.id, prefillExchange) {
        mutableStateOf(existingPosition?.exchange ?: prefillExchange)
    }
    var companyName by remember(existingPosition?.id, prefillCompanyName) {
        mutableStateOf(existingPosition?.companyName ?: prefillCompanyName)
    }
    var sharesText by remember(existingPosition?.id) {
        mutableStateOf(existingPosition?.shares?.let { formatPositionShares(it) } ?: "10")
    }
    var entryText by remember(existingPosition?.id, prefillPrice) {
        mutableStateOf(
            existingPosition?.avgEntryPrice?.let { fmtInput(it, exchange, symbol) }
                ?: prefillPrice?.let { fmtInput(it, exchange, symbol) }
                ?: ""
        )
    }
    var slText by remember(existingPosition?.id, prefillStopLoss) {
        mutableStateOf(
            existingPosition?.stopLossPrice?.takeIf { it > 0.0 }?.let { fmtInput(it, exchange, symbol) }
                ?: prefillStopLoss?.let { fmtInput(it, exchange, symbol) }
                ?: ""
        )
    }
    var tpText by remember(existingPosition?.id, prefillTakeProfit) {
        mutableStateOf(
            existingPosition?.takeProfitPrice?.takeIf { it > 0.0 }?.let { fmtInput(it, exchange, symbol) }
                ?: prefillTakeProfit?.let { fmtInput(it, exchange, symbol) }
                ?: ""
        )
    }
    var riskPctText by remember(existingPosition?.id) {
        mutableStateOf(existingPosition?.maxRiskPercent?.let { String.format(Locale.US, "%.1f", it) } ?: "2.0")
    }
    var notes by remember(existingPosition?.id) { mutableStateOf(existingPosition?.notes ?: "") }
    var validationError by remember(existingPosition?.id) { mutableStateOf<String?>(null) }
    val currHint = currencyFor(exchange, symbol)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TerminalSurface,
        title = {
            Text(
                text = if (existingPosition == null) "Track Active Investment" else "Edit ${existingPosition.symbol} Position",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = symbol,
                    onValueChange = { if (existingPosition == null) symbol = it.uppercase() },
                    enabled = existingPosition == null,
                    label = { Text("Ticker Symbol (e.g. NVDA, AAPL)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("position_symbol_input")
                )
                if (existingPosition == null) {
                    OutlinedTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = { Text("Company Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sharesText,
                        onValueChange = { sharesText = it },
                        label = { Text("Shares") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("position_shares_input")
                    )
                    OutlinedTextField(
                        value = entryText,
                        onValueChange = { entryText = it },
                        label = { Text("Avg Entry $currHint") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("position_entry_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = slText,
                        onValueChange = { slText = it },
                        label = { Text("Stop-Loss $currHint") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tpText,
                        onValueChange = { tpText = it },
                        label = { Text("Take-Profit $currHint") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = riskPctText,
                    onValueChange = { riskPctText = it },
                    label = { Text("Max Capital Risk %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(300) },
                    label = { Text("Thesis / Notes") },
                    supportingText = { Text("${notes.length}/300") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = BearCoral
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanSym = symbol.trim().uppercase()
                    val sh = sharesText.toDoubleOrNull()
                    val ep = entryText.toDoubleOrNull()
                    val sl = if (slText.isBlank()) 0.0 else slText.toDoubleOrNull()
                    val tp = if (tpText.isBlank()) 0.0 else tpText.toDoubleOrNull()
                    val rp = if (riskPctText.isBlank()) 2.0 else riskPctText.toDoubleOrNull()

                    val inferredExchange = exchange.trim().ifBlank {
                        val ac = detectAssetClass(cleanSym)
                        when {
                            cleanSym.contains(':') -> cleanSym.substringBefore(':')
                            cleanSym.endsWith(".NS") || cleanSym == "NIFTY" || cleanSym == "BANKNIFTY" -> "NSE"
                            cleanSym.endsWith(".BO") || cleanSym == "SENSEX" -> "BSE"
                            ac != AssetClass.STOCKS -> toCanonicalTvTicker(cleanSym, assetClass = ac).substringBefore(':', "NASDAQ")
                            else -> "NASDAQ"
                        }
                    }

                    when {
                        cleanSym.isEmpty() || cleanSym.length > 20 ->
                            validationError = "Enter a valid ticker symbol (1-20 chars)."
                        sh == null || !sh.isFinite() || sh <= 0.0 || sh > 100_000_000.0 ->
                            validationError = "Shares must be between 0 and 100,000,000."
                        ep == null || !ep.isFinite() || ep <= 0.0 || ep > 10_000_000.0 ->
                            validationError = "Average entry price must be between 0 and 10,000,000."
                        sl == null || !sl.isFinite() || sl < 0.0 || sl > 10_000_000.0 ->
                            validationError = "Stop-loss must be a valid number between 0 and 10,000,000."
                        tp == null || !tp.isFinite() || tp < 0.0 || tp > 10_000_000.0 ->
                            validationError = "Take-profit must be a valid number between 0 and 10,000,000."
                        rp == null || !rp.isFinite() || rp < 0.1 || rp > 100.0 ->
                            validationError = "Max risk % must be between 0.1 and 100."
                        else -> onSave(
                            cleanSym,
                            inferredExchange,
                            companyName.ifBlank { cleanSym },
                            sh,
                            ep,
                            sl,
                            tp,
                            rp,
                            notes
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = BullEmerald,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier.testTag("save_position_button")
            ) {
                Text("Save Position", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRiskAlertDialog(
    prefillSymbol: String = "",
    prefillExchange: String = "",
    prefillPrice: Double? = null,
    prefillStopLoss: Double? = null,
    onDismiss: () -> Unit,
    onSave: (symbol: String, alertType: AlertType, threshold: Double, notes: String) -> Unit
) {
    var symbol by remember(prefillSymbol) { mutableStateOf(prefillSymbol.ifBlank { "NVDA" }) }
    val activeExchange = if (symbol.equals(prefillSymbol.ifBlank { "NVDA" }, ignoreCase = true)) prefillExchange else ""
    var selectedType by remember(prefillSymbol) { mutableStateOf(AlertType.STOP_LOSS) }
    var expanded by remember { mutableStateOf(false) }
    var thresholdText by remember(prefillSymbol, prefillExchange, prefillPrice, prefillStopLoss) {
        mutableStateOf(
            prefillStopLoss?.let { fmtInput(it, prefillExchange, prefillSymbol) }
                ?: prefillPrice?.let { fmtInput(it * 0.94, prefillExchange, prefillSymbol) }
                ?: "100.00"
        )
    }
    var notes by remember(prefillSymbol) { mutableStateOf("") }
    var errorText by remember(prefillSymbol) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TerminalSurface,
        title = { Text("Create Risk Management Alert", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = symbol,
                    onValueChange = { symbol = it.uppercase() },
                    label = { Text("Ticker Symbol") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("alert_symbol_input")
                )
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = selectedType.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Alert Condition") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        AlertType.entries.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type.label) },
                                onClick = {
                                    selectedType = type
                                    errorText = null
                                    thresholdText = when (type) {
                                        AlertType.RSI_OVERBOUGHT -> "70.0"
                                        AlertType.RSI_OVERSOLD -> "30.0"
                                        AlertType.DRAWDOWN_LIMIT -> "8.0"
                                        AlertType.SIGNAL_FLIP -> "0.0"
                                        AlertType.STOP_LOSS -> prefillStopLoss?.let { fmtInput(it, activeExchange, symbol) }
                                            ?: prefillPrice?.let { fmtInput(it * 0.94, activeExchange, symbol) }
                                            ?: "100.00"
                                        AlertType.TAKE_PROFIT -> prefillPrice?.let { fmtInput(it * 1.12, activeExchange, symbol) } ?: "150.00"
                                    }
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                val activeCurrHint = currencyFor(activeExchange, symbol)
                if (selectedType == AlertType.SIGNAL_FLIP) {
                    Surface(
                        color = AiCyanDim.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Triggers automatically when the technical consensus rating shifts bearish (<= -0.25).",
                            style = MaterialTheme.typography.bodySmall,
                            color = AiCyan,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    val thresholdLabel = when (selectedType) {
                        AlertType.STOP_LOSS, AlertType.TAKE_PROFIT -> "Price Threshold ($activeCurrHint)"
                        AlertType.RSI_OVERBOUGHT, AlertType.RSI_OVERSOLD -> "RSI Level (1 - 99)"
                        AlertType.DRAWDOWN_LIMIT -> "Drawdown % (0.5 - 99)"
                        AlertType.SIGNAL_FLIP -> "Threshold"
                    }
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = {
                            thresholdText = it
                            errorText = null
                        },
                        label = { Text(thresholdLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("alert_threshold_input")
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(200) },
                    label = { Text("Action Plan Note") },
                    supportingText = { Text("${notes.length}/200") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(errorText.orEmpty(), color = BearCoral, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanSym = symbol.trim().uppercase()
                    val threshold = if (selectedType == AlertType.SIGNAL_FLIP) 0.0 else thresholdText.toDoubleOrNull()
                    when {
                        cleanSym.isEmpty() || cleanSym.length > 20 ->
                            errorText = "Enter a valid ticker symbol."
                        selectedType == AlertType.SIGNAL_FLIP ->
                            onSave(cleanSym, selectedType, 0.0, notes)
                        (selectedType == AlertType.STOP_LOSS || selectedType == AlertType.TAKE_PROFIT) &&
                            (threshold == null || !threshold.isFinite() || threshold <= 0.0 || threshold > 10_000_000.0) ->
                            errorText = "Enter a price threshold above 0 and up to 10,000,000."
                        (selectedType == AlertType.RSI_OVERBOUGHT || selectedType == AlertType.RSI_OVERSOLD) &&
                            (threshold == null || !threshold.isFinite() || threshold < 1.0 || threshold > 99.0) ->
                            errorText = "Enter an RSI threshold between 1 and 99."
                        selectedType == AlertType.DRAWDOWN_LIMIT &&
                            (threshold == null || !threshold.isFinite() || threshold < 0.5 || threshold > 99.0) ->
                            errorText = "Enter a drawdown % between 0.5 and 99."
                        else -> onSave(cleanSym, selectedType, threshold ?: 0.0, notes)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = RiskAmber, contentColor = ObsidianBg),
                modifier = Modifier.testTag("save_alert_button")
            ) {
                Text("Create Alert", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun fmtInput(v: Double, exchange: String = "", symbol: String = ""): String =
    formatAssetNumber(v, exchange = exchange, symbol = symbol)

@Composable
fun <T> TerminalSegmentedTabBar(
    items: List<T>,
    selectedItem: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = AiCyan,
    tagPrefix: String = "seg"
) {
    Surface(
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = item == selectedItem
                Surface(
                    color = if (isSelected) TerminalSurfaceHighest else Color.Transparent,
                    border = if (isSelected) BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)) else null,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onSelect(item) }
                        .testTag("${tagPrefix}_${labelFor(item).lowercase().replace(" ", "_")}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = labelFor(item),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) accentColor else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CompactPillTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = AiCyan,
    accentContainer: Color = AiCyanDim
) {
    Surface(
        color = if (selected) accentContainer.copy(alpha = 0.85f) else TerminalSurface,
        border = BorderStroke(1.dp, if (selected) accentColor.copy(alpha = 0.75f) else TerminalBorder),
        shape = RoundedCornerShape(9.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accentColor else TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TerminalSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.9.sp),
                color = TextMuted,
                fontWeight = FontWeight.Bold
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
        trailing?.invoke()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    indicatorColor: Color = AiCyan,
    contentAlignment: Alignment = Alignment.TopCenter,
    content: @Composable BoxScope.() -> Unit
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = state,
        modifier = modifier,
        contentAlignment = contentAlignment,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                containerColor = TerminalSurfaceElevated,
                color = indicatorColor,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        },
        content = content
    )
}

