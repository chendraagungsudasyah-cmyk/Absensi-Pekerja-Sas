package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.config.AttendanceConfig
import com.example.data.model.LeaveQuotaSummary
import com.example.ui.components.WorkerTopHeader
import com.example.ui.viewmodel.AttendanceScreenUiState
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun LeaveScreen(
    modifier: Modifier = Modifier,
    uiState: AttendanceScreenUiState,
    onSubmitLeaveRequest: (type: String, start: String, end: String, days: Int, replacement: String, contact: String, reason: String) -> Unit,
    onDeleteLeaveRequest: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    var selectedType by remember { mutableStateOf(AttendanceConfig.leaveTypes[0]) }
    var startDate by remember { mutableStateOf(today) }
    var endDate by remember { mutableStateOf(today) }
    var replacementOfficer by remember { mutableStateOf("") }
    var emergencyContact by remember { mutableStateOf("") }
    var reasonInput by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    val userLeaveRequests = remember(uiState.leaveRequests, uiState.employeeId) {
        uiState.leaveRequests.filter {
            uiState.employeeId.isBlank() ||
                it.idPegawai.isBlank() ||
                it.idPegawai.equals(uiState.employeeId, ignoreCase = true)
        }
    }

    val leaveQuota = remember(uiState.employeeId, uiState.matchedEmployee, userLeaveRequests) {
        LeaveQuotaSummary.calculate(
            employeeId = uiState.employeeId,
            matchedEmployee = uiState.matchedEmployee,
            leaveRequests = userLeaveRequests
        )
    }

    val totalDays = remember(startDate, endDate) {
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val d1 = sdf.parse(startDate)
            val d2 = sdf.parse(endDate)
            if (d1 != null && d2 != null) {
                val diff = ((d2.time - d1.time) / (1000 * 60 * 60 * 24)).toInt()
                if (diff >= 0) diff + 1 else 0
            } else 1
        } catch (_: Exception) {
            1
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        WorkerTopHeader(
            workerName = uiState.nama,
            workerRole = uiState.role,
            employeeId = uiState.employeeId,
            pageTitle = "Pengajuan Cuti",
            profilePhotoBase64 = uiState.profilePhotoBase64,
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
            // Leave Quota Summary Card: Total Cuti, Sudah Diambil, Belum Diambil
            LeaveQuotaSummaryCard(
                summary = leaveQuota,
                year = currentYear,
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            Card(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Form Pengajuan Cuti / Izin",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // Type Chips
                    Text("Jenis Pengajuan", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AttendanceConfig.leaveTypes) { type ->
                            val isSel = selectedType == type
                            Surface(
                                color = if (isSel) Color(0xFF015AAA) else Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { selectedType = type }
                            ) {
                                Text(
                                    text = type,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSel) Color.White else Color(0xFF334155),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Date Pickers (Start & End)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = { Text("Tgl Mulai (YYYY-MM-DD)") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text("Tgl Selesai (YYYY-MM-DD)") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        color = Color(0xFFE6F2FC),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Durasi Cuti: $totalDays Hari Kerja",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF003B73),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = replacementOfficer,
                        onValueChange = { replacementOfficer = it },
                        label = { Text("Petugas Pengganti (Opsional)") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = emergencyContact,
                        onValueChange = { emergencyContact = it },
                        label = { Text("Nomor Kontak Darurat") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text("Alasan / Keperluan Cuti") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (formError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = formError ?: "", color = Color(0xFFDC2626), fontSize = 12.sp)
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            if (totalDays <= 0) {
                                formError = "Tanggal selesai harus sama atau setelah tanggal mulai."
                                return@Button
                            }
                            if (reasonInput.trim().isEmpty()) {
                                formError = "Alasan pengajuan cuti wajib diisi."
                                return@Button
                            }
                            formError = null
                            onSubmitLeaveRequest(
                                selectedType,
                                startDate,
                                endDate,
                                totalDays,
                                replacementOfficer,
                                emergencyContact,
                                reasonInput
                            )
                            reasonInput = ""
                            replacementOfficer = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("submit_leave_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF015AAA))
                    ) {
                        Text("Kirim Pengajuan Cuti", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Riwayat Pengajuan Cuti",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = "${userLeaveRequests.size} Pengajuan",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF64748B)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (userLeaveRequests.isEmpty()) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.EventBusy, contentDescription = null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Belum ada pengajuan cuti", fontSize = 13.sp, color = Color(0xFF64748B))
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (item in userLeaveRequests) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            shadowElevation = 0.5.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = item.leaveType,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = Color(0xFFFEF3C7),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = item.approvalStatus,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF92400E),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${item.startDate} s/d ${item.endDate} (${item.totalDays} hari)",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    Text(
                                        text = "Alasan: ${item.reason}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF334155)
                                    )
                                }

                                IconButton(onClick = { onDeleteLeaveRequest(item.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus", tint = Color(0xFF94A3B8))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaveQuotaSummaryCard(
    summary: LeaveQuotaSummary,
    year: Int,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = summary.usageRatio,
        animationSpec = tween(durationMillis = 450),
        label = "leave_usage_progress"
    )

    val (badgeBg, badgeFg, badgeText) = when {
        summary.remainingDays == 0 -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), "Kuota Habis")
        summary.remainingDays <= 3 -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), "Sisa Terbatas")
        else -> Triple(Color(0xFFDCFCE7), Color(0xFF15803D), "Kuota Tersedia")
    }

    Card(
        modifier = modifier.testTag("leave_quota_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF015AAA),
                                Color(0xFF0EA5E9),
                                Color(0xFF38BDF8)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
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
                                .size(34.dp)
                                .background(Color(0xFFE0F2FE), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.EventAvailable,
                                contentDescription = "Ringkasan Kuota Cuti",
                                tint = Color(0xFF015AAA),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Ringkasan Kuota Cuti",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Periode Tahun $year",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3-column metrics: Total Cuti, Sudah Diambil, Belum Diambil
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LeaveQuotaMetricTile(
                        label = "Total Cuti",
                        value = summary.totalDays,
                        dotColor = Color(0xFF015AAA),
                        valueColor = Color(0xFF015AAA),
                        containerColor = Color(0xFFF0F7FF),
                        borderColor = Color(0xFFBAE6FD),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("leave_total_tile")
                    )

                    LeaveQuotaMetricTile(
                        label = "Sudah Diambil",
                        value = summary.takenDays,
                        dotColor = Color(0xFFD97706),
                        valueColor = Color(0xFFB45309),
                        containerColor = Color(0xFFFFFBEB),
                        borderColor = Color(0xFFFDE68A),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("leave_taken_tile")
                    )

                    LeaveQuotaMetricTile(
                        label = "Belum Diambil",
                        value = summary.remainingDays,
                        dotColor = Color(0xFF16A34A),
                        valueColor = Color(0xFF15803D),
                        containerColor = Color(0xFFECFDF5),
                        borderColor = Color(0xFFA7F3D0),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("leave_remaining_tile")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Usage progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFE2E8F0))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color(0xFF015AAA), Color(0xFF0EA5E9))
                                )
                            )
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Terpakai ${summary.takenDays} dari ${summary.totalDays} hari cuti",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
                    )
                    Text(
                        text = "${summary.usagePercent}%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF015AAA)
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaveQuotaMetricTile(
    label: String,
    value: Int,
    dotColor: Color,
    valueColor: Color,
    containerColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(dotColor, CircleShape)
                )
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF475569),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = value.toString(),
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor
            )
            Text(
                text = "Hari",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF64748B)
            )
        }
    }
}

