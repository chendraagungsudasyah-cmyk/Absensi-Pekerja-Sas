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
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.config.AttendanceConfig
import com.example.data.model.OvertimeEntry
import com.example.ui.components.CameraSelfieView
import com.example.ui.components.WorkerTopHeader
import com.example.ui.viewmodel.AttendanceScreenUiState

@Composable
fun OvertimeScreen(
    modifier: Modifier = Modifier,
    uiState: AttendanceScreenUiState,
    onSubmitOvertime: (action: String, category: String, location: String, reason: String, shift: String, selfie: Bitmap?) -> Unit,
    onDeleteOvertime: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val overtimeLocationOptions = remember(
        uiState.idLokasi,
        uiState.lokasiKeterangan,
        uiState.siteLocations,
        uiState.sheetEmployees
    ) {
        val combined = mutableListOf<Pair<String, String>>() // idLokasi to namaLokasi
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
        if (combined.isEmpty()) {
            AttendanceConfig.overtimeLocations.forEach { combined.add("" to it) }
        }
        combined
            .groupBy { it.second.lowercase() }
            .map { (_, entries) ->
                entries.firstOrNull { it.first.isNotBlank() } ?: entries.first()
            }
    }

    var actionType by remember { mutableStateOf("Mulai Lembur") }
    var selectedCategory by remember { mutableStateOf(AttendanceConfig.overtimeCategories[0]) }
    var locationInput by remember(uiState.lokasiKeterangan) {
        mutableStateOf(
            uiState.lokasiKeterangan.ifBlank {
                overtimeLocationOptions.firstOrNull()?.second ?: ""
            }
        )
    }
    var reasonInput by remember { mutableStateOf("") }
    var showCamera by remember { mutableStateOf(false) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }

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
        label = "overtime_camera_transition"
    ) { cameraOpen ->
        if (cameraOpen) {
            CameraSelfieView(
                onPhotoCaptured = { bitmap, _ ->
                    capturedBitmap = bitmap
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
            pageTitle = "Lembur",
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
            // Overtime Form Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Form Pencatatan Lembur",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // Action Toggle: Mulai vs Selesai
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF1F5F9), RoundedCornerShape(12.dp))
                            .padding(4.dp)
                    ) {
                        val actions = listOf("Mulai Lembur", "Selesai Lembur")
                        for (act in actions) {
                            val isSelected = actionType == act
                            Surface(
                                color = if (isSelected) Color(0xFF015AAA) else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { actionType = act }
                            ) {
                                Text(
                                    text = act,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else Color(0xFF475569),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Category Chips
                    Text("Kategori Lembur", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AttendanceConfig.overtimeCategories) { cat ->
                            val isSel = selectedCategory == cat
                            Surface(
                                color = if (isSel) Color(0xFF0EA5E9) else Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { selectedCategory = cat }
                            ) {
                                Text(
                                    text = cat,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSel) Color.White else Color(0xFF334155),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Location Preset from Users / Lokasi
                    Text("Lokasi Kerja", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(overtimeLocationOptions) { (idLoc, locName) ->
                            val isSel = locationInput.equals(locName, ignoreCase = true)
                            val label = if (idLoc.isNotBlank() && !locName.equals(idLoc, ignoreCase = true)) {
                                "$idLoc • $locName"
                            } else {
                                locName
                            }
                            Surface(
                                color = if (isSel) Color(0xFF015AAA) else Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { locationInput = locName }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSel) Color.White else Color(0xFF334155),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Reason Input
                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text("Keterangan / Alasan Lembur") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Selfie Photo Trigger
                    OutlinedButton(
                        onClick = { showCamera = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = if (capturedBitmap != null) Icons.Default.CheckCircle else Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = if (capturedBitmap != null) Color(0xFF16A34A) else Color(0xFF015AAA)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (capturedBitmap != null) "Foto Tersimpan (Ketuk untuk ganti)" else "Ambil Foto Selfie Lembur",
                            color = if (capturedBitmap != null) Color(0xFF16A34A) else Color(0xFF015AAA),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Submit Button
                    Button(
                        onClick = {
                            onSubmitOvertime(
                                actionType,
                                selectedCategory,
                                locationInput,
                                reasonInput,
                                uiState.shift,
                                capturedBitmap
                            )
                            reasonInput = ""
                            capturedBitmap = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("submit_overtime_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF015AAA)),
                        enabled = !uiState.isSubmitting
                    ) {
                        if (uiState.isSubmitting) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                        } else {
                            Text("Simpan & Kirim Lembur", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Overtime History List
            Text(
                text = "Riwayat Catatan Lembur",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.overtimeEntries.isEmpty()) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Belum ada data lembur tersimpan", fontSize = 13.sp, color = Color(0xFF64748B))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (entry in uiState.overtimeEntries) {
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
                                            text = entry.overtimeAction,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = Color(0xFFE0F2FE),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = entry.category,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF0369A1),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${entry.location} • ${entry.dateKey} ${entry.startTime}${entry.endTime}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    if (entry.reason.isNotEmpty()) {
                                        Text(
                                            text = "Ket: ${entry.reason}",
                                            fontSize = 11.sp,
                                            color = Color(0xFF334155)
                                        )
                                    }
                                }

                                IconButton(onClick = { onDeleteOvertime(entry.id) }) {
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
