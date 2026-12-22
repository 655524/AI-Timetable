package com.sakana.timetable

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.sakana.timetable.data.prefs.ThemeMode
import com.sakana.timetable.ui.MainViewModel
import com.sakana.timetable.ui.components.AuroraBackdropCanvas
import com.sakana.timetable.ui.components.GlassNavItem
import com.sakana.timetable.ui.components.LiquidGlassBottomNavBar
import com.sakana.timetable.ui.components.LiquidGlassSurface
import com.sakana.timetable.ui.screens.AiHubScreen
import com.sakana.timetable.ui.screens.ImportSettingsScreen
import com.sakana.timetable.ui.screens.TimetableGridScreen
import com.sakana.timetable.ui.screens.TodayScreen
import com.sakana.timetable.ui.theme.MistSeaTeal
import com.sakana.timetable.ui.theme.SakanaTimetableTheme
import com.sakana.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()
            val importState by vm.importState.collectAsStateWithLifecycle()

            val isDark = when (state.prefs.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            SakanaTimetableTheme(themeMode = state.prefs.themeMode) {
                TimetableRootApp(vm = vm, state = state, importState = importState)
            }
        }
    }
}

@Composable
private fun TimetableRootApp(
    vm: MainViewModel,
    state: com.sakana.timetable.ui.MainUiState,
    importState: com.sakana.timetable.ui.SmartImportUiState,
) {
    val context = LocalContext.current
    val colors = TimetableTheme.colors
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        vm.toggleServer(true)
    }

    LaunchedEffect(Unit) {
        vm.toastEvents.collect { msg ->
            toastMessage = msg
        }
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2800L)
            toastMessage = null
        }
    }

    // Dual non-cyclic Backdrop layers:
    // - bgBackdrop captures the animated Aurora mesh for in-screen Liquid Glass cards & headers
    // - contentBackdrop captures the full scrollable screen for the floating Bottom Nav Bar & Toast
    val bgBackdrop = rememberLayerBackdrop()
    val contentBackdrop = rememberLayerBackdrop()

    val navItems = remember(state.serverState.isRunning, state.pendingLogs.size) {
        listOf(
            GlassNavItem(
                route = "grid",
                label = "课表",
                icon = Icons.Outlined.CalendarViewWeek,
                selectedIcon = Icons.Rounded.CalendarViewWeek,
            ),
            GlassNavItem(
                route = "today",
                label = "今日",
                icon = Icons.Outlined.Today,
                selectedIcon = Icons.Rounded.Today,
            ),
            GlassNavItem(
                route = "ai",
                label = "AI 接入",
                icon = Icons.Outlined.AutoAwesome,
                selectedIcon = Icons.Rounded.AutoAwesome,
                badgeCount = state.pendingLogs.size,
                showLiveDot = state.serverState.isRunning,
            ),
            GlassNavItem(
                route = "settings",
                label = "导入设置",
                icon = Icons.Outlined.Tune,
                selectedIcon = Icons.Rounded.Tune,
            ),
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Captured full content layer so floating Liquid Glass Nav Bar refracts live courses underneath
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(contentBackdrop)
        ) {
            AuroraBackdropCanvas(
                modifier = Modifier.layerBackdrop(bgBackdrop)
            )

            when (selectedTab) {
                0 -> TimetableGridScreen(
                    state = state,
                    backdrop = bgBackdrop,
                    onJumpToAiHub = { selectedTab = 2 },
                    onSaveCourse = vm::saveCourse,
                    onDeleteCourse = vm::deleteCourse,
                    onCancelCourseForWeek = vm::cancelCourseForWeek,
                    onRescheduleCourseForWeek = vm::rescheduleCourseForWeek,
                    onAddExtraClass = vm::addExtraClass,
                    onDeleteOverride = vm::deleteOverride,
                )

                1 -> TodayScreen(
                    state = state,
                    backdrop = bgBackdrop,
                    onJumpToAiHub = { selectedTab = 2 },
                    onJumpToImport = { selectedTab = 3 },
                    onSaveRegularCourse = vm::saveCourse,
                    onAddExtraClass = vm::addExtraClass,
                )

                2 -> AiHubScreen(
                    state = state,
                    backdrop = bgBackdrop,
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
                    onUpdatePort = vm::updateServerPort,
                    onRefreshAddresses = vm::refreshNetworkAddresses,
                    onSetRequireApprovalAll = vm::setRequireApprovalForAllAi,
                    onSetAutoStart = vm::setServerAutoStart,
                    onCreateClient = vm::createAiClient,
                    onToggleClientEnabled = vm::toggleAiClientEnabled,
                    onChangeClientPermission = vm::changeAiClientPermission,
                    onRotateClientToken = vm::rotateClientToken,
                    onDeleteClient = vm::deleteAiClient,
                    onApprovePending = vm::approvePendingChange,
                    onRejectPending = vm::rejectPendingChange,
                    onRollbackChange = vm::rollbackChange,
                    onClearLogs = vm::clearChangeLogs,
                    onShowMessage = { toastMessage = it },
                )

                else -> ImportSettingsScreen(
                    state = state,
                    importState = importState,
                    backdrop = bgBackdrop,
                    onPickImage = vm::loadImageForImport,
                    onPickPdf = vm::loadPdfForImport,
                    onClearImportSource = vm::clearImportSource,
                    onRunInAppAiParse = vm::runInAppAiParse,
                    onParseExternalJson = vm::parseExternalJson,
                    onToggleDraftSelected = vm::toggleDraftSelected,
                    onCommitDrafts = vm::commitParsedDrafts,
                    onBuildIcsContent = vm::buildIcsExportContent,
                    onBuildJsonBackup = vm::buildJsonBackupContent,
                    onSaveSemester = vm::saveSemester,
                    onSwitchSemester = vm::switchSemester,
                    onDeleteSemester = vm::deleteSemester,
                    onSaveTimeSlots = vm::saveTimeSlots,
                    onSetThemeMode = vm::setThemeMode,
                    onSetShowWeekend = vm::setShowWeekend,
                    onSetShowNonCurrentWeek = vm::setShowNonCurrentWeek,
                    onResetDemo = vm::resetDemoCourses,
                    onClearSemesterCourses = vm::clearCurrentSemesterCourses,
                    onShowMessage = { toastMessage = it },
                )
            }
        }

        // Floating iOS 26 Liquid Glass Pill Navigation Bar
        LiquidGlassBottomNavBar(
            backdrop = contentBackdrop,
            items = navItems,
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Floating Liquid Glass Toast Banner
        AnimatedVisibility(
            visible = toastMessage != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 20.dp, end = 20.dp),
        ) {
            LiquidGlassSurface(
                backdrop = contentBackdrop,
                shape = CircleShape,
                strongTint = true,
                elevation = 14.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = MistSeaTeal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = toastMessage.orEmpty(),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.labelPrimary,
                    )
                }
            }
        }
    }
}
