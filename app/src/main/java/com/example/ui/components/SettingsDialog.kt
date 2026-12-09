package com.example.ui.components

import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.window.Dialog
import com.example.data.config.AttendanceConfig
import com.example.data.model.RuntimeServerConfig

@Composable
fun SettingsDialog(
    currentConfig: RuntimeServerConfig,
    employeeId: String,
    employeeName: String,
    employeeRole: String,
    isSyncing: Boolean,
    syncMessage: String?,
    onSyncGoogleSheet: () -> Unit,
    onSaveProfile: (name: String, role: String) -> Unit,
    onSaveConfig: (RuntimeServerConfig) -> Unit,
    onResetConfig: () -> Unit,
    onDismiss: () -> Unit
) {
    var gasUrlInput by remember { mutableStateOf(currentConfig.gasWebAppUrl) }
    var sheetCsvUrlInput by remember { mutableStateOf(currentConfig.googleSheetCsvUrl) }
    var latInput by remember { mutableStateOf(currentConfig.targetLat.toString()) }
    var lngInput by remember { mutableStateOf(currentConfig.targetLng.toString()) }
    var radiusInput by remember { mutableStateOf(currentConfig.maxRadiusMeter.toString()) }
    var nameInput by remember { mutableStateOf(employeeName) }
    var roleInput by remember { mutableStateOf(employeeRole) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pengaturan Server & Profil",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", tint = Color(0xFF64748B))
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Profile Section
                Text(
                    text = "Profil Petugas (ID: $employeeId)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF015AAA)
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Nama Petugas") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = roleInput,
                    onValueChange = { roleInput = it },
                    label = { Text("Jabatan / Role") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Spacer(modifier = Modifier.height(16.dp))

                // Server Configuration Section
                Text(
                    text = "Integrasi Google Apps Script & Sheet",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF015AAA)
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = gasUrlInput,
                    onValueChange = { gasUrlInput = it },
                    label = { Text("URL Web App GAS (doPost)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = sheetCsvUrlInput,
                    onValueChange = { sheetCsvUrlInput = it },
                    label = { Text("URL Google Sheet CSV (Opsional)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Sync Database Action
                OutlinedButton(
                    onClick = onSyncGoogleSheet,
                    enabled = !isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_sync_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(color = Color(0xFF015AAA), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Default.Sync, contentDescription = null, tint = Color(0xFF015AAA), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = syncMessage ?: "Sinkronisasi Petugas dari Google Sheet",
                        fontSize = 12.sp,
                        color = Color(0xFF015AAA),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Spacer(modifier = Modifier.height(16.dp))

                // GPS Target Coordinates
                Text(
                    text = "Koordinat Titik Validasi Kantor",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF015AAA)
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = latInput,
                        onValueChange = { latInput = it },
                        label = { Text("Target Lat") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = lngInput,
                        onValueChange = { lngInput = it },
                        label = { Text("Target Lng") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = radiusInput,
                    onValueChange = { radiusInput = it },
                    label = { Text("Radius Maksimal (Meter)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Actions: Reset & Save
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = {
                            onResetConfig()
                            gasUrlInput = AttendanceConfig.GAS_WEB_APP_URL
                            sheetCsvUrlInput = ""
                            latInput = AttendanceConfig.TARGET_LAT.toString()
                            lngInput = AttendanceConfig.TARGET_LNG.toString()
                            radiusInput = AttendanceConfig.MAX_RADIUS_METER.toString()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Reset Default", color = Color(0xFF64748B), fontSize = 13.sp)
                    }

                    Button(
                        onClick = {
                            onSaveProfile(nameInput.trim(), roleInput.trim())
                            val updatedConfig = RuntimeServerConfig(
                                targetLat = latInput.toDoubleOrNull() ?: currentConfig.targetLat,
                                targetLng = lngInput.toDoubleOrNull() ?: currentConfig.targetLng,
                                maxRadiusMeter = radiusInput.toDoubleOrNull() ?: currentConfig.maxRadiusMeter,
                                gasWebAppUrl = AttendanceConfig.normalizeGasWebAppUrl(gasUrlInput),
                                googleSheetCsvUrl = AttendanceConfig.normalizeGoogleSheetCsvUrl(sheetCsvUrlInput),
                                hasCustomLocationOverride = true
                            )
                            onSaveConfig(updatedConfig)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_save_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF015AAA))
                    ) {
                        Text("Simpan", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}
