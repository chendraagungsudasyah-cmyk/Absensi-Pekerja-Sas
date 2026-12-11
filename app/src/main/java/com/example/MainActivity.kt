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
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppTab
import com.example.data.model.AttendanceStep
import com.example.ui.components.AbstractAppBackground
import com.example.ui.components.AttendanceHistoryDialog
import com.example.ui.components.SettingsDialog
import com.example.ui.screens.*
import com.example.ui.theme.AbsensiSasTheme
import com.example.ui.viewmodel.AttendanceViewModel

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

    if (!uiState.isLoggedIn) {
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
        Scaffold(
            bottomBar = {
                // Only show bottom navigation when on the main screens (not inside camera/confirm steps)
                if (uiState.attendanceStep == AttendanceStep.HOME) {
                    val haptic = LocalHapticFeedback.current
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White,
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                Color(0xFF015AAA),
                                                Color(0xFF38BDF8),
                                                Color(0xFFDBEAFE),
                                                Color.White
                                            )
                                        )
                                    )
                            )
                            Row(
                                modifier = Modifier
                                    .widthIn(max = 600.dp)
                                    .fillMaxWidth()
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                                    .height(64.dp)
                                    .padding(horizontal = 6.dp)
                                    .testTag("bottom_nav_bar"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FlatNavItem(
                                    modifier = Modifier.weight(1f),
                                    label = "Lembur",
                                    selectedIcon = Icons.Filled.Timer,
                                    unselectedIcon = Icons.Outlined.Timer,
                                    selected = uiState.currentTab == AppTab.OVERTIME,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectTab(AppTab.OVERTIME)
                                    }
                                )
                                FlatNavItem(
                                    modifier = Modifier.weight(1f),
                                    label = "Izin",
                                    selectedIcon = Icons.Filled.EventNote,
                                    unselectedIcon = Icons.Outlined.EventNote,
                                    selected = uiState.currentTab == AppTab.LEAVE,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectTab(AppTab.LEAVE)
                                    }
                                )
                                FlatNavItem(
                                    modifier = Modifier.weight(1f),
                                    label = "Absen",
                                    selectedIcon = Icons.Filled.Fingerprint,
                                    unselectedIcon = Icons.Outlined.Fingerprint,
                                    selected = uiState.currentTab == AppTab.ATTENDANCE,
                                    isCenterPrimary = true,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectTab(AppTab.ATTENDANCE)
                                    }
                                )
                                FlatNavItem(
                                    modifier = Modifier.weight(1f),
                                    label = "Patroli",
                                    selectedIcon = Icons.Filled.Security,
                                    unselectedIcon = Icons.Outlined.Security,
                                    selected = uiState.currentTab == AppTab.PATROL,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectTab(AppTab.PATROL)
                                    }
                                )
                                FlatNavItem(
                                    modifier = Modifier.weight(1f),
                                    label = "Gaji",
                                    selectedIcon = Icons.Filled.ReceiptLong,
                                    unselectedIcon = Icons.Outlined.ReceiptLong,
                                    selected = uiState.currentTab == AppTab.PAYSLIP,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectTab(AppTab.PAYSLIP)
                                    }
                                )
                            }
                        }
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
                Crossfade(
                    targetState = uiState.currentTab,
                    animationSpec = tween(180),
                    label = "tab_crossfade"
                ) { tab ->
                    when (tab) {
                        AppTab.ATTENDANCE -> {
                            AttendanceScreen(
                                uiState = uiState,
                                onStartAttendanceFlow = viewModel::startAttendanceFlow,
                                onStepBack = viewModel::stepBack,
                                onShiftSelect = viewModel::onShiftSelect,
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
private fun FlatNavItem(
    modifier: Modifier = Modifier,
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    isCenterPrimary: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.90f
            selected -> 1.03f
            else -> 1.0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "flat_nav_scale_$label"
    )
    val pillWidth by animateDpAsState(
        targetValue = if (selected) 48.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "flat_nav_pill_$label"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) Color(0xFF015AAA) else Color(0xFF64748B),
        animationSpec = tween(180),
        label = "flat_nav_tint_$label"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) Color(0xFF015AAA) else Color(0xFF64748B),
        animationSpec = tween(180),
        label = "flat_nav_label_$label"
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color(0xFF015AAA).copy(alpha = 0.25f))
            ) { onClick() }
            .padding(vertical = 4.dp)
            .testTag("nav_item_${label.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.height(30.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(pillWidth)
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) Color(0xFFE6F2FC) else Color.Transparent
                    )
            )
            Icon(
                imageVector = if (selected) selectedIcon else unselectedIcon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(if (isCenterPrimary) 24.dp else 22.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = labelColor
        )
    }
}

