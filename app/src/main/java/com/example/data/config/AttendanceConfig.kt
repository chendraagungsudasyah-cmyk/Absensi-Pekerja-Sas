package com.example.data.config

object AttendanceConfig {
    const val TARGET_LAT = -7.272780
    const val TARGET_LNG = 112.741040
    const val MAX_RADIUS_METER = 100.0
    const val GAS_DEPLOYMENT_ID = "AKfycby_f5s1Pc8Wdy1mWB45zweYKk7QTm3hylYblNniaaNRLu-YdwUv-61OYDQkcP3HXnHd"
    const val GAS_WEB_APP_URL = "https://script.google.com/macros/s/$GAS_DEPLOYMENT_ID/exec"
    const val DEFAULT_SPREADSHEET_ID = "1QvGqORvwZMhVD_jKPe4-JcemvmHRJFOtsQIWoP5lcCY"
    const val DEFAULT_GOOGLE_SHEET_CSV_URL = "https://docs.google.com/spreadsheets/d/1QvGqORvwZMhVD_jKPe4-JcemvmHRJFOtsQIWoP5lcCY/gviz/tq?tqx=out:csv&sheet=Users"
    const val OVERTIME_DRIVE_FOLDER_ID = "19Eng_-V0tmB4KG5mLh1TlVv2yRvJMQUw"
    const val OVERTIME_DRIVE_FOLDER_URL = "https://drive.google.com/drive/folders/19Eng_-V0tmB4KG5mLh1TlVv2yRvJMQUw?usp=drive_link"
    const val ATTENDANCE_DRIVE_FOLDER_ID = "19Eng_-V0tmB4KG5mLh1TlVv2yRvJMQUw"
    const val ATTENDANCE_DRIVE_FOLDER_URL = "https://drive.google.com/drive/folders/19Eng_-V0tmB4KG5mLh1TlVv2yRvJMQUw?usp=sharing"

    const val SHIFT_MOBILE = "Mobile"
    const val NIGHT_SHIFT_START_HOUR = 22
    const val NIGHT_SHIFT_START_MINUTE = 0
    const val CROSS_DAY_CARD_CUTOFF_HOURS_BEFORE_WORK = 2
    const val DEFAULT_ANNUAL_LEAVE_QUOTA = 12

    val roles = listOf("Petugas", "Team Leader", "SPV", "Koordinator", "Admin")
    val attendanceTypes = listOf("Masuk", "Pulang")
    val shifts = listOf(
        "pagi",
        "sore",
        "malam",
        "st1",
        "st2",
        "st3",
        "shift1019",
        "shift0716"
    )

    val guardPostPresets = listOf(
        "Management Office",
        "Besmen",
        "Mobile"
    )

    val overtimeCategories = listOf(
        "Lembur",
        "Lembur Padel",
        "Lembur Wedding",
        "Lembur Penebalan",
        "Tuker Jaga"
    )

    val overtimeLocations = listOf(
        "Management Office",
        "Parking Building",
        "Posko",
        "Mobile"
    )

    val patrolAreas = listOf(
        "Area Parkir Mobil",
        "Area Parkir Motor",
        "Besmen B1 / B2",
        "Perimeter Luar",
        "Area Operasional"
    )

    val vehicleTypes = listOf(
        "Motor Patroli",
        "Mobil Patroli",
        "Sepeda Listrik",
        "Patroli Area Kendaraan"
    )

    val leaveTypes = listOf(
        "Cuti Tahunan",
        "Cuti Sakit",
        "Izin Keperluan Khusus",
        "Cuti Penting / Keluarga"
    )

    fun isSupervisorRole(role: String): Boolean {
        val clean = role.trim().lowercase()
        return clean == "spv" || clean == "supervisor"
    }

    fun isSpvOnlyShiftId(shiftId: String): Boolean {
        val clean = shiftId.trim().lowercase()
        return clean == "shift0716" || clean == "shift 07-16" || clean == "07-16"
    }

    fun normalizeShiftId(raw: String): String {
        val clean = raw.trim().lowercase()
        return when (clean) {
            "pagi" -> "pagi"
            "sore" -> "sore"
            "malam" -> "malam"
            "shift0716", "shift 07-16", "shift 07-16 (spv)", "07-16" -> "shift0716"
            "shift1019", "shift 10-19", "10-19" -> "shift1019"
            "st1", "st 1" -> "st1"
            "st2", "st 2" -> "st2"
            "st3", "st 3" -> "st3"
            "mobile", "mobile (bebas radius)" -> SHIFT_MOBILE
            else -> clean
        }
    }

    fun getShiftStartTime(shiftId: String): Pair<Int, Int>? {
        return when (normalizeShiftId(shiftId)) {
            "pagi", "st1", "jdwmuqlenmz" -> 6 to 0
            "shift0716", "st3", "jdwmwa3y7a1" -> 7 to 0
            "shift1019" -> 10 to 0
            "st2", "jdwmuxmvl13" -> 12 to 0
            "sore" -> 14 to 0
            "jdwmuqlepsj" -> 18 to 0
            "malam" -> NIGHT_SHIFT_START_HOUR to NIGHT_SHIFT_START_MINUTE
            else -> null
        }
    }

    fun shiftsForRole(role: String): List<String> {
        val isSpv = isSupervisorRole(role)
        val base = shifts.filter { isSpv || !isSpvOnlyShiftId(it) }
        return if (isSpv) base + listOf(SHIFT_MOBILE) else base
    }

    fun isRadiusExempt(role: String, shift: String): Boolean {
        return isSupervisorRole(role) && shift.trim().equals(SHIFT_MOBILE, ignoreCase = true)
    }

    fun isShiftRadiusExempt(
        role: String,
        shift: String,
        schedule: com.example.data.model.ShiftSchedule? = null
    ): Boolean {
        return isRadiusExempt(role, shift) || schedule?.isFleksibel == true
    }

    fun normalizeGasWebAppUrl(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            return clean
        }
        val bareId = clean.trim('/')
        if (!bareId.contains('/') && !bareId.contains(' ')) {
            return "https://script.google.com/macros/s/$bareId/exec"
        }
        return clean
    }

    fun extractSpreadsheetId(raw: String): String? {
        val clean = raw.trim()
        val regex = Regex("docs\\.google\\.com/spreadsheets/d/(?!e/)([a-zA-Z0-9_-]+)")
        val urlMatch = regex.find(clean)?.groupValues?.getOrNull(1)
        if (urlMatch != null) return urlMatch
        if (!clean.contains('/') && !clean.contains(' ') && Regex("^[a-zA-Z0-9_-]{10,}$").matches(clean)) {
            return clean
        }
        return null
    }

    fun deriveUsersSheetCsvUrl(raw: String): String? {
        val sheetId = extractSpreadsheetId(raw) ?: return null
        return "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Users"
    }

    fun deriveUsersSheetCsvUrls(raw: String): List<String> {
        val sheetId = extractSpreadsheetId(raw) ?: return emptyList()
        return listOf(
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Users",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=User",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Petugas",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Pegawai",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Data%20Petugas",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Data%20Users",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Karyawan"
        )
    }

    fun deriveLocationsSheetCsvUrls(raw: String): List<String> {
        val sheetId = extractSpreadsheetId(raw) ?: return emptyList()
        return listOf(
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Lokasi%20Kerja",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Lokasi",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Master%20Lokasi",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Data%20Lokasi",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Locations",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Sites",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Pos"
        )
    }

    fun deriveShiftSchedulesSheetCsvUrls(raw: String): List<String> {
        val sheetId = extractSpreadsheetId(raw) ?: return emptyList()
        return listOf(
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Jadwal%20Shift",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=JadwalShift",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Jadwal",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Master%20Shift",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Shift",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Shifts"
        )
    }

    fun deriveAbsensiSheetCsvUrls(raw: String): List<String> {
        val sheetId = extractSpreadsheetId(raw) ?: return emptyList()
        return listOf(
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Absensi",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Absen",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Sheet1"
        )
    }

    fun normalizeGoogleSheetCsvUrl(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        val lower = clean.lowercase()
        if (lower.contains("/export") || lower.contains("/gviz/tq") || lower.contains("output=csv") || lower.contains("/pub?")) {
            return clean
        }
        val sheetId = extractSpreadsheetId(clean)
        if (sheetId != null) {
            val gidMatch = Regex("[?#&]gid=([0-9]+)").find(clean)
            val explicitGid = gidMatch?.groupValues?.get(1)
            if (explicitGid != null && explicitGid != "0") {
                return "https://docs.google.com/spreadsheets/d/$sheetId/export?format=csv&gid=$explicitGid"
            }
            return "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Users"
        }
        return clean
    }
}
