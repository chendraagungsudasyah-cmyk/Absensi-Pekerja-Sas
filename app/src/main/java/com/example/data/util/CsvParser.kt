package com.example.data.util

import com.example.data.config.AttendanceConfig
import com.example.data.model.AttendanceLogEntry
import com.example.data.model.SheetEmployee
import com.example.data.model.ShiftSchedule
import com.example.data.model.SiteLocation
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

object CsvParser {

    fun parseLocations(rawText: String): List<SiteLocation> {
        val trimmed = rawText.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val jsonParsed = parseLocationsFromJson(trimmed)
            if (jsonParsed.isNotEmpty()) return jsonParsed
        }

        val lines = rawText.lines().filter { it.trim().isNotEmpty() }
        if (lines.size <= 1) return emptyList()

        val parsedLines = lines.map { parseCsvLine(it) }
        val header = parsedLines.firstOrNull() ?: return emptyList()
        val normHeader = header.map { normalizeKey(it) }

        // Prevent misidentifying Users or Absensi sheets as Lokasi sheet
        if (
            normHeader.contains("timestamp") ||
            findColumn(normHeader, "idpegawai", "idpetugas", "iduser", "role", "jabatan", "shift", "password") >= 0
        ) {
            return emptyList()
        }

        val idIdx = findColumn(
            normHeader,
            "idlokasi", "kodelokasi", "locationid", "siteid", "lokasiid", "idpos", "kodepos", "idsite", "kode", "id"
        )
        val nameIdx = findColumn(
            normHeader,
            "namalokasi", "sitename", "lokasikerja", "namapos", "namacabang", "namatempat", "lokasi", "pos", "nama", "name", "alamat", "keterangan"
        )
        if (idIdx < 0 || nameIdx < 0 || idIdx == nameIdx) return emptyList()

        val latIdx = findColumn(normHeader, "latitude", "lat", "sitelatitude")
        val lngIdx = findColumn(normHeader, "longitude", "lng", "lon", "sitelongitude")
        val radIdx = findColumn(normHeader, "radius", "radiusmeter", "maxradius", "siteradiusmeter")

        val result = mutableListOf<SiteLocation>()
        for (row in parsedLines.drop(1)) {
            val idLok = row.getOrNull(idIdx)?.trim() ?: continue
            val namaLok = row.getOrNull(nameIdx)?.trim() ?: continue
            if (idLok.isEmpty() || namaLok.isEmpty()) continue
            result.add(
                SiteLocation(
                    idLokasi = idLok,
                    namaLokasi = namaLok,
                    latitude = row.getOrNull(latIdx)?.trim()?.replace(",", ".")?.toDoubleOrNull(),
                    longitude = row.getOrNull(lngIdx)?.trim()?.replace(",", ".")?.toDoubleOrNull(),
                    radiusMeter = row.getOrNull(radIdx)?.trim()?.toDoubleOrNull()
                )
            )
        }
        return result.distinctBy { it.idLokasi.uppercase() }
    }

    private fun parseLocationsFromJson(rawJson: String): List<SiteLocation> {
        return try {
            val array = if (rawJson.startsWith("[")) {
                org.json.JSONArray(rawJson)
            } else {
                val obj = org.json.JSONObject(rawJson)
                obj.optJSONArray("data")
                    ?: obj.optJSONArray("locations")
                    ?: obj.optJSONArray("lokasi")
                    ?: obj.optJSONArray("rows")
                    ?: return emptyList()
            }
            val result = mutableListOf<SiteLocation>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val idLok = findJsonField(item, "idLokasi", "id_lokasi", "kodeLokasi", "kode_lokasi", "locationId", "siteId", "id").trim()
                val namaLok = findJsonField(item, "namaLokasi", "nama_lokasi", "siteName", "lokasiKerja", "nama", "name", "lokasi").trim()
                if (idLok.isNotEmpty() && namaLok.isNotEmpty()) {
                    result.add(
                        SiteLocation(
                            idLokasi = idLok,
                            namaLokasi = namaLok,
                            latitude = item.optString("latitude").ifEmpty { item.optString("lat") }.replace(",", ".").toDoubleOrNull(),
                            longitude = item.optString("longitude").ifEmpty { item.optString("lng") }.replace(",", ".").toDoubleOrNull(),
                            radiusMeter = item.optString("radius").ifEmpty { item.optString("radiusMeter") }.toDoubleOrNull()
                        )
                    )
                }
            }
            result.distinctBy { it.idLokasi.uppercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isShiftScheduleSheet(rawText: String): Boolean {
        val trimmed = rawText.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return trimmed.contains("idShift", ignoreCase = true) ||
                trimmed.contains("namaShift", ignoreCase = true)
        }
        val lines = rawText.lines().filter { it.trim().isNotEmpty() }
        if (lines.size <= 1) return false
        val normHeader = parseCsvLine(lines.first()).map { normalizeKey(it) }
        if (
            normHeader.contains("timestamp") ||
            findColumn(normHeader, "idpegawai", "idpetugas", "iduser", "jenisabsen", "password") >= 0
        ) {
            return false
        }
        val idIdx = findColumn(normHeader, "idshift", "kodeshift", "shiftid", "id")
        val nameIdx = findColumn(normHeader, "namashift", "namajadwal", "shift", "nama", "name")
        return idIdx >= 0 && nameIdx >= 0 && idIdx != nameIdx
    }

    fun parseShiftSchedules(rawText: String): List<ShiftSchedule> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val jsonParsed = parseShiftSchedulesFromJson(trimmed)
            if (jsonParsed.isNotEmpty()) return jsonParsed
        }

        val lines = rawText.lines().filter { it.trim().isNotEmpty() }
        if (lines.size <= 1) return emptyList()

        val parsedLines = lines.map { parseCsvLine(it) }
        val header = parsedLines.firstOrNull() ?: return emptyList()
        val normHeader = header.map { normalizeKey(it) }

        if (
            normHeader.contains("timestamp") ||
            findColumn(normHeader, "idpegawai", "idpetugas", "iduser", "jenisabsen", "password") >= 0
        ) {
            return emptyList()
        }

        val idIdx = findColumn(normHeader, "idshift", "kodeshift", "shiftid", "id")
        val nameIdx = findColumn(normHeader, "namashift", "namajadwal", "shift", "nama", "name")
        if (idIdx < 0 || nameIdx < 0 || idIdx == nameIdx) return emptyList()

        val startIdx = findColumn(normHeader, "jammulai", "mulai", "starttime", "masuk", "jammask")
        val endIdx = findColumn(normHeader, "jamselesai", "selesai", "endtime", "pulang", "jampulang")
        val statusIdx = findColumn(normHeader, "status", "statusaktif")
        val flexIdx = findColumn(normHeader, "fleksibel", "flexible", "bebasradius")
        val locIdx = findColumn(normHeader, "idlokasi", "kodelokasi", "locationid", "lokasi")

        val result = mutableListOf<ShiftSchedule>()
        for (row in parsedLines.drop(1)) {
            val idShift = row.getOrNull(idIdx)?.trim() ?: continue
            val namaShift = row.getOrNull(nameIdx)?.trim() ?: continue
            if (idShift.isEmpty() || namaShift.isEmpty()) continue
            val status = row.getOrNull(statusIdx)?.trim()?.ifEmpty { "Aktif" } ?: "Aktif"
            val flexRaw = row.getOrNull(flexIdx)?.trim()?.lowercase() ?: ""
            val isFlex = flexRaw in setOf("ya", "yes", "true", "1", "fleksibel")
            val locRaw = row.getOrNull(locIdx)?.trim() ?: ""
            val locIds = locRaw.split(",", ";")
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val schedule = ShiftSchedule(
                idShift = idShift,
                namaShift = namaShift,
                jamMulai = row.getOrNull(startIdx)?.trim() ?: "",
                jamSelesai = row.getOrNull(endIdx)?.trim() ?: "",
                status = status,
                isFleksibel = isFlex,
                locationIds = locIds
            )
            if (schedule.isActive) {
                result.add(schedule)
            }
        }
        return result.distinctBy { it.idShift.trim().lowercase() }
    }

    private fun parseShiftSchedulesFromJson(rawJson: String): List<ShiftSchedule> {
        return try {
            val array = if (rawJson.startsWith("[")) {
                org.json.JSONArray(rawJson)
            } else {
                val obj = org.json.JSONObject(rawJson)
                obj.optJSONArray("data")
                    ?: obj.optJSONArray("jadwal")
                    ?: obj.optJSONArray("jadwalShift")
                    ?: obj.optJSONArray("shifts")
                    ?: obj.optJSONArray("rows")
                    ?: return emptyList()
            }
            val result = mutableListOf<ShiftSchedule>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val idShift = findJsonField(item, "idShift", "id_shift", "kodeShift", "shiftId", "id").trim()
                val namaShift = findJsonField(item, "namaShift", "nama_shift", "namaJadwal", "nama", "name", "shift").trim()
                if (idShift.isNotEmpty() && namaShift.isNotEmpty()) {
                    val jamMulai = findJsonField(item, "jamMulai", "jam_mulai", "startTime", "mulai").trim()
                    val jamSelesai = findJsonField(item, "jamSelesai", "jam_selesai", "endTime", "selesai").trim()
                    val status = findJsonField(item, "status", "statusAktif").trim().ifEmpty { "Aktif" }
                    val flexRaw = findJsonField(item, "fleksibel", "flexible", "isFleksibel").trim().lowercase()
                    val isFlex = flexRaw in setOf("ya", "yes", "true", "1", "fleksibel")
                    val locRaw = findJsonField(item, "idLokasi", "id_lokasi", "locationId", "lokasi").trim()
                    val locIds = locRaw.split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }

                    val schedule = ShiftSchedule(
                        idShift = idShift,
                        namaShift = namaShift,
                        jamMulai = jamMulai,
                        jamSelesai = jamSelesai,
                        status = status,
                        isFleksibel = isFlex,
                        locationIds = locIds
                    )
                    if (schedule.isActive) {
                        result.add(schedule)
                    }
                }
            }
            result.distinctBy { it.idShift.trim().lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun inferShiftSchedulesFromDatabase(
        existingSchedules: List<ShiftSchedule>,
        logs: List<AttendanceLogEntry>,
        employees: List<SheetEmployee>
    ): List<ShiftSchedule> {
        val merged = linkedMapOf<String, ShiftSchedule>()
        existingSchedules.forEach { schedule ->
            if (schedule.isActive && schedule.idShift.isNotBlank()) {
                merged[schedule.idShift.trim().lowercase()] = schedule
            }
        }

        val dbShiftIds = (logs.map { it.shift } + employees.map { it.defaultShift })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }

        for (rawShift in dbShiftIds) {
            val key = rawShift.lowercase()
            if (!merged.containsKey(key)) {
                val startPair = AttendanceConfig.getShiftStartTime(rawShift)
                val startStr = startPair?.let { "%02d:%02d".format(it.first, it.second) } ?: ""
                val displayName = when (key) {
                    "pagi" -> "Shift Pagi"
                    "sore" -> "Shift Sore"
                    "malam" -> "Shift Malam"
                    "st1" -> "Shift ST1"
                    "st2" -> "Shift ST2"
                    "st3" -> "Shift ST3"
                    "shift0716" -> "Mobile 1"
                    "shift1019" -> "Mobile 2"
                    else -> rawShift
                }
                merged[key] = ShiftSchedule(
                    idShift = rawShift,
                    namaShift = displayName,
                    jamMulai = startStr,
                    jamSelesai = "",
                    status = "Aktif",
                    isFleksibel = rawShift.equals(AttendanceConfig.SHIFT_MOBILE, ignoreCase = true)
                )
            }
        }
        return merged.values.toList()
    }

    private fun findJsonField(obj: org.json.JSONObject, vararg keys: String): String {
        for (key in keys) {
            if (obj.has(key)) {
                val v = obj.optString(key, "")
                if (v.isNotEmpty() && !v.equals("null", ignoreCase = true)) return v
            }
        }
        val iter = obj.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            val norm = normalizeKey(k)
            if (keys.any { normalizeKey(it) == norm }) {
                val v = obj.optString(k, "")
                if (v.isNotEmpty() && !v.equals("null", ignoreCase = true)) return v
            }
        }
        return ""
    }

    fun isUsersSheet(csvText: String): Boolean {
        val trimmed = csvText.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return trimmed.contains("idPegawai", ignoreCase = true) ||
                trimmed.contains("id_pegawai", ignoreCase = true) ||
                trimmed.contains("idLokasi", ignoreCase = true)
        }
        val lines = csvText.lines().filter { it.trim().isNotEmpty() }
        if (lines.size <= 1) return false
        val normHeader = parseCsvLine(lines.first()).map { normalizeKey(it) }
        val idIdx = findColumn(normHeader, "idpegawai", "idpetugas", "iduser", "id", "username", "nik")
        val nameIdx = findColumn(normHeader, "nama", "namalengkap", "name", "fullname")
        return idIdx >= 0 && nameIdx >= 0 && !normHeader.contains("timestamp")
    }

    private fun normalizeLocationCode(raw: String): String {
        return raw.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
    }

    fun resolveEmployeeLocations(
        employees: List<SheetEmployee>,
        locations: List<SiteLocation>
    ): List<SheetEmployee> {
        if (locations.isEmpty()) return employees
        val byIdMap = locations.associateBy { it.idLokasi.trim().uppercase() }
        val byNormIdMap = locations.associateBy { normalizeLocationCode(it.idLokasi) }
        val byNameMap = locations.associateBy { it.namaLokasi.trim().uppercase() }
        return employees.map { emp ->
            val idKey = emp.idLokasi.trim().uppercase()
            val normIdKey = normalizeLocationCode(emp.idLokasi)
            val locKey = emp.defaultLocation.trim().uppercase()
            val normLocKey = normalizeLocationCode(emp.defaultLocation)
            val siteNameKey = emp.siteName?.trim()?.uppercase() ?: ""
            val matchedSite = byIdMap[idKey]
                ?: byNormIdMap[normIdKey]
                ?: byIdMap[locKey]
                ?: byNormIdMap[normLocKey]
                ?: byNameMap[siteNameKey]
                ?: byNameMap[locKey]
            if (matchedSite != null) {
                emp.copy(
                    idLokasi = emp.idLokasi.ifEmpty { matchedSite.idLokasi },
                    defaultLocation = matchedSite.namaLokasi,
                    siteName = matchedSite.namaLokasi,
                    siteLatitude = matchedSite.latitude ?: emp.siteLatitude,
                    siteLongitude = matchedSite.longitude ?: emp.siteLongitude,
                    siteRadiusMeter = matchedSite.radiusMeter ?: emp.siteRadiusMeter
                )
            } else {
                emp
            }
        }
    }

    fun parseEmployees(
        csvText: String,
        locations: List<SiteLocation> = emptyList()
    ): List<SheetEmployee> {
        val lines = csvText.lines().filter { it.trim().isNotEmpty() }
        if (lines.isEmpty()) return emptyList()

        val parsedLines = lines.map { parseCsvLine(it) }
        val header = parsedLines.firstOrNull() ?: return emptyList()
        val normHeader = header.map { normalizeKey(it) }
        val byIdMap = locations.associateBy { it.idLokasi.trim().uppercase() }
        val byNameMap = locations.associateBy { it.namaLokasi.trim().uppercase() }

        // Check if header is Users sheet
        val idIdx = findColumn(normHeader, "idpegawai", "idpetugas", "iduser", "id", "username", "nik")
        val nameIdx = findColumn(normHeader, "nama", "namalengkap", "name", "fullname")
        val roleIdx = findColumn(normHeader, "role", "jabatan", "posisi")
        val shiftIdx = findColumn(normHeader, "shift", "defaultshift", "shiftkerja")
        val idLokasiIdx = findColumn(
            normHeader,
            "idlokasi", "kodelokasi", "locationid", "siteid", "lokasiid",
            "idpos", "kodepos", "idsite", "kodesite"
        )
        val siteNameIdx = findColumn(normHeader, "namalokasi", "sitename", "namapos", "namacabang")
        val locIdx = findColumn(
            normHeader,
            "lokasiketerangan", "lokasikerja", "lokasi", "pos", "posjaga",
            "penempatan", "cabang", "site", "unit", "area"
        )
        val latIdx = findColumn(normHeader, "latitude", "lat", "sitelatitude")
        val lngIdx = findColumn(normHeader, "longitude", "lng", "lon", "sitelongitude")
        val radIdx = findColumn(normHeader, "radius", "radiusmeter", "siteradiusmeter", "maxradius")
        val passIdx = findColumn(normHeader, "password", "pass", "pwd", "pin", "sandi")
        val totalCutiIdx = findColumn(normHeader, "totalcuti", "jatahcuti", "kuotacuti", "cuti", "leavequota", "annualleave")
        val takenCutiIdx = findColumn(normHeader, "cutidiambil", "cutisudahdiambil", "sudahdiambil", "leavetaken", "takenleave")

        val employeeMap = mutableMapOf<String, EmployeeBuilder>()

        if (idIdx >= 0 && nameIdx >= 0 && !normHeader.contains("timestamp")) {
            // Direct Users sheet format
            for (row in parsedLines.drop(1)) {
                val id = row.getOrNull(idIdx)?.trim()?.uppercase() ?: continue
                if (id.isEmpty()) continue
                val name = row.getOrNull(nameIdx)?.trim()?.ifEmpty { id } ?: id
                val role = row.getOrNull(roleIdx)?.trim()?.ifEmpty { "Petugas" } ?: "Petugas"
                val shift = row.getOrNull(shiftIdx)?.trim()?.ifEmpty { "pagi" } ?: "pagi"
                val rawIdLokasi = row.getOrNull(idLokasiIdx)?.trim() ?: ""
                val explicitSiteName = row.getOrNull(siteNameIdx)?.trim() ?: ""
                val rawLoc = row.getOrNull(locIdx)?.trim() ?: ""

                val matchedSite = byIdMap[rawIdLokasi.uppercase()]
                    ?: byIdMap[rawLoc.uppercase()]
                    ?: byNameMap[explicitSiteName.uppercase()]
                    ?: byNameMap[rawLoc.uppercase()]

                val resolvedLocName = matchedSite?.namaLokasi?.ifEmpty { null }
                    ?: explicitSiteName.ifEmpty { null }
                    ?: rawLoc.ifEmpty { null }
                    ?: rawIdLokasi.ifEmpty { "" }

                val lat = row.getOrNull(latIdx)?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: matchedSite?.latitude
                val lng = row.getOrNull(lngIdx)?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: matchedSite?.longitude
                val rad = row.getOrNull(radIdx)?.trim()?.toDoubleOrNull() ?: matchedSite?.radiusMeter
                val pass = row.getOrNull(passIdx)?.trim()?.ifEmpty { null }
                val totalCuti = row.getOrNull(totalCutiIdx)?.trim()?.toIntOrNull()
                    ?: AttendanceConfig.DEFAULT_ANNUAL_LEAVE_QUOTA
                val takenCuti = row.getOrNull(takenCutiIdx)?.trim()?.toIntOrNull()

                employeeMap[id] = EmployeeBuilder(
                    id = id,
                    name = name,
                    role = role,
                    shift = shift,
                    location = resolvedLocName,
                    idLokasi = rawIdLokasi.ifEmpty { matchedSite?.idLokasi ?: "" },
                    siteName = resolvedLocName.ifEmpty { null },
                    siteLat = lat,
                    siteLng = lng,
                    siteRadius = rad,
                    password = pass,
                    annualLeaveQuota = totalCuti,
                    takenLeaveDays = takenCuti,
                    count = 1
                )
            }
        } else {
            // Attendance log CSV format (e.g. absensi_sas.csv)
            val knownShifts = setOf("pagi", "sore", "malam", "st1", "st2", "st3", "shift1019", "shift0716", "mobile")
            for ((index, row) in parsedLines.withIndex()) {
                if (index == 0 || row.size < 4) continue
                val id = row.getOrNull(1)?.trim()?.uppercase() ?: continue
                if (id.isEmpty() || id == "ID PEGAWAI" || id == "ID") continue
                val name = row.getOrNull(2)?.trim() ?: id
                val role = row.getOrNull(3)?.trim()?.ifEmpty { "Petugas" } ?: "Petugas"
                val loc = cleanAttendanceLocation(row.getOrNull(5)?.trim() ?: "")
                val shiftRaw = row.getOrNull(12)?.trim()?.ifEmpty { row.getOrNull(14)?.trim() ?: "" } ?: ""
                val shift = AttendanceConfig.normalizeShiftId(shiftRaw)
                val (_, latVal, lngVal, _) = extractCoordinateAndDistance(row)

                val builder = employeeMap.getOrPut(id) {
                    EmployeeBuilder(
                        id = id,
                        name = name,
                        role = role,
                        shift = if (shift.isNotEmpty()) shift else "pagi",
                        location = loc,
                        siteName = loc.ifEmpty { null },
                        siteLat = latVal,
                        siteLng = lngVal,
                        count = 0
                    )
                }
                builder.count++
                if (name.isNotEmpty() && name != id) {
                    builder.name = name
                }
                if (role.isNotEmpty()) {
                    builder.role = role
                }
                if (shift.isNotEmpty() && (shift.lowercase() in knownShifts || builder.shift.lowercase() !in knownShifts)) {
                    builder.shift = shift
                }
                if (loc.isNotEmpty()) {
                    builder.location = loc
                    builder.siteName = loc
                }
                if (latVal != null && lngVal != null) {
                    builder.siteLat = latVal
                    builder.siteLng = lngVal
                }
            }
        }

        return employeeMap.values.map {
            val fallbackLoc = it.location.ifEmpty {
                inferSiteAreaLabel(it.siteLat, it.siteLng)
            }
            SheetEmployee(
                idPegawai = it.id,
                nama = it.name,
                role = it.role,
                defaultShift = it.shift.ifEmpty { "pagi" },
                defaultLocation = fallbackLoc,
                idLokasi = it.idLokasi,
                siteLatitude = it.siteLat,
                siteLongitude = it.siteLng,
                siteName = it.siteName?.ifEmpty { null } ?: fallbackLoc.ifEmpty { null },
                siteRadiusMeter = it.siteRadius,
                attendanceCount = it.count,
                password = it.password,
                annualLeaveQuota = it.annualLeaveQuota,
                takenLeaveDaysFromSheet = it.takenLeaveDays
            )
        }.sortedBy { it.idPegawai }
    }

    fun inferLocationsFromEmployees(employees: List<SheetEmployee>): List<SiteLocation> {
        val seen = linkedMapOf<String, SiteLocation>()
        employees.forEachIndexed { idx, emp ->
            val siteName = emp.siteName?.trim()?.takeIf { it.isNotEmpty() }
                ?: emp.defaultLocation.trim().takeIf { it.isNotEmpty() }
                ?: return@forEachIndexed
            val key = siteName.lowercase()
            if (!seen.containsKey(key)) {
                val idLok = emp.idLokasi.trim().ifEmpty { "LOK${(seen.size + 1).toString().padStart(2, '0')}" }
                seen[key] = SiteLocation(
                    idLokasi = idLok,
                    namaLokasi = siteName,
                    latitude = emp.siteLatitude,
                    longitude = emp.siteLongitude,
                    radiusMeter = emp.siteRadiusMeter ?: AttendanceConfig.MAX_RADIUS_METER
                )
            }
        }
        return seen.values.toList()
    }

    fun parseAttendanceLogs(csvText: String): List<AttendanceLogEntry> {
        val lines = csvText.lines().filter { it.trim().isNotEmpty() }
        if (lines.size <= 1) return emptyList()

        val logs = mutableListOf<AttendanceLogEntry>()
        val parsedLines = lines.map { parseCsvLine(it) }

        for ((index, row) in parsedLines.withIndex()) {
            if (index == 0 || row.size < 6) continue
            val rawTimestamp = row.getOrNull(0)?.trim() ?: continue
            val id = row.getOrNull(1)?.trim()?.uppercase() ?: continue
            if (id.isEmpty() || id == "ID PEGAWAI") continue
            val name = row.getOrNull(2)?.trim() ?: id
            val role = row.getOrNull(3)?.trim() ?: "Petugas"
            val jenis = row.getOrNull(4)?.trim() ?: "Masuk"
            val loc = row.getOrNull(5)?.trim() ?: ""
            val status = row.getOrNull(6)?.trim() ?: "Hadir"
            val driveUrl = row.getOrNull(7)?.trim() ?: ""
            val (coord, _, _, dist) = extractCoordinateAndDistance(row)
            val shiftRaw = row.getOrNull(12)?.trim()?.ifEmpty { row.getOrNull(14)?.trim() ?: "" } ?: ""
            val shift = AttendanceConfig.normalizeShiftId(shiftRaw).ifEmpty { shiftRaw }

            val (dateKey, timeLabel) = parseDateAndTime(rawTimestamp)

            logs.add(
                AttendanceLogEntry(
                    id = "csv_${dateKey}_${timeLabel}_${id}_${jenis}_$index",
                    dateKey = dateKey,
                    timeLabel = timeLabel,
                    idPegawai = id,
                    nama = name,
                    role = role,
                    jenisAbsen = jenis,
                    shift = shift,
                    lokasiKeterangan = loc,
                    status = status,
                    koordinat = coord,
                    jarakMeter = dist,
                    isWithinRadius = dist <= AttendanceConfig.MAX_RADIUS_METER ||
                        AttendanceConfig.isRadiusExempt(role, shift),
                    driveUrl = driveUrl
                )
            )
        }

        return logs.sortedWith(
            compareByDescending<AttendanceLogEntry> { parseSortTimestamp(it.dateKey, it.timeLabel) }
        )
    }

    fun parseSortTimestamp(dateKey: String, timeLabel: String): Long {
        return try {
            val cleanDate = normalizeDateKey(dateKey)
            val dateParts = cleanDate.split("-")
            val timeParts = timeLabel.trim().split(":")
            if (dateParts.size == 3) {
                val cal = java.util.Calendar.getInstance()
                cal.set(
                    dateParts[0].toInt(),
                    (dateParts[1].toInt() - 1).coerceIn(0, 11),
                    dateParts[2].toInt().coerceIn(1, 31),
                    timeParts.getOrNull(0)?.toIntOrNull() ?: 0,
                    timeParts.getOrNull(1)?.toIntOrNull() ?: 0,
                    timeParts.getOrNull(2)?.toIntOrNull() ?: 0
                )
                cal.set(java.util.Calendar.MILLISECOND, 0)
                cal.timeInMillis
            } else {
                0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    private fun parseDateAndTime(rawTimestamp: String): Pair<String, String> {
        val parts = rawTimestamp.trim().split(Regex("\\s+"))
        val datePart = parts.getOrNull(0) ?: ""
        val timePart = parts.getOrNull(1) ?: ""
        return normalizeDateKey(datePart) to timePart
    }

    private fun normalizeDateKey(rawDate: String): String {
        val clean = rawDate.trim()
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(clean)) return clean
        val slashParts = clean.split("/")
        if (slashParts.size == 3) {
            val m = slashParts[0].toIntOrNull()
            val d = slashParts[1].toIntOrNull()
            val y = slashParts[2].toIntOrNull()
            if (m != null && d != null && y != null) {
                return "%04d-%02d-%02d".format(y, m, d)
            }
        }
        return clean
    }

    private fun cleanAttendanceLocation(raw: String): String {
        if (raw.isEmpty() || raw == "-" || raw.startsWith("Koreksi Admin", ignoreCase = true)) {
            return ""
        }
        return when (raw.trim().lowercase()) {
            "mo" -> "Management Office"
            "mobilea" -> "Mobile"
            else -> raw.trim()
        }
    }

    private fun inferSiteAreaLabel(lat: Double?, lng: Double?): String {
        if (lat == null || lng == null) return ""
        return when {
            lat < -7.0 && lng > 112.0 -> "Plaza BRI Surabaya"
            lat in -6.5..-6.0 && lng in 106.5..107.1 -> "Saspark Jakarta"
            else -> ""
        }
    }

    private data class ParsedCoordDist(
        val coord: String,
        val lat: Double?,
        val lng: Double?,
        val dist: Double
    )

    private fun extractCoordinateAndDistance(row: List<String>): ParsedCoordDist {
        val col9 = row.getOrNull(9)?.trim() ?: ""
        val col10 = row.getOrNull(10)?.trim() ?: ""
        val col11 = row.getOrNull(11)?.trim() ?: ""
        val col13 = row.getOrNull(13)?.trim() ?: ""

        if (col9.contains(",")) {
            val pieces = col9.split(",").map { it.trim() }
            val lat = pieces.getOrNull(0)?.toDoubleOrNull()
            val lng = pieces.getOrNull(1)?.toDoubleOrNull()
            val dist = col10.toDoubleOrNull() ?: col11.toDoubleOrNull() ?: col13.toDoubleOrNull() ?: 0.0
            return ParsedCoordDist(col9, lat, lng, dist)
        }

        val lat = col9.toDoubleOrNull()
        val lngCandidate = col10.toDoubleOrNull()
        val col11Num = col11.toDoubleOrNull()

        return if (lat != null && lngCandidate != null && (col11Num != null || kotlin.math.abs(lngCandidate) > 90.0)) {
            val coordStr = "$col9, $col10"
            val dist = col11Num ?: col13.toDoubleOrNull() ?: 0.0
            ParsedCoordDist(coordStr, lat, lngCandidate, dist)
        } else {
            val dist = lngCandidate ?: col11Num ?: col13.toDoubleOrNull() ?: 0.0
            ParsedCoordDist(col9, lat, null, dist)
        }
    }

    fun readStreamToString(inputStream: InputStream): String {
        return BufferedReader(InputStreamReader(inputStream)).use { it.readText() }
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    sb.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (c == ',' && !inQuotes) {
                result.add(sb.toString())
                sb.clear()
            } else {
                sb.append(c)
            }
            i++
        }
        result.add(sb.toString())
        return result
    }

    private fun normalizeKey(raw: String): String {
        return raw.replace("\uFEFF", "")
            .trim()
            .lowercase()
            .replace(Regex("[_\\s/-]+"), "")
    }

    private fun findColumn(headers: List<String>, vararg candidates: String): Int {
        for (cand in candidates) {
            val idx = headers.indexOf(cand)
            if (idx >= 0) return idx
        }
        return -1
    }

    private class EmployeeBuilder(
        val id: String,
        var name: String,
        var role: String,
        var shift: String,
        var location: String,
        var idLokasi: String = "",
        var siteName: String? = null,
        var siteLat: Double? = null,
        var siteLng: Double? = null,
        var siteRadius: Double? = null,
        var password: String? = null,
        var annualLeaveQuota: Int = AttendanceConfig.DEFAULT_ANNUAL_LEAVE_QUOTA,
        var takenLeaveDays: Int? = null,
        var count: Int = 0
    )
}
