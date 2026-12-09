package com.example.data.repository

import android.content.Context
import com.example.data.config.AttendanceConfig
import com.example.data.local.AttendancePreferences
import com.example.data.location.LocationTracker
import com.example.data.model.*
import com.example.data.remote.GasAttendanceApi
import com.example.data.remote.GasSubmitResult
import com.example.data.util.CsvParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class AttendanceRepository(
    private val context: Context,
    private val preferences: AttendancePreferences = AttendancePreferences(context),
    private val api: GasAttendanceApi = GasAttendanceApi(),
    private val locationTracker: LocationTracker = LocationTracker(context)
) {
    suspend fun loadInitialEmployees(): List<SheetEmployee> = withContext(Dispatchers.IO) {
        val cached = preferences.loadCachedEmployees()
        if (cached.isNotEmpty()) return@withContext cached

        // Read from assets/absensi_sas.csv
        try {
            context.assets.open("absensi_sas.csv").use { stream ->
                val text = CsvParser.readStreamToString(stream)
                val parsed = CsvParser.parseEmployees(text)
                if (parsed.isNotEmpty()) {
                    preferences.saveEmployees(parsed)
                    return@withContext parsed
                }
            }
        } catch (_: Exception) {}

        // Fallback default employees if asset missing
        listOf(
            SheetEmployee("SAS001", "CHENDRA AGUNG SUDASYAH", "Petugas", "shift1019", "Management Office"),
            SheetEmployee("SAS002", "MEDITYA DWI R.", "Petugas", "shift0716", "Manajemen office"),
            SheetEmployee("SAS003", "DIAN SAPUTRA", "Petugas", "sore", "Pos masuk"),
            SheetEmployee("SAS004", "SUSILO", "Petugas", "pagi", "Pos Keluar P2"),
            SheetEmployee("SAS005", "BHIMA ANANTA W.", "Petugas", "malam", "Pos keluar plaza BRI")
        )
    }

    suspend fun loadInitialAttendanceHistory(): List<AttendanceLogEntry> = withContext(Dispatchers.IO) {
        val local = preferences.loadAttendanceHistory()
        if (local.isNotEmpty()) return@withContext local

        // Load pre-bundled recent logs from CSV
        try {
            context.assets.open("absensi_sas.csv").use { stream ->
                val text = CsvParser.readStreamToString(stream)
                val parsed = CsvParser.parseAttendanceLogs(text)
                if (parsed.isNotEmpty()) {
                    return@withContext parsed.take(50)
                }
            }
        } catch (_: Exception) {}
        emptyList()
    }

    suspend fun syncEmployeesOnline(csvUrl: String, gasUrl: String): Result<List<SheetEmployee>> = withContext(Dispatchers.IO) {
        val cleanCsvUrl = AttendanceConfig.normalizeGoogleSheetCsvUrl(csvUrl)
        if (cleanCsvUrl.isNotEmpty() && cleanCsvUrl.startsWith("http")) {
            val res = api.fetchUrlText(cleanCsvUrl)
            if (res.isSuccess) {
                val employees = CsvParser.parseEmployees(res.getOrThrow())
                if (employees.isNotEmpty()) {
                    preferences.saveEmployees(employees)
                    return@withContext Result.success(employees)
                }
            }
        }

        val cleanGasUrl = AttendanceConfig.normalizeGasWebAppUrl(gasUrl)
        if (cleanGasUrl.isNotEmpty() && cleanGasUrl.startsWith("http")) {
            val res = api.fetchUrlText("$cleanGasUrl?action=getUsers&sheet=Users")
            if (res.isSuccess) {
                val employees = CsvParser.parseEmployees(res.getOrThrow())
                if (employees.isNotEmpty()) {
                    preferences.saveEmployees(employees)
                    return@withContext Result.success(employees)
                }
            }
        }

        Result.failure(Exception("Gagal menyinkronkan data Google Sheet."))
    }

    suspend fun updateLocation(
        targetLat: Double,
        targetLng: Double,
        maxRadiusMeter: Double,
        isRadiusExempt: Boolean
    ): GpsUiState = locationTracker.getCurrentLocation(targetLat, targetLng, maxRadiusMeter, isRadiusExempt)

    suspend fun submitAttendance(
        url: String,
        payload: AttendancePayload
    ): GasSubmitResult = api.submitAttendance(url, payload)

    suspend fun submitOvertime(
        url: String,
        entry: OvertimeEntry,
        selfieBase64: String
    ): GasSubmitResult = api.submitOvertime(
        url,
        entry,
        selfieBase64,
        AttendanceConfig.OVERTIME_DRIVE_FOLDER_ID,
        AttendanceConfig.OVERTIME_DRIVE_FOLDER_URL
    )

    suspend fun submitLeaveRequest(
        url: String,
        entry: LeaveRequestEntry
    ): GasSubmitResult {
        val json = JSONObject().apply {
            put("idPegawai", entry.idPegawai)
            put("nama", entry.nama)
            put("role", entry.role)
            put("leaveType", entry.leaveType)
            put("startDate", entry.startDate)
            put("endDate", entry.endDate)
            put("totalDays", entry.totalDays)
            put("replacementOfficer", entry.replacementOfficer)
            put("emergencyContact", entry.emergencyContact)
            put("reason", entry.reason)
        }
        return api.submitOperationalRecord(url, "leave", json)
    }

    suspend fun submitVehiclePatrol(
        url: String,
        entry: VehiclePatrolEntry
    ): GasSubmitResult {
        val json = JSONObject().apply {
            put("idPegawai", entry.idPegawai)
            put("nama", entry.nama)
            put("role", entry.role)
            put("patrolArea", entry.patrolArea)
            put("vehicleType", entry.vehicleType)
            put("vehiclePlate", entry.vehiclePlate)
            put("odometerKm", entry.odometerKm)
            put("conditionStatus", entry.conditionStatus)
            put("notes", entry.notes)
            put("coordinateLabel", entry.coordinateLabel)
            put("photoBase64", entry.photoBase64 ?: "")
        }
        return api.submitOperationalRecord(url, "patrol", json)
    }

    // Preferences Passthrough
    fun getPreferences(): AttendancePreferences = preferences
}
