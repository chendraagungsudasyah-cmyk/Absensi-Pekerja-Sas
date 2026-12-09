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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                MainAppShell(viewModel = viewModel)
            }
        }
    }
}

data class BottomNavItem(
    val tab: AppTab,
    val icon: ImageVector,
    val label: String
)

val NAV_ITEMS = listOf(
    BottomNavItem(AppTab.ATTENDANCE, Icons.Default.CheckCircle, "Absensi"),
    BottomNavItem(AppTab.OVERTIME, Icons.Default.Timer, "Lembur"),
    BottomNavItem(AppTab.LEAVE, Icons.Default.EventBusy, "Cuti"),
    BottomNavItem(AppTab.PATROL, Icons.Default.DirectionsCar, "Patroli"),
    BottomNavItem(AppTab.PAYSLIP, Icons.Default.ReceiptLong, "Slip Gaji")
)

@Composable
fun MainAppShell(viewModel: AttendanceViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showSettingsDialog by remember { mutableStateOf(false) }

    // Request Camera and Location runtime permissions
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val hasLoc = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val hasCam = permissions[Manifest.permission.CAMERA] == true
        viewModel.updatePermissionState(hasLoc, hasCam)
        if (hasLoc) {
            viewModel.refreshLocation()
        }
    }

    LaunchedEffect(Unit) {
        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        viewModel.updatePermissionState(hasLoc, hasCam)
        if (!hasCam || !hasLoc) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // Hardware Back Button Navigation Handler
    BackHandler(enabled = uiState.isLoggedIn) {
        when {
            showSettingsDialog -> {
                showSettingsDialog = false
            }
            uiState.attendanceStep != AttendanceStep.HOME -> {
                viewModel.stepBack()
            }
            uiState.currentTab != AppTab.ATTENDANCE -> {
                viewModel.selectTab(AppTab.ATTENDANCE)
            }
        }
    }

    if (!uiState.isLoggedIn) {
        LoginScreen(
            employeeIdInput = uiState.loginInputId,
            passwordInput = uiState.loginInputPassword,
            employees = uiState.sheetEmployees,
            matchedEmployee = uiState.matchedEmployee,
            errorMessage = uiState.loginError,
            isLoading = uiState.isLoginLoading,
            isSyncing = uiState.isSyncing,
            syncMessage = uiState.syncMessage,
            onEmployeeIdChange = viewModel::onLoginIdChange,
            onPasswordChange = viewModel::onLoginPasswordChange,
            onLoginClick = viewModel::login,
            onSyncClick = viewModel::syncEmployeesOnline
        )
    } else {
        Scaffold(
            bottomBar = {
                // Only show bottom navigation when on the main screens (not inside camera/confirm steps)
                if (uiState.attendanceStep == AttendanceStep.HOME) {
                    NavigationBar(
                        containerColor = Color.White,
                        tonalElevation = 8.dp,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .testTag("bottom_nav_bar")
                    ) {
                        for (item in NAV_ITEMS) {
                            val selected = uiState.currentTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color(0xFF015AAA),
                                    selectedTextColor = Color(0xFF003B73),
                                    indicatorColor = Color(0xFFE6F2FC),
                                    unselectedIconColor = Color(0xFF64748B),
                                    unselectedTextColor = Color(0xFF64748B)
                                ),
                                modifier = Modifier.testTag("nav_item_${item.label.lowercase()}")
                            )
                        }
                    }
                }
            },
            contentWindowInsets = WindowInsets(0.dp)
        ) { paddingValues ->
            Box(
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

    // Settings Dialog
    if (showSettingsDialog) {
        SettingsDialog(
            currentConfig = uiState.runtimeConfig,
            employeeId = uiState.employeeId,
            employeeName = uiState.nama,
            employeeRole = uiState.role,
            isSyncing = uiState.isSyncing,
            syncMessage = uiState.syncMessage,
            onSyncGoogleSheet = viewModel::syncEmployeesOnline,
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
