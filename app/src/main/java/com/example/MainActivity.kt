package com.example

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.SavedHtmlTemplateEntity
import com.example.diagnostics.AppLogStore
import com.example.domain.AdobeStockCompliance
import com.example.market.AppliedMetadataPack
import com.example.ui.components.AiGeneratorSheet
import com.example.ui.components.MarketResearchSheet
import com.example.ui.components.ProLicenseSheet
import com.example.ui.components.RenderStatusDialog
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LogcatScreen
import com.example.ui.screens.PresetsScreen
import com.example.ui.screens.QualityCheckScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.UpscaleScreen
import com.example.ui.theme.SignalFail
import com.example.ui.theme.StockRenderTheme
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TallyAmber
import com.example.ui.theme.TallyAmberContainer
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.LogcatUiState
import com.example.ui.viewmodel.LogcatViewModel
import com.example.ui.viewmodel.MarketResearchViewModel
import com.example.ui.viewmodel.QualityCheckUiState
import com.example.ui.viewmodel.QualityCheckViewModel
import com.example.ui.viewmodel.StockRenderViewModel
import com.example.ui.viewmodel.UpscaleUiState
import com.example.ui.viewmodel.UpscaleViewModel
import com.example.video.ShareHelper
import kotlinx.coroutines.launch

private data class NavDestination(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_DESTINATIONS = listOf(
    NavDestination(
        tab = AppTab.STUDIO,
        label = "Studio",
        selectedIcon = Icons.Rounded.MovieCreation,
        unselectedIcon = Icons.Outlined.MovieCreation,
        testTag = "nav_studio"
    ),
    NavDestination(
        tab = AppTab.UPSCALE,
        label = "Upscale",
        selectedIcon = Icons.Rounded.AutoFixHigh,
        unselectedIcon = Icons.Outlined.AutoFixHigh,
        testTag = "nav_upscale"
    ),
    NavDestination(
        tab = AppTab.QUALITY,
        label = "QC",
        selectedIcon = Icons.Rounded.VerifiedUser,
        unselectedIcon = Icons.Outlined.VerifiedUser,
        testTag = "nav_qc"
    ),
    NavDestination(
        tab = AppTab.PRESETS,
        label = "Presets",
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_presets"
    ),
    NavDestination(
        tab = AppTab.HISTORY,
        label = "History",
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_history"
    ),
    NavDestination(
        tab = AppTab.LOGCAT,
        label = "Logcat",
        selectedIcon = Icons.Rounded.Terminal,
        unselectedIcon = Icons.Outlined.Terminal,
        testTag = "nav_logcat"
    )
)

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogStore.init(this)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )
        setContent {
            StockRenderTheme {
                StockRenderApp()
            }
        }
    }
}

@Composable
private fun StockRenderApp(
    viewModel: StockRenderViewModel = viewModel(),
    upscaleViewModel: UpscaleViewModel = viewModel(),
    qualityCheckViewModel: QualityCheckViewModel = viewModel(),
    marketViewModel: MarketResearchViewModel = viewModel(),
    logcatViewModel: LogcatViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val proState by viewModel.proLicenseState.collectAsStateWithLifecycle()
    val upscaleUiState by upscaleViewModel.uiState.collectAsStateWithLifecycle()
    val qcUiState by qualityCheckViewModel.uiState.collectAsStateWithLifecycle()
    val marketUiState by marketViewModel.uiState.collectAsStateWithLifecycle()
    val logcatUiState by logcatViewModel.uiState.collectAsStateWithLifecycle()
    val hasUnreadCrash by AppLogStore.hasUnreadCrash.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val savedTemplates by viewModel.savedTemplates.collectAsStateWithLifecycle()
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(proState.isPro) {
        if (!proState.isPro) {
            viewModel.enforceFreeLimitsIfNeeded()
            upscaleViewModel.enforceFreeLimitsIfNeeded()
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    // Back from secondary tabs returns to Studio tab
    BackHandler(enabled = uiState.activeTab != AppTab.STUDIO) {
        viewModel.selectTab(AppTab.STUDIO)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBackground)
    ) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = StudioSurface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    NAV_DESTINATIONS.forEach { dest ->
                        val selected = uiState.activeTab == dest.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(dest.tab) },
                            icon = {
                                NavIconWithBadge(
                                    dest = dest,
                                    selected = selected,
                                    historyCount = jobs.size,
                                    hasUnreadCrash = hasUnreadCrash
                                )
                            },
                            label = {
                                Text(
                                    text = navLabel(dest.tab),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 11.sp
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = TallyAmber,
                                selectedTextColor = TallyAmber,
                                indicatorColor = TallyAmberContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
                Scaffold(
                    containerColor = StudioBackground,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    modifier = Modifier.weight(1f)
                ) { innerPadding ->
                    AppTabContent(
                        uiState = uiState,
                        isPro = proState.isPro,
                        upscaleUiState = upscaleUiState,
                        qcUiState = qcUiState,
                        logcatUiState = logcatUiState,
                        appliedMetadataPack = marketUiState.appliedMetadataForQc,
                        presets = presets,
                        savedTemplates = savedTemplates,
                        jobs = jobs,
                        viewModel = viewModel,
                        upscaleViewModel = upscaleViewModel,
                        qualityCheckViewModel = qualityCheckViewModel,
                        logcatViewModel = logcatViewModel,
                        onShowMessage = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = StudioBackground,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    NavigationBar(
                        containerColor = StudioSurface,
                        tonalElevation = 0.dp
                    ) {
                        NAV_DESTINATIONS.forEach { dest ->
                            val selected = uiState.activeTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    NavIconWithBadge(
                                        dest = dest,
                                        selected = selected,
                                        historyCount = jobs.size,
                                        hasUnreadCrash = hasUnreadCrash
                                    )
                                },
                                label = {
                                    Text(
                                        text = navLabel(dest.tab),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 10.sp
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TallyAmber,
                                    selectedTextColor = TallyAmber,
                                    indicatorColor = TallyAmberContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                AppTabContent(
                    uiState = uiState,
                    isPro = proState.isPro,
                    upscaleUiState = upscaleUiState,
                    qcUiState = qcUiState,
                    logcatUiState = logcatUiState,
                    appliedMetadataPack = marketUiState.appliedMetadataForQc,
                    presets = presets,
                    savedTemplates = savedTemplates,
                    jobs = jobs,
                    viewModel = viewModel,
                    upscaleViewModel = upscaleViewModel,
                    qualityCheckViewModel = qualityCheckViewModel,
                    logcatViewModel = logcatViewModel,
                    onShowMessage = { msg ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }

    RenderStatusDialog(
        status = uiState.renderStatus,
        onCancel = { viewModel.cancelRender() },
        onDismiss = { viewModel.dismissRenderStatus() },
        onOpenHistory = {
            viewModel.dismissRenderStatus()
            viewModel.selectTab(AppTab.HISTORY)
        },
        onShareVideo = { uri, fileName ->
            ShareHelper.shareVideo(context, uri, fileName)
        }
    )

    if (uiState.showAiSheet) {
        val (targetW, targetH) = AdobeStockCompliance.resolveHtmlTargetDimensions(uiState.config)
        AiGeneratorSheet(
            aiState = uiState.aiState,
            selectedProvider = uiState.aiProvider,
            hasGeminiKey = uiState.hasGeminiKey,
            hasOpenAiKey = uiState.hasOpenAiKey,
            aiKeyMessage = uiState.aiKeyMessage,
            aiKeyMessageIsError = uiState.aiKeyMessageIsError,
            aspectRatio = uiState.config.aspectTarget.ratio,
            resolutionBadge = "${targetW}×${targetH}",
            fpsBadge = uiState.config.frameRate.label,
            onSelectProvider = { provider -> viewModel.selectAiProvider(provider) },
            onSaveApiKey = { provider, rawKey -> viewModel.saveAiApiKey(provider, rawKey) },
            onClearApiKey = { provider -> viewModel.clearAiApiKey(provider) },
            onGenerate = { prompt, style -> viewModel.generateAiAnimation(prompt, style) },
            onApplyToStudio = { preset -> viewModel.applyAiPresetToStudio(preset) },
            onSaveAsTemplate = { preset -> viewModel.saveAiPresetAsTemplate(preset) },
            onDismiss = { viewModel.closeAiSheet() },
            initialPrompt = uiState.aiInitialPrompt
        )
    }

    if (uiState.showMarketSheet) {
        MarketResearchSheet(
            uiState = marketUiState,
            isPro = proState.isPro,
            viewModel = marketViewModel,
            onRequirePro = { reason -> viewModel.openProSheet(reason) },
            onSendPromptToStudioAi = { prompt -> viewModel.openAiSheet(initialPrompt = prompt) },
            onApplyMetadataForQc = { _ ->
                viewModel.closeMarketSheet()
                viewModel.selectTab(AppTab.QUALITY)
            },
            onShowMessage = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            },
            onDismiss = { viewModel.closeMarketSheet() }
        )
    }

    if (uiState.showProSheet) {
        ProLicenseSheet(
            licenseState = proState,
            onActivate = { key, onSuccess -> viewModel.activateProLicense(key, onSuccess) },
            onRevalidate = { viewModel.revalidateProLicense() },
            onDeactivate = { viewModel.deactivateProLicense() },
            onDismiss = { viewModel.closeProSheet() }
        )
    }
}

@Composable
private fun navLabel(tab: AppTab): String = when (tab) {
    AppTab.STUDIO -> stringResource(R.string.nav_studio)
    AppTab.UPSCALE -> stringResource(R.string.nav_upscale)
    AppTab.QUALITY -> stringResource(R.string.nav_qc)
    AppTab.PRESETS -> stringResource(R.string.nav_presets)
    AppTab.HISTORY -> stringResource(R.string.nav_history)
    AppTab.LOGCAT -> stringResource(R.string.nav_logcat)
}

@Composable
private fun NavIconWithBadge(
    dest: NavDestination,
    selected: Boolean,
    historyCount: Int,
    hasUnreadCrash: Boolean = false
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    when {
        dest.tab == AppTab.HISTORY && historyCount > 0 -> {
            BadgedBox(
                badge = {
                    Badge(
                        containerColor = TallyAmber,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Text(historyCount.coerceAtMost(99).toString())
                    }
                }
            ) {
                Icon(imageVector = icon, contentDescription = navLabel(dest.tab))
            }
        }
        dest.tab == AppTab.LOGCAT && hasUnreadCrash -> {
            BadgedBox(
                badge = {
                    Badge(containerColor = SignalFail)
                }
            ) {
                Icon(imageVector = icon, contentDescription = navLabel(dest.tab))
            }
        }
        else -> {
            Icon(imageVector = icon, contentDescription = dest.label)
        }
    }
}

@Composable
private fun AppTabContent(
    uiState: com.example.ui.viewmodel.StudioUiState,
    isPro: Boolean,
    upscaleUiState: UpscaleUiState,
    qcUiState: QualityCheckUiState,
    logcatUiState: LogcatUiState,
    appliedMetadataPack: AppliedMetadataPack?,
    presets: List<com.example.data.local.RenderPresetEntity>,
    savedTemplates: List<SavedHtmlTemplateEntity>,
    jobs: List<com.example.data.local.RenderJobEntity>,
    viewModel: StockRenderViewModel,
    upscaleViewModel: UpscaleViewModel,
    qualityCheckViewModel: QualityCheckViewModel,
    logcatViewModel: LogcatViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        Crossfade(targetState = uiState.activeTab, label = "tab_crossfade") { tab ->
            when (tab) {
                AppTab.STUDIO -> StudioScreen(
                    uiState = uiState,
                    isPro = isPro,
                    presets = presets,
                    savedTemplates = savedTemplates,
                    viewModel = viewModel
                )
                AppTab.UPSCALE -> UpscaleScreen(
                    uiState = upscaleUiState,
                    isPro = isPro,
                    viewModel = upscaleViewModel,
                    onRequirePro = { reason -> viewModel.openProSheet(reason) },
                    onShowMessage = onShowMessage,
                    onOpenLogcat = { viewModel.selectTab(AppTab.LOGCAT) }
                )
                AppTab.QUALITY -> QualityCheckScreen(
                    uiState = qcUiState,
                    isPro = isPro,
                    viewModel = qualityCheckViewModel,
                    appliedMetadataPack = appliedMetadataPack,
                    onOpenMarketResearch = { viewModel.openMarketSheet() },
                    onSendToUpscale = { uri ->
                        upscaleViewModel.pickImage(uri)
                        viewModel.selectTab(AppTab.UPSCALE)
                        onShowMessage("Gambar dikirim ke Upscale — pilih 2×/4× lalu mulai.")
                    },
                    onRequirePro = { reason -> viewModel.openProSheet(reason) },
                    onShowMessage = onShowMessage
                )
                AppTab.PRESETS -> PresetsScreen(
                    presets = presets,
                    savedTemplates = savedTemplates,
                    activePresetId = uiState.config.presetId,
                    viewModel = viewModel
                )
                AppTab.HISTORY -> HistoryScreen(
                    jobs = jobs,
                    isPro = isPro,
                    viewModel = viewModel,
                    onRequirePro = { reason -> viewModel.openProSheet(reason) }
                )
                AppTab.LOGCAT -> LogcatScreen(
                    uiState = logcatUiState,
                    viewModel = logcatViewModel,
                    onShowMessage = onShowMessage
                )
            }
        }
    }
}
