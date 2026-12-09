package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.config.AttendanceConfig
import com.example.data.model.*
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
    onShiftSelect: (String) -> Unit,
    onGuardPostChange: (String) -> Unit,
    onProceedToTakePhoto: () -> Unit,
    onSelfieCaptured: (Bitmap, Boolean) -> Unit,
    onRetakeSelfie: () -> Unit,
    onSubmitAttendance: () -> Unit,
    onRefreshLocation: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    when (uiState.attendanceStep) {
        AttendanceStep.HOME -> {
            AttendanceHomeView(
                modifier = modifier,
                uiState = uiState,
                onStartAttendanceFlow = onStartAttendanceFlow,
                onRefreshLocation = onRefreshLocation,
                onOpenHistory = onOpenHistory,
                onOpenSettings = onOpenSettings,
                onLogout = onLogout
            )
        }
        AttendanceStep.CHECK_LOCATION -> {
            AttendanceLocationCheckView(
                modifier = modifier,
                uiState = uiState,
                onStepBack = onStepBack,
                onShiftSelect = onShiftSelect,
                onGuardPostChange = onGuardPostChange,
                onProceedToTakePhoto = onProceedToTakePhoto,
                onRefreshLocation = onRefreshLocation
            )
        }
        AttendanceStep.TAKE_PHOTO -> {
            CameraSelfieView(
                modifier = modifier,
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

@Composable
private fun AttendanceHomeView(
    modifier: Modifier = Modifier,
    uiState: AttendanceScreenUiState,
    onStartAttendanceFlow: (String) -> Unit,
    onRefreshLocation: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }

    val daysMap = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
    val monthsMap = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )

    LaunchedEffect(Unit) {
        while (true) {
            val now = Calendar.getInstance()
            val dayOfWeek = daysMap[now.get(Calendar.DAY_OF_WEEK) - 1]
            val dayOfMonth = now.get(Calendar.DAY_OF_MONTH)
            val month = monthsMap[now.get(Calendar.MONTH)]
            val year = now.get(Calendar.YEAR)

            val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            currentTime = timeFormat.format(now.time)
            currentDate = "$dayOfWeek, %02d %s %d".format(dayOfMonth, month, year)
            kotlinx.coroutines.delay(1000)
        }
    }

    // Today's stats calculation
    val todayDateKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val todayLogs = uiState.attendanceHistory.filter { it.dateKey.contains(todayDateKey) || it.dateKey.startsWith("9/") || it.dateKey.startsWith("10/") }
    val masukEntry = todayLogs.find { it.jenisAbsen.equals("Masuk", ignoreCase = true) }
    val pulangEntry = todayLogs.find { it.jenisAbsen.equals("Pulang", ignoreCase = true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        WorkerTopHeader(
            workerName = uiState.nama,
            workerRole = uiState.role,
            employeeId = uiState.employeeId,
            pageTitle = "Absensi",
            onOpenHistory = onOpenHistory,
            onOpenSettings = onOpenSettings,
            onLogout = onLogout
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Live Clock Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = currentDate,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF64748B)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = currentTime.ifEmpty { "00:00:00" },
                        fontSize = 38.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF015AAA),
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = Color(0xFFE6F2FC),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = Color(0xFF015AAA), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Shift Aktif: ${uiState.shift.uppercase()} • ${uiState.lokasiKeterangan}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF003B73)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Live Location Status Card
            LocationStatusCard(
                gpsState = uiState.gpsState,
                targetLat = uiState.runtimeConfig.targetLat,
                targetLng = uiState.runtimeConfig.targetLng,
                maxRadius = uiState.runtimeConfig.maxRadiusMeter,
                isRadiusExempt = uiState.isRadiusExempt,
                onRefreshLocation = onRefreshLocation
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Action Buttons: Masuk & Pulang
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Absen Masuk Button
                Button(
                    onClick = { onStartAttendanceFlow("Masuk") },
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .testTag("absen_masuk_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color(0x33FFFFFF), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Login, contentDescription = null, tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("ABSEN", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xCCFFFFFF))
                            Text("MASUK", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        }
                    }
                }

                // Absen Pulang Button
                Button(
                    onClick = { onStartAttendanceFlow("Pulang") },
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .testTag("absen_pulang_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF015AAA)),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color(0x33FFFFFF), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Logout, contentDescription = null, tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("ABSEN", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xCCFFFFFF))
                            Text("PULANG", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Today's Attendance Summary Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Ringkasan Hari Ini",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Masuk Info
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(Color(0xFFF8FAFC), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(if (masukEntry != null) Color(0xFF16A34A) else Color(0xFF94A3B8), CircleShape)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Masuk", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = masukEntry?.timeLabel ?: "--:--",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (masukEntry != null) Color(0xFF16A34A) else Color(0xFF0F172A)
                            )
                            Text(
                                text = masukEntry?.lokasiKeterangan ?: "Belum absen",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        // Pulang Info
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(Color(0xFFF8FAFC), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(if (pulangEntry != null) Color(0xFF015AAA) else Color(0xFF94A3B8), CircleShape)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pulang", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = pulangEntry?.timeLabel ?: "--:--",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (pulangEntry != null) Color(0xFF015AAA) else Color(0xFF0F172A)
                            )
                            Text(
                                text = pulangEntry?.lokasiKeterangan ?: "Belum absen",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Recent Logs List Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Riwayat Kehadiran",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = "${uiState.attendanceHistory.size} Catatan",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF64748B)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.attendanceHistory.isEmpty()) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Belum ada riwayat absensi", fontSize = 13.sp, color = Color(0xFF64748B))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (entry in uiState.attendanceHistory.take(10)) {
                        AttendanceLogItem(entry = entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun LocationStatusCard(
    gpsState: GpsUiState,
    targetLat: Double,
    targetLng: Double,
    maxRadius: Double,
    isRadiusExempt: Boolean,
    onRefreshLocation: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Place,
                        contentDescription = null,
                        tint = Color(0xFF015AAA),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Validasi Lokasi Kerja",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                }

                IconButton(
                    onClick = onRefreshLocation,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("refresh_location_button")
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Refresh GPS",
                        tint = Color(0xFF015AAA),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (gpsState) {
                is GpsUiState.Loading -> {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = Color(0xFF015AAA),
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Memperbarui sinyal GPS...", fontSize = 12.sp, color = Color(0xFF64748B))
                    }
                }
                is GpsUiState.PermissionRequired -> {
                    Surface(
                        color = Color(0xFFFEF3C7),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Izin lokasi diperlukan untuk menghitung jarak.",
                                fontSize = 12.sp,
                                color = Color(0xFF92400E)
                            )
                        }
                    }
                }
                is GpsUiState.Error -> {
                    Text(
                        text = "GPS Error: ${gpsState.message}",
                        fontSize = 12.sp,
                        color = Color(0xFFDC2626)
                    )
                }
                is GpsUiState.Available -> {
                    val isWithin = isRadiusExempt || gpsState.isWithinRadius
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Koordinat: ${String.format(Locale.US, "%.5f", gpsState.latitude)}, ${String.format(Locale.US, "%.5f", gpsState.longitude)}",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFF334155)
                            )
                            Text(
                                text = "Jarak ke Kantor: ${Haversine.formatDistance(gpsState.distanceMeters)} (Maks ${maxRadius.toInt()}m)",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }

                        // Status Badge
                        Surface(
                            color = if (isWithin) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (isRadiusExempt) "Mode Mobile (SPV)" else if (isWithin) "Dalam Radius" else "Di Luar Radius",
                                color = if (isWithin) Color(0xFF166534) else Color(0xFF92400E),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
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
    onShiftSelect: (String) -> Unit,
    onGuardPostChange: (String) -> Unit,
    onProceedToTakePhoto: () -> Unit,
    onRefreshLocation: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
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
                        text = "Langkah 1 dari 3: Cek Lokasi & Shift",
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
            // Location Status
            LocationStatusCard(
                gpsState = uiState.gpsState,
                targetLat = uiState.runtimeConfig.targetLat,
                targetLng = uiState.runtimeConfig.targetLng,
                maxRadius = uiState.runtimeConfig.maxRadiusMeter,
                isRadiusExempt = uiState.isRadiusExempt,
                onRefreshLocation = onRefreshLocation
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Shift Selector
            Text(
                text = "Pilih Jadwal Shift",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(8.dp))

            val availableShifts = AttendanceConfig.shiftsForRole(uiState.role)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(availableShifts) { s ->
                    val isSelected = uiState.shift.equals(s, ignoreCase = true)
                    Surface(
                        color = if (isSelected) Color(0xFF015AAA) else Color.White,
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) Color(0xFF015AAA) else Color(0xFFCBD5E1)),
                        modifier = Modifier.clickable { onShiftSelect(s) }
                    ) {
                        Text(
                            text = s.uppercase(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else Color(0xFF334155),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Guard Post Selector
            Text(
                text = "Pilih Pos Jaga / Penempatan",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AttendanceConfig.guardPostPresets) { post ->
                    val isSelected = uiState.lokasiKeterangan.equals(post, ignoreCase = true)
                    Surface(
                        color = if (isSelected) Color(0xFF0EA5E9) else Color.White,
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) Color(0xFF0EA5E9) else Color(0xFFCBD5E1)),
                        modifier = Modifier.clickable { onGuardPostChange(post) }
                    ) {
                        Text(
                            text = post,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else Color(0xFF334155),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Proceed Button
            Button(
                onClick = onProceedToTakePhoto,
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
                        text = "Lanjut Ambil Foto Selfie",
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
            .background(Color(0xFFF8FAFC))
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
                        text = "Langkah 3 dari 3: Konfirmasi",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF015AAA)
                    )
                    Text(
                        text = "Konfirmasi Absen ${uiState.jenisAbsen}",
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

                    SummaryRow("Petugas", "${uiState.nama} (${uiState.employeeId})")
                    SummaryRow("Jenis Absen", uiState.jenisAbsen)
                    SummaryRow("Shift Kerja", uiState.shift.uppercase())
                    SummaryRow("Pos Jaga", uiState.lokasiKeterangan)
                    SummaryRow("Waktu & Tanggal", selfie?.timestampLabel ?: "-")
                    SummaryRow("Koordinat", selfie?.coordinateLabel ?: "-")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Retake Button
            OutlinedButton(
                onClick = onRetakeSelfie,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("retake_photo_button"),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1))
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ambil Ulang Foto", color = Color(0xFF475569), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Final Submit Button
            Button(
                onClick = onSubmitAttendance,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_attendance_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF015AAA)),
                enabled = !uiState.isSubmitting
            ) {
                if (uiState.isSubmitting) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Mengirim ke Server GAS...", color = Color.White)
                } else {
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
                        text = "Absen ${entry.jenisAbsen} • ${entry.shift.uppercase()}",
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
