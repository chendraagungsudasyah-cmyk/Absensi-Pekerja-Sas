package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.config.AttendanceConfig
import com.example.data.model.RuntimeServerConfig
import com.example.data.model.SheetEmployee
import com.example.data.model.SiteLocation
import com.example.data.util.ProfileImageUtils
import kotlinx.coroutines.launch

@Composable
fun SettingsDialog(
    currentConfig: RuntimeServerConfig,
    employeeId: String,
    employeeName: String,
    employeeRole: String,
    employeeLocation: String,
    employeeLocationId: String = "",
    profilePhotoBase64: String? = null,
    siteLocations: List<SiteLocation> = emptyList(),
    sheetEmployees: List<SheetEmployee> = emptyList(),
    isSyncing: Boolean,
    syncMessage: String?,
    isLoginMode: Boolean = false,
    onSyncGoogleSheet: () -> Unit,
    onImportCsvUri: (Uri) -> Unit = {},
    onSaveProfilePhoto: (String?) -> Unit = {},
    onSaveProfile: (name: String, role: String, location: String, idLokasi: String) -> Unit,
    onSaveConfig: (RuntimeServerConfig) -> Unit,
    onResetConfig: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    val matchedUser = remember(employeeId, sheetEmployees) {
        sheetEmployees.find { it.idPegawai.equals(employeeId, ignoreCase = true) }
    }
    val effectiveLocationId = matchedUser?.idLokasi?.ifBlank { employeeLocationId } ?: employeeLocationId

    // Resolve Nama Lokasi automatically from database using the user's idLokasi
    val matchedDatabaseSite = remember(effectiveLocationId, siteLocations) {
        val cleanId = effectiveLocationId.trim()
        if (cleanId.isNotEmpty()) {
            val normId = cleanId.uppercase().replace(Regex("[^A-Z0-9]"), "")
            siteLocations.find { it.idLokasi.trim().equals(cleanId, ignoreCase = true) }
                ?: siteLocations.find {
                    it.idLokasi.trim().uppercase().replace(Regex("[^A-Z0-9]"), "") == normId
                }
        } else null
    }
    val resolvedDatabaseLocationName = matchedDatabaseSite?.namaLokasi?.ifBlank { null }
        ?: matchedUser?.siteName?.ifBlank { null }
        ?: matchedUser?.defaultLocation?.ifBlank { null }
        ?: employeeLocation

    var spreadsheetIdInput by remember(currentConfig.googleSheetCsvUrl) {
        val currentUrl = currentConfig.googleSheetCsvUrl
        val extracted = AttendanceConfig.extractSpreadsheetId(currentUrl)
        mutableStateOf(extracted ?: AttendanceConfig.DEFAULT_SPREADSHEET_ID)
    }
    var nameInput by remember(employeeName) { mutableStateOf(employeeName) }
    var roleInput by remember(employeeRole) { mutableStateOf(employeeRole) }
    var currentPhotoBase64 by remember(profilePhotoBase64) { mutableStateOf(profilePhotoBase64) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var photoStatusMessage by remember { mutableStateOf<String?>(null) }
    var isPhotoError by remember { mutableStateOf(false) }

    val decodedProfileBitmap = remember(currentPhotoBase64) {
        ProfileImageUtils.decodeBase64ToBitmap(currentPhotoBase64)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessingPhoto = true
            photoStatusMessage = null
            isPhotoError = false
            coroutineScope.launch {
                val encoded = ProfileImageUtils.encodeUriToBase64(context, uri)
                isProcessingPhoto = false
                if (!encoded.isNullOrBlank()) {
                    currentPhotoBase64 = encoded
                    onSaveProfilePhoto(encoded)
                    photoStatusMessage = "Foto profil berhasil diperbarui"
                    isPhotoError = false
                } else {
                    photoStatusMessage = "Gagal memproses foto yang dipilih"
                    isPhotoError = true
                }
            }
        }
    }

    val launchPhotoPicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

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
                        text = if (isLoginMode) "Pengaturan Server" else "Profil Petugas",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", tint = Color(0xFF64748B))
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (!isLoginMode) {
                    // Halaman Absen: Profil Petugas (Foto Profil, Nama, Jabatan, dan Lokasi Kerja otomatis dari ID Lokasi database)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier.size(96.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEFF6FF))
                                    .border(2.dp, Color(0xFF015AAA), CircleShape)
                                    .clickable(enabled = !isProcessingPhoto) { launchPhotoPicker() }
                                    .testTag("profile_photo_preview"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isProcessingPhoto) {
                                    CircularProgressIndicator(
                                        color = Color(0xFF015AAA),
                                        modifier = Modifier.size(28.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                } else if (decodedProfileBitmap != null) {
                                    Image(
                                        bitmap = decodedProfileBitmap.asImageBitmap(),
                                        contentDescription = "Foto Profil Petugas",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = "Belum Ada Foto Profil",
                                        tint = Color(0xFF015AAA),
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF015AAA))
                                    .border(2.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = "Pilih Foto Profil",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = launchPhotoPicker,
                                enabled = !isProcessingPhoto,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF015AAA)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("upload_profile_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Upload,
                                    contentDescription = null,
                                    tint = Color(0xFF015AAA),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (decodedProfileBitmap != null) "Ganti Foto" else "Upload Foto",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF015AAA)
                                )
                            }

                            if (decodedProfileBitmap != null) {
                                TextButton(
                                    onClick = {
                                        currentPhotoBase64 = null
                                        onSaveProfilePhoto(null)
                                        photoStatusMessage = "Foto profil dihapus"
                                        isPhotoError = false
                                    },
                                    enabled = !isProcessingPhoto,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("remove_profile_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Hapus Foto Profil",
                                        tint = Color(0xFFDC2626),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Hapus",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFDC2626)
                                    )
                                }
                            }
                        }

                        if (!photoStatusMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = photoStatusMessage!!,
                                fontSize = 11.sp,
                                color = if (isPhotoError) Color(0xFFDC2626) else Color(0xFF16A34A),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ID Pegawai: $employeeId",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF015AAA)
                            )
                        }
                        IconButton(
                            onClick = onSyncGoogleSheet,
                            enabled = !isSyncing,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("profile_sync_button")
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    color = Color(0xFF015AAA),
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Default.Sync,
                                    contentDescription = "Sinkronkan Data Database",
                                    tint = Color(0xFF015AAA),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Nama Petugas") },
                        leadingIcon = {
                            Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFF015AAA))
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_name_input"),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = roleInput,
                        onValueChange = { roleInput = it },
                        label = { Text("Jabatan / Role") },
                        leadingIcon = {
                            Icon(Icons.Default.Badge, contentDescription = null, tint = Color(0xFF015AAA))
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_role_input"),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = resolvedDatabaseLocationName.ifBlank { "-" },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Lokasi Kerja") },
                        supportingText = {
                            Text(
                                text = "Otomatis menampilkan Nama Lokasi dari database petugas",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Place, contentDescription = null, tint = Color(0xFF015AAA))
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_location_input"),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            onSaveProfile(
                                nameInput.trim(),
                                roleInput.trim(),
                                resolvedDatabaseLocationName.trim(),
                                effectiveLocationId.trim()
                            )
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_profile_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF015AAA))
                    ) {
                        Text("Simpan Profil", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                } else {
                    // Halaman Login: hanya input SERVER ID
                    OutlinedTextField(
                        value = spreadsheetIdInput,
                        onValueChange = { raw ->
                            spreadsheetIdInput = AttendanceConfig.extractSpreadsheetId(raw) ?: raw.trim()
                        },
                        label = { Text("SERVER ID") },
                        placeholder = { Text("Masukkan SERVER ID", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Dns,
                                contentDescription = null,
                                tint = Color(0xFF015AAA)
                            )
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (spreadsheetIdInput.isNotEmpty()) {
                                    IconButton(
                                        onClick = { spreadsheetIdInput = "" },
                                        modifier = Modifier.testTag("clear_sheet_url_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Hapus SERVER ID",
                                            tint = Color(0xFF64748B)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val clipText = clipboardManager.getText()?.text?.trim().orEmpty()
                                        if (clipText.isNotEmpty()) {
                                            spreadsheetIdInput = AttendanceConfig.extractSpreadsheetId(clipText) ?: clipText
                                        }
                                    },
                                    modifier = Modifier.testTag("paste_sheet_url_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentPaste,
                                        contentDescription = "Tempel SERVER ID",
                                        tint = Color(0xFF015AAA)
                                    )
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF1E293B),
                            unfocusedTextColor = Color(0xFF1E293B),
                            focusedBorderColor = Color(0xFF015AAA),
                            unfocusedBorderColor = Color(0xFFCBD5E1)
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sheet_url_input"),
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
                                spreadsheetIdInput = AttendanceConfig.DEFAULT_SPREADSHEET_ID
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Reset", color = Color(0xFF64748B), fontSize = 13.sp)
                        }

                        Button(
                            onClick = {
                                val cleanId = (AttendanceConfig.extractSpreadsheetId(spreadsheetIdInput)
                                    ?: spreadsheetIdInput.trim())
                                    .ifBlank { AttendanceConfig.DEFAULT_SPREADSHEET_ID }
                                val updatedConfig = RuntimeServerConfig(
                                    targetLat = currentConfig.targetLat,
                                    targetLng = currentConfig.targetLng,
                                    maxRadiusMeter = currentConfig.maxRadiusMeter,
                                    gasWebAppUrl = currentConfig.gasWebAppUrl,
                                    googleSheetCsvUrl = AttendanceConfig.normalizeGoogleSheetCsvUrl(cleanId),
                                    hasCustomLocationOverride = currentConfig.hasCustomLocationOverride
                                )
                                onSaveConfig(updatedConfig)
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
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
}
