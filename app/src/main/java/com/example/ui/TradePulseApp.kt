package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.firebase.AiForecastRepository
import com.example.data.firebase.FirebaseReadiness
import com.example.data.firebase.PortfolioRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.evaluateFirebaseReadiness
import com.example.data.firebase.safeFirebaseAuth
import com.example.data.firebase.safeFirebaseFirestore
import com.example.data.model.ChartTimeframe
import com.example.data.model.UiState
import com.example.data.remote.MarketDataRepository
import com.example.notifications.RiskAlertNotifier
import com.example.worker.AlertMonitorScheduler
import com.example.ui.auth.AuthScreen
import com.example.ui.components.AddRiskAlertDialog
import com.example.ui.components.ErrorCard
import com.example.ui.components.FullScreenTradingViewTerminal
import com.example.ui.components.LoadingCard
import com.example.ui.components.TradeWingSplashScreen
import com.example.ui.screens.AiLabScreen
import com.example.ui.screens.MarketsScreen
import com.example.ui.screens.RiskAlertsScreen
import com.example.ui.screens.StockDetailScreen
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AiCyanDim
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralDim
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.TradePulseViewModel
import com.google.firebase.auth.FirebaseAuth

const val ROUTE_MARKETS = "markets"
const val ROUTE_AI_LAB = "ai_lab"
const val ROUTE_ALERTS = "alerts"
const val ROUTE_STOCK_DETAIL = "stock_detail"

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val topLevelTabs = listOf(
    NavTab(
        route = ROUTE_MARKETS,
        labelRes = R.string.nav_markets,
        selectedIcon = Icons.Filled.CandlestickChart,
        unselectedIcon = Icons.Outlined.CandlestickChart,
        testTag = "nav_markets"
    ),
    NavTab(
        route = ROUTE_AI_LAB,
        labelRes = R.string.nav_ai_lab,
        selectedIcon = Icons.Filled.Psychology,
        unselectedIcon = Icons.Outlined.Psychology,
        testTag = "nav_ai_lab"
    ),
    NavTab(
        route = ROUTE_ALERTS,
        labelRes = R.string.nav_alerts,
        selectedIcon = Icons.Filled.NotificationsActive,
        unselectedIcon = Icons.Outlined.NotificationsActive,
        testTag = "nav_alerts"
    )
)

@Composable
fun TradePulseApp(
    launchSymbol: String? = null,
    launchOpenAlerts: Boolean = false,
    onConsumeLaunchTarget: () -> Unit = {}
) {
    val context = LocalContext.current
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var firebaseReadiness by remember(context) {
        mutableStateOf(evaluateFirebaseReadiness(context))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!firebaseReadiness.isReady) {
            FirebaseSetupRequiredScreen(
                readiness = firebaseReadiness,
                onRetry = {
                    configureAppCheck(context, (context as? android.app.Activity)?.intent)
                    firebaseReadiness = evaluateFirebaseReadiness(context)
                }
            )
        } else {
            val firebaseAuth = remember(firebaseReadiness) { safeFirebaseAuth() }
            if (firebaseAuth == null) {
                FirebaseSetupRequiredScreen(
                    readiness = FirebaseReadiness(
                        isReady = false,
                        missingItems = listOf("Firebase Authentication instance"),
                        detailMessage = "Firebase Authentication could not be initialized."
                    ),
                    onRetry = {
                        configureAppCheck(context, (context as? android.app.Activity)?.intent)
                        firebaseReadiness = evaluateFirebaseReadiness(context)
                    }
                )
            } else {
                var currentUser by remember(firebaseAuth) { mutableStateOf(firebaseAuth.currentUser) }

                DisposableEffect(firebaseAuth) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        currentUser = auth.currentUser
                    }
                    firebaseAuth.addAuthStateListener(listener)
                    onDispose { firebaseAuth.removeAuthStateListener(listener) }
                }

                val user = currentUser
                if (user == null) {
                    AuthScreen(
                        onAuthSuccess = {
                            currentUser = safeFirebaseAuth()?.currentUser
                        },
                        enableAutoSignIn = !showSplash
                    )
                } else {
                    val uid = user.uid
                    key(uid) {
                        AuthenticatedShell(
                            currentUserId = uid,
                            launchSymbol = launchSymbol,
                            launchOpenAlerts = launchOpenAlerts,
                            onConsumeLaunchTarget = onConsumeLaunchTarget
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(animationSpec = tween(durationMillis = 420)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(100f)
        ) {
            TradeWingSplashScreen(
                onFinished = { showSplash = false }
            )
        }
    }
}

@Composable
private fun FirebaseSetupRequiredScreen(
    readiness: FirebaseReadiness,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                border = BorderStroke(1.dp, BearCoral.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(BearCoralDim, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = "Firebase configuration required",
                                tint = BearCoral
                            )
                        }
                        Column {
                            Text(
                                text = "Firebase Setup Incomplete",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Trade Wing needs valid Firebase config before sign-in",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Text(
                        text = readiness.detailMessage
                            ?: "Required Firebase configuration files or values are missing from this build.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    if (readiness.missingItems.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianBg, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "MISSING OR PLACEHOLDER ITEMS",
                                style = MaterialTheme.typography.labelSmall,
                                color = BearCoral,
                                fontWeight = FontWeight.Bold
                            )
                            readiness.missingItems.forEach { item ->
                                Text(
                                    text = "• $item",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BullEmerald,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("retry_firebase_setup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Retry Initialization",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    launchSymbol: String?,
    launchOpenAlerts: Boolean,
    onConsumeLaunchTarget: () -> Unit
) {
    val context = LocalContext.current
    val databaseId = remember(context) {
        try {
            context.applicationContext.getString(R.string.firestore_database_id)
        } catch (_: Throwable) {
            ""
        }
    }
    var dbInitNonce by remember { mutableStateOf(0) }
    val firestoreDb = remember(databaseId, dbInitNonce) {
        safeFirebaseFirestore(databaseId)
    }
    val firebaseAuth = remember(dbInitNonce) {
        safeFirebaseAuth()
    }

    if (firestoreDb == null || firebaseAuth == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            ErrorCard(
                message = "Unable to initialize Cloud Firestore ($databaseId). Verify app/google-services.json and firebase_applet_config.xml.",
                onRetry = { dbInitNonce++ },
                modifier = Modifier.widthIn(max = 520.dp)
            )
        }
        return
    }

    val viewModel: TradePulseViewModel = viewModel(
        key = "$currentUserId:$databaseId",
        factory = viewModelFactory {
            initializer {
                TradePulseViewModel(
                    portfolioRepo = PortfolioRepository(firestoreDb, firebaseAuth),
                    marketRepo = MarketDataRepository(),
                    aiRepo = AiForecastRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopLevelNav = currentRoute != ROUTE_STOCK_DETAIL

    val triggeredAlerts by viewModel.triggeredRiskAlerts.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val isFullScreenChartOpen by viewModel.isFullScreenChartOpen.collectAsStateWithLifecycle()
    val isChartLoading by viewModel.isChartLoading.collectAsStateWithLifecycle()
    val stockIntelState by viewModel.stockIntelligenceState.collectAsStateWithLifecycle()
    val aiForecastState by viewModel.aiForecastState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val riskProfileState by viewModel.riskProfileState.collectAsStateWithLifecycle()
    val selectedSymbol by viewModel.selectedSymbol.collectAsStateWithLifecycle()
    val selectedTimeframe by viewModel.selectedTimeframe.collectAsStateWithLifecycle()
    val isLiveChartEnabled by viewModel.isLiveChartEnabled.collectAsStateWithLifecycle()
    val lastChartUpdatedMs by viewModel.lastChartUpdatedMs.collectAsStateWithLifecycle()
    val chartPrefs by viewModel.chartPrefs.collectAsStateWithLifecycle()
    val selectedChartBarIdx by viewModel.selectedChartBarIdx.collectAsStateWithLifecycle()
    val chartVisibleStart by viewModel.chartVisibleStart.collectAsStateWithLifecycle()
    val chartVisibleCount by viewModel.chartVisibleCount.collectAsStateWithLifecycle()

    var showFullScreenAlertDialog by remember { mutableStateOf(false) }
    var fullScreenAlertPrefillStop by remember { mutableStateOf<Double?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(currentUserId) {
        AlertMonitorScheduler.ensureScheduledIfEnabled(context)
    }

    LaunchedEffect(triggeredAlerts) {
        RiskAlertNotifier.notifyTriggeredAlerts(
            context = context,
            alerts = triggeredAlerts,
            forceNotify = false
        )
    }

    LaunchedEffect(launchSymbol, launchOpenAlerts) {
        if (!launchSymbol.isNullOrBlank() && !launchSymbol.equals("PORTFOLIO", ignoreCase = true)) {
            viewModel.selectStock(launchSymbol)
            navController.navigate(ROUTE_STOCK_DETAIL) {
                launchSingleTop = true
            }
            onConsumeLaunchTarget()
        } else if (launchOpenAlerts || launchSymbol.equals("PORTFOLIO", ignoreCase = true)) {
            navController.navigate(ROUTE_ALERTS) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            onConsumeLaunchTarget()
        }
    }

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeFeedback()
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { if (!isFullScreenChartOpen) SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(containerColor = TerminalSurface) {
                        topLevelTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val badgeCount = if (tab.route == ROUTE_ALERTS) triggeredAlerts.size else 0
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge(containerColor = BearCoral) {
                                                    Text(badgeCount.toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AiCyan,
                                    selectedTextColor = AiCyan,
                                    indicatorColor = AiCyanDim,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(containerColor = TerminalSurface) {
                        topLevelTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val badgeCount = if (tab.route == ROUTE_ALERTS) triggeredAlerts.size else 0
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge(containerColor = BearCoral) {
                                                    Text(badgeCount.toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AiCyan,
                                    selectedTextColor = AiCyan,
                                    indicatorColor = AiCyanDim,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_MARKETS
                    ) {
                        composable(ROUTE_MARKETS) {
                            MarketsScreen(
                                viewModel = viewModel,
                                onOpenStock = { sym, exch, tf ->
                                    if (tf != null) {
                                        viewModel.selectStock(sym, exch, tf)
                                    } else {
                                        viewModel.selectStock(sym, exch)
                                    }
                                    navController.navigate(ROUTE_STOCK_DETAIL)
                                }
                            )
                        }
                        composable(ROUTE_AI_LAB) {
                            AiLabScreen(
                                viewModel = viewModel,
                                onOpenMarkets = { navigateToTab(ROUTE_MARKETS) }
                            )
                        }
                        composable(ROUTE_ALERTS) {
                            RiskAlertsScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_STOCK_DETAIL) {
                            StockDetailScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenAiLab = {
                                    navController.popBackStack()
                                    navigateToTab(ROUTE_AI_LAB)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (isFullScreenChartOpen) {
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                viewModel.setFullScreenChartActive(true)
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.onAppResumedForLiveChart()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    viewModel.setFullScreenChartActive(false)
                }
            }
            val currentSuccess = (stockIntelState as? UiState.Success)?.data
                ?.takeIf { it.timeframe == selectedTimeframe }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(20f)
            ) {
                if (currentSuccess != null) {
                    val aiForecast = (aiForecastState as? UiState.Success)?.data
                    val watchlistItems = (watchlistState as? UiState.Success)?.data.orEmpty()
                    FullScreenTradingViewTerminal(
                        bundle = currentSuccess,
                        selectedTimeframe = selectedTimeframe,
                        aiForecast = aiForecast,
                        isAiLoading = aiForecastState is UiState.Loading,
                        riskProfile = riskProfileState,
                        watchlist = watchlistItems,
                        isLiveStreaming = isLiveChartEnabled,
                        lastUpdatedMs = lastChartUpdatedMs,
                        showBuySellMarkers = chartPrefs.showBuySellMarkers,
                        onToggleBuySellMarkers = { viewModel.updateChartPrefs { it.copy(showBuySellMarkers = !it.showBuySellMarkers) } },
                        showTrendlines = chartPrefs.showTrendlines,
                        onToggleTrendlines = { viewModel.updateChartPrefs { it.copy(showTrendlines = !it.showTrendlines) } },
                        showAutoPatterns = chartPrefs.showAutoPatterns,
                        onToggleAutoPatterns = { viewModel.updateChartPrefs { it.copy(showAutoPatterns = !it.showAutoPatterns) } },
                        showFibonacci = chartPrefs.showFibonacci,
                        onToggleFibonacci = { viewModel.updateChartPrefs { it.copy(showFibonacci = !it.showFibonacci) } },
                        showSupertrend = chartPrefs.showSupertrend,
                        onToggleSupertrend = { viewModel.updateChartPrefs { it.copy(showSupertrend = !it.showSupertrend) } },
                        showVwap = chartPrefs.showVwap,
                        onToggleVwap = { viewModel.updateChartPrefs { it.copy(showVwap = !it.showVwap) } },
                        showBollinger = chartPrefs.showBollinger,
                        onToggleBollinger = { viewModel.updateChartPrefs { it.copy(showBollinger = !it.showBollinger) } },
                        showVolumeProfile = chartPrefs.showVolumeProfile,
                        onToggleVolumeProfile = { viewModel.updateChartPrefs { it.copy(showVolumeProfile = !it.showVolumeProfile) } },
                        showIchimoku = chartPrefs.showIchimoku,
                        onToggleIchimoku = { viewModel.updateChartPrefs { it.copy(showIchimoku = !it.showIchimoku) } },
                        showSmartMoney = chartPrefs.showSmartMoney,
                        onToggleSmartMoney = { viewModel.updateChartPrefs { it.copy(showSmartMoney = !it.showSmartMoney) } },
                        selectedOscillator = chartPrefs.selectedOscillator,
                        onSelectOscillator = { osc -> viewModel.updateChartPrefs { it.copy(selectedOscillator = osc) } },
                        selectedChartBarIdx = selectedChartBarIdx,
                        onSelectedChartBarIdxChange = { viewModel.setSelectedChartBarIdx(it) },
                        chartVisibleStart = chartVisibleStart,
                        chartVisibleCount = chartVisibleCount,
                        onViewportChanged = { start, count ->
                            viewModel.setChartViewport(start, count)
                        },
                        onSelectTimeframe = { tf -> viewModel.selectTimeframe(tf) },
                        onSelectSymbol = { sym, exch -> viewModel.selectStock(sym, exch, selectedTimeframe) },
                        onToggleLiveStreaming = { viewModel.toggleLiveChart() },
                        onManualRefresh = { viewModel.loadStockIntelligence(forceRefresh = true) },
                        onRunAiVerify = { viewModel.runAiForecast() },
                        onOpenAlertDialog = { prefillPrice ->
                            fullScreenAlertPrefillStop = prefillPrice ?: currentSuccess.technicals.stopLossLevel
                            showFullScreenAlertDialog = true
                        },
                        onQuickCreateAlert = { sym, type, threshold, notes ->
                            viewModel.addRiskAlert(sym, type, threshold, notes)
                            AlertMonitorScheduler.runImmediateCheck(context, forceNotify = false)
                        },
                        onAddTrackedPosition = { sym, exch, company, shares, entry, stopLoss, target, riskPct ->
                            viewModel.addPosition(
                                symbol = sym,
                                exchange = exch,
                                companyName = company,
                                shares = shares,
                                avgEntryPrice = entry,
                                stopLossPrice = stopLoss,
                                takeProfitPrice = target,
                                maxRiskPercent = riskPct,
                                notes = "Added from Full-Screen TradingView Terminal"
                            )
                        },
                        isChartLoading = isChartLoading,
                        onDismiss = { viewModel.closeFullScreenChart() }
                    )
                } else {
                    BackHandler { viewModel.closeFullScreenChart() }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ObsidianBg)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$selectedSymbol • ${selectedTimeframe.label} Terminal",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { viewModel.closeFullScreenChart() },
                                modifier = Modifier.size(48.dp).testTag("close_full_chart_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close Full-Screen Chart")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChartTimeframe.entries.forEach { tf ->
                                val selected = selectedTimeframe == tf
                                Surface(
                                    color = if (selected) AiCyanDim else TerminalSurface,
                                    border = BorderStroke(1.dp, if (selected) AiCyan.copy(alpha = 0.7f) else TerminalBorder),
                                    shape = RoundedCornerShape(7.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable { viewModel.selectTimeframe(tf) }
                                        .testTag("fs_fallback_tf_${tf.name.lowercase()}")
                                ) {
                                    Text(
                                        text = tf.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) AiCyan else TextSecondary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(modifier = Modifier.widthIn(max = 520.dp)) {
                                when (val st = stockIntelState) {
                                    is UiState.Error -> ErrorCard(
                                        message = st.message,
                                        onRetry = { viewModel.loadStockIntelligence(forceRefresh = true) }
                                    )
                                    else -> LoadingCard("Loading ${selectedTimeframe.label} OHLCV chart for $selectedSymbol...")
                                }
                            }
                        }
                    }
                }
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 16.dp, vertical = 54.dp)
                        .zIndex(25f)
                )
            }
        }

        if (showFullScreenAlertDialog) {
            val bundle = (stockIntelState as? UiState.Success)?.data
            AddRiskAlertDialog(
                prefillSymbol = selectedSymbol,
                prefillExchange = bundle?.quote?.exchange.orEmpty(),
                prefillPrice = bundle?.quote?.price,
                prefillStopLoss = fullScreenAlertPrefillStop ?: bundle?.technicals?.stopLossLevel,
                onDismiss = { showFullScreenAlertDialog = false },
                onSave = { sym, type, threshold, notes ->
                    viewModel.addRiskAlert(sym, type, threshold, notes)
                    AlertMonitorScheduler.runImmediateCheck(context, forceNotify = false)
                    showFullScreenAlertDialog = false
                }
            )
        }
    }
}
