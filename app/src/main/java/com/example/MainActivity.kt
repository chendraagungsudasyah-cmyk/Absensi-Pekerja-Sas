package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppTab
import com.example.data.model.AttendanceStep
import com.example.data.util.AttendanceSessionResolver
import com.example.ui.components.AbstractAppBackground
import com.example.ui.components.AttendanceHistoryDialog
import com.example.ui.components.SettingsDialog
import com.example.ui.screens.*
import com.example.ui.theme.AbsensiSasTheme
import com.example.ui.viewmodel.AttendanceViewModel

private enum class DailyAttendanceBadge {
    PENDING,
    WORKING,
    COMPLETED
}

private data class NavTabSpec(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val isCenterPrimary: Boolean = false
)

private val NAV_TAB_SPECS = listOf(
    NavTabSpec(AppTab.OVERTIME, "Lembur", Icons.Filled.Timer, Icons.Outlined.Timer),
    NavTabSpec(AppTab.LEAVE, "Izin", Icons.Filled.EventNote, Icons.Outlined.EventNote),
    NavTabSpec(AppTab.ATTENDANCE, "Absen", Icons.Filled.Fingerprint, Icons.Outlined.Fingerprint, isCenterPrimary = true),
    NavTabSpec(AppTab.PATROL, "Patroli", Icons.Filled.Security, Icons.Outlined.Security),
    NavTabSpec(AppTab.PAYSLIP, "Gaji", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong)
)

private fun navVisualIndex(tab: AppTab): Int {
    val idx = NAV_TAB_SPECS.indexOfFirst { it.tab == tab }
    return if (idx >= 0) idx else 2
}

class MainActivity : ComponentActivity() {
    private val viewModel: AttendanceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AbsensiSasTheme {
                MainAppContent(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun MainAppContent(viewModel: AttendanceViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showSettingsDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] ?: false
        val locGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        if (cameraGranted || locGranted) {
            viewModel.selectTab(AppTab.ATTENDANCE)
        }
    }

    LaunchedEffect(Unit) {
        val cameraCheck = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val locCheck = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!cameraCheck || !locCheck) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // Derive daily attendance state for live badge on the center Absen tab
    val dailyBadge = remember(uiState.attendanceHistory, uiState.employeeId) {
        if (!uiState.isLoggedIn || uiState.employeeId.isBlank()) {
            DailyAttendanceBadge.PENDING
        } else {
            val userLogs = uiState.attendanceHistory.filter {
                it.idPegawai.equals(uiState.employeeId, ignoreCase = true)
            }
            val status = AttendanceSessionResolver.resolveCurrentStatus(userLogs)
            when {
                status.activeMasuk != null -> DailyAttendanceBadge.WORKING
                status.displayPulang != null -> DailyAttendanceBadge.COMPLETED
                else -> DailyAttendanceBadge.PENDING
            }
        }
    }

    // Intuitive back behavior: return to Absen home tab before exiting
    BackHandler(
        enabled = uiState.isLoggedIn &&
            uiState.attendanceStep == AttendanceStep.HOME &&
            uiState.currentTab != AppTab.ATTENDANCE
    ) {
        viewModel.selectTab(AppTab.ATTENDANCE)
    }

    AnimatedContent(
        targetState = uiState.isLoggedIn,
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(300, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.96f, animationSpec = tween(300, easing = FastOutSlowInEasing)))
                    .togetherWith(fadeOut(tween(200)))
            } else {
                fadeIn(tween(280)).togetherWith(fadeOut(tween(200)))
            }
        },
        label = "auth_transition"
    ) { loggedIn ->
        if (!loggedIn) {
            LoginScreen(
                employeeIdInput = uiState.loginInputId,
                passwordInput = uiState.loginInputPassword,
                errorMessage = uiState.loginError,
                isLoading = uiState.isLoginLoading,
                onEmployeeIdChange = viewModel::onLoginIdChange,
                onPasswordChange = viewModel::onLoginPasswordChange,
                onLoginClick = viewModel::login,
                onOpenSettings = { showSettingsDialog = true }
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useSideRail = maxWidth >= 840.dp
                val showMainNav = uiState.attendanceStep == AttendanceStep.HOME

                Row(modifier = Modifier.fillMaxSize()) {
                    if (useSideRail) {
                        AnimatedVisibility(
                            visible = showMainNav,
                            enter = slideInHorizontally { -it } + fadeIn(tween(220)),
                            exit = slideOutHorizontally { -it } + fadeOut(tween(180))
                        ) {
                            AdaptiveSideNavigationRail(
                                currentTab = uiState.currentTab,
                                dailyBadge = dailyBadge,
                                onSelectTab = { tab ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.selectTab(tab)
                                }
                            )
                        }
                    }

                    Scaffold(
                        modifier = Modifier.weight(1f),
                        bottomBar = {
                            if (!useSideRail) {
                                AnimatedVisibility(
                                    visible = showMainNav,
                                    enter = slideInVertically(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    ) { it } + fadeIn(tween(200)),
                                    exit = slideOutVertically(
                                        animationSpec = tween(180, easing = FastOutSlowInEasing)
                                    ) { it } + fadeOut(tween(150))
                                ) {
                                    FluidBottomNavigationBar(
                                        currentTab = uiState.currentTab,
                                        dailyBadge = dailyBadge,
                                        onSelectTab = { tab ->
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.selectTab(tab)
                                        }
                                    )
                                }
                            }
                        },
                        contentWindowInsets = WindowInsets(0.dp)
                    ) { paddingValues ->
                        AbstractAppBackground(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(paddingValues)
                        ) {
                            AnimatedContent(
                                targetState = uiState.currentTab,
                                transitionSpec = {
                                    val fromIdx = navVisualIndex(initialState)
                                    val toIdx = navVisualIndex(targetState)
                                    val direction = if (toIdx >= fromIdx) 1 else -1
                                    (slideInHorizontally(
                                        animationSpec = tween(260, easing = FastOutSlowInEasing)
                                    ) { fullWidth -> direction * (fullWidth / 10) } +
                                        fadeIn(tween(240, easing = FastOutSlowInEasing)))
                                        .togetherWith(
                                            slideOutHorizontally(
                                                animationSpec = tween(200, easing = FastOutSlowInEasing)
                                            ) { fullWidth -> -direction * (fullWidth / 12) } +
                                                fadeOut(tween(170))
                                        )
                                },
                                label = "tab_slide_transition"
                            ) { tab ->
                                when (tab) {
                                    AppTab.ATTENDANCE -> {
                                        AttendanceScreen(
                                            uiState = uiState,
                                            onStartAttendanceFlow = viewModel::startAttendanceFlow,
                                            onStepBack = viewModel::stepBack,
                                            onShiftSelect = viewModel::onShiftSelect,
                                            onConfirmShiftAndProceedToPhoto = viewModel::confirmShiftAndProceedToPhoto,
                                            onRefreshShiftSchedules = viewModel::syncShiftSchedulesOnline,
                                            onGuardPostChange = viewModel::onGuardPostChange,
                                            onProceedToTakePhoto = viewModel::proceedToTakePhoto,
                                            onSelfieCaptured = viewModel::onSelfieCaptured,
                                            onRetakeSelfie = viewModel::onRetakeSelfie,
                                            onSubmitAttendance = viewModel::submitAttendance,
                                            onRefreshLocation = viewModel::refreshLocation,
                                            onRefreshAttendance = viewModel::refreshAttendanceFromServer,
                                            onOpenHistory = { viewModel.showHistoryDialog(true) },
                                            onOpenSettings = { showSettingsDialog = true },
                                            onLogout = viewModel::logout,
                                            onDismissRadiusAlert = viewModel::dismissRadiusAlert
                                        )
                                    }
                                    AppTab.OVERTIME -> {
                                        OvertimeScreen(
                                            uiState = uiState,
                                            onSubmitOvertime = viewModel::submitOvertime,
                                            onDeleteOvertime = viewModel::deleteOvertime,
                                            onOpenSettings = { showSettingsDialog = true },
                                            onLogout = viewModel::logout
                                        )
                                    }
                                    AppTab.LEAVE -> {
                                        LeaveScreen(
                                            uiState = uiState,
                                            onSubmitLeaveRequest = viewModel::submitLeaveRequest,
                                            onDeleteLeaveRequest = viewModel::deleteLeaveRequest,
                                            onOpenSettings = { showSettingsDialog = true },
                                            onLogout = viewModel::logout
                                        )
                                    }
                                    AppTab.PATROL -> {
                                        VehiclePatrolScreen(
                                            uiState = uiState,
                                            onSubmitPatrol = viewModel::submitVehiclePatrol,
                                            onDeletePatrol = viewModel::deleteVehiclePatrol,
                                            onOpenSettings = { showSettingsDialog = true },
                                            onLogout = viewModel::logout
                                        )
                                    }
                                    AppTab.PAYSLIP -> {
                                        SlipGajiScreen(
                                            uiState = uiState,
                                            onOpenSettings = { showSettingsDialog = true },
                                            onLogout = viewModel::logout
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // History Dialog
    if (uiState.showHistoryDialog) {
        AttendanceHistoryDialog(
            employeeId = uiState.employeeId,
            historyList = uiState.attendanceHistory,
            onDismiss = { viewModel.showHistoryDialog(false) }
        )
    }

    // Settings Dialog
    if (showSettingsDialog) {
        SettingsDialog(
            currentConfig = uiState.runtimeConfig,
            employeeId = uiState.employeeId,
            employeeName = uiState.nama,
            employeeRole = uiState.role,
            employeeLocation = uiState.lokasiKeterangan,
            employeeLocationId = uiState.idLokasi,
            profilePhotoBase64 = uiState.profilePhotoBase64,
            siteLocations = uiState.siteLocations,
            sheetEmployees = uiState.sheetEmployees,
            isSyncing = uiState.isSyncing,
            syncMessage = uiState.syncMessage,
            isLoginMode = !uiState.isLoggedIn,
            onSyncGoogleSheet = viewModel::syncEmployeesOnline,
            onImportCsvUri = { uri -> viewModel.importCsvFromUri(context, uri) },
            onSaveProfilePhoto = viewModel::saveProfilePhoto,
            onSaveProfile = viewModel::updateProfile,
            onSaveConfig = viewModel::saveServerConfig,
            onResetConfig = viewModel::resetServerConfig,
            onDismiss = { showSettingsDialog = false }
        )
    }

    // Submission Feedback Dialog
    val feedback = uiState.feedback
    if (feedback != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissFeedback,
            confirmButton = {
                Button(
                    onClick = viewModel::dismissFeedback,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF015AAA)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Tutup", color = Color.White)
                }
            },
            icon = {
                Icon(
                    imageVector = if (feedback.isSuccess) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (feedback.isSuccess) Color(0xFF16A34A) else Color(0xFFDC2626),
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = feedback.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            },
            text = {
                Text(
                    text = feedback.message,
                    fontSize = 13.sp,
                    color = Color(0xFF475569),
                    lineHeight = 18.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            },
            shape = RoundedCornerShape(18.dp),
            containerColor = Color.White
        )
    }
}

@Composable
private fun FluidBottomNavigationBar(
    currentTab: AppTab,
    dailyBadge: DailyAttendanceBadge,
    onSelectTab: (AppTab) -> Unit
) {
    val activeIdx = navVisualIndex(currentTab)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        tonalElevation = 0.dp,
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle corporate blue-to-ice-white accent border
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF015AAA),
                                Color(0xFF38BDF8),
                                Color(0xFFDBEAFE),
                                Color(0xFF38BDF8),
                                Color(0xFF015AAA)
                            )
                        )
                    )
            )

            BoxWithConstraints(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .height(68.dp)
                    .padding(horizontal = 6.dp)
                    .testTag("bottom_nav_bar")
            ) {
                val itemWidth = maxWidth / NAV_TAB_SPECS.size
                val indicatorOffset by animateDpAsState(
                    targetValue = itemWidth * activeIdx,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "sliding_nav_indicator_offset"
                )
                val indicatorWidth = 52.dp

                // Smooth gliding active top bar + pill background
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset + (itemWidth - indicatorWidth) / 2f)
                        .width(indicatorWidth)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(Color(0xFF015AAA))
                    )
                }

                Box(
                    modifier = Modifier
                        .offset(
                            x = indicatorOffset + (itemWidth - indicatorWidth) / 2f,
                            y = 8.dp
                        )
                        .width(indicatorWidth)
                        .height(30.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color(0xFFE6F2FC))
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NAV_TAB_SPECS.forEach { spec ->
                        FluidNavItem(
                            modifier = Modifier.weight(1f),
                            spec = spec,
                            selected = currentTab == spec.tab,
                            dailyBadge = if (spec.isCenterPrimary) dailyBadge else null,
                            onClick = { onSelectTab(spec.tab) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdaptiveSideNavigationRail(
    currentTab: AppTab,
    dailyBadge: DailyAttendanceBadge,
    onSelectTab: (AppTab) -> Unit
) {
    NavigationRail(
        containerColor = Color.White,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("side_nav_rail")
    ) {
        Spacer(modifier = Modifier.weight(1f))
        NAV_TAB_SPECS.forEach { spec ->
            val selected = currentTab == spec.tab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(spec.tab) },
                icon = {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Icon(
                            imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                            contentDescription = spec.label
                        )
                        if (spec.isCenterPrimary) {
                            DailyStatusDot(
                                badge = dailyBadge,
                                modifier = Modifier.offset(x = 4.dp, y = (-2).dp)
                            )
                        }
                    }
                },
                label = {
                    Text(
                        text = spec.label,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = Color(0xFF015AAA),
                    selectedTextColor = Color(0xFF015AAA),
                    indicatorColor = Color(0xFFE6F2FC),
                    unselectedIconColor = Color(0xFF64748B),
                    unselectedTextColor = Color(0xFF64748B)
                )
            )
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun FluidNavItem(
    modifier: Modifier = Modifier,
    spec: NavTabSpec,
    selected: Boolean,
    dailyBadge: DailyAttendanceBadge?,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.90f
            selected -> 1.04f
            else -> 1.0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "fluid_nav_scale_${spec.label}"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            selected -> Color(0xFF015AAA)
            spec.isCenterPrimary -> Color(0xFF334155)
            else -> Color(0xFF64748B)
        },
        animationSpec = tween(200),
        label = "fluid_nav_tint_${spec.label}"
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            selected -> Color(0xFF015AAA)
            spec.isCenterPrimary -> Color(0xFF334155)
            else -> Color(0xFF64748B)
        },
        animationSpec = tween(200),
        label = "fluid_nav_label_${spec.label}"
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color(0xFF015AAA).copy(alpha = 0.22f))
            ) { onClick() }
            .padding(vertical = 6.dp)
            .testTag("nav_item_${spec.label.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.height(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                contentDescription = spec.label,
                tint = iconTint,
                modifier = Modifier.size(if (spec.isCenterPrimary) 25.dp else 22.dp)
            )
            if (dailyBadge != null) {
                DailyStatusDot(
                    badge = dailyBadge,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 7.dp, y = 1.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = spec.label,
            fontSize = 11.sp,
            fontWeight = when {
                selected -> FontWeight.ExtraBold
                spec.isCenterPrimary -> FontWeight.SemiBold
                else -> FontWeight.Medium
            },
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DailyStatusDot(
    badge: DailyAttendanceBadge,
    modifier: Modifier = Modifier
) {
    val dotColor = when (badge) {
        DailyAttendanceBadge.WORKING -> Color(0xFF16A34A)
        DailyAttendanceBadge.COMPLETED -> Color(0xFF0EA5E9)
        DailyAttendanceBadge.PENDING -> Color(0xFFF59E0B)
    }

    if (badge == DailyAttendanceBadge.WORKING) {
        val infiniteTransition = rememberInfiniteTransition(label = "nav_working_pulse")
        val pulseScale by infiniteTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.45f,
            animationSpec = infiniteRepeatable(
                animation = tween(1000),
                repeatMode = RepeatMode.Reverse
            ),
            label = "nav_dot_scale"
        )
        Box(
            modifier = modifier.size(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .graphicsLayer {
                        scaleX = pulseScale
                        scaleY = pulseScale
                    }
                    .background(dotColor.copy(alpha = 0.28f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape)
                    .border(1.2.dp, Color.White, CircleShape)
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(8.dp)
                .background(dotColor, CircleShape)
                .border(1.2.dp, Color.White, CircleShape)
        )
    }
}
