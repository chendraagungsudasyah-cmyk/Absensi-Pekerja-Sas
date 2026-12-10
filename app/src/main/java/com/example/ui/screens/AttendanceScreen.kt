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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
    onRefreshAttendance: () -> Unit,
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
                onRefreshAttendance = onRefreshAttendance,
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

    // Today's stats calculation from sheet Absensi for current employee
    val todayDateStr = remember(currentTime) {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }
    val userLogs = uiState.attendanceHistory.filter { it.idPegawai.equals(uiState.employeeId, ignoreCase = true) }
    val todayLogs = userLogs.filter { it.dateKey == todayDateStr }
    val masukEntry = todayLogs.find { it.jenisAbsen.equals("Masuk", ignoreCase = true) }
    val pulangEntry = todayLogs.find { it.jenisAbsen.equals("Pulang", ignoreCase = true) }
    val selectedMasukShift = masukEntry?.shift?.trim()?.takeIf { it.isNotEmpty() }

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

                    val shiftLokasiDisplay = when {
                        uiState.idLokasi.isNotBlank() && uiState.lokasiKeterangan.isNotBlank() &&
                            !uiState.lokasiKeterangan.equals(uiState.idLokasi, ignoreCase = true) ->
                            "${uiState.idLokasi} • ${uiState.lokasiKeterangan}"
                        uiState.lokasiKeterangan.isNotBlank() -> uiState.lokasiKeterangan
                        uiState.idLokasi.isNotBlank() -> uiState.idLokasi
                        else -> "-"
                    }

                    val hasMasukShift = selectedMasukShift != null
                    val badgeText = if (hasMasukShift) {
                        if (shiftLokasiDisplay != "-") {
                            "Shift: ${selectedMasukShift!!.uppercase()} • $shiftLokasiDisplay"
                        } else {
                            "Shift: ${selectedMasukShift!!.uppercase()}"
                        }
                    } else {
                        shiftLokasiDisplay
                    }

                    Surface(
                        color = Color(0xFFE6F2FC),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (hasMasukShift) Icons.Default.Schedule else Icons.Default.Place,
                                contentDescription = null,
                                tint = Color(0xFF015AAA),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = badgeText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF003B73)
                            )
                        }
                    }
                }
            }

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
                                text = if (masukEntry != null) {
                                    if (masukEntry.shift.isNotBlank()) "${masukEntry.shift.uppercase()} • ${masukEntry.lokasiKeterangan.ifEmpty { "-" }}" else masukEntry.lokasiKeterangan.ifEmpty { "Masuk" }
                                } else {
                                    "Belum absen"
                                },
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
                                text = if (pulangEntry != null) {
                                    if (pulangEntry.shift.isNotBlank()) "${pulangEntry.shift.uppercase()} • ${pulangEntry.lokasiKeterangan.ifEmpty { "-" }}" else pulangEntry.lokasiKeterangan.ifEmpty { "Pulang" }
                                } else {
                                    "Belum absen"
                                },
                                fontSize = 11.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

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
                    text = "${userLogs.size} Catatan",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF64748B)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (userLogs.isEmpty()) {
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
                    for (entry in userLogs.take(10)) {
                        AttendanceLogItem(entry = entry)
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
                        text = "Langkah 1 dari 3: Pilih Shift & Lokasi",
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

            // Work Location Selector from Users / Lokasi database
            Text(
                text = "Lokasi Kerja Petugas",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(8.dp))

            val userLocationOptions = remember(
                uiState.matchedEmployee,
                uiState.idLokasi,
                uiState.lokasiKeterangan,
                uiState.siteLocations,
                uiState.sheetEmployees
            ) {
                val combined = mutableListOf<Pair<String, String>>() // idLokasi to namaLokasi
                val matchedEmp = uiState.matchedEmployee
                if (matchedEmp != null) {
                    val empLocName = matchedEmp.siteName?.ifBlank { null }
                        ?: matchedEmp.defaultLocation.ifBlank { null }
                        ?: matchedEmp.idLokasi.ifBlank { null }
                    if (empLocName != null) {
                        combined.add(matchedEmp.idLokasi to empLocName)
                    }
                }
                if (uiState.lokasiKeterangan.isNotBlank()) {
                    combined.add(uiState.idLokasi to uiState.lokasiKeterangan)
                }
                uiState.siteLocations.forEach { site ->
                    if (site.namaLokasi.isNotBlank()) {
                        combined.add(site.idLokasi to site.namaLokasi)
                    }
                }
                uiState.sheetEmployees.forEach { emp ->
                    val empLocName = emp.siteName?.ifBlank { null } ?: emp.defaultLocation.ifBlank { null }
                    if (empLocName != null) {
                        combined.add(emp.idLokasi to empLocName)
                    }
                }
                combined
                    .groupBy { it.second.lowercase() }
                    .map { (_, entries) ->
                        entries.firstOrNull { it.first.isNotBlank() } ?: entries.first()
                    }
            }

            if (userLocationOptions.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(userLocationOptions) { (idLoc, locName) ->
                        val isSelected = uiState.lokasiKeterangan.equals(locName, ignoreCase = true)
                        val label = if (idLoc.isNotBlank() && !locName.equals(idLoc, ignoreCase = true)) {
                            "$idLoc • $locName"
                        } else {
                            locName
                        }
                        Surface(
                            color = if (isSelected) Color(0xFF0EA5E9) else Color.White,
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) Color(0xFF0EA5E9) else Color(0xFFCBD5E1)),
                            modifier = Modifier.clickable { onGuardPostChange(locName) }
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else Color(0xFF334155),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Belum ada data lokasi kerja di sheet Users/Lokasi",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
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

                    val confirmLokasiDisplay = when {
                        uiState.idLokasi.isNotBlank() && uiState.lokasiKeterangan.isNotBlank() &&
                            !uiState.lokasiKeterangan.equals(uiState.idLokasi, ignoreCase = true) ->
                            "${uiState.idLokasi} • ${uiState.lokasiKeterangan}"
                        uiState.lokasiKeterangan.isNotBlank() -> uiState.lokasiKeterangan
                        uiState.idLokasi.isNotBlank() -> uiState.idLokasi
                        else -> "-"
                    }
                    SummaryRow("Petugas", "${uiState.nama} (${uiState.employeeId})")
                    SummaryRow("Jenis Absen", uiState.jenisAbsen)
                    SummaryRow("Shift Kerja", uiState.shift.uppercase())
                    SummaryRow("Lokasi Kerja", confirmLokasiDisplay)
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
