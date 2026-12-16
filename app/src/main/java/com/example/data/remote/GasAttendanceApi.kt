package com.example.data.remote

import com.example.data.model.AttendancePayload
import com.example.data.model.OvertimeEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GasSubmitResult(
    val isOk: Boolean,
    val message: String,
    val driveUrl: String? = null
)

class GasAttendanceApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun submitAttendance(url: String, payload: AttendancePayload): GasSubmitResult = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty() || cleanUrl.contains("your_script_id", ignoreCase = true)) {
            return@withContext GasSubmitResult(
                isOk = false,
                message = "URL Google Apps Script (GAS_WEB_APP_URL) belum dikonfigurasi."
            )
        }

        val json = JSONObject().apply {
            put("idPegawai", payload.idPegawai)
            put("nama", payload.nama)
            put("role", payload.role)
            put("jenisAbsen", payload.jenisAbsen)
            put("lokasiKeterangan", payload.lokasiKeterangan)
            put("status", payload.status)
            put("koordinat", payload.koordinat)
            put("jarak", payload.jarak)
            put("latitude", payload.latitude)
            put("longitude", payload.longitude)
            put("shift", payload.shift)
            if (payload.jenisAbsen.equals("Pulang", ignoreCase = true) && payload.shift.isNotBlank()) {
                put("shiftMasuk", payload.shift)
            }
            if (payload.shiftName.isNotBlank()) {
                put("namaShift", payload.shiftName)
                put("jadwalShift", payload.shiftName)
            }
            put("imageBase64", payload.imageBase64)
            put("fileName", payload.fileName)
            if (payload.driveFolderId.isNotBlank()) {
                put("driveFolderId", payload.driveFolderId)
                put("folderId", payload.driveFolderId)
            }
            if (payload.driveFolderUrl.isNotBlank()) {
                put("driveFolderUrl", payload.driveFolderUrl)
                put("folderUrl", payload.driveFolderUrl)
            }
            if (payload.idLokasi.isNotBlank()) put("idLokasi", payload.idLokasi)
            if (payload.tanggal.isNotBlank()) put("tanggal", payload.tanggal)
            if (payload.waktuAbsen.isNotBlank()) put("waktuAbsen", payload.waktuAbsen)
            if (payload.waktuMasuk.isNotBlank()) put("waktuMasuk", payload.waktuMasuk)
            if (payload.waktuPulang.isNotBlank()) put("waktuPulang", payload.waktuPulang)
            if (payload.isCrossDay) put("lintasHari", true)
            if (payload.shiftDateKey.isNotBlank()) put("shiftTanggal", payload.shiftDateKey)
        }

        try {
            val request = Request.Builder()
                .url(cleanUrl)
                .post(json.toString().toRequestBody(jsonMediaType))
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return@withContext GasSubmitResult(
                    isOk = false,
                    message = "Server mengembalikan HTTP ${response.code}."
                )
            }

            parseGasResponse(body)
        } catch (e: Exception) {
            GasSubmitResult(
                isOk = false,
                message = "Gagal terhubung ke server: ${e.localizedMessage ?: "Periksa koneksi internet Anda"}"
            )
        }
    }

    suspend fun submitOvertime(
        url: String,
        entry: OvertimeEntry,
        selfieBase64: String,
        folderId: String,
        folderUrl: String
    ): GasSubmitResult = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) {
            return@withContext GasSubmitResult(isOk = false, message = "URL server belum diatur.")
        }

        val json = JSONObject().apply {
            put("idPegawai", entry.idPegawai)
            put("nama", entry.nama)
            put("role", entry.role)
            put("jenisAbsen", entry.overtimeAction)
            put("overtimeAction", entry.overtimeAction)
            put("shift", entry.shift)
            put("location", entry.location)
            put("lokasiKeterangan", entry.location)
            put("reason", entry.reason)
            put("category", entry.category)
            put("jenisLembur", entry.category)
            put("dateKey", entry.dateKey)
            put("tanggal", entry.dateKey)
            put("startTime", entry.startTime)
            put("jamMulai", entry.startTime)
            put("endTime", entry.endTime)
            put("jamSelesai", entry.endTime)
            put("durationMinutes", entry.durationMinutes)
            put("durasiMenit", entry.durationMinutes)
            put("imageBase64", selfieBase64)
            put("fileName", entry.fileName)
            put("driveFolderId", folderId)
            put("folderId", folderId)
            put("driveFolderUrl", folderUrl)
            put("folderUrl", folderUrl)
            put("sheetName", "Lembur")
        }

        try {
            val request = Request.Builder()
                .url(cleanUrl)
                .post(json.toString().toRequestBody(jsonMediaType))
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return@withContext GasSubmitResult(
                    isOk = false,
                    message = "Server HTTP ${response.code}."
                )
            }

            parseGasResponse(body)
        } catch (e: Exception) {
            GasSubmitResult(
                isOk = false,
                message = "Gagal mengirim lembur: ${e.localizedMessage ?: "Periksa koneksi"}"
            )
        }
    }

    suspend fun submitOperationalRecord(
        url: String,
        action: String,
        data: JSONObject
    ): GasSubmitResult = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) {
            return@withContext GasSubmitResult(isOk = false, message = "Tersimpan di perangkat (offline).")
        }

        try {
            data.put("action", action)
            val request = Request.Builder()
                .url(cleanUrl)
                .post(data.toString().toRequestBody(jsonMediaType))
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return@withContext GasSubmitResult(isOk = false, message = "Server HTTP ${response.code}")
            }

            parseGasResponse(body)
        } catch (e: Exception) {
            GasSubmitResult(isOk = false, message = "Tersimpan lokal (${e.localizedMessage ?: "offline"})")
        }
    }

    suspend fun fetchUrlText(url: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(url)
                .get()
                .build()
            val response = client.newCall(request).execute()
            val text = response.body?.string() ?: ""
            if (response.isSuccessful) {
                Result.success(text)
            } else {
                Result.failure(Exception("HTTP ${response.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseGasResponse(raw: String): GasSubmitResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return GasSubmitResult(isOk = true, message = "Data berhasil dikirim ke server.")
        }

        try {
            val json = JSONObject(trimmed)
            val status = json.optString("status", json.optString("result", "")).lowercase()
            val message = json.optString("message", json.optString("msg", ""))

            if (status == "error" || status == "failed" || status == "gagal") {
                return GasSubmitResult(
                    isOk = false,
                    message = message.ifEmpty { "Server menolak data absensi." }
                )
            }

            val driveUrl = json.optString("driveUrl")
                .ifEmpty { json.optString("fileUrl") }
                .ifEmpty { json.optString("urlFoto") }
                .ifEmpty { json.optString("url") }
                .ifEmpty { null }

            return GasSubmitResult(
                isOk = true,
                message = message.ifEmpty { "Data tersimpan di Google Sheet & Google Drive." },
                driveUrl = driveUrl
            )
        } catch (_: Exception) {
            if (trimmed.contains("accounts.google.com", ignoreCase = true)) {
                return GasSubmitResult(
                    isOk = false,
                    message = "Web App GAS meminta login Google. Ubah Deploy -> Who has access ke 'Anyone'."
                )
            }
            return GasSubmitResult(
                isOk = true,
                message = "Berhasil dikirim ke server."
            )
        }
    }
}
