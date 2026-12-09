package com.example.data.util

import com.example.data.config.AttendanceConfig
import com.example.data.model.AttendanceLogEntry
import com.example.data.model.SheetEmployee
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import kotlin.math.abs

object CsvParser {

    fun parseEmployees(csvText: String): List<SheetEmployee> {
        val lines = csvText.lines().filter { it.trim().isNotEmpty() }
        if (lines.isEmpty()) return emptyList()

        val parsedLines = lines.map { parseCsvLine(it) }
        val header = parsedLines.firstOrNull() ?: return emptyList()
        val normHeader = header.map { normalizeKey(it) }

        // Check if header is Users sheet
        val idIdx = findColumn(normHeader, "idpegawai", "idpetugas", "iduser", "id", "username", "nik")
        val nameIdx = findColumn(normHeader, "nama", "namalengkap", "name", "fullname")
        val roleIdx = findColumn(normHeader, "role", "jabatan", "posisi")
        val shiftIdx = findColumn(normHeader, "shift", "defaultshift", "shiftkerja")
        val locIdx = findColumn(normHeader, "lokasiketerangan", "lokasikerja", "lokasi", "pos", "posjaga")
        val passIdx = findColumn(normHeader, "password", "pass", "pwd", "pin", "sandi")

        val employeeMap = mutableMapOf<String, EmployeeBuilder>()

        if (idIdx >= 0 && nameIdx >= 0 && !normHeader.contains("timestamp")) {
            // Direct Users sheet format
            for (row in parsedLines.drop(1)) {
                val id = row.getOrNull(idIdx)?.trim()?.uppercase() ?: continue
                if (id.isEmpty()) continue
                val name = row.getOrNull(nameIdx)?.trim()?.ifEmpty { id } ?: id
                val role = row.getOrNull(roleIdx)?.trim()?.ifEmpty { "Petugas" } ?: "Petugas"
                val shift = row.getOrNull(shiftIdx)?.trim()?.ifEmpty { "pagi" } ?: "pagi"
                val loc = row.getOrNull(locIdx)?.trim()?.ifEmpty { "Pos Masuk" } ?: "Pos Masuk"
                val pass = row.getOrNull(passIdx)?.trim()?.ifEmpty { null }

                employeeMap[id] = EmployeeBuilder(
                    id = id,
                    name = name,
                    role = role,
                    shift = shift,
                    location = loc,
                    password = pass,
                    count = 1
                )
            }
        } else {
            // Attendance log CSV format (e.g. absensi_sas.csv)
            for ((index, row) in parsedLines.withIndex()) {
                if (index == 0 || row.size < 4) continue
                val id = row.getOrNull(1)?.trim()?.uppercase() ?: continue
                if (id.isEmpty() || id == "ID PEGAWAI" || id == "ID") continue
                val name = row.getOrNull(2)?.trim() ?: id
                val role = row.getOrNull(3)?.trim()?.ifEmpty { "Petugas" } ?: "Petugas"
                val loc = row.getOrNull(5)?.trim() ?: ""
                val shiftRaw = row.getOrNull(12)?.trim()?.ifEmpty { row.getOrNull(14)?.trim() ?: "" } ?: ""
                val shift = AttendanceConfig.normalizeShiftId(shiftRaw).ifEmpty { "pagi" }

                val builder = employeeMap.getOrPut(id) {
                    EmployeeBuilder(
                        id = id,
                        name = name,
                        role = role,
                        shift = shift,
                        location = if (loc.isNotEmpty() && loc != "-") loc else "Pos Masuk",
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
                if (shift.isNotEmpty()) {
                    builder.shift = shift
                }
                if (loc.isNotEmpty() && loc != "-" && !loc.startsWith("Koreksi Admin", ignoreCase = true)) {
                    builder.location = loc
                }
            }
        }

        return employeeMap.values.map {
            SheetEmployee(
                idPegawai = it.id,
                nama = it.name,
                role = it.role,
                defaultShift = it.shift,
                defaultLocation = it.location,
                attendanceCount = it.count,
                password = it.password
            )
        }.sortedBy { it.idPegawai }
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
            val coord = row.getOrNull(9)?.trim() ?: ""
            val dist = row.getOrNull(10)?.trim()?.toDoubleOrNull() ?: 0.0
            val shift = row.getOrNull(12)?.trim()?.ifEmpty { row.getOrNull(14)?.trim() ?: "" } ?: ""

            // dateKey from timestamp (e.g. 9/28/2026 15:35:12)
            val parts = rawTimestamp.split(" ")
            val datePart = parts.getOrNull(0) ?: ""
            val timePart = parts.getOrNull(1) ?: ""

            logs.add(
                AttendanceLogEntry(
                    id = "log_$index",
                    dateKey = datePart,
                    timeLabel = timePart,
                    idPegawai = id,
                    nama = name,
                    role = role,
                    jenisAbsen = jenis,
                    shift = shift,
                    lokasiKeterangan = loc,
                    status = status,
                    koordinat = coord,
                    jarakMeter = dist,
                    isWithinRadius = dist <= AttendanceConfig.MAX_RADIUS_METER,
                    driveUrl = driveUrl
                )
            )
        }

        return logs.reversed() // most recent first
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
        var password: String? = null,
        var count: Int = 0
    )
}
