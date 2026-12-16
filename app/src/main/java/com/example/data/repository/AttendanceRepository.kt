package com.example.data.repository

import android.content.Context
import com.example.data.config.AttendanceConfig
import com.example.data.local.AttendancePreferences
import com.example.data.local.db.AbsensiDao
import com.example.data.local.db.AbsensiDatabase
import com.example.data.local.db.AttendanceLogEntity
import com.example.data.local.db.EmployeeEntity
import com.example.data.local.db.ShiftScheduleEntity
import com.example.data.local.db.SiteLocationEntity
import com.example.data.location.LocationTracker
import com.example.data.model.*
import com.example.data.remote.GasAttendanceApi
import com.example.data.remote.GasSubmitResult
import com.example.data.util.CsvParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

class AttendanceRepository(
    private val context: Context,
    private val preferences: AttendancePreferences = AttendancePreferences(context),
    private val api: GasAttendanceApi = GasAttendanceApi(),
    private val locationTracker: LocationTracker = LocationTracker(context),
    private val database: AbsensiDatabase = AbsensiDatabase.getInstance(context)
) {
    private val dao: AbsensiDao = database.absensiDao()
    private val seedMutex = Mutex()

    private suspend fun ensureAssetDatabaseSeeded() = seedMutex.withLock {
        val defaultList = listOf(
            SheetEmployee("SAS001", "CHENDRA AGUNG SUDASYAH", "SPV", "shift1019", "Management Office", siteName = "Management Office", siteLatitude = -7.272780, siteLongitude = 112.741040),
            SheetEmployee("SAS002", "MEDITYA DWI R.", "Team Leader", "shift0716", "Manajemen office", siteName = "Manajemen office", siteLatitude = -7.272780, siteLongitude = 112.741040),
            SheetEmployee("SAS003", "DIAN SAPUTRA", "Petugas", "sore", "Pos masuk", siteName = "Pos masuk", siteLatitude = -7.272780, siteLongitude = 112.741040),
            SheetEmployee("SAS004", "SUSILO", "Petugas", "pagi", "Management room", siteName = "Management room", siteLatitude = -7.272780, siteLongitude = 112.741040),
            SheetEmployee("SAS005", "BHIMA ANANTA W.", "Petugas", "pagi", "Pos keluar plaza BRI", siteName = "Pos keluar plaza BRI", siteLatitude = -7.272780, siteLongitude = 112.741040)
        )

        val csvText = try {
            context.assets.open("absensi_sas.csv").use { stream ->
                CsvParser.readStreamToString(stream)
            }
        } catch (_: Exception) {
            ""
        }

        val shiftCsvText = try {
            context.assets.open("jadwal_shift.csv").use { stream ->
                CsvParser.readStreamToString(stream)
            }
        } catch (_: Exception) {
            ""
        }

        val currentSig = if (csvText.isNotEmpty()) "${csvText.length}:${csvText.hashCode()}" else ""
        val currentShiftSig = if (shiftCsvText.isNotEmpty()) "${shiftCsvText.length}:${shiftCsvText.hashCode()}" else ""
        val existingEmployees = dao.getAllEmployees()
        val existingLogCount = dao.countAttendanceLogs()
        val existingShifts = dao.getAllShiftSchedules()
        val needsReseed = (currentSig.isNotEmpty() && preferences.csvDatabaseSignature != currentSig) ||
            existingEmployees.isEmpty() ||
            existingLogCount == 0
        val needsShiftReseed = (currentShiftSig.isNotEmpty() && preferences.shiftCsvSignature != currentShiftSig) ||
            existingShifts.isEmpty()

        if (!needsReseed && !needsShiftReseed) return@withLock

        val parsedEmployees = if (csvText.isNotEmpty()) CsvParser.parseEmployees(csvText) else emptyList()
        val parsedLogs = if (csvText.isNotEmpty()) CsvParser.parseAttendanceLogs(csvText) else emptyList()
        val parsedShifts = if (shiftCsvText.isNotEmpty()) CsvParser.parseShiftSchedules(shiftCsvText) else emptyList()

        if (needsReseed) {
            val map = (if (parsedEmployees.isNotEmpty()) parsedEmployees else defaultList)
                .associateBy { it.idPegawai.uppercase() }
                .toMutableMap()
            for (def in defaultList) {
                if (!map.containsKey(def.idPegawai.uppercase())) {
                    map[def.idPegawai.uppercase()] = def
                }
            }

            var locations = dao.getAllLocations().map { it.toModel() }
                .ifEmpty { preferences.loadCachedLocations() }
            if (locations.isEmpty()) {
                locations = CsvParser.inferLocationsFromEmployees(map.values.toList())
            }
            if (locations.isNotEmpty()) {
                dao.replaceLocations(locations.map { SiteLocationEntity.fromModel(it) })
                preferences.saveLocations(locations)
            }

            val resolvedEmployees = CsvParser.resolveEmployeeLocations(
                map.values.sortedBy { it.idPegawai },
                locations
            )
            dao.replaceEmployees(resolvedEmployees.map { EmployeeEntity.fromModel(it) })
            preferences.saveEmployees(resolvedEmployees)

            // Preserve any user-submitted logs stored in SharedPreferences before migrating into Room
            val legacyLocalLogs = preferences.loadAttendanceHistory()
                .filter { !it.id.startsWith("csv_") && !it.id.startsWith("log_") || it.serverMessage.isNotBlank() }
            if (legacyLocalLogs.isNotEmpty()) {
                dao.insertAttendanceLogs(
                    legacyLocalLogs.map { log ->
                        AttendanceLogEntity.fromModel(
                            entry = log,
                            sortTimestamp = CsvParser.parseSortTimestamp(log.dateKey, log.timeLabel),
                            isUserSubmitted = true
                        )
                    }
                )
            }

            if (parsedLogs.isNotEmpty()) {
                dao.replaceSyncedAttendanceLogs(
                    parsedLogs.map { log ->
                        AttendanceLogEntity.fromModel(
                            entry = log,
                            sortTimestamp = CsvParser.parseSortTimestamp(log.dateKey, log.timeLabel),
                            isUserSubmitted = false
                        )
                    }
                )
            }

            if (currentSig.isNotEmpty()) {
                preferences.csvDatabaseSignature = currentSig
            }
        }

        if (needsShiftReseed || needsReseed) {
            val existingScheduleModels = dao.getAllShiftSchedules().map { it.toModel() }
                .ifEmpty { preferences.loadCachedShiftSchedules() }
            val currentLogs = parsedLogs.ifEmpty { dao.getAllAttendanceLogs().map { it.toModel() } }
            val currentEmps = parsedEmployees.ifEmpty { dao.getAllEmployees().map { it.toModel() } }
            val baseShifts = if (parsedShifts.isNotEmpty()) parsedShifts else existingScheduleModels
            val mergedShifts = CsvParser.inferShiftSchedulesFromDatabase(baseShifts, currentLogs, currentEmps)
            if (mergedShifts.isNotEmpty()) {
                dao.replaceShiftSchedules(mergedShifts.map { ShiftScheduleEntity.fromModel(it) })
                preferences.saveShiftSchedules(mergedShifts)
            }
            if (currentShiftSig.isNotEmpty()) {
                preferences.shiftCsvSignature = currentShiftSig
            }
        }
    }

    suspend fun loadInitialLocations(): List<SiteLocation> = withContext(Dispatchers.IO) {
        ensureAssetDatabaseSeeded()
        dao.getAllLocations().map { it.toModel() }
            .ifEmpty { preferences.loadCachedLocations() }
    }

    suspend fun loadInitialEmployees(): List<SheetEmployee> = withContext(Dispatchers.IO) {
        ensureAssetDatabaseSeeded()
        dao.getAllEmployees().map { it.toModel() }
    }

    suspend fun loadInitialAttendanceHistory(): List<AttendanceLogEntry> = withContext(Dispatchers.IO) {
        ensureAssetDatabaseSeeded()
        dao.getAllAttendanceLogs().map { it.toModel() }
    }

    suspend fun loadInitialShiftSchedules(): List<ShiftSchedule> = withContext(Dispatchers.IO) {
        ensureAssetDatabaseSeeded()
        val stored = dao.getAllShiftSchedules().map { it.toModel() }
            .ifEmpty { preferences.loadCachedShiftSchedules() }
        val logs = dao.getAllAttendanceLogs().map { it.toModel() }
        val emps = dao.getAllEmployees().map { it.toModel() }
        CsvParser.inferShiftSchedulesFromDatabase(stored, logs, emps)
    }

    suspend fun saveLocalAttendanceLog(entry: AttendanceLogEntry): List<AttendanceLogEntry> = withContext(Dispatchers.IO) {
        preferences.saveAttendanceHistory(entry)
        dao.insertAttendanceLog(
            AttendanceLogEntity.fromModel(
                entry = entry,
                sortTimestamp = System.currentTimeMillis(),
                isUserSubmitted = true
            )
        )
        dao.getAllAttendanceLogs().map { it.toModel() }
    }

    suspend fun importCsvIntoDatabase(csvText: String): Result<Triple<List<SheetEmployee>, List<SiteLocation>, List<AttendanceLogEntry>>> =
        withContext(Dispatchers.IO) {
            val cleanText = csvText.trim()
            if (cleanText.isEmpty()) {
                return@withContext Result.failure(Exception("File CSV kosong."))
            }

            var existingLocations = dao.getAllLocations().map { it.toModel() }
                .ifEmpty { preferences.loadCachedLocations() }
            if (CsvParser.isShiftScheduleSheet(cleanText)) {
                val parsedShifts = CsvParser.parseShiftSchedules(cleanText)
                if (parsedShifts.isNotEmpty()) {
                    val emps = dao.getAllEmployees().map { it.toModel() }
                    val logs = dao.getAllAttendanceLogs().map { it.toModel() }
                    val merged = CsvParser.inferShiftSchedulesFromDatabase(parsedShifts, logs, emps)
                    dao.replaceShiftSchedules(merged.map { ShiftScheduleEntity.fromModel(it) })
                    preferences.saveShiftSchedules(merged)
                    return@withContext Result.success(Triple(emps, existingLocations, logs))
                }
            }
            val parsedLocations = CsvParser.parseLocations(cleanText)
            if (parsedLocations.isNotEmpty()) {
                dao.replaceLocations(parsedLocations.map { SiteLocationEntity.fromModel(it) })
                preferences.saveLocations(parsedLocations)
                val emps = dao.getAllEmployees().map { it.toModel() }
                val logs = dao.getAllAttendanceLogs().map { it.toModel() }
                return@withContext Result.success(Triple(emps, parsedLocations, logs))
            }

            val parsedEmployees = CsvParser.parseEmployees(cleanText, existingLocations)
            val parsedLogs = if (!CsvParser.isUsersSheet(cleanText)) {
                CsvParser.parseAttendanceLogs(cleanText)
            } else {
                emptyList()
            }

            if (parsedEmployees.isEmpty() && parsedLogs.isEmpty()) {
                return@withContext Result.failure(Exception("Format file CSV tidak dikenali."))
            }

            if (existingLocations.isEmpty() && parsedEmployees.isNotEmpty()) {
                existingLocations = CsvParser.inferLocationsFromEmployees(parsedEmployees)
                if (existingLocations.isNotEmpty()) {
                    dao.replaceLocations(existingLocations.map { SiteLocationEntity.fromModel(it) })
                    preferences.saveLocations(existingLocations)
                }
            }

            val finalEmployees = if (parsedEmployees.isNotEmpty()) {
                val resolved = CsvParser.resolveEmployeeLocations(parsedEmployees, existingLocations)
                dao.replaceEmployees(resolved.map { EmployeeEntity.fromModel(it) })
                preferences.saveEmployees(resolved)
                resolved
            } else {
                dao.getAllEmployees().map { it.toModel() }
            }

            val finalLogs = if (parsedLogs.isNotEmpty()) {
                dao.replaceSyncedAttendanceLogs(
                    parsedLogs.map { log ->
                        AttendanceLogEntity.fromModel(
                            entry = log,
                            sortTimestamp = CsvParser.parseSortTimestamp(log.dateKey, log.timeLabel),
                            isUserSubmitted = false
                        )
                    }
                )
                dao.getAllAttendanceLogs().map { it.toModel() }
            } else {
                dao.getAllAttendanceLogs().map { it.toModel() }
            }

            Result.success(Triple(finalEmployees, existingLocations, finalLogs))
        }

    private suspend fun fetchLocationsOnline(csvUrl: String, gasUrl: String): List<SiteLocation> {
        val candidateUrls = AttendanceConfig.deriveLocationsSheetCsvUrls(csvUrl)
        for (locUrl in candidateUrls) {
            val res = api.fetchUrlText(locUrl)
            if (res.isSuccess) {
                val parsed = CsvParser.parseLocations(res.getOrThrow())
                if (parsed.isNotEmpty()) {
                    dao.replaceLocations(parsed.map { SiteLocationEntity.fromModel(it) })
                    preferences.saveLocations(parsed)
                    return parsed
                }
            }
        }

        val cleanGasUrl = AttendanceConfig.normalizeGasWebAppUrl(gasUrl)
        if (cleanGasUrl.isNotEmpty() && cleanGasUrl.startsWith("http")) {
            val gasCandidates = listOf(
                "$cleanGasUrl?action=getLokasi&sheet=Lokasi",
                "$cleanGasUrl?action=getLocations&sheet=Locations"
            )
            for (url in gasCandidates) {
                val res = api.fetchUrlText(url)
                if (res.isSuccess) {
                    val parsed = CsvParser.parseLocations(res.getOrThrow())
                    if (parsed.isNotEmpty()) {
                        dao.replaceLocations(parsed.map { SiteLocationEntity.fromModel(it) })
                        preferences.saveLocations(parsed)
                        return parsed
                    }
                }
            }
        }

        return dao.getAllLocations().map { it.toModel() }.ifEmpty { preferences.loadCachedLocations() }
    }

    suspend fun syncShiftSchedulesOnline(csvUrl: String, gasUrl: String): Result<List<ShiftSchedule>> = withContext(Dispatchers.IO) {
        ensureAssetDatabaseSeeded()
        val candidateUrls = AttendanceConfig.deriveShiftSchedulesSheetCsvUrls(csvUrl)
        for (shiftUrl in candidateUrls) {
            val res = api.fetchUrlText(shiftUrl)
            if (res.isSuccess) {
                val text = res.getOrThrow()
                if (CsvParser.isShiftScheduleSheet(text)) {
                    val parsed = CsvParser.parseShiftSchedules(text)
                    if (parsed.isNotEmpty()) {
                        val logs = dao.getAllAttendanceLogs().map { it.toModel() }
                        val emps = dao.getAllEmployees().map { it.toModel() }
                        val merged = CsvParser.inferShiftSchedulesFromDatabase(parsed, logs, emps)
                        dao.replaceShiftSchedules(merged.map { ShiftScheduleEntity.fromModel(it) })
                        preferences.saveShiftSchedules(merged)
                        return@withContext Result.success(merged)
                    }
                }
            }
        }

        val cleanGasUrl = AttendanceConfig.normalizeGasWebAppUrl(gasUrl)
        if (cleanGasUrl.isNotEmpty() && cleanGasUrl.startsWith("http")) {
            val gasCandidates = listOf(
                "$cleanGasUrl?action=getJadwalShift&sheet=Jadwal%20Shift",
                "$cleanGasUrl?action=getJadwal&sheet=Jadwal",
                "$cleanGasUrl?action=getShifts&sheet=Shift"
            )
            for (url in gasCandidates) {
                val res = api.fetchUrlText(url)
                if (res.isSuccess) {
                    val parsed = CsvParser.parseShiftSchedules(res.getOrThrow())
                    if (parsed.isNotEmpty()) {
                        val logs = dao.getAllAttendanceLogs().map { it.toModel() }
                        val emps = dao.getAllEmployees().map { it.toModel() }
                        val merged = CsvParser.inferShiftSchedulesFromDatabase(parsed, logs, emps)
                        dao.replaceShiftSchedules(merged.map { ShiftScheduleEntity.fromModel(it) })
                        preferences.saveShiftSchedules(merged)
                        return@withContext Result.success(merged)
                    }
                }
            }
        }

        val cached = loadInitialShiftSchedules()
        if (cached.isNotEmpty()) {
            Result.success(cached)
        } else {
            Result.failure(Exception("Gagal memuat jadwal shift dari server."))
        }
    }

    suspend fun syncEmployeesOnline(csvUrl: String, gasUrl: String): Result<List<SheetEmployee>> = withContext(Dispatchers.IO) {
        ensureAssetDatabaseSeeded()
        val locations = fetchLocationsOnline(csvUrl, gasUrl)
        val cleanCsvUrl = AttendanceConfig.normalizeGoogleSheetCsvUrl(csvUrl)

        if (cleanCsvUrl.isNotEmpty() && cleanCsvUrl.startsWith("http")) {
            val res = api.fetchUrlText(cleanCsvUrl)
            if (res.isSuccess) {
                val primaryText = res.getOrThrow()
                var employees = if (CsvParser.isUsersSheet(primaryText)) {
                    CsvParser.parseEmployees(primaryText, locations)
                } else {
                    emptyList()
                }

                // If primary URL wasn't a Users sheet (e.g. linked to Absensi), try candidate Users sheet tabs
                if (employees.isEmpty()) {
                    for (userUrl in AttendanceConfig.deriveUsersSheetCsvUrls(csvUrl)) {
                        if (userUrl.equals(cleanCsvUrl, ignoreCase = true)) continue
                        val usersRes = api.fetchUrlText(userUrl)
                        if (usersRes.isSuccess) {
                            val uText = usersRes.getOrThrow()
                            if (CsvParser.isUsersSheet(uText)) {
                                val usersParsed = CsvParser.parseEmployees(uText, locations)
                                if (usersParsed.isNotEmpty()) {
                                    employees = usersParsed
                                    break
                                }
                            }
                        }
                    }
                }

                // Fallback to parsing primary CSV (e.g. attendance log format)
                if (employees.isEmpty()) {
                    employees = CsvParser.parseEmployees(primaryText, locations)
                }

                if (employees.isNotEmpty()) {
                    val resolved = CsvParser.resolveEmployeeLocations(employees, locations)
                    dao.replaceEmployees(resolved.map { EmployeeEntity.fromModel(it) })
                    preferences.saveEmployees(resolved)
                    return@withContext Result.success(resolved)
                }
            }
        }

        val cleanGasUrl = AttendanceConfig.normalizeGasWebAppUrl(gasUrl)
        if (cleanGasUrl.isNotEmpty() && cleanGasUrl.startsWith("http")) {
            val res = api.fetchUrlText("$cleanGasUrl?action=getUsers&sheet=Users")
            if (res.isSuccess) {
                val employees = CsvParser.parseEmployees(res.getOrThrow(), locations)
                if (employees.isNotEmpty()) {
                    val resolved = CsvParser.resolveEmployeeLocations(employees, locations)
                    dao.replaceEmployees(resolved.map { EmployeeEntity.fromModel(it) })
                    preferences.saveEmployees(resolved)
                    return@withContext Result.success(resolved)
                }
            }
        }

        val localEmployees = dao.getAllEmployees().map { it.toModel() }
        if (cleanCsvUrl.isEmpty() && localEmployees.isNotEmpty()) {
            return@withContext Result.success(localEmployees)
        }

        Result.failure(Exception("Gagal menyinkronkan data Google Sheet."))
    }

    suspend fun refreshAttendanceFromServer(csvUrl: String): Result<List<AttendanceLogEntry>> = withContext(Dispatchers.IO) {
        ensureAssetDatabaseSeeded()
        val cleanCsvUrl = AttendanceConfig.normalizeGoogleSheetCsvUrl(csvUrl)
        if (cleanCsvUrl.isNotEmpty() && cleanCsvUrl.startsWith("http")) {
            val res = api.fetchUrlText(cleanCsvUrl)
            if (res.isSuccess) {
                val primaryText = res.getOrThrow()
                if (!CsvParser.isUsersSheet(primaryText)) {
                    val parsed = CsvParser.parseAttendanceLogs(primaryText)
                    if (parsed.isNotEmpty()) {
                        dao.replaceSyncedAttendanceLogs(
                            parsed.map { log ->
                                AttendanceLogEntity.fromModel(
                                    entry = log,
                                    sortTimestamp = CsvParser.parseSortTimestamp(log.dateKey, log.timeLabel),
                                    isUserSubmitted = false
                                )
                            }
                        )
                        return@withContext Result.success(dao.getAllAttendanceLogs().map { it.toModel() })
                    }
                }
            }
            for (absensiUrl in AttendanceConfig.deriveAbsensiSheetCsvUrls(csvUrl)) {
                val absRes = api.fetchUrlText(absensiUrl)
                if (absRes.isSuccess) {
                    val text = absRes.getOrThrow()
                    if (!CsvParser.isUsersSheet(text)) {
                        val parsed = CsvParser.parseAttendanceLogs(text)
                        if (parsed.isNotEmpty()) {
                            dao.replaceSyncedAttendanceLogs(
                                parsed.map { log ->
                                    AttendanceLogEntity.fromModel(
                                        entry = log,
                                        sortTimestamp = CsvParser.parseSortTimestamp(log.dateKey, log.timeLabel),
                                        isUserSubmitted = false
                                    )
                                }
                            )
                            return@withContext Result.success(dao.getAllAttendanceLogs().map { it.toModel() })
                        }
                    }
                }
            }
            return@withContext Result.failure(Exception("Gagal mengambil data dari server."))
        }

        Result.success(dao.getAllAttendanceLogs().map { it.toModel() })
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
