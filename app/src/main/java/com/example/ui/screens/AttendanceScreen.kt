package com.example.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.config.AttendanceConfig
import com.example.data.model.*
import com.example.data.util.AttendanceSessionResolver
import com.example.data.util.Haversine
import com.example.ui.components.CameraSelfieView
import com.example.ui.components.WorkerTopHeader
import com.example.ui.viewmodel.AttendanceScreenUiState
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun AttendanceScreen(
    modifier: Modifier = Modifier,
    uiState: AttendanceScreenUiState,
    onStartAttendanceFlow: (String) -> Unit,
    onStepBack: () -> Unit,
    onShiftSelect: (String) -> Unit = {},
    onConfirmShiftAndProceedToPhoto: () -> Unit = {},
    onRefreshShiftSchedules: () -> Unit = {},
    onGuardPostChange: (String) -> Unit = {},
    onProceedToTakePhoto: () -> Unit,
    onSelfieCaptured: (Bitmap, Boolean) -> Unit,
    onRetakeSelfie: () -> Unit,
    onSubmitAttendance: () -> Unit,
    onRefreshLocation: () -> Unit,
    onRefreshAttendance: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onDismissRadiusAlert: () -> Unit = {}
) {
    if (uiState.attendanceStep != AttendanceStep.HOME) {
        BackHandler(enabled = !uiState.isSubmitting && !uiState.isCheckingLocation) {
            onStepBack()
        }
    }

    AnimatedContent(
        targetState = uiState.attendanceStep,
        transitionSpec = {
            val forward = targetState.ordinal >= initialState.ordinal
            if (forward) {
                (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 6 } +
                    scaleIn(initialScale = 0.97f, animationSpec = tween(280, easing = FastOutSlowInEasing)) +
                    fadeIn(tween(240)))
                    .togetherWith(
                        slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 8 } +
                            fadeOut(tween(180))
                    )
            } else {
                (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 6 } +
                    fadeIn(tween(220)))
                    .togetherWith(
                        slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 6 } +
                            fadeOut(tween(180))
                    )
            }
        },
        label = "attendance_step_transition"
    ) { step ->
        when (step) {
            AttendanceStep.HOME -> {
                AttendanceHomeView(
                    modifier = modifier,
                    uiState = uiState,
                    onStartAttendanceFlow = onStartAttendanceFlow,
                    onRefreshLocation = onRefreshLocation,
                    onRefreshAttendance = onRefreshAttendance,
                    onOpenHistory = onOpenHistory,
                    onOpenSettings = onOpenSettings,
                    onLogout = onLogout,
                    onDismissRadiusAlert = onDismissRadiusAlert
                )
            }
            AttendanceStep.SELECT_SHIFT -> {
                AttendanceShiftSelectionView(
                    modifier = modifier,
                    uiState = uiState,
                    onStepBack = onStepBack,
                    onShiftSelect = onShiftSelect,
                    onConfirmShiftAndProceedToPhoto = onConfirmShiftAndProceedToPhoto,
                    onRefreshShiftSchedules = onRefreshShiftSchedules
                )
            }
            AttendanceStep.CHECK_LOCATION -> {
                AttendanceLocationCheckView(
                    modifier = modifier,
                    uiState = uiState,
                    onStepBack = onStepBack,
                    onProceedToTakePhoto = onProceedToTakePhoto,
                    onRefreshLocation = onRefreshLocation
                )
            }
            AttendanceStep.TAKE_PHOTO -> {
                val matchedSchedule = uiState.shiftSchedules.find {
                    it.idShift.equals(uiState.shift, ignoreCase = true)
                }
                val shiftLabel = if (matchedSchedule != null) {
                    if (matchedSchedule.jamMulai.isNotBlank() && matchedSchedule.jamSelesai.isNotBlank()) {
                        "${matchedSchedule.namaShift} (${matchedSchedule.jamMulai}-${matchedSchedule.jamSelesai})"
                    } else {
                        matchedSchedule.namaShift
                    }
                } else {
                    uiState.shift.ifBlank { "-" }
                }
                CameraSelfieView(
                    modifier = modifier,
                    contextLabel = "Absen ${uiState.jenisAbsen} • Shift: $shiftLabel",
                    onPhotoCaptured = onSelfieCaptured,
                    onCancel = onStepBack
                )
            }
            AttendanceStep.CONFIRM_SAVE -> {
                AttendanceConfirmSaveView(
                    modifier = modifier,
                    uiState = uiState,
                    onStepBack = onStepBack,
                    onRetakeSelfie = onRetakeSelfie,
                    onSubmitAttendance = onSubmitAttendance
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttendanceHomeView(
    modifier: Modifier = Modifier,
    uiState: AttendanceScreenUiState,
    onStartAttendanceFlow: (String) -> Unit,
    onRefreshLocation: () -> Unit,
    onRefreshAttendance: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onDismissRadiusAlert: () -> Unit
) {
    // Update date & minute bucket infrequently (every 30s) so H-2h cross-day cutoff updates cleanly
    val timeTickMs by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    val todayDateStr = remember(timeTickMs / 60_000L) {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(timeTickMs))
    }

    val userLogs = remember(uiState.attendanceHistory, uiState.employeeId) {
        uiState.attendanceHistory.filter { it.idPegawai.equals(uiState.employeeId, ignoreCase = true) }
    }
    val shiftStatus = remember(userLogs, timeTickMs) {
        AttendanceSessionResolver.resolveCurrentStatus(userLogs, timeTickMs)
    }
    val masukEntry = shiftStatus.displayMasuk
    val pulangEntry = shiftStatus.displayPulang
    val isMasukDone = !shiftStatus.canClockIn
    val isPulangDone = !shiftStatus.canClockOut
    val isWorkingActive = shiftStatus.activeMasuk != null
    val isShiftCompletedBanner = pulangEntry != null
    val isCrossDayShift = shiftStatus.isCrossDay
    val masukDateLabel = remember(masukEntry, todayDateStr) {
        if (masukEntry != null && masukEntry.dateKey != todayDateStr) {
            AttendanceSessionResolver.formatShortDate(masukEntry.dateKey)
        } else ""
    }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val firstName = remember(uiState.nama) {
        uiState.nama.trim()
            .split(Regex("\\s+"))
            .firstOrNull()
            ?.lowercase()
            ?.replaceFirstChar { it.uppercase() }
            .orEmpty()
    }

    val namaLokasiDisplay = remember(uiState.lokasiKeterangan, uiState.matchedEmployee) {
        uiState.lokasiKeterangan.ifBlank {
            uiState.matchedEmployee?.siteName?.ifBlank { null }
                ?: uiState.matchedEmployee?.defaultLocation?.ifBlank { null }
                ?: "-"
        }
    }
    val activeShiftId = remember(shiftStatus, uiState.shift) {
        shiftStatus.activeMasuk?.shift?.ifBlank { null }
            ?: shiftStatus.displayPulang?.shift?.ifBlank { null }
            ?: shiftStatus.displayMasuk?.shift?.ifBlank { null }
            ?: uiState.shift
    }
    val activeShiftDisplay = remember(activeShiftId, uiState.shiftSchedules) {
        val matched = uiState.shiftSchedules.find { it.idShift.equals(activeShiftId, ignoreCase = true) }
        matched?.namaShift?.ifBlank { activeShiftId } ?: activeShiftId
    }

    val sevenDaysData = remember(userLogs, todayDateStr) {
        val daysOfWeek = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
        val monthsShort = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val pairedSessions = AttendanceSessionResolver.pairSessions(userLogs)

        val calendarKeys = (0..6).map { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
            dateFormat.format(cal.time)
        }

        val dbDatesWithLogs = pairedSessions.map { it.sessionDateKey }.distinct().sortedDescending()
        val activeDaysFromDb = dbDatesWithLogs.take(7)

        val targetDateKeys = if (activeDaysFromDb.isNotEmpty() && !calendarKeys.any { it in dbDatesWithLogs }) {
            (listOf(todayDateStr) + activeDaysFromDb).distinct().take(7)
        } else {
            calendarKeys
        }

        targetDateKeys.map { dateKey ->
            val daySession = pairedSessions.lastOrNull { it.sessionDateKey == dateKey }
            val masuk = daySession?.masuk
            val pulang = daySession?.pulang

            val parsedCal = Calendar.getInstance().apply {
                try {
                    val parsed = dateFormat.parse(dateKey)
                    if (parsed != null) time = parsed
                } catch (_: Exception) {}
            }
            val dayName = daysOfWeek[parsedCal.get(Calendar.DAY_OF_WEEK) - 1]
            val dayNum = parsedCal.get(Calendar.DAY_OF_MONTH)
            val monthStr = monthsShort.getOrElse(parsedCal.get(Calendar.MONTH)) { "" }
            val yearNum = parsedCal.get(Calendar.YEAR)

            val dateTitle = if (dateKey == todayDateStr) {
                "Hari Ini • $dayName, %02d %s %d".format(dayNum, monthStr, yearNum)
            } else {
                "$dayName, %02d %s %d".format(dayNum, monthStr, yearNum)
            }

            DayAttendanceSummary(
                dateKey = dateKey,
                dateTitle = dateTitle,
                isToday = (dateKey == todayDateStr),
                masuk = masuk,
                pulang = pulang,
                isCrossDay = daySession?.isCrossDay == true
            )
        }
    }

    val pullRefreshState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = uiState.isSyncing,
        onRefresh = onRefreshAttendance,
        state = pullRefreshState,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
        ) {
            WorkerTopHeader(
                workerName = uiState.nama,
                workerRole = uiState.role,
                employeeId = uiState.employeeId,
                pageTitle = "Absensi",
                profilePhotoBase64 = uiState.profilePhotoBase64,
                onOpenHistory = onOpenHistory,
                onOpenSettings = onOpenSettings,
                onLogout = onLogout
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Live Clock & Detected Location Hero Card (Isolated recomposition every 1s)
                item(key = "live_clock_card") {
                    LiveClockLocationCard(
                        namaLokasiDisplay = namaLokasiDisplay,
                        maxRadiusMeter = uiState.maxRadiusMeter,
                        gpsState = uiState.gpsState,
                        isRadiusExempt = uiState.isRadiusExempt,
                        onRefreshLocation = onRefreshLocation,
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                    )
                }

                // 1b. Out-of-radius notification alert banner
                val radiusAlert = uiState.radiusAlertMessage
                if (!radiusAlert.isNullOrBlank()) {
                    item(key = "radius_alert_banner") {
                        Surface(
                            modifier = Modifier
                                .widthIn(max = 640.dp)
                                .fillMaxWidth()
                                .testTag("radius_alert_banner"),
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFEF2F2),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            shadowElevation = 1.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(Color(0xFFDC2626), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOff,
                                        contentDescription = "Jarak Tidak Sesuai",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Jarak Tidak Sesuai",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF991B1B)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = radiusAlert,
                                        fontSize = 11.sp,
                                        color = Color(0xFF7F1D1D),
                                        lineHeight = 16.sp
                                    )
                                }
                                IconButton(
                                    onClick = onDismissRadiusAlert,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Tutup Peringatan",
                                        tint = Color(0xFF991B1B),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Notification / Horizontal Progress Bar / Kerja Bagus Banner (supports cross-day shifts)
                if (isShiftCompletedBanner || isWorkingActive) {
                    item(key = "attendance_status_banner") {
                        AnimatedVisibility(
                            visible = isShiftCompletedBanner || isWorkingActive,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            if (isShiftCompletedBanner && pulangEntry != null) {
                                KerjaBagusCard(
                                    firstName = firstName,
                                    masukEntry = masukEntry,
                                    pulangEntry = pulangEntry,
                                    masukDateLabel = masukDateLabel,
                                    isCrossDay = isCrossDayShift,
                                    kerjaBagusUntilLabel = shiftStatus.kerjaBagusUntilLabel,
                                    modifier = Modifier
                                        .widthIn(max = 640.dp)
                                        .fillMaxWidth()
                                )
                            } else if (isWorkingActive && shiftStatus.activeMasuk != null) {
                                val activeMasuk = shiftStatus.activeMasuk
                                AttendanceProgressStepperCard(
                                    masukTime = activeMasuk.timeLabel,
                                    masukDateLabel = if (isCrossDayShift) AttendanceSessionResolver.formatShortDate(activeMasuk.dateKey) else "",
                                    isCrossDay = isCrossDayShift,
                                    lokasi = activeMasuk.lokasiKeterangan.ifBlank { namaLokasiDisplay },
                                    shiftLabel = activeShiftDisplay,
                                    modifier = Modifier
                                        .widthIn(max = 640.dp)
                                        .fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // 3. Action Buttons: Masuk & Pulang (Klik Ambil Foto -> Cek Radius Sekarang -> Kamera -> Kirim Otomatis)
                item(key = "action_buttons") {
                    val isCheckingMasuk = uiState.isCheckingLocation && uiState.checkingJenisAbsen.equals("Masuk", ignoreCase = true)
                    val isCheckingPulang = uiState.isCheckingLocation && uiState.checkingJenisAbsen.equals("Pulang", ignoreCase = true)

                    val masukInteraction = remember { MutableInteractionSource() }
                    val masukPressed by masukInteraction.collectIsPressedAsState()
                    val masukScale by animateFloatAsState(
                        targetValue = if (masukPressed && !isMasukDone && !uiState.isCheckingLocation) 0.96f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "masuk_btn_scale"
                    )

                    val pulangInteraction = remember { MutableInteractionSource() }
                    val pulangPressed by pulangInteraction.collectIsPressedAsState()
                    val pulangScale by animateFloatAsState(
                        targetValue = if (pulangPressed && !isPulangDone && !uiState.isCheckingLocation) 0.96f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "pulang_btn_scale"
                    )

                    Row(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Tombol Absen Masuk (Ambil Foto + Cek Radius)
                        Card(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isMasukDone && masukEntry != null) {
                                    Toast.makeText(
                                        context,
                                        "Anda sudah melakukan Absen Masuk hari ini pada pukul ${masukEntry.timeLabel} WIB",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else if (!uiState.isCheckingLocation && !uiState.isSubmitting) {
                                    onStartAttendanceFlow("Masuk")
                                }
                            },
                            interactionSource = masukInteraction,
                            modifier = Modifier
                                .weight(1f)
                                .height(80.dp)
                                .graphicsLayer {
                                    scaleX = masukScale
                                    scaleY = masukScale
                                }
                                .testTag("absen_masuk_button"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isMasukDone) Color(0xFFF1F5F9) else Color(0xFF059669)
                            ),
                            elevation = CardDefaults.cardElevation(
                                defaultElevation = if (isMasukDone) 0.dp else 3.dp,
                                pressedElevation = if (isMasukDone) 0.dp else 1.dp
                            ),
                            border = if (isMasukDone) BorderStroke(1.2.dp, Color(0xFFCBD5E1)) else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            color = if (isMasukDone) Color(0xFFE2E8F0) else Color.White.copy(alpha = 0.22f),
                                            shape = RoundedCornerShape(12.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isCheckingMasuk) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isMasukDone) Icons.Default.CheckCircle else Icons.Default.PhotoCamera,
                                            contentDescription = "Ambil Foto Masuk",
                                            tint = if (isMasukDone) Color(0xFF16A34A) else Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Masuk",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isMasukDone) Color(0xFF64748B) else Color.White
                                        )
                                        if (isMasukDone) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFFE2E8F0)
                                            ) {
                                                Text(
                                                    text = "TERKUNCI",
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF64748B),
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = when {
                                            isCheckingMasuk -> "Cek radius..."
                                            isMasukDone && masukEntry != null && isCrossDayShift -> "Masuk $masukDateLabel (${masukEntry.timeLabel})"
                                            isMasukDone && masukEntry != null -> "Sudah Absen (${masukEntry.timeLabel})"
                                            else -> "Pilih Shift & Foto"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isMasukDone) Color(0xFF94A3B8) else Color.White.copy(alpha = 0.92f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Tombol Absen Pulang (Ambil Foto + Cek Radius)
                        Card(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isPulangDone && pulangEntry != null) {
                                    val greeting = if (firstName.isNotEmpty()) "Kerja bagus, $firstName!" else "Kerja bagus!"
                                    Toast.makeText(
                                        context,
                                        "$greeting Anda sudah melakukan Absen Pulang pada pukul ${pulangEntry.timeLabel} WIB. Selamat beristirahat!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else if (!uiState.isCheckingLocation && !uiState.isSubmitting) {
                                    onStartAttendanceFlow("Pulang")
                                }
                            },
                            interactionSource = pulangInteraction,
                            modifier = Modifier
                                .weight(1f)
                                .height(80.dp)
                                .graphicsLayer {
                                    scaleX = pulangScale
                                    scaleY = pulangScale
                                }
                                .testTag("absen_pulang_button"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = when {
                                    isPulangDone -> Color(0xFFF1F5F9)
                                    isWorkingActive -> Color(0xFF015AAA)
                                    else -> Color(0xFF003D73)
                                }
                            ),
                            elevation = CardDefaults.cardElevation(
                                defaultElevation = when {
                                    isPulangDone -> 0.dp
                                    isWorkingActive -> 4.dp
                                    else -> 2.dp
                                },
                                pressedElevation = if (isPulangDone) 0.dp else 1.dp
                            ),
                            border = when {
                                isPulangDone -> BorderStroke(1.2.dp, Color(0xFFCBD5E1))
                                isWorkingActive -> BorderStroke(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.6f))
                                else -> null
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            color = if (isPulangDone) Color(0xFFE2E8F0) else Color.White.copy(alpha = 0.22f),
                                            shape = RoundedCornerShape(12.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isCheckingPulang) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isPulangDone) Icons.Default.CheckCircle else Icons.Default.PhotoCamera,
                                            contentDescription = "Ambil Foto Pulang",
                                            tint = if (isPulangDone) Color(0xFF16A34A) else Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Pulang",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isPulangDone) Color(0xFF64748B) else Color.White
                                        )
                                        if (isPulangDone) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFFE2E8F0)
                                            ) {
                                                Text(
                                                    text = "TERKUNCI",
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF64748B),
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        } else if (isWorkingActive) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFF38BDF8)
                                            ) {
                                                Text(
                                                    text = if (isCrossDayShift) "LINTAS HARI" else "SIAP",
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF003D73),
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = when {
                                            isCheckingPulang -> "Cek radius..."
                                            isPulangDone && pulangEntry != null -> "Sudah Pulang (${pulangEntry.timeLabel})"
                                            isWorkingActive && activeShiftDisplay.isNotBlank() -> "Shift $activeShiftDisplay • Foto"
                                            else -> "Cek Lokasi & Foto"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isPulangDone) Color(0xFF94A3B8) else Color.White.copy(alpha = 0.92f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Today's / Active Shift Attendance Summary Card
                item(key = "today_summary_card") {
                    val todayStatusLabel = when {
                        isShiftCompletedBanner && isCrossDayShift -> "Lintas Hari"
                        isShiftCompletedBanner -> "Lengkap"
                        isWorkingActive && isCrossDayShift -> "Lintas Hari"
                        isWorkingActive -> "Bertugas"
                        else -> "Belum Absen"
                    }
                    val todayStatusBg = when {
                        isShiftCompletedBanner -> Color(0xFFDCFCE7)
                        isWorkingActive -> Color(0xFFE0F2FE)
                        else -> Color(0xFFF1F5F9)
                    }
                    val todayStatusFg = when {
                        isShiftCompletedBanner -> Color(0xFF166534)
                        isWorkingActive -> Color(0xFF015AAA)
                        else -> Color(0xFF64748B)
                    }

                    Card(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isCrossDayShift) "Ringkasan Shift Lintas Hari" else "Ringkasan Hari Ini",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                    if ((masukEntry != null || isWorkingActive) && activeShiftDisplay.isNotBlank()) {
                                        Text(
                                            text = "Jadwal Shift: $activeShiftDisplay",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF015AAA)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = todayStatusBg
                                ) {
                                    Text(
                                        text = todayStatusLabel,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = todayStatusFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Masuk Info
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFFF8FAFC), RoundedCornerShape(12.dp))
                                        .border(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                        .padding(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(if (masukEntry != null) Color(0xFF16A34A) else Color(0xFF94A3B8), CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Masuk", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = masukEntry?.timeLabel ?: "--:--",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (masukEntry != null) Color(0xFF16A34A) else Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = when {
                                            masukEntry != null && masukDateLabel.isNotEmpty() ->
                                                "$masukDateLabel • ${masukEntry.lokasiKeterangan.ifEmpty { "Masuk" }}"
                                            masukEntry != null ->
                                                masukEntry.lokasiKeterangan.ifEmpty { "Masuk" }
                                            else -> "Belum absen"
                                        },
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Pulang Info
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFFF8FAFC), RoundedCornerShape(12.dp))
                                        .border(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                        .padding(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(if (pulangEntry != null) Color(0xFF015AAA) else Color(0xFF94A3B8), CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Pulang", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = pulangEntry?.timeLabel ?: "--:--",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (pulangEntry != null) Color(0xFF015AAA) else Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = pulangEntry?.lokasiKeterangan?.ifEmpty { "Pulang" } ?: "Belum absen",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Riwayat 7 Hari Terakhir Header
                item(key = "seven_days_header") {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Riwayat 7 Hari Terakhir",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = "Catatan absensi per hari otomatis dari database",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }

                        Surface(
                            color = Color(0xFFE6F2FC),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${sevenDaysData.size} Hari",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF015AAA),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // 6. Lazy items for 7-day history
                items(
                    items = sevenDaysData,
                    key = { it.dateKey }
                ) { day ->
                    DayAttendanceCard(
                        day = day,
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                    )
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun LiveClockLocationCard(
    namaLokasiDisplay: String,
    maxRadiusMeter: Double,
    gpsState: GpsUiState,
    isRadiusExempt: Boolean,
    onRefreshLocation: () -> Unit,
    modifier: Modifier = Modifier
) {
    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val daysMap = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
        val monthsMap = listOf(
            "Januari", "Februari", "Maret", "April", "Mei", "Juni",
            "Juli", "Agustus", "September", "Oktober", "November", "Desember"
        )
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        while (true) {
            val now = Calendar.getInstance()
            val dayOfWeek = daysMap[now.get(Calendar.DAY_OF_WEEK) - 1]
            val dayOfMonth = now.get(Calendar.DAY_OF_MONTH)
            val month = monthsMap[now.get(Calendar.MONTH)]
            val year = now.get(Calendar.YEAR)

            currentTime = timeFormat.format(now.time)
            currentDate = "$dayOfWeek, %02d %s %d".format(dayOfMonth, month, year)
            kotlinx.coroutines.delay(1000)
        }
    }

    val (gpsBadgeBg, gpsBadgeFg, gpsBadgeText) = when (gpsState) {
        is GpsUiState.Available -> {
            val dist = Haversine.formatDistance(gpsState.distanceMeters)
            val limit = "${gpsState.maxRadiusMeter.toInt()} m"
            if (gpsState.isWithinRadius || isRadiusExempt) {
                Triple(Color(0xFFDCFCE7), Color(0xFF15803D), "Dalam Radius • $dist")
            } else {
                Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), "Luar Radius • $dist / $limit")
            }
        }
        is GpsUiState.Loading -> Triple(Color(0xFFE0F2FE), Color(0xFF0369A1), "Mencari GPS...")
        is GpsUiState.PermissionRequired -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), "Izin GPS")
        is GpsUiState.Error -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), "Perbarui GPS")
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Date & Interactive GPS status chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = currentDate.ifEmpty { "-" },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    onClick = onRefreshLocation,
                    shape = RoundedCornerShape(20.dp),
                    color = gpsBadgeBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "Perbarui GPS",
                            tint = gpsBadgeFg,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = gpsBadgeText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = gpsBadgeFg
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Clock Display
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = currentTime.ifEmpty { "00:00:00" },
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF0F172A),
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "WIB",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF015AAA),
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Detected Location Strip with assigned radius info
            Surface(
                color = Color(0xFFF0F7FF),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFFBAE6FD).copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Place,
                        contentDescription = null,
                        tint = Color(0xFF015AAA),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isRadiusExempt) {
                            "$namaLokasiDisplay • Bebas Radius (SPV)"
                        } else {
                            "$namaLokasiDisplay • Radius Maks ${maxRadiusMeter.toInt()} m"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF003B73),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun KerjaBagusCard(
    firstName: String,
    masukEntry: AttendanceLogEntry?,
    pulangEntry: AttendanceLogEntry,
    masukDateLabel: String,
    isCrossDay: Boolean,
    kerjaBagusUntilLabel: String?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.testTag("kerja_bagus_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, Color(0xFF86EFAC)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFECFDF5),
                            Color(0xFFF7FEE7).copy(alpha = 0.45f),
                            Color.White
                        )
                    )
                )
        ) {
            // Subtle crisp emerald-to-teal top accent strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF16A34A),
                                Color(0xFF10B981),
                                Color(0xFF34D399)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Layered circular check badge
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(Color(0xFFDCFCE7), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color(0xFF16A34A), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Kerja Bagus",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFDCFCE7)
                ) {
                    Text(
                        text = if (isCrossDay) "SHIFT LINTAS HARI SELESAI" else "SHIFT HARI INI SELESAI",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF15803D),
                        letterSpacing = 0.5.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (firstName.isNotEmpty()) "Kerja Bagus, $firstName!" else "Kerja Bagus!",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF064E3B),
                    letterSpacing = 0.2.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = if (isCrossDay) {
                        "Shift lintas hari telah selesai. Selamat beristirahat!"
                    } else {
                        "Tugas hari ini telah selesai. Selamat beristirahat!"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF475569),
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Clean two-column time comparison panel
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFD1FAE5))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 10.dp, horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(Color(0xFF16A34A), CircleShape)
                                )
                                Text(
                                    text = if (isCrossDay && masukDateLabel.isNotEmpty()) {
                                        "Masuk • $masukDateLabel"
                                    } else {
                                        "Masuk"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF64748B)
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = masukEntry?.timeLabel ?: "--:--",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFF15803D)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .padding(vertical = 2.dp)
                                .background(Color(0xFFD1FAE5))
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(Color(0xFF015AAA), CircleShape)
                                )
                                Text(
                                    text = if (isCrossDay) "Pulang (+1H)" else "Pulang",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF64748B)
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = pulangEntry.timeLabel,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFF015AAA)
                            )
                        }
                    }
                }

                if (isCrossDay && kerjaBagusUntilLabel != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFECFDF5),
                        border = BorderStroke(1.dp, Color(0xFFA7F3D0))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = Color(0xFF15803D),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Tampil hingga $kerjaBagusUntilLabel WIB (H-2 jam shift malam)",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF166534)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceProgressStepperCard(
    masukTime: String,
    masukDateLabel: String = "",
    isCrossDay: Boolean = false,
    lokasi: String,
    shiftLabel: String = "",
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "working_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Card(
        modifier = modifier.testTag("attendance_progress_stepper"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isCrossDay) "Progres Shift Lintas Hari" else "Progres Tugas Hari Ini",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isCrossDay) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = "Lintas Hari",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFE0F2FE)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(Color(0xFF015AAA), CircleShape)
                            )
                            Text(
                                text = "Sedang Bekerja",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF015AAA)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3-Node Horizontal Progress Track + Nodes
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
                contentAlignment = Alignment.Center
            ) {
                // Connector Lines aligned strictly to the 3 equal-column centers (1/6, 1/2, 5/6)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    val centerY = size.height / 2f
                    val x1 = size.width / 6f
                    val x2 = size.width / 2f
                    val x3 = size.width * 5f / 6f
                    val strokePx = 4.dp.toPx()

                    // Segment 2 -> 3 background track
                    drawLine(
                        color = Color(0xFFE2E8F0),
                        start = Offset(x2, centerY),
                        end = Offset(x3, centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )

                    // Segment 2 -> 3 partial in-progress indicator
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color(0xFF015AAA), Color(0xFF38BDF8))
                        ),
                        start = Offset(x2, centerY),
                        end = Offset(x2 + (x3 - x2) * 0.30f, centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )

                    // Segment 1 -> 2 completed gradient bar
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color(0xFF16A34A), Color(0xFF015AAA))
                        ),
                        start = Offset(x1, centerY),
                        end = Offset(x2, centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                }

                // 3 Node Dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Titik 1: Absen Masuk (Completed)
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .background(Color(0xFFDCFCE7), CircleShape)
                                .padding(2.dp)
                                .background(Color(0xFF16A34A), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Absen Masuk Selesai",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Titik 2: Bekerja (Active)
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .graphicsLayer {
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                }
                                .background(Color(0xFF015AAA).copy(alpha = pulseAlpha), CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .background(Color.White, CircleShape)
                                .padding(2.dp)
                                .background(Color(0xFF015AAA), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Work,
                                contentDescription = "Sedang Bekerja",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    // Titik 3: Pulang (Pending)
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .background(Color(0xFFF8FAFC), CircleShape)
                                .border(1.5.dp, Color(0xFFCBD5E1), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = "Menunggu Pulang",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3 Labels Row
            Row(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Absen Masuk",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF15803D),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Text(
                        text = if (isCrossDay && masukDateLabel.isNotEmpty()) "$masukDateLabel • $masukTime" else "$masukTime WIB",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Bekerja",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF015AAA),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Text(
                        text = "Sedang Bertugas",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0284C7),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Pulang",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Text(
                        text = "Menunggu",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF94A3B8),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Subtle location footer
            Surface(
                color = Color(0xFFF8FAFC),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Place,
                        contentDescription = null,
                        tint = Color(0xFF16A34A),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (shiftLabel.isNotBlank()) {
                            "Shift $shiftLabel • ${lokasi.ifBlank { "Lokasi Tugas" }}"
                        } else {
                            "Masuk tercatat di ${lokasi.ifBlank { "Lokasi Tugas" }}"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF475569),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}


@Composable
private fun AttendanceShiftSelectionView(
    modifier: Modifier = Modifier,
    uiState: AttendanceScreenUiState,
    onStepBack: () -> Unit,
    onShiftSelect: (String) -> Unit,
    onConfirmShiftAndProceedToPhoto: () -> Unit,
    onRefreshShiftSchedules: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val allSchedules = remember(uiState.shiftSchedules) {
        uiState.shiftSchedules.filter { it.isActive }
    }
    val locationSchedules = remember(allSchedules, uiState.idLokasi) {
        if (uiState.idLokasi.isBlank()) {
            allSchedules
        } else {
            allSchedules.filter { it.matchesLocation(uiState.idLokasi) }.ifEmpty { allSchedules }
        }
    }
    val hasOtherLocationSchedules = locationSchedules.size < allSchedules.size
    var showAllLocations by remember { mutableStateOf(false) }

    val displayedSchedules = remember(showAllLocations, allSchedules, locationSchedules) {
        if (showAllLocations) allSchedules else locationSchedules
    }

    val selectedSchedule = remember(allSchedules, uiState.shift) {
        allSchedules.find { it.idShift.equals(uiState.shift, ignoreCase = true) }
    }

    val namaLokasiDisplay = remember(uiState.lokasiKeterangan, uiState.matchedEmployee) {
        uiState.lokasiKeterangan.ifBlank {
            uiState.matchedEmployee?.siteName?.ifBlank { null }
                ?: uiState.matchedEmployee?.defaultLocation?.ifBlank { null }
                ?: "Lokasi Tugas"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header Bar
        Surface(
            color = Color.White,
            tonalElevation = 2.dp,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onStepBack,
                    enabled = !uiState.isCheckingLocation,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("back_from_shift_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali",
                        tint = Color(0xFF0F172A)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Langkah 1 dari 2 • Absen Masuk",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF015AAA)
                    )
                    Text(
                        text = "Pilih Jadwal Shift",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRefreshShiftSchedules()
                    },
                    enabled = !uiState.isCheckingLocation,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("refresh_shift_schedules_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = "Segarkan Jadwal Shift",
                        tint = Color(0xFF015AAA)
                    )
                }
            }
        }

        // Scrollable Shift List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Context Info Card
            item(key = "shift_context_card") {
                Card(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(Color(0xFFE6F2FC), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = Color(0xFF015AAA),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pilih jadwal shift dari database sebelum foto",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${uiState.nama} • $namaLokasiDisplay",
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Radius Alert if GPS failed
            val radiusAlert = uiState.radiusAlertMessage
            if (!radiusAlert.isNullOrBlank()) {
                item(key = "shift_radius_alert") {
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .testTag("shift_radius_alert_banner"),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOff,
                                contentDescription = null,
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = radiusAlert,
                                fontSize = 11.5.sp,
                                color = Color(0xFF7F1D1D),
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            // Filter Chips (Lokasi Anda vs Semua Lokasi)
            if (hasOtherLocationSchedules) {
                item(key = "shift_location_filter") {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !showAllLocations,
                            onClick = { showAllLocations = false },
                            label = {
                                Text(
                                    text = "Lokasi Anda (${locationSchedules.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            modifier = Modifier.testTag("shift_filter_location"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFE6F2FC),
                                selectedLabelColor = Color(0xFF015AAA)
                            )
                        )
                        FilterChip(
                            selected = showAllLocations,
                            onClick = { showAllLocations = true },
                            label = {
                                Text(
                                    text = "Semua Lokasi (${allSchedules.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            modifier = Modifier.testTag("shift_filter_all"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFE6F2FC),
                                selectedLabelColor = Color(0xFF015AAA)
                            )
                        )
                    }
                }
            }

            if (displayedSchedules.isEmpty()) {
                item(key = "shift_empty_state") {
                    Card(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.EventBusy,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Belum ada data jadwal shift",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF334155)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Ketuk ikon segarkan di kanan atas untuk memuat dari Google Sheet.",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(
                    items = displayedSchedules,
                    key = { it.idShift }
                ) { schedule ->
                    val isSelected = uiState.shift.equals(schedule.idShift, ignoreCase = true)
                    val isDefaultForUser = uiState.matchedEmployee?.defaultShift
                        ?.equals(schedule.idShift, ignoreCase = true) == true
                    val locationSummary = remember(schedule.locationIds, uiState.siteLocations) {
                        if (schedule.locationIds.isEmpty()) {
                            "Semua Lokasi"
                        } else {
                            schedule.locationIds.joinToString(", ") { locId ->
                                uiState.siteLocations.find { it.idLokasi.equals(locId, ignoreCase = true) }
                                    ?.namaLokasi ?: locId
                            }
                        }
                    }

                    Card(
                        onClick = {
                            if (!uiState.isCheckingLocation) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onShiftSelect(schedule.idShift)
                            }
                        },
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                            .testTag("shift_option_${schedule.idShift.lowercase()}"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) Color(0xFFF0F7FF) else Color.White
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) Color(0xFF015AAA) else Color(0xFFE2E8F0)
                        ),
                        elevation = CardDefaults.cardElevation(
                            defaultElevation = if (isSelected) 3.dp else 0.5.dp
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(
                                        color = if (isSelected) Color(0xFF015AAA) else Color(0xFFF8FAFC),
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = if (isSelected) Color(0xFF015AAA) else Color(0xFFCBD5E1),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Terpilih",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = schedule.namaShift,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color(0xFF003B73) else Color(0xFF0F172A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isDefaultForUser) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFFDCFCE7)
                                        ) {
                                            Text(
                                                text = "Default",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF15803D),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (schedule.isFleksibel) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFFFEF3C7)
                                        ) {
                                            Text(
                                                text = "Fleksibel",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFB45309),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = schedule.timeRangeLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF015AAA)
                                    )
                                    Text(
                                        text = "•",
                                        fontSize = 12.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                    Text(
                                        text = locationSummary,
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "shift_list_bottom_spacer") {
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        // Bottom Sticky Action Bar
        Surface(
            color = Color.White,
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (selectedSchedule != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Shift dipilih: ${selectedSchedule.namaShift}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = selectedSchedule.timeRangeLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF015AAA)
                        )
                    }
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onConfirmShiftAndProceedToPhoto()
                    },
                    enabled = !uiState.isCheckingLocation && (selectedSchedule != null || uiState.shift.isNotBlank()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_shift_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                ) {
                    if (uiState.isCheckingLocation) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Memeriksa Radius Lokasi...",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PhotoCamera,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Lanjut Ambil Foto Masuk",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceLocationCheckView(
    modifier: Modifier = Modifier,
    uiState: AttendanceScreenUiState,
    onStepBack: () -> Unit,
    onProceedToTakePhoto: () -> Unit,
    onRefreshLocation: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Step Flow Top Bar
        Surface(
            color = Color.White,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onStepBack, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Color(0xFF0F172A))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Langkah 1 dari 3: Verifikasi Lokasi",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF015AAA)
                    )
                    Text(
                        text = "Absen ${uiState.jenisAbsen}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            val namaLokasiOtomatis = uiState.lokasiKeterangan.ifBlank {
                uiState.matchedEmployee?.siteName?.ifBlank { null }
                    ?: uiState.matchedEmployee?.defaultLocation?.ifBlank { null }
                    ?: "Management Office"
            }

            // Card Lokasi Terdeteksi Otomatis
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(Color(0xFFE6F2FC), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Place,
                                    contentDescription = null,
                                    tint = Color(0xFF015AAA),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Lokasi Kerja Terdeteksi",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF64748B)
                            )
                        }

                        IconButton(
                            onClick = onRefreshLocation,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Perbarui Lokasi",
                                tint = Color(0xFF015AAA)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = namaLokasiOtomatis,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // GPS Status details
                    when (val gps = uiState.gpsState) {
                        is GpsUiState.Available -> {
                            Surface(
                                color = if (gps.isWithinRadius || uiState.isRadiusExempt) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (gps.isWithinRadius || uiState.isRadiusExempt) Icons.Default.CheckCircle else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (gps.isWithinRadius || uiState.isRadiusExempt) Color(0xFF16A34A) else Color(0xFFD97706),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = if (uiState.isRadiusExempt) {
                                                "Mode Bebas Radius (SPV)"
                                            } else if (gps.isWithinRadius) {
                                                "Dalam Radius Absensi (${com.example.data.util.Haversine.formatDistance(gps.distanceMeters)})"
                                            } else {
                                                "Di Luar Radius (${com.example.data.util.Haversine.formatDistance(gps.distanceMeters)})"
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (gps.isWithinRadius || uiState.isRadiusExempt) Color(0xFF166534) else Color(0xFF92400E)
                                        )
                                        Text(
                                            text = "Akurasi GPS: ±${gps.accuracyMeters.toInt()}m • Diperbarui: ${gps.updatedAtLabel}",
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }
                            }
                        }
                        is GpsUiState.Loading -> {
                            Row(
                                modifier = Modifier.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF015AAA))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Mendeteksi posisi GPS petugas...",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                        is GpsUiState.PermissionRequired -> {
                            Text(
                                text = "Izin lokasi diperlukan untuk verifikasi lokasi otomatis.",
                                fontSize = 12.sp,
                                color = Color(0xFFDC2626)
                            )
                        }
                        is GpsUiState.Error -> {
                            Text(
                                text = "GPS Error: ${gps.message}",
                                fontSize = 12.sp,
                                color = Color(0xFFDC2626)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            val canProceedPhoto = when (val gps = uiState.gpsState) {
                is GpsUiState.Available -> gps.isWithinRadius || uiState.isRadiusExempt
                else -> false
            }

            // Proceed Button
            Button(
                onClick = onProceedToTakePhoto,
                enabled = canProceedPhoto,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("proceed_to_photo_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF015AAA))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (canProceedPhoto) "Ambil Foto Selfie" else "Jarak Tidak Sesuai",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun AttendanceConfirmSaveView(
    modifier: Modifier = Modifier,
    uiState: AttendanceScreenUiState,
    onStepBack: () -> Unit,
    onRetakeSelfie: () -> Unit,
    onSubmitAttendance: () -> Unit
) {
    val selfie = uiState.capturedSelfie

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Step Flow Top Bar
        Surface(
            color = Color.White,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!uiState.isSubmitting) {
                    IconButton(onClick = onStepBack, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Color(0xFF0F172A))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column {
                    Text(
                        text = if (uiState.isSubmitting) "Pengiriman Otomatis ke Database" else "Konfirmasi Absen",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF015AAA)
                    )
                    Text(
                        text = "Absen ${uiState.jenisAbsen}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Watermarked Image Card
            if (selfie?.bitmap != null) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                ) {
                    Image(
                        bitmap = selfie.bitmap.asImageBitmap(),
                        contentDescription = "Foto Selfie Ter-watermark",
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color(0xFF015AAA))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Memproses foto absensi...",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Details Summary Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Ringkasan Data Absensi",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    val confirmLokasiDisplay = uiState.lokasiKeterangan.ifBlank {
                        uiState.matchedEmployee?.siteName?.ifBlank { null }
                            ?: uiState.matchedEmployee?.defaultLocation?.ifBlank { null }
                            ?: "-"
                    }
                    val confirmShiftSchedule = uiState.shiftSchedules.find {
                        it.idShift.equals(uiState.shift, ignoreCase = true)
                    }
                    val confirmShiftDisplay = if (confirmShiftSchedule != null) {
                        if (confirmShiftSchedule.jamMulai.isNotBlank() && confirmShiftSchedule.jamSelesai.isNotBlank()) {
                            "${confirmShiftSchedule.namaShift} (${confirmShiftSchedule.jamMulai}-${confirmShiftSchedule.jamSelesai})"
                        } else {
                            confirmShiftSchedule.namaShift
                        }
                    } else {
                        uiState.shift.ifBlank { "-" }
                    }
                    SummaryRow("Petugas", "${uiState.nama} (${uiState.employeeId})")
                    SummaryRow("Jenis Absen", uiState.jenisAbsen)
                    SummaryRow("Jadwal Shift", confirmShiftDisplay)
                    SummaryRow("Lokasi Kerja", confirmLokasiDisplay)
                    SummaryRow("Waktu & Tanggal", selfie?.timestampLabel ?: "Memproses...")
                    SummaryRow("Koordinat", selfie?.coordinateLabel ?: "-")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (uiState.isSubmitting) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFE6F2FC),
                    border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = Color(0xFF015AAA),
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Mengirim foto & waktu ${uiState.jenisAbsen.lowercase()} otomatis ke database...",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF003B73)
                        )
                    }
                }
            } else {
                // Retake Button
                OutlinedButton(
                    onClick = onRetakeSelfie,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("retake_photo_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ambil Ulang Foto", color = Color(0xFF475569), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Fallback Manual Submit Button
                Button(
                    onClick = onSubmitAttendance,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("submit_attendance_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF015AAA))
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Kirim Absensi Sekarang",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 12.sp, color = Color(0xFF64748B))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF0F172A),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AttendanceLogItem(entry: AttendanceLogEntry) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val isMasuk = entry.jenisAbsen.equals("Masuk", ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(if (isMasuk) Color(0xFFDCFCE7) else Color(0xFFE6F2FC), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isMasuk) Icons.Default.Login else Icons.Default.Logout,
                        contentDescription = null,
                        tint = if (isMasuk) Color(0xFF16A34A) else Color(0xFF015AAA),
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = "Absen ${entry.jenisAbsen}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "${entry.lokasiKeterangan} • ${entry.timeLabel}",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
                    )
                }
            }

            Surface(
                color = if (entry.isWithinRadius) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = if (entry.isWithinRadius) "Valid" else "Luar Radius",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (entry.isWithinRadius) Color(0xFF166534) else Color(0xFF92400E),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

data class DayAttendanceSummary(
    val dateKey: String,
    val dateTitle: String,
    val isToday: Boolean,
    val masuk: AttendanceLogEntry?,
    val pulang: AttendanceLogEntry?,
    val isCrossDay: Boolean = false
)

@Composable
private fun DayAttendanceCard(
    day: DayAttendanceSummary,
    modifier: Modifier = Modifier
) {
    val hasMasuk = day.masuk != null
    val hasPulang = day.pulang != null
    val hasAnyLog = hasMasuk || hasPulang

    val statusBadgeColor = when {
        hasMasuk && hasPulang -> Color(0xFFDCFCE7)
        hasMasuk || hasPulang -> Color(0xFFE0F2FE)
        else -> Color(0xFFF1F5F9)
    }
    val statusTextColor = when {
        hasMasuk && hasPulang -> Color(0xFF166534)
        hasMasuk || hasPulang -> Color(0xFF0284C7)
        else -> Color(0xFF64748B)
    }
    val statusText = when {
        hasMasuk && hasPulang && day.isCrossDay -> "Lintas Hari"
        hasMasuk && hasPulang -> "Lengkap"
        hasMasuk -> "Masuk"
        hasPulang -> "Pulang"
        else -> "Tidak Ada Absen"
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            width = 1.dp,
            color = if (day.isToday) Color(0xFFBAE6FD) else Color(0xFFE2E8F0)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (day.isToday) 2.dp else 0.5.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            // Day Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(
                                color = if (day.isToday) Color(0xFF015AAA) else Color(0xFFF1F5F9),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = if (day.isToday) Color.White else Color(0xFF64748B),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = day.dateTitle,
                        fontSize = 13.sp,
                        fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (day.isToday) Color(0xFF015AAA) else Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    color = statusBadgeColor,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = statusText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusTextColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!hasAnyLog) {
                // Empty state for this day
                Text(
                    text = "Tidak ada catatan absensi",
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8),
                    modifier = Modifier.padding(start = 4.dp)
                )
            } else {
                // Dual column for Masuk & Pulang
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Masuk Box
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(Color(0xFFF8FAFC), RoundedCornerShape(10.dp))
                            .padding(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(if (hasMasuk) Color(0xFF16A34A) else Color(0xFFCBD5E1), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Masuk",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF64748B)
                            )
                            if (hasMasuk) {
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = if (day.masuk!!.isWithinRadius) "Valid" else "Luar",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (day.masuk.isWithinRadius) Color(0xFF16A34A) else Color(0xFFD97706)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = day.masuk?.timeLabel ?: "--:--",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasMasuk) Color(0xFF0F172A) else Color(0xFF94A3B8)
                        )
                        Text(
                            text = day.masuk?.lokasiKeterangan?.ifBlank { "-" } ?: "-",
                            fontSize = 10.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Pulang Box
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(Color(0xFFF8FAFC), RoundedCornerShape(10.dp))
                            .padding(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(if (hasPulang) Color(0xFF015AAA) else Color(0xFFCBD5E1), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (day.isCrossDay && hasPulang) "Pulang (+1H)" else "Pulang",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF64748B)
                            )
                            if (hasPulang) {
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = if (day.pulang!!.isWithinRadius) "Valid" else "Luar",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (day.pulang.isWithinRadius) Color(0xFF015AAA) else Color(0xFFD97706)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = day.pulang?.timeLabel ?: "--:--",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasPulang) Color(0xFF0F172A) else Color(0xFF94A3B8)
                        )
                        Text(
                            text = day.pulang?.lokasiKeterangan?.ifBlank { "-" } ?: "-",
                            fontSize = 10.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
