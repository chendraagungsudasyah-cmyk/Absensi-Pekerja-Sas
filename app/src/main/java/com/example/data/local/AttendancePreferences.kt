package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.config.AttendanceConfig
import com.example.data.model.*
import org.json.JSONArray
import org.json.JSONObject

class AttendancePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("absensi_sas_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_LOGGED_IN = "session_logged_in"
        private const val KEY_EMPLOYEE_ID = "session_employee_id"
        private const val KEY_EMPLOYEE_NAME = "session_employee_name"
        private const val KEY_EMPLOYEE_ROLE = "session_employee_role"
        private const val KEY_EMPLOYEE_SHIFT = "session_employee_shift"
        private const val KEY_EMPLOYEE_LOCATION = "session_employee_location"
        private const val KEY_EMPLOYEE_LOCATION_ID = "session_employee_location_id"
        private const val KEY_PROFILE_PHOTO = "session_profile_photo"

        private const val KEY_TARGET_LAT = "config_target_lat"
        private const val KEY_TARGET_LNG = "config_target_lng"
        private const val KEY_MAX_RADIUS = "config_max_radius"
        private const val KEY_GAS_URL = "config_gas_url"
        private const val KEY_SHEET_CSV_URL = "config_sheet_csv_url"
        private const val KEY_CUSTOM_OVERRIDE = "config_custom_override"

        private const val KEY_HISTORY_JSON = "history_json"
        private const val KEY_OVERTIME_JSON = "overtime_json"
        private const val KEY_LEAVE_JSON = "leave_json"
        private const val KEY_PATROL_JSON = "patrol_json"
        private const val KEY_EMPLOYEES_JSON = "cached_employees_json"
        private const val KEY_LOCATIONS_JSON = "cached_locations_json"
        private const val KEY_SHIFTS_JSON = "cached_shifts_json"
        private const val KEY_CSV_DB_SIGNATURE = "csv_database_signature"
        private const val KEY_SHIFT_CSV_SIGNATURE = "shift_csv_signature"
    }

    // Session
    var isLoggedIn: Boolean
        get() = prefs.getBoolean(KEY_LOGGED_IN, false)
        set(value) = prefs.edit().putBoolean(KEY_LOGGED_IN, value).apply()

    var employeeId: String
        get() = prefs.getString(KEY_EMPLOYEE_ID, "") ?: ""
        set(value) = prefs.edit().putString(KEY_EMPLOYEE_ID, value).apply()

    var employeeName: String
        get() = prefs.getString(KEY_EMPLOYEE_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_EMPLOYEE_NAME, value).apply()

    var employeeRole: String
        get() = prefs.getString(KEY_EMPLOYEE_ROLE, AttendanceConfig.roles[0]) ?: AttendanceConfig.roles[0]
        set(value) = prefs.edit().putString(KEY_EMPLOYEE_ROLE, value).apply()

    var employeeShift: String
        get() = prefs.getString(KEY_EMPLOYEE_SHIFT, AttendanceConfig.shifts[0]) ?: AttendanceConfig.shifts[0]
        set(value) = prefs.edit().putString(KEY_EMPLOYEE_SHIFT, value).apply()

    var employeeLocation: String
        get() = prefs.getString(KEY_EMPLOYEE_LOCATION, "") ?: ""
        set(value) = prefs.edit().putString(KEY_EMPLOYEE_LOCATION, value).apply()

    var employeeLocationId: String
        get() = prefs.getString(KEY_EMPLOYEE_LOCATION_ID, "") ?: ""
        set(value) = prefs.edit().putString(KEY_EMPLOYEE_LOCATION_ID, value).apply()

    var profilePhotoBase64: String?
        get() = prefs.getString(KEY_PROFILE_PHOTO, null)
        set(value) = prefs.edit().putString(KEY_PROFILE_PHOTO, value).apply()

    var csvDatabaseSignature: String
        get() = prefs.getString(KEY_CSV_DB_SIGNATURE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CSV_DB_SIGNATURE, value).apply()

    var shiftCsvSignature: String
        get() = prefs.getString(KEY_SHIFT_CSV_SIGNATURE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SHIFT_CSV_SIGNATURE, value).apply()

    fun saveProfilePhoto(employeeId: String, base64: String?) {
        val cleanId = employeeId.trim().uppercase()
        prefs.edit().apply {
            if (cleanId.isNotEmpty()) {
                val perUserKey = "user_profile_photo_$cleanId"
                if (base64.isNullOrBlank()) {
                    remove(perUserKey)
                } else {
                    putString(perUserKey, base64)
                }
            }
            if (base64.isNullOrBlank()) {
                remove(KEY_PROFILE_PHOTO)
            } else {
                putString(KEY_PROFILE_PHOTO, base64)
            }
        }.apply()
    }

    fun loadProfilePhoto(employeeId: String): String? {
        val cleanId = employeeId.trim().uppercase()
        if (cleanId.isNotEmpty()) {
            val perUser = prefs.getString("user_profile_photo_$cleanId", null)
            if (!perUser.isNullOrBlank()) return perUser
        }
        return profilePhotoBase64?.takeIf { it.isNotBlank() }
    }

    fun saveUserProfile(employeeId: String, name: String, role: String, location: String, locationId: String = "") {
        val cleanId = employeeId.trim().uppercase()
        if (cleanId.isNotEmpty()) {
            val obj = JSONObject().apply {
                put("name", name)
                put("role", role)
                put("location", location)
                put("locationId", locationId)
            }
            prefs.edit().putString("user_profile_$cleanId", obj.toString()).apply()
        }
        employeeName = name
        employeeRole = role
        employeeLocation = location
        if (locationId.isNotEmpty()) {
            employeeLocationId = locationId
        }
    }

    fun loadUserProfile(employeeId: String): Triple<String, String, String>? {
        val cleanId = employeeId.trim().uppercase()
        if (cleanId.isEmpty()) return null
        val raw = prefs.getString("user_profile_$cleanId", null) ?: return null
        return try {
            val obj = JSONObject(raw)
            Triple(
                obj.optString("name", ""),
                obj.optString("role", ""),
                obj.optString("location", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveLastMasukShift(employeeId: String, dateKey: String, shiftId: String) {
        val cleanId = employeeId.trim().uppercase()
        val cleanShift = shiftId.trim()
        if (cleanId.isEmpty() || cleanShift.isEmpty()) return
        val obj = JSONObject().apply {
            put("shift", cleanShift)
            put("dateKey", dateKey.trim())
            put("savedAt", System.currentTimeMillis())
        }
        prefs.edit()
            .putString("last_masuk_shift_$cleanId", obj.toString())
            .putString(KEY_EMPLOYEE_SHIFT, cleanShift)
            .apply()
    }

    fun loadLastMasukShift(employeeId: String, expectedDateKey: String? = null): Pair<String, String>? {
        val cleanId = employeeId.trim().uppercase()
        if (cleanId.isEmpty()) return null
        val raw = prefs.getString("last_masuk_shift_$cleanId", null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val shift = obj.optString("shift", "").trim()
            val dateKey = obj.optString("dateKey", "").trim()
            if (shift.isEmpty()) return null
            if (!expectedDateKey.isNullOrBlank() && dateKey.isNotEmpty() && dateKey != expectedDateKey.trim()) {
                return null
            }
            shift to dateKey
        } catch (_: Exception) {
            null
        }
    }

    fun clearSession() {
        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, false)
            .putString(KEY_EMPLOYEE_ID, "")
            .remove(KEY_PROFILE_PHOTO)
            .apply()
    }

    // Config
    fun loadServerConfig(): RuntimeServerConfig {
        val lat = prefs.getString(KEY_TARGET_LAT, null)?.toDoubleOrNull() ?: AttendanceConfig.TARGET_LAT
        val lng = prefs.getString(KEY_TARGET_LNG, null)?.toDoubleOrNull() ?: AttendanceConfig.TARGET_LNG
        val radius = prefs.getString(KEY_MAX_RADIUS, null)?.toDoubleOrNull() ?: AttendanceConfig.MAX_RADIUS_METER
        val gasUrl = prefs.getString(KEY_GAS_URL, null)?.ifEmpty { AttendanceConfig.GAS_WEB_APP_URL } ?: AttendanceConfig.GAS_WEB_APP_URL
        val csvUrl = prefs.getString(KEY_SHEET_CSV_URL, null)
            ?.ifBlank { AttendanceConfig.DEFAULT_GOOGLE_SHEET_CSV_URL }
            ?: AttendanceConfig.DEFAULT_GOOGLE_SHEET_CSV_URL
        val override = prefs.getBoolean(KEY_CUSTOM_OVERRIDE, false)

        return RuntimeServerConfig(
            targetLat = lat,
            targetLng = lng,
            maxRadiusMeter = radius,
            gasWebAppUrl = gasUrl,
            googleSheetCsvUrl = csvUrl,
            hasCustomLocationOverride = override
        )
    }

    fun saveServerConfig(config: RuntimeServerConfig) {
        val permanentCsvUrl = config.googleSheetCsvUrl.ifBlank { AttendanceConfig.DEFAULT_GOOGLE_SHEET_CSV_URL }
        prefs.edit()
            .putString(KEY_TARGET_LAT, config.targetLat.toString())
            .putString(KEY_TARGET_LNG, config.targetLng.toString())
            .putString(KEY_MAX_RADIUS, config.maxRadiusMeter.toString())
            .putString(KEY_GAS_URL, config.gasWebAppUrl)
            .putString(KEY_SHEET_CSV_URL, permanentCsvUrl)
            .putBoolean(KEY_CUSTOM_OVERRIDE, config.hasCustomLocationOverride)
            .apply()
    }

    fun resetServerConfig(): RuntimeServerConfig {
        prefs.edit()
            .remove(KEY_TARGET_LAT)
            .remove(KEY_TARGET_LNG)
            .remove(KEY_MAX_RADIUS)
            .remove(KEY_GAS_URL)
            .remove(KEY_SHEET_CSV_URL)
            .remove(KEY_CUSTOM_OVERRIDE)
            .apply()
        return loadServerConfig()
    }

    // Attendance History
    fun loadAttendanceHistory(): List<AttendanceLogEntry> {
        val raw = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        val list = mutableListOf<AttendanceLogEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    AttendanceLogEntry(
                        id = obj.optString("id"),
                        dateKey = obj.optString("dateKey"),
                        timeLabel = obj.optString("timeLabel"),
                        idPegawai = obj.optString("idPegawai"),
                        nama = obj.optString("nama"),
                        role = obj.optString("role"),
                        jenisAbsen = obj.optString("jenisAbsen"),
                        shift = obj.optString("shift"),
                        lokasiKeterangan = obj.optString("lokasiKeterangan"),
                        status = obj.optString("status", "Hadir"),
                        koordinat = obj.optString("koordinat"),
                        jarakMeter = obj.optDouble("jarakMeter", 0.0),
                        isWithinRadius = obj.optBoolean("isWithinRadius", false),
                        fileName = obj.optString("fileName"),
                        serverMessage = obj.optString("serverMessage"),
                        driveUrl = obj.optString("driveUrl")
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun saveAttendanceHistory(entry: AttendanceLogEntry): List<AttendanceLogEntry> {
        val current = loadAttendanceHistory().toMutableList()
        current.add(0, entry)
        val trimmed = if (current.size > 100) current.take(100) else current

        val arr = JSONArray()
        for (item in trimmed) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("dateKey", item.dateKey)
                put("timeLabel", item.timeLabel)
                put("idPegawai", item.idPegawai)
                put("nama", item.nama)
                put("role", item.role)
                put("jenisAbsen", item.jenisAbsen)
                put("shift", item.shift)
                put("lokasiKeterangan", item.lokasiKeterangan)
                put("status", item.status)
                put("koordinat", item.koordinat)
                put("jarakMeter", item.jarakMeter)
                put("isWithinRadius", item.isWithinRadius)
                put("fileName", item.fileName)
                put("serverMessage", item.serverMessage)
                put("driveUrl", item.driveUrl)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_HISTORY_JSON, arr.toString()).apply()
        return trimmed
    }

    // Overtime
    fun loadOvertimeEntries(): List<OvertimeEntry> {
        val raw = prefs.getString(KEY_OVERTIME_JSON, null) ?: return emptyList()
        val list = mutableListOf<OvertimeEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    OvertimeEntry(
                        id = obj.optString("id"),
                        dateKey = obj.optString("dateKey"),
                        startTime = obj.optString("startTime"),
                        endTime = obj.optString("endTime"),
                        durationMinutes = obj.optInt("durationMinutes"),
                        idPegawai = obj.optString("idPegawai"),
                        nama = obj.optString("nama"),
                        role = obj.optString("role"),
                        category = obj.optString("category"),
                        location = obj.optString("location"),
                        reason = obj.optString("reason"),
                        shift = obj.optString("shift"),
                        overtimeAction = obj.optString("overtimeAction"),
                        syncStatus = obj.optString("syncStatus"),
                        createdAtLabel = obj.optString("createdAtLabel"),
                        driveUrl = obj.optString("driveUrl"),
                        fileName = obj.optString("fileName")
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun saveOvertimeEntry(entry: OvertimeEntry): List<OvertimeEntry> {
        val current = loadOvertimeEntries().toMutableList()
        current.add(0, entry)
        saveOvertimeList(current)
        return current
    }

    fun deleteOvertimeEntry(id: String): List<OvertimeEntry> {
        val current = loadOvertimeEntries().filter { it.id != id }
        saveOvertimeList(current)
        return current
    }

    private fun saveOvertimeList(list: List<OvertimeEntry>) {
        val arr = JSONArray()
        for (item in list) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("dateKey", item.dateKey)
                put("startTime", item.startTime)
                put("endTime", item.endTime)
                put("durationMinutes", item.durationMinutes)
                put("idPegawai", item.idPegawai)
                put("nama", item.nama)
                put("role", item.role)
                put("category", item.category)
                put("location", item.location)
                put("reason", item.reason)
                put("shift", item.shift)
                put("overtimeAction", item.overtimeAction)
                put("syncStatus", item.syncStatus)
                put("createdAtLabel", item.createdAtLabel)
                put("driveUrl", item.driveUrl)
                put("fileName", item.fileName)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_OVERTIME_JSON, arr.toString()).apply()
    }

    // Leave
    fun loadLeaveRequests(): List<LeaveRequestEntry> {
        val raw = prefs.getString(KEY_LEAVE_JSON, null) ?: return emptyList()
        val list = mutableListOf<LeaveRequestEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    LeaveRequestEntry(
                        id = obj.optString("id"),
                        leaveType = obj.optString("leaveType"),
                        startDate = obj.optString("startDate"),
                        endDate = obj.optString("endDate"),
                        totalDays = obj.optInt("totalDays"),
                        idPegawai = obj.optString("idPegawai"),
                        nama = obj.optString("nama"),
                        role = obj.optString("role"),
                        replacementOfficer = obj.optString("replacementOfficer"),
                        emergencyContact = obj.optString("emergencyContact"),
                        reason = obj.optString("reason"),
                        approvalStatus = obj.optString("approvalStatus"),
                        syncStatus = obj.optString("syncStatus"),
                        createdAtLabel = obj.optString("createdAtLabel")
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun saveLeaveRequest(entry: LeaveRequestEntry): List<LeaveRequestEntry> {
        val current = loadLeaveRequests().toMutableList()
        current.add(0, entry)
        saveLeaveList(current)
        return current
    }

    fun deleteLeaveRequest(id: String): List<LeaveRequestEntry> {
        val current = loadLeaveRequests().filter { it.id != id }
        saveLeaveList(current)
        return current
    }

    private fun saveLeaveList(list: List<LeaveRequestEntry>) {
        val arr = JSONArray()
        for (item in list) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("leaveType", item.leaveType)
                put("startDate", item.startDate)
                put("endDate", item.endDate)
                put("totalDays", item.totalDays)
                put("idPegawai", item.idPegawai)
                put("nama", item.nama)
                put("role", item.role)
                put("replacementOfficer", item.replacementOfficer)
                put("emergencyContact", item.emergencyContact)
                put("reason", item.reason)
                put("approvalStatus", item.approvalStatus)
                put("syncStatus", item.syncStatus)
                put("createdAtLabel", item.createdAtLabel)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_LEAVE_JSON, arr.toString()).apply()
    }

    // Vehicle Patrol
    fun loadVehiclePatrols(): List<VehiclePatrolEntry> {
        val raw = prefs.getString(KEY_PATROL_JSON, null) ?: return emptyList()
        val list = mutableListOf<VehiclePatrolEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    VehiclePatrolEntry(
                        id = obj.optString("id"),
                        dateKey = obj.optString("dateKey"),
                        timeLabel = obj.optString("timeLabel"),
                        idPegawai = obj.optString("idPegawai"),
                        nama = obj.optString("nama"),
                        role = obj.optString("role"),
                        patrolArea = obj.optString("patrolArea"),
                        vehicleType = obj.optString("vehicleType"),
                        vehiclePlate = obj.optString("vehiclePlate"),
                        odometerKm = obj.optString("odometerKm"),
                        conditionStatus = obj.optString("conditionStatus"),
                        coordinateLabel = obj.optString("coordinateLabel"),
                        notes = obj.optString("notes"),
                        photoBase64 = obj.optString("photoBase64").ifEmpty { null },
                        syncStatus = obj.optString("syncStatus")
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun saveVehiclePatrol(entry: VehiclePatrolEntry): List<VehiclePatrolEntry> {
        val current = loadVehiclePatrols().toMutableList()
        current.add(0, entry)
        savePatrolList(current)
        return current
    }

    fun deleteVehiclePatrol(id: String): List<VehiclePatrolEntry> {
        val current = loadVehiclePatrols().filter { it.id != id }
        savePatrolList(current)
        return current
    }

    private fun savePatrolList(list: List<VehiclePatrolEntry>) {
        val arr = JSONArray()
        for (item in list) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("dateKey", item.dateKey)
                put("timeLabel", item.timeLabel)
                put("idPegawai", item.idPegawai)
                put("nama", item.nama)
                put("role", item.role)
                put("patrolArea", item.patrolArea)
                put("vehicleType", item.vehicleType)
                put("vehiclePlate", item.vehiclePlate)
                put("odometerKm", item.odometerKm)
                put("conditionStatus", item.conditionStatus)
                put("coordinateLabel", item.coordinateLabel)
                put("notes", item.notes)
                put("photoBase64", item.photoBase64 ?: "")
                put("syncStatus", item.syncStatus)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_PATROL_JSON, arr.toString()).apply()
    }

    // Cached Employees
    fun saveEmployees(employees: List<SheetEmployee>) {
        val arr = JSONArray()
        for (emp in employees) {
            val obj = JSONObject().apply {
                put("idPegawai", emp.idPegawai)
                put("nama", emp.nama)
                put("role", emp.role)
                put("defaultShift", emp.defaultShift)
                put("defaultLocation", emp.defaultLocation)
                put("idLokasi", emp.idLokasi)
                put("siteName", emp.siteName ?: "")
                if (emp.siteLatitude != null) put("siteLatitude", emp.siteLatitude)
                if (emp.siteLongitude != null) put("siteLongitude", emp.siteLongitude)
                if (emp.siteRadiusMeter != null) put("siteRadiusMeter", emp.siteRadiusMeter)
                put("attendanceCount", emp.attendanceCount)
                put("password", emp.password ?: "")
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_EMPLOYEES_JSON, arr.toString()).apply()
    }

    fun loadCachedEmployees(): List<SheetEmployee> {
        val raw = prefs.getString(KEY_EMPLOYEES_JSON, null) ?: return emptyList()
        val list = mutableListOf<SheetEmployee>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val siteLat = if (obj.has("siteLatitude")) obj.optDouble("siteLatitude") else null
                val siteLng = if (obj.has("siteLongitude")) obj.optDouble("siteLongitude") else null
                val siteRad = if (obj.has("siteRadiusMeter")) obj.optDouble("siteRadiusMeter") else null
                list.add(
                    SheetEmployee(
                        idPegawai = obj.optString("idPegawai"),
                        nama = obj.optString("nama"),
                        role = obj.optString("role"),
                        defaultShift = obj.optString("defaultShift"),
                        defaultLocation = obj.optString("defaultLocation"),
                        idLokasi = obj.optString("idLokasi"),
                        siteLatitude = siteLat,
                        siteLongitude = siteLng,
                        siteName = obj.optString("siteName").ifEmpty { null },
                        siteRadiusMeter = siteRad,
                        attendanceCount = obj.optInt("attendanceCount"),
                        password = obj.optString("password").ifEmpty { null }
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    // Cached Locations
    fun saveLocations(locations: List<SiteLocation>) {
        val arr = JSONArray()
        for (loc in locations) {
            val obj = JSONObject().apply {
                put("idLokasi", loc.idLokasi)
                put("namaLokasi", loc.namaLokasi)
                if (loc.latitude != null) put("latitude", loc.latitude)
                if (loc.longitude != null) put("longitude", loc.longitude)
                if (loc.radiusMeter != null) put("radiusMeter", loc.radiusMeter)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_LOCATIONS_JSON, arr.toString()).apply()
    }

    fun loadCachedLocations(): List<SiteLocation> {
        val raw = prefs.getString(KEY_LOCATIONS_JSON, null) ?: return emptyList()
        val list = mutableListOf<SiteLocation>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    SiteLocation(
                        idLokasi = obj.optString("idLokasi"),
                        namaLokasi = obj.optString("namaLokasi"),
                        latitude = if (obj.has("latitude")) obj.optDouble("latitude") else null,
                        longitude = if (obj.has("longitude")) obj.optDouble("longitude") else null,
                        radiusMeter = if (obj.has("radiusMeter")) obj.optDouble("radiusMeter") else null
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    // Cached Shift Schedules
    fun saveShiftSchedules(schedules: List<ShiftSchedule>) {
        val arr = JSONArray()
        for (item in schedules) {
            val obj = JSONObject().apply {
                put("idShift", item.idShift)
                put("namaShift", item.namaShift)
                put("jamMulai", item.jamMulai)
                put("jamSelesai", item.jamSelesai)
                put("status", item.status)
                put("isFleksibel", item.isFleksibel)
                put("locationIdsCsv", item.locationIds.joinToString(","))
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_SHIFTS_JSON, arr.toString()).apply()
    }

    fun loadCachedShiftSchedules(): List<ShiftSchedule> {
        val raw = prefs.getString(KEY_SHIFTS_JSON, null) ?: return emptyList()
        val list = mutableListOf<ShiftSchedule>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val idShift = obj.optString("idShift")
                val namaShift = obj.optString("namaShift")
                if (idShift.isNotBlank() && namaShift.isNotBlank()) {
                    list.add(
                        ShiftSchedule(
                            idShift = idShift,
                            namaShift = namaShift,
                            jamMulai = obj.optString("jamMulai"),
                            jamSelesai = obj.optString("jamSelesai"),
                            status = obj.optString("status", "Aktif"),
                            isFleksibel = obj.optBoolean("isFleksibel", false),
                            locationIds = obj.optString("locationIdsCsv")
                                .split(",")
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }
}
