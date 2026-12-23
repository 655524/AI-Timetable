package com.sakana.timetable

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.domain.ResolvedCourseItem
import com.sakana.timetable.ui.MainUiState
import com.sakana.timetable.ui.MainViewModel
import com.sakana.timetable.ui.SmartImportUiState
import com.sakana.timetable.ui.components.AnchorBoundsPx
import com.sakana.timetable.ui.components.CloudSyncPopover
import com.sakana.timetable.ui.components.CourseDetailPopover
import com.sakana.timetable.ui.components.CourseEditorDraftRequest
import com.sakana.timetable.ui.components.CourseEditorPopover
import com.sakana.timetable.ui.components.CreateAiClientPopover
import com.sakana.timetable.ui.components.GlassNavItem
import com.sakana.timetable.ui.components.IntegrationKitPopover
import com.sakana.timetable.ui.components.LiquidGlassBottomNavBar
import com.sakana.timetable.ui.components.LiquidGlassSurface
import com.sakana.timetable.ui.components.LocalStableStatusBarTop
import com.sakana.timetable.ui.components.OnboardingGuideOverlay
import com.sakana.timetable.ui.components.SemesterEditorPopover
import com.sakana.timetable.ui.components.ServerPortPopover
import com.sakana.timetable.ui.components.TimeSlotsEditorPopover
import com.sakana.timetable.ui.components.TimetableSettingsPopover
import com.sakana.timetable.ui.components.TopProgressiveBlurEdge
import com.sakana.timetable.ui.components.WeekPickerPopover
import com.sakana.timetable.ui.screens.AiHubScreen
import com.sakana.timetable.ui.screens.ImportSettingsScreen
import com.sakana.timetable.ui.screens.PortalWebImportScreen
import com.sakana.timetable.ui.screens.TimetableGridScreen
import com.sakana.timetable.ui.screens.TodayScreen
import com.sakana.timetable.ui.theme.SakanaTimetableTheme
import com.sakana.timetable.ui.theme.TimetableTheme
import com.sakana.timetable.widget.TimetableWidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()
            val importState by vm.importState.collectAsStateWithLifecycle()

            SakanaTimetableTheme(themeMode = state.prefs.themeMode) {
                TimetableShellRoot(vm = vm, state = state, importState = importState)
            }
        }
    }
}

@Composable
private fun TimetableShellRoot(
    vm: MainViewModel,
    state: MainUiState,
    importState: SmartImportUiState,
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val density = LocalDensity.current
    val orientation = LocalConfiguration.current.orientation
    val scope = rememberCoroutineScope()
    val colors = TimetableTheme.colors
    val shellStateHolder = rememberSaveableStateHolder()

    // Exact AndroidReader stable status-bar top calculation
    val liveStatusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val ignoringVisStatusBarTop = remember(hostView, orientation, liveStatusBarTop) {
        val rootInsets = ViewCompat.getRootWindowInsets(hostView)
        val statusTopPx = rootInsets?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        val cutoutTopPx = rootInsets?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.displayCutout())?.top ?: 0
        val topPx = maxOf(statusTopPx, cutoutTopPx)
        if (topPx > 0) with(density) { topPx.toDp() } else 0.dp
    }
    var cachedStatusBarTop by remember(orientation) { mutableStateOf(0.dp) }
    val candidateStatusBarTop = maxOf(liveStatusBarTop, ignoringVisStatusBarTop)
    if (candidateStatusBarTop > 0.dp && cachedStatusBarTop != candidateStatusBarTop) {
        cachedStatusBarTop = candidateStatusBarTop
    }
    val stableStatusBarTop = if (candidateStatusBarTop > 0.dp) candidateStatusBarTop else cachedStatusBarTop

    // True AGSL RuntimeShader Liquid Glass backdrop capturing the 4-tab shell (exact AndroidReader pattern!)
    val bgColor = colors.background
    val shellBackdrop = rememberLayerBackdrop {
        drawRect(bgColor)
        drawContent()
    }
    val animatedRootBg by animateColorAsState(
        targetValue = colors.background,
        animationSpec = tween(280),
        label = "root_bg"
    )

    var activeTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabBackStack = remember { mutableStateListOf<Int>() }
    var viewingWeek by rememberSaveable { mutableIntStateOf(state.currentWeek) }
    var syncedSemesterId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(state.activeSemester?.id, state.currentWeek) {
        val semId = state.activeSemester?.id
        if (semId != null && semId != syncedSemesterId) {
            syncedSemesterId = semId
            viewingWeek = state.currentWeek
        }
    }

    // Popover overlay states (all anchored directly to their trigger buttons!)
    var showWeekPicker by remember { mutableStateOf(false) }
    var weekPickerAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }

    var detailItem by remember { mutableStateOf<ResolvedCourseItem?>(null) }
    var detailAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }

    var editorRequest by remember { mutableStateOf<CourseEditorDraftRequest?>(null) }
    var editorAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }

    var showCreateClient by remember { mutableStateOf(false) }
    var createClientAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }

    var integrationClient by remember { mutableStateOf<AiClientEntity?>(null) }
    var integrationAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }

    var showPortPopover by remember { mutableStateOf(false) }
    var portAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }

    var showCloudSyncPopover by remember { mutableStateOf(false) }
    var cloudSyncAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }

    var showSettingsPopover by remember { mutableStateOf(false) }
    var settingsAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }

    var showSemesterEditor by remember { mutableStateOf(false) }
    var editingSemester by remember { mutableStateOf<SemesterEntity?>(null) }
    var semesterAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }

    var showTimeSlotsEditor by remember { mutableStateOf(false) }
    var timeSlotsAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }

    var showPortalWebImport by rememberSaveable { mutableStateOf(false) }
    var portalAiFallbackText by remember { mutableStateOf("") }

    var showOnboardingGuide by rememberSaveable { mutableStateOf(false) }
    var onboardingAutoChecked by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.isReady, state.prefs.onboardingCompleted) {
        if (state.isReady && !onboardingAutoChecked) {
            onboardingAutoChecked = true
            if (!state.prefs.onboardingCompleted) {
                delay(260L)
                showOnboardingGuide = true
            }
        }
    }

    var toastMessage by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> vm.toggleServer(true) }

    val icsExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ics = vm.buildIcsExportContent()
                if (ics != null) {
                    runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(ics.toByteArray()) } }
                        .onSuccess { toastMessage = "已导出 .ics 日历文件" }
                        .onFailure { toastMessage = "导出失败：${it.message}" }
                }
            }
        }
    }
    val jsonExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val backup = vm.buildJsonBackupContent()
                runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(backup.toByteArray()) } }
                    .onSuccess { toastMessage = "已导出课表 JSON 备份" }
                    .onFailure { toastMessage = "导出失败：${it.message}" }
            }
        }
    }

    // Auto-pull latest AI cloud edits every time the user returns to the App!
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshClock()
                vm.syncCloudNow(silent = true)
                TimetableWidgetUpdater.requestUpdateAll(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        vm.toastEvents.collect { toastMessage = it }
    }
    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2600L)
            toastMessage = null
        }
    }

    fun switchTab(targetIndex: Int) {
        if (targetIndex == activeTabIndex) return
        tabBackStack.removeAll { it == activeTabIndex }
        tabBackStack.add(activeTabIndex)
        activeTabIndex = targetIndex
    }

    val anyPopoverOpen = showOnboardingGuide || showWeekPicker || detailItem != null || editorRequest != null ||
        showCreateClient || integrationClient != null || showPortPopover || showCloudSyncPopover ||
        showSemesterEditor || showTimeSlotsEditor || showSettingsPopover

    BackHandler(enabled = !showPortalWebImport && (anyPopoverOpen || tabBackStack.isNotEmpty() || activeTabIndex != 0)) {
        when {
            showOnboardingGuide -> {
                vm.markOnboardingCompleted()
                showOnboardingGuide = false
            }
            showSemesterEditor -> showSemesterEditor = false
            showTimeSlotsEditor -> showTimeSlotsEditor = false
            editorRequest != null -> editorRequest = null
            detailItem != null -> detailItem = null
            integrationClient != null -> integrationClient = null
            showCreateClient -> showCreateClient = false
            showCloudSyncPopover -> showCloudSyncPopover = false
            showPortPopover -> showPortPopover = false
            showWeekPicker -> showWeekPicker = false
            showSettingsPopover -> showSettingsPopover = false
            tabBackStack.isNotEmpty() -> activeTabIndex = tabBackStack.removeAt(tabBackStack.lastIndex)
            activeTabIndex != 0 -> activeTabIndex = 0
        }
    }

    val navItems = remember {
        listOf(
            GlassNavItem("grid", "课表", Icons.Outlined.CalendarViewWeek, Icons.Rounded.CalendarViewWeek),
            GlassNavItem("today", "今日", Icons.Outlined.Today, Icons.Rounded.Today),
            GlassNavItem("ai", "AI 接入", Icons.Outlined.AutoAwesome, Icons.Rounded.AutoAwesome),
            GlassNavItem("import", "导入", Icons.Outlined.DocumentScanner, Icons.Rounded.DocumentScanner),
        )
    }

    CompositionLocalProvider(LocalStableStatusBarTop provides stableStatusBarTop) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(animatedRootBg)
        ) {
            // LAYER 0: Main 4-Tab Shell captured by Kyant0 Backdrop for true AGSL refraction
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(shellBackdrop)
            ) {
                shellStateHolder.SaveableStateProvider("timetable_shell") {
                    AnimatedContent(
                        targetState = activeTabIndex,
                        transitionSpec = {
                            val forward = targetState > initialState
                            val inOffset: (Int) -> Int = { w -> if (forward) w / 11 else -w / 11 }
                            val outOffset: (Int) -> Int = { w -> if (forward) -w / 14 else w / 14 }
                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(260, easing = FastOutSlowInEasing), inOffset)) togetherWith
                                (fadeOut(tween(150)) +
                                    slideOutHorizontally(tween(220, easing = FastOutSlowInEasing), outOffset))
                        },
                        label = "shell_tab_transition",
                    ) { tabIdx ->
                        when (tabIdx) {
                            0 -> TimetableGridScreen(
                                state = state,
                                viewingWeek = viewingWeek,
                                onViewingWeekChange = { viewingWeek = it },
                                onOpenWeekPicker = { anchor ->
                                    weekPickerAnchor = anchor
                                    showWeekPicker = true
                                },
                                onJumpToAiHub = { switchTab(2) },
                                onOpenAddCourse = { day, sec, week, anchor ->
                                    editorAnchor = anchor
                                    editorRequest = CourseEditorDraftRequest(
                                        editingCourse = null,
                                        dayOfWeek = day,
                                        startSection = sec,
                                        week = week,
                                        temporaryMode = false,
                                    )
                                },
                                onOpenCourseDetail = { item, anchor ->
                                    detailAnchor = anchor
                                    detailItem = item
                                },
                                onOpenSettings = { anchor ->
                                    settingsAnchor = anchor
                                    showSettingsPopover = true
                                },
                                isAddExpanded = editorRequest != null,
                                isSettingsExpanded = showSettingsPopover,
                            )

                            1 -> TodayScreen(
                                state = state,
                                onJumpToAiHub = { switchTab(2) },
                                onJumpToImport = { switchTab(3) },
                                onOpenQuickTempAdd = { anchor ->
                                    editorAnchor = anchor
                                    editorRequest = CourseEditorDraftRequest(
                                        editingCourse = null,
                                        dayOfWeek = LocalDate.now().dayOfWeek.value,
                                        startSection = 5,
                                        week = state.currentWeek,
                                        temporaryMode = true,
                                    )
                                },
                                onOpenCourseDetail = { item, anchor ->
                                    detailAnchor = anchor
                                    detailItem = item
                                },
                                onOpenSettings = { anchor ->
                                    settingsAnchor = anchor
                                    showSettingsPopover = true
                                },
                                isSettingsExpanded = showSettingsPopover,
                            )

                            2 -> AiHubScreen(
                                state = state,
                                onToggleServer = { shouldStart ->
                                    if (shouldStart && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            vm.toggleServer(true)
                                        }
                                    } else {
                                        vm.toggleServer(shouldStart)
                                    }
                                },
                                onOpenCloudSync = { anchor ->
                                    cloudSyncAnchor = anchor
                                    showCloudSyncPopover = true
                                },
                                onSyncCloudNow = { vm.syncCloudNow(silent = false) },
                                onOpenPortPopover = { anchor ->
                                    portAnchor = anchor
                                    showPortPopover = true
                                },
                                onRefreshAddresses = vm::refreshNetworkAddresses,
                                onSetRequireApprovalAll = vm::setRequireApprovalForAllAi,
                                onSetAutoStart = vm::setServerAutoStart,
                                onOpenCreateClient = { anchor ->
                                    createClientAnchor = anchor
                                    showCreateClient = true
                                },
                                onToggleClientEnabled = vm::toggleAiClientEnabled,
                                onChangeClientPermission = vm::changeAiClientPermission,
                                onRotateClientToken = vm::rotateClientToken,
                                onDeleteClient = vm::deleteAiClient,
                                onOpenIntegrationKit = { client, anchor ->
                                    integrationAnchor = anchor
                                    integrationClient = client
                                },
                                onApprovePending = vm::approvePendingChange,
                                onRejectPending = vm::rejectPendingChange,
                                onRollbackChange = vm::rollbackChange,
                                onClearLogs = vm::clearChangeLogs,
                                onOpenSettings = { anchor ->
                                    settingsAnchor = anchor
                                    showSettingsPopover = true
                                },
                                onShowMessage = { toastMessage = it },
                                isCreateClientExpanded = showCreateClient,
                                isSettingsExpanded = showSettingsPopover,
                            )

                            else -> ImportSettingsScreen(
                                state = state,
                                importState = importState,
                                prefillRawText = portalAiFallbackText,
                                onConsumePrefillText = { portalAiFallbackText = "" },
                                onOpenPortalWebImport = { showPortalWebImport = true },
                                onPickImage = vm::loadImageForImport,
                                onPickPdf = vm::loadPdfForImport,
                                onClearImportSource = vm::clearImportSource,
                                onRunInAppAiParse = vm::runInAppAiParse,
                                onParseExternalJson = vm::parseExternalJson,
                                onToggleDraftSelected = vm::toggleDraftSelected,
                                onCommitDrafts = vm::commitParsedDrafts,
                                onExportIcs = {
                                    icsExportLauncher.launch("${state.activeSemester?.name ?: "timetable"}.ics")
                                },
                                onExportJson = {
                                    jsonExportLauncher.launch("${state.activeSemester?.name ?: "timetable"}_backup.json")
                                },
                                onOpenSemesterEditor = { anchor ->
                                    editingSemester = state.activeSemester
                                    semesterAnchor = anchor
                                    showSemesterEditor = true
                                },
                                onOpenTimeSlotsEditor = { anchor ->
                                    timeSlotsAnchor = anchor
                                    showTimeSlotsEditor = true
                                },
                                onOpenSettings = { anchor ->
                                    settingsAnchor = anchor
                                    showSettingsPopover = true
                                },
                                onShowMessage = { toastMessage = it },
                                isSettingsExpanded = showSettingsPopover,
                            )
                        }
                    }
                }
            }

            // Seamless iOS 26 Progressive Variable Blur at the top edge behind status bar
            TopProgressiveBlurEdge(
                backdrop = shellBackdrop,
                tintColor = if (activeTabIndex == 0 && !colors.isDark) Color.White else colors.background,
                modifier = Modifier.align(Alignment.TopCenter),
            )

            // Exact AndroidReader Floating Liquid Glass Pill Bottom Navigation Bar
            LiquidGlassBottomNavBar(
                backdrop = shellBackdrop,
                items = navItems,
                selectedIndex = activeTabIndex,
                onSelect = { switchTab(it) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            // In-window AGSL Liquid Glass Anchored Morph Popovers (exact AndroidReader craft!)
            WeekPickerPopover(
                visible = showWeekPicker,
                anchorBounds = weekPickerAnchor,
                backdrop = shellBackdrop,
                semesterName = state.activeSemester?.name.orEmpty(),
                currentWeek = state.currentWeek,
                viewingWeek = viewingWeek,
                totalWeeks = state.activeSemester?.totalWeeks ?: 20,
                onSelectWeek = { viewingWeek = it },
                onDismiss = { showWeekPicker = false },
            )

            CourseDetailPopover(
                visible = detailItem != null,
                item = detailItem,
                anchorBounds = detailAnchor,
                backdrop = shellBackdrop,
                viewingWeek = viewingWeek,
                totalWeeks = state.activeSemester?.totalWeeks ?: 20,
                timeSlots = state.timeSlots,
                onDismiss = { detailItem = null },
                onEditCourse = { course ->
                    editorAnchor = detailAnchor
                    editorRequest = CourseEditorDraftRequest(
                        editingCourse = course,
                        dayOfWeek = course.dayOfWeek,
                        startSection = course.startSection,
                        week = viewingWeek,
                    )
                },
                onDeleteCourse = { vm.deleteCourse(it.id, it.name) },
                onCancelThisWeek = vm::cancelCourseForWeek,
                onRescheduleThisWeek = vm::rescheduleCourseForWeek,
                onDeleteOverride = vm::deleteOverride,
            )

            CourseEditorPopover(
                visible = editorRequest != null,
                request = editorRequest,
                anchorBounds = editorAnchor,
                backdrop = shellBackdrop,
                totalWeeks = state.activeSemester?.totalWeeks ?: 20,
                maxSection = state.timeSlots.maxOfOrNull { it.section } ?: 12,
                onOpenPortalWebImport = { showPortalWebImport = true },
                onDismiss = { editorRequest = null },
                onSaveRegular = vm::saveCourse,
                onSaveExtra = vm::addExtraClass,
            )

            CreateAiClientPopover(
                visible = showCreateClient,
                anchorBounds = createClientAnchor,
                backdrop = shellBackdrop,
                onCreate = vm::createAiClient,
                onDismiss = { showCreateClient = false },
            )

            IntegrationKitPopover(
                visible = integrationClient != null,
                client = integrationClient,
                anchorBounds = integrationAnchor,
                backdrop = shellBackdrop,
                addresses = state.serverState.addresses,
                cloudBaseUrl = if (state.prefs.cloudSyncEnabled) state.prefs.cloudBaseUrl else null,
                port = state.prefs.serverPort,
                onCopy = { label, text ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText(label, text))
                    toastMessage = "已复制 $label"
                },
                onDismiss = { integrationClient = null },
            )

            CloudSyncPopover(
                visible = showCloudSyncPopover,
                anchorBounds = cloudSyncAnchor,
                backdrop = shellBackdrop,
                initialEnabled = state.prefs.cloudSyncEnabled,
                initialBaseUrl = state.prefs.cloudBaseUrl,
                initialSecret = state.prefs.cloudAdminSecret,
                lastRevision = state.prefs.cloudLastRevision,
                onTestConnection = vm::testCloudConnection,
                onSaveAndSync = vm::saveCloudSyncConfig,
                onPushForce = vm::pushLocalToCloudForce,
                onPullForce = vm::pullCloudToLocalForce,
                onDismiss = { showCloudSyncPopover = false },
            )

            ServerPortPopover(
                visible = showPortPopover,
                currentPort = state.prefs.serverPort,
                anchorBounds = portAnchor,
                backdrop = shellBackdrop,
                onSavePort = vm::updateServerPort,
                onDismiss = { showPortPopover = false },
            )

            TimetableSettingsPopover(
                visible = showSettingsPopover,
                anchorBounds = settingsAnchor,
                backdrop = shellBackdrop,
                state = state,
                onDismiss = { showSettingsPopover = false },
                onChangeTheme = vm::setThemeMode,
                onSetShowWeekend = vm::setShowWeekend,
                onSetShowNonCurrentWeek = vm::setShowNonCurrentWeek,
                onOpenSemesterEditor = { sem, anchor ->
                    editingSemester = sem
                    semesterAnchor = anchor ?: settingsAnchor
                    showSemesterEditor = true
                },
                onSwitchSemester = vm::switchSemester,
                onDeleteSemester = vm::deleteSemester,
                onOpenTimeSlotsEditor = { anchor ->
                    timeSlotsAnchor = anchor ?: settingsAnchor
                    showTimeSlotsEditor = true
                },
                onOpenOnboardingGuide = {
                    showSettingsPopover = false
                    showOnboardingGuide = true
                },
                onExportIcs = {
                    icsExportLauncher.launch("${state.activeSemester?.name ?: "timetable"}.ics")
                },
                onExportJson = {
                    jsonExportLauncher.launch("${state.activeSemester?.name ?: "timetable"}_backup.json")
                },
                onResetDemo = vm::resetDemoCourses,
                onClearSemester = vm::clearCurrentSemesterCourses,
            )

            SemesterEditorPopover(
                visible = showSemesterEditor,
                semester = editingSemester,
                anchorBounds = semesterAnchor,
                backdrop = shellBackdrop,
                scrimAlphaBoost = showSettingsPopover,
                onSave = { id, name, start, weeks -> vm.saveSemester(id, name, start, weeks, true) },
                onDismiss = { showSemesterEditor = false },
            )

            TimeSlotsEditorPopover(
                visible = showTimeSlotsEditor,
                initialSlots = state.timeSlots,
                anchorBounds = timeSlotsAnchor,
                backdrop = shellBackdrop,
                scrimAlphaBoost = showSettingsPopover,
                onSave = vm::saveTimeSlots,
                onDismiss = { showTimeSlotsEditor = false },
            )

            // First-launch & replayable Liquid Glass Beginner Onboarding Guide
            OnboardingGuideOverlay(
                visible = showOnboardingGuide,
                backdrop = shellBackdrop,
                onFinish = {
                    vm.markOnboardingCompleted()
                    showOnboardingGuide = false
                },
                onJumpToPortalImport = {
                    vm.markOnboardingCompleted()
                    showOnboardingGuide = false
                    showPortalWebImport = true
                },
            )

            // Full-Screen In-App School Educational Portal WebView Importer
            AnimatedVisibility(
                visible = showPortalWebImport,
                enter = slideInVertically { it / 6 } + fadeIn(tween(220)),
                exit = slideOutVertically { it / 6 } + fadeOut(tween(180)),
            ) {
                PortalWebImportScreen(
                    initialUrl = state.prefs.savedPortalUrl,
                    maxWeek = state.activeSemester?.totalWeeks ?: 20,
                    onSavePortalUrl = vm::savePortalUrl,
                    onCommitCourses = { drafts, replace, semHint ->
                        vm.commitPortalImport(drafts, replace, semHint)
                        activeTabIndex = 0
                    },
                    onFallbackToAiWithText = { text ->
                        portalAiFallbackText = text
                        activeTabIndex = 3
                        toastMessage = "已填入网页课表文本，请点击「开始 AI 智能解析」"
                    },
                    onShowMessage = { toastMessage = it },
                    onClose = { showPortalWebImport = false },
                )
            }

            // Floating Liquid Glass Toast Pill (exact AndroidReader style)
            AnimatedVisibility(
                visible = toastMessage != null,
                enter = slideInVertically { -it } + fadeIn(tween(180)),
                exit = slideOutVertically { -it } + fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = stableStatusBarTop + 10.dp, start = 20.dp, end = 20.dp),
            ) {
                LiquidGlassSurface(
                    backdrop = shellBackdrop,
                    shape = CircleShape,
                    strongTint = true,
                    elevation = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = colors.accentBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = toastMessage.orEmpty(),
                            color = colors.labelPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
