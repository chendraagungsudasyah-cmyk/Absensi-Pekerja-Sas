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
        get() = prefs.getString(KEY_EMPLOYEE_LOCATION, AttendanceConfig.guardPostPresets[0]) ?: AttendanceConfig.guardPostPresets[0]
        set(value) = prefs.edit().putString(KEY_EMPLOYEE_LOCATION, value).apply()

    var profilePhotoBase64: String?
        get() = prefs.getString(KEY_PROFILE_PHOTO, null)
        set(value) = prefs.edit().putString(KEY_PROFILE_PHOTO, value).apply()

    fun clearSession() {
        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, false)
            .putString(KEY_EMPLOYEE_ID, "")
            .apply()
    }

    // Config
    fun loadServerConfig(): RuntimeServerConfig {
        val lat = prefs.getString(KEY_TARGET_LAT, null)?.toDoubleOrNull() ?: AttendanceConfig.TARGET_LAT
        val lng = prefs.getString(KEY_TARGET_LNG, null)?.toDoubleOrNull() ?: AttendanceConfig.TARGET_LNG
        val radius = prefs.getString(KEY_MAX_RADIUS, null)?.toDoubleOrNull() ?: AttendanceConfig.MAX_RADIUS_METER
        val gasUrl = prefs.getString(KEY_GAS_URL, null)?.ifEmpty { AttendanceConfig.GAS_WEB_APP_URL } ?: AttendanceConfig.GAS_WEB_APP_URL
        val csvUrl = prefs.getString(KEY_SHEET_CSV_URL, "") ?: ""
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
        prefs.edit()
            .putString(KEY_TARGET_LAT, config.targetLat.toString())
            .putString(KEY_TARGET_LNG, config.targetLng.toString())
            .putString(KEY_MAX_RADIUS, config.maxRadiusMeter.toString())
            .putString(KEY_GAS_URL, config.gasWebAppUrl)
            .putString(KEY_SHEET_CSV_URL, config.googleSheetCsvUrl)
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
                list.add(
                    SheetEmployee(
                        idPegawai = obj.optString("idPegawai"),
                        nama = obj.optString("nama"),
                        role = obj.optString("role"),
                        defaultShift = obj.optString("defaultShift"),
                        defaultLocation = obj.optString("defaultLocation"),
                        attendanceCount = obj.optInt("attendanceCount"),
                        password = obj.optString("password").ifEmpty { null }
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }
}
