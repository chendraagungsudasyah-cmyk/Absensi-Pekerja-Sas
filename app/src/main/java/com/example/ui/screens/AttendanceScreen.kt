package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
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
    onShiftSelect: (String) -> Unit = {},
    onGuardPostChange: (String) -> Unit = {},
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
    val isMasukDone = masukEntry != null
    val isPulangDone = pulangEntry != null
    val context = LocalContext.current

    val sevenDaysData = remember(userLogs, todayDateStr) {
        val daysOfWeek = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
        val monthsShort = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        val calendarKeys = (0..6).map { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
            dateFormat.format(cal.time)
        }

        val dbDatesWithLogs = userLogs.map { it.dateKey }.distinct().sortedDescending()
        val activeDaysFromDb = dbDatesWithLogs.take(7)

        val targetDateKeys = if (activeDaysFromDb.isNotEmpty() && !calendarKeys.any { it in dbDatesWithLogs }) {
            (listOf(todayDateStr) + activeDaysFromDb).distinct().take(7)
        } else {
            calendarKeys
        }

        targetDateKeys.map { dateKey ->
            val dayLogs = userLogs.filter { it.dateKey == dateKey }
            val masuk = dayLogs.find { it.jenisAbsen.equals("Masuk", ignoreCase = true) }
            val pulang = dayLogs.find { it.jenisAbsen.equals("Pulang", ignoreCase = true) }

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
                pulang = pulang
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

                    val namaLokasiDisplay = uiState.lokasiKeterangan.ifBlank {
                        uiState.matchedEmployee?.siteName?.ifBlank { null }
                            ?: uiState.matchedEmployee?.defaultLocation?.ifBlank { null }
                            ?: "-"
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
                                imageVector = Icons.Default.Place,
                                contentDescription = null,
                                tint = Color(0xFF015AAA),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = namaLokasiDisplay,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF003B73)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Notifikasi Kehadiran Hari Ini (Sudah Absen Masuk / Pulang)
            if (isPulangDone && pulangEntry != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    border = BorderStroke(1.dp, Color(0xFF6EE7B7).copy(alpha = 0.55f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF10B981),
                                        Color(0xFF059669),
                                        Color(0xFF047857)
                                    )
                                )
                            )
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(Color.White.copy(alpha = 0.22f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Kerja Bagus",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Kerja Bagus!",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                letterSpacing = 0.3.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tugas hari ini telah selesai.\nAbsen pulang tercatat pukul ${pulangEntry.timeLabel} WIB, selamat beristirahat!",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.92f),
                                lineHeight = 17.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White.copy(alpha = 0.22f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DoneAll,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (masukEntry != null) {
                                            "Masuk ${masukEntry.timeLabel} • Pulang ${pulangEntry.timeLabel}"
                                        } else {
                                            "Kehadiran Hari Ini Lengkap"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (isMasukDone && masukEntry != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFDCFCE7),
                    border = BorderStroke(1.2.dp, Color(0xFF86EFAC)),
                    shadowElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color(0xFF16A34A), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Sudah Absen Masuk Hari Ini",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF14532D)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFBBF7D0)
                                ) {
                                    Text(
                                        text = "TERCATAT",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF15803D),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Pukul ${masukEntry.timeLabel} WIB • ${masukEntry.lokasiKeterangan.ifBlank { "Lokasi Tugas" }}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF166534),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Action Buttons: Absen Masuk & Absen Pulang (Dinamis & Lebih Simpel)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Tombol Absen Masuk (Terdisable jika sudah absen masuk hari ini)
                Card(
                    onClick = {
                        if (isMasukDone && masukEntry != null) {
                            Toast.makeText(
                                context,
                                "Anda sudah melakukan Absen Masuk hari ini pada pukul ${masukEntry.timeLabel} WIB",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            onStartAttendanceFlow("Masuk")
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(78.dp)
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
                            Icon(
                                imageVector = if (isMasukDone) Icons.Default.CheckCircle else Icons.Default.Login,
                                contentDescription = "Absen Masuk",
                                tint = if (isMasukDone) Color(0xFF16A34A) else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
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
                                text = if (isMasukDone && masukEntry != null) {
                                    "Sudah Absen (${masukEntry.timeLabel})"
                                } else {
                                    "Mulai Tugas"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isMasukDone) Color(0xFF94A3B8) else Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Tombol Absen Pulang
                Card(
                    onClick = {
                        if (isPulangDone && pulangEntry != null) {
                            Toast.makeText(
                                context,
                                "Kerja bagus! Anda sudah melakukan Absen Pulang hari ini pada pukul ${pulangEntry.timeLabel} WIB. Selamat beristirahat!",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            onStartAttendanceFlow("Pulang")
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(78.dp)
                        .testTag("absen_pulang_button"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            isPulangDone -> Color(0xFFF1F5F9)
                            isMasukDone -> Color(0xFF015AAA) // Highlighted when ready to clock out
                            else -> Color(0xFF003D73)
                        }
                    ),
                    elevation = CardDefaults.cardElevation(
                        defaultElevation = when {
                            isPulangDone -> 0.dp
                            isMasukDone -> 4.dp
                            else -> 2.dp
                        },
                        pressedElevation = if (isPulangDone) 0.dp else 1.dp
                    ),
                    border = when {
                        isPulangDone -> BorderStroke(1.2.dp, Color(0xFFCBD5E1))
                        isMasukDone -> BorderStroke(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.6f))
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
                            Icon(
                                imageVector = if (isPulangDone) Icons.Default.CheckCircle else Icons.Default.Logout,
                                contentDescription = "Absen Pulang",
                                tint = if (isPulangDone) Color(0xFF16A34A) else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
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
                                } else if (isMasukDone) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFF38BDF8)
                                    ) {
                                        Text(
                                            text = "SIAP",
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
                                    isPulangDone && pulangEntry != null -> "Sudah Pulang (${pulangEntry.timeLabel})"
                                    isMasukDone -> "Selesai Tugas"
                                    else -> "Akhir Shift"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isPulangDone) Color(0xFF94A3B8) else Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                                text = masukEntry?.lokasiKeterangan?.ifEmpty { "Masuk" } ?: "Belum absen",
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

            Spacer(modifier = Modifier.height(20.dp))

            // Riwayat Kehadiran 7 Hari Terakhir
            SevenDaysAttendanceSection(days = sevenDaysData)

            Spacer(modifier = Modifier.height(24.dp))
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

                    val confirmLokasiDisplay = uiState.lokasiKeterangan.ifBlank {
                        uiState.matchedEmployee?.siteName?.ifBlank { null }
                            ?: uiState.matchedEmployee?.defaultLocation?.ifBlank { null }
                            ?: "-"
                    }
                    SummaryRow("Petugas", "${uiState.nama} (${uiState.employeeId})")
                    SummaryRow("Jenis Absen", uiState.jenisAbsen)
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
    val pulang: AttendanceLogEntry?
)

@Composable
private fun SevenDaysAttendanceSection(
    days: List<DayAttendanceSummary>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    text = "${days.size} Hari",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF015AAA),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        for (day in days) {
            DayAttendanceCard(day = day)
        }
    }
}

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
        hasMasuk && hasPulang -> "Lengkap"
        hasMasuk -> "Masuk"
        hasPulang -> "Pulang"
        else -> "Tidak Ada Absen"
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = if (day.isToday) 2.dp else 1.dp)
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
                                text = "Pulang",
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
