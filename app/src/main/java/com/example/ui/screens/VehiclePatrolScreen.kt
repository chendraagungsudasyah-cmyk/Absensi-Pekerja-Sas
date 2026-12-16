package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.config.AttendanceConfig
import com.example.ui.components.CameraSelfieView
import com.example.ui.components.WorkerTopHeader
import com.example.ui.viewmodel.AttendanceScreenUiState

@Composable
fun VehiclePatrolScreen(
    modifier: Modifier = Modifier,
    uiState: AttendanceScreenUiState,
    onSubmitPatrol: (area: String, type: String, plate: String, odo: String, status: String, notes: String, photo: String?) -> Unit,
    onDeletePatrol: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    var selectedArea by remember { mutableStateOf(AttendanceConfig.patrolAreas[0]) }
    var selectedType by remember { mutableStateOf(AttendanceConfig.vehicleTypes[0]) }
    var plateInput by remember { mutableStateOf("") }
    var odoInput by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf("Aman") }
    var notesInput by remember { mutableStateOf("") }
    var showCamera by remember { mutableStateOf(false) }

    BackHandler(enabled = showCamera) {
        showCamera = false
    }

    AnimatedContent(
        targetState = showCamera,
        transitionSpec = {
            if (targetState) {
                (slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 8 } +
                    fadeIn(tween(220)))
                    .togetherWith(fadeOut(tween(180)))
            } else {
                fadeIn(tween(220))
                    .togetherWith(
                        slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 8 } +
                            fadeOut(tween(180))
                    )
            }
        },
        label = "patrol_camera_transition"
    ) { cameraOpen ->
        if (cameraOpen) {
            CameraSelfieView(
                onPhotoCaptured = { _, _ ->
                    showCamera = false
                },
                onCancel = { showCamera = false }
            )
        } else {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(Color.Transparent)
            ) {
        WorkerTopHeader(
            workerName = uiState.nama,
            workerRole = uiState.role,
            employeeId = uiState.employeeId,
            pageTitle = "Patroli Kendaraan",
            profilePhotoBase64 = uiState.profilePhotoBase64,
            onOpenSettings = onOpenSettings,
            onLogout = onLogout
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Laporan Patroli & Kendaraan",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // Patrol Area
                    Text("Area Patroli", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AttendanceConfig.patrolAreas) { area ->
                            val isSel = selectedArea == area
                            Surface(
                                color = if (isSel) Color(0xFF015AAA) else Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { selectedArea = area }
                            ) {
                                Text(
                                    text = area,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSel) Color.White else Color(0xFF334155),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Vehicle Type
                    Text("Tipe Kendaraan", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AttendanceConfig.vehicleTypes) { type ->
                            val isSel = selectedType == type
                            Surface(
                                color = if (isSel) Color(0xFF0EA5E9) else Color(0xFFF1F5F9),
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

                    // Plat Nomor & Odometer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = plateInput,
                            onValueChange = { plateInput = it },
                            label = { Text("Nomor Polisi / Plat") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = odoInput,
                            onValueChange = { odoInput = it },
                            label = { Text("Odometer (Km)") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Condition Status
                    Text("Kondisi Lapangan", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Spacer(modifier = Modifier.height(8.dp))
                    val statuses = listOf("Aman", "Ada Temuan", "Butuh Tindak Lanjut")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (st in statuses) {
                            val isSel = selectedStatus == st
                            val stColor = when (st) {
                                "Aman" -> Color(0xFF16A34A)
                                "Ada Temuan" -> Color(0xFFD97706)
                                else -> Color(0xFFDC2626)
                            }
                            Surface(
                                color = if (isSel) stColor else Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { selectedStatus = st }
                            ) {
                                Text(
                                    text = st,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSel) Color.White else Color(0xFF334155),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Catatan / Temuan Patroli") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedButton(
                        onClick = { showCamera = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color(0xFF015AAA))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ambil Foto Dokumentasi Patroli", color = Color(0xFF015AAA), fontSize = 13.sp)
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            onSubmitPatrol(
                                selectedArea,
                                selectedType,
                                plateInput,
                                odoInput,
                                selectedStatus,
                                notesInput,
                                null
                            )
                            plateInput = ""
                            odoInput = ""
                            notesInput = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("submit_patrol_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF015AAA))
                    ) {
                        Text("Simpan Laporan Patroli", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Riwayat Catatan Patroli",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.vehiclePatrols.isEmpty()) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Belum ada laporan patroli", fontSize = 13.sp, color = Color(0xFF64748B))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (patrol in uiState.vehiclePatrols) {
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = patrol.patrolArea,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = when (patrol.conditionStatus) {
                                                "Aman" -> Color(0xFFDCFCE7)
                                                "Ada Temuan" -> Color(0xFFFEF3C7)
                                                else -> Color(0xFFFEE2E2)
                                            },
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = patrol.conditionStatus,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = when (patrol.conditionStatus) {
                                                    "Aman" -> Color(0xFF166534)
                                                    "Ada Temuan" -> Color(0xFF92400E)
                                                    else -> Color(0xFF991B1B)
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${patrol.vehicleType} (${patrol.vehiclePlate}) • Odo: ${patrol.odometerKm} km",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    if (patrol.notes.isNotEmpty()) {
                                        Text(
                                            text = "Temuan: ${patrol.notes}",
                                            fontSize = 11.sp,
                                            color = Color(0xFF334155)
                                        )
                                    }
                                }

                                IconButton(onClick = { onDeletePatrol(patrol.id) }) {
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
    }
}
