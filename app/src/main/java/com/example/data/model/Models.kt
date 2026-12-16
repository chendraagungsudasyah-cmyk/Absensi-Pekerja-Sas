package com.example.data.model

import android.graphics.Bitmap

enum class AttendanceStep {
    HOME,
    SELECT_SHIFT,
    CHECK_LOCATION,
    TAKE_PHOTO,
    CONFIRM_SAVE
}

enum class AppTab(val title: String) {
    ATTENDANCE("Absensi"),
    OVERTIME("Lembur"),
    LEAVE("Cuti"),
    PATROL("Patroli"),
    PAYSLIP("Slip Gaji")
}

data class RuntimeServerConfig(
    val targetLat: Double = -7.272780,
    val targetLng: Double = 112.741040,
    val maxRadiusMeter: Double = 100.0,
    val gasWebAppUrl: String = "https://script.google.com/macros/s/AKfycby_f5s1Pc8Wdy1mWB45zweYKk7QTm3hylYblNniaaNRLu-YdwUv-61OYDQkcP3HXnHd/exec",
    val googleSheetCsvUrl: String = com.example.data.config.AttendanceConfig.DEFAULT_GOOGLE_SHEET_CSV_URL,
    val hasCustomLocationOverride: Boolean = false
)

data class SiteLocation(
    val idLokasi: String,
    val namaLokasi: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val radiusMeter: Double? = null
)

data class ShiftSchedule(
    val idShift: String,
    val namaShift: String,
    val jamMulai: String = "",
    val jamSelesai: String = "",
    val status: String = "Aktif",
    val isFleksibel: Boolean = false,
    val locationIds: List<String> = emptyList()
) {
    val isActive: Boolean
        get() = status.isBlank() ||
            status.equals("Aktif", ignoreCase = true) ||
            status.equals("Active", ignoreCase = true)

    val timeRangeLabel: String
        get() = when {
            jamMulai.isNotBlank() && jamSelesai.isNotBlank() -> "$jamMulai - $jamSelesai WIB"
            isFleksibel -> "Jam Kerja Fleksibel"
            else -> "Sesuai Jadwal Database"
        }

    fun matchesLocation(employeeLocationId: String): Boolean {
        if (locationIds.isEmpty() || employeeLocationId.isBlank()) return true
        val cleanTarget = employeeLocationId.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        return locationIds.any {
            it.trim().equals(employeeLocationId.trim(), ignoreCase = true) ||
                it.trim().uppercase().replace(Regex("[^A-Z0-9]"), "") == cleanTarget
        }
    }
}

data class SheetEmployee(
    val idPegawai: String,
    val nama: String,
    val role: String = "Petugas",
    val defaultShift: String = "pagi",
    val defaultLocation: String = "",
    val idLokasi: String = "",
    val siteLatitude: Double? = null,
    val siteLongitude: Double? = null,
    val siteName: String? = null,
    val siteRadiusMeter: Double? = null,
    val attendanceCount: Int = 0,
    val password: String? = null,
    val annualLeaveQuota: Int = com.example.data.config.AttendanceConfig.DEFAULT_ANNUAL_LEAVE_QUOTA,
    val takenLeaveDaysFromSheet: Int? = null
)

data class LeaveQuotaSummary(
    val totalDays: Int,
    val takenDays: Int,
    val remainingDays: Int
) {
    val usageRatio: Float
        get() = if (totalDays > 0) (takenDays.toFloat() / totalDays.toFloat()).coerceIn(0f, 1f) else 0f

    val usagePercent: Int
        get() = (usageRatio * 100f).toInt().coerceIn(0, 100)

    companion object {
        fun calculate(
            employeeId: String,
            matchedEmployee: SheetEmployee?,
            leaveRequests: List<LeaveRequestEntry>
        ): LeaveQuotaSummary {
            val totalQuota = (matchedEmployee?.annualLeaveQuota
                ?: com.example.data.config.AttendanceConfig.DEFAULT_ANNUAL_LEAVE_QUOTA)
                .coerceAtLeast(0)

            val localTakenDays = leaveRequests
                .asSequence()
                .filter { entry ->
                    (employeeId.isBlank() || entry.idPegawai.isBlank() || entry.idPegawai.equals(employeeId, ignoreCase = true)) &&
                        !entry.approvalStatus.contains("ditolak", ignoreCase = true) &&
                        !entry.approvalStatus.contains("rejected", ignoreCase = true)
                }
                .sumOf { it.totalDays.coerceAtLeast(0) }

            val sheetTaken = matchedEmployee?.takenLeaveDaysFromSheet?.coerceAtLeast(0)
            val taken = if (sheetTaken != null) maxOf(sheetTaken, localTakenDays) else localTakenDays
            val remaining = (totalQuota - taken).coerceAtLeast(0)

            return LeaveQuotaSummary(
                totalDays = totalQuota,
                takenDays = taken,
                remainingDays = remaining
            )
        }
    }
}

sealed class GpsUiState {
    object PermissionRequired : GpsUiState()
    object Loading : GpsUiState()
    data class Available(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float,
        val distanceMeters: Double,
        val isWithinRadius: Boolean,
        val updatedAtLabel: String,
        val maxRadiusMeter: Double = com.example.data.config.AttendanceConfig.MAX_RADIUS_METER
    ) : GpsUiState()
    data class Error(val message: String) : GpsUiState()
}

data class CapturedSelfie(
    val bitmap: Bitmap? = null,
    val base64DataUri: String,
    val fileName: String,
    val sizeKb: Int,
    val timestampLabel: String,
    val coordinateLabel: String
)

data class AttendancePayload(
    val idPegawai: String,
    val nama: String,
    val role: String,
    val jenisAbsen: String,
    val lokasiKeterangan: String,
    val status: String = "Hadir",
    val koordinat: String,
    val jarak: Double,
    val latitude: Double,
    val longitude: Double,
    val shift: String,
    val imageBase64: String,
    val fileName: String,
    val idLokasi: String = "",
    val tanggal: String = "",
    val waktuAbsen: String = "",
    val waktuMasuk: String = "",
    val waktuPulang: String = "",
    val isCrossDay: Boolean = false,
    val shiftDateKey: String = "",
    val shiftName: String = "",
    val driveFolderId: String = com.example.data.config.AttendanceConfig.ATTENDANCE_DRIVE_FOLDER_ID,
    val driveFolderUrl: String = com.example.data.config.AttendanceConfig.ATTENDANCE_DRIVE_FOLDER_URL
)

data class AttendanceLogEntry(
    val id: String,
    val dateKey: String,
    val timeLabel: String,
    val idPegawai: String,
    val nama: String,
    val role: String,
    val jenisAbsen: String,
    val shift: String,
    val lokasiKeterangan: String,
    val status: String = "Hadir",
    val koordinat: String,
    val jarakMeter: Double,
    val isWithinRadius: Boolean,
    val fileName: String = "",
    val serverMessage: String = "",
    val driveUrl: String = ""
)

data class OvertimeEntry(
    val id: String,
    val dateKey: String,
    val startTime: String,
    val endTime: String,
    val durationMinutes: Int,
    val idPegawai: String,
    val nama: String,
    val role: String,
    val category: String,
    val location: String,
    val reason: String,
    val shift: String = "",
    val overtimeAction: String = "Mulai Lembur",
    val syncStatus: String = "Tersimpan Lokal",
    val createdAtLabel: String = "",
    val driveUrl: String = "",
    val fileName: String = ""
)

data class LeaveRequestEntry(
    val id: String,
    val leaveType: String,
    val startDate: String,
    val endDate: String,
    val totalDays: Int,
    val idPegawai: String,
    val nama: String,
    val role: String,
    val replacementOfficer: String,
    val emergencyContact: String,
    val reason: String,
    val approvalStatus: String = "Menunggu Persetujuan",
    val syncStatus: String = "Tersimpan Lokal",
    val createdAtLabel: String = ""
)

data class VehiclePatrolEntry(
    val id: String,
    val dateKey: String,
    val timeLabel: String,
    val idPegawai: String,
    val nama: String,
    val role: String,
    val patrolArea: String,
    val vehicleType: String,
    val vehiclePlate: String,
    val odometerKm: String,
    val conditionStatus: String, // 'Aman' | 'Ada Temuan' | 'Butuh Tindak Lanjut'
    val coordinateLabel: String,
    val notes: String,
    val photoBase64: String? = null,
    val syncStatus: String = "Tersimpan Lokal"
)

data class SubmissionFeedback(
    val isSuccess: Boolean,
    val title: String,
    val message: String
)
