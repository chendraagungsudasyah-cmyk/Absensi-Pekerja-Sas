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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp)
                                .shadow(elevation = 16.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                            color = Color.Transparent
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                Color(0xFF001529), // Deep Midnight Navy
                                                Color(0xFF00274D), // Dark Sapphire Blue
                                                Color(0xFF014F86), // Rich Royal Dark Blue
                                                Color(0xFF001B36)  // Midnight Blue
                                            ),
                                            start = Offset(0f, 0f),
                                            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                                        )
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.navigationBars)
                                        .height(68.dp)
                                        .padding(horizontal = 6.dp)
                                        .testTag("bottom_nav_bar"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StandardNavItem(
                                        modifier = Modifier.weight(1f),
                                        label = "Lembur",
                                        icon = Icons.Default.Timer,
                                        selected = uiState.currentTab == AppTab.OVERTIME,
                                        onClick = { viewModel.selectTab(AppTab.OVERTIME) }
                                    )
                                    StandardNavItem(
                                        modifier = Modifier.weight(1f),
                                        label = "Izin",
                                        icon = Icons.Default.EventNote,
                                        selected = uiState.currentTab == AppTab.LEAVE,
                                        onClick = { viewModel.selectTab(AppTab.LEAVE) }
                                    )

                                    // Reserved space for the prominent centered Absen button
                                    Spacer(modifier = Modifier.weight(1.3f))

                                    StandardNavItem(
                                        modifier = Modifier.weight(1f),
                                        label = "Patroli",
                                        icon = Icons.Default.Security,
                                        selected = uiState.currentTab == AppTab.PATROL,
                                        onClick = { viewModel.selectTab(AppTab.PATROL) }
                                    )
                                    StandardNavItem(
                                        modifier = Modifier.weight(1f),
                                        label = "Gaji",
                                        icon = Icons.Default.ReceiptLong,
                                        selected = uiState.currentTab == AppTab.PAYSLIP,
                                        onClick = { viewModel.selectTab(AppTab.PAYSLIP) }
                                    )
                                }
                            }
                        }

                        // Stand-out elevated circular Absen button in the center
                        CenterAbsenNavItem(
                            modifier = Modifier
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(bottom = 6.dp),
                            selected = uiState.currentTab == AppTab.ATTENDANCE,
                            onClick = { viewModel.selectTab(AppTab.ATTENDANCE) }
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
                when (uiState.currentTab) {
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
                            onLogout = viewModel::logout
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
private fun StandardNavItem(
    modifier: Modifier = Modifier,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp)
            .testTag("nav_item_${label.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .height(30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(if (selected) Color(0x330284C7) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) Color.White else Color(0xFF94A3B8),
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else Color(0xFF94A3B8)
        )
    }
}

@Composable
private fun CenterAbsenNavItem(
    modifier: Modifier = Modifier,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .testTag("nav_item_absen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .shadow(
                    elevation = if (selected) 14.dp else 8.dp,
                    shape = CircleShape,
                    spotColor = if (selected) Color(0xFF38BDF8) else Color(0xFF001B36)
                )
                .background(
                    brush = if (selected) {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF38BDF8), // Electric Sky Blue
                                Color(0xFF0284C7), // Vivid Deep Ocean
                                Color(0xFF015AAA)  // Corporate Primary Blue
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0284C7),
                                Color(0xFF015AAA),
                                Color(0xFF003B73)
                            )
                        )
                    },
                    shape = CircleShape
                )
                .border(
                    width = 3.5.dp,
                    color = if (selected) Color.White else Color(0xFFE0F2FE).copy(alpha = 0.9f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Fingerprint,
                contentDescription = "Absen",
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = "Absen",
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) Color.White else Color(0xFFBAE6FD)
        )
    }
}
