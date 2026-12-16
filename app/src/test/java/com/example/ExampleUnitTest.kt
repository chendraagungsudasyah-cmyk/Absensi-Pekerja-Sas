package com.example

import com.example.data.config.AttendanceConfig
import com.example.data.model.AttendanceLogEntry
import com.example.data.model.LeaveQuotaSummary
import com.example.data.model.LeaveRequestEntry
import com.example.data.model.SheetEmployee
import com.example.data.util.AttendanceSessionResolver
import com.example.data.util.CsvParser
import com.example.data.util.Haversine
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

class ExampleUnitTest {
    @Test
    fun testHaversineDistance_samePoint_isZero() {
        val dist = Haversine.distanceMeters(-7.272780, 112.741040, -7.272780, 112.741040)
        assertEquals(0.0, dist, 0.1)
    }

    @Test
    fun testHaversineDistance_surabayaSite() {
        val dist = Haversine.distanceMeters(-7.272780, 112.741040, -7.2728267, 112.7409837)
        assertTrue("Distance should be within 20m", dist < 20.0)
    }

    @Test
    fun testHaversineFormat() {
        assertEquals("25 m", Haversine.formatDistance(24.8))
        assertEquals("1.5 km", Haversine.formatDistance(1500.0))
    }

    @Test
    fun testAttendanceConfig_normalizeShift() {
        assertEquals("pagi", AttendanceConfig.normalizeShiftId("PAGI"))
        assertEquals("sore", AttendanceConfig.normalizeShiftId("Sore"))
        assertEquals("shift0716", AttendanceConfig.normalizeShiftId("shift 07-16"))
        assertEquals("Mobile", AttendanceConfig.normalizeShiftId("mobile (bebas radius)"))
    }

    @Test
    fun testAttendanceConfig_radiusExemption() {
        assertTrue(AttendanceConfig.isRadiusExempt("SPV", "Mobile"))
        assertTrue(AttendanceConfig.isRadiusExempt("Supervisor", "Mobile"))
        assertFalse(AttendanceConfig.isRadiusExempt("Petugas", "Mobile"))
        assertFalse(AttendanceConfig.isRadiusExempt("SPV", "pagi"))
    }

    @Test
    fun testAttendanceConfig_bareSpreadsheetId() {
        assertEquals("1QvGqORvwZMhVD_jKPe4-JcemvmHRJFOtsQIWoP5lcCY", AttendanceConfig.DEFAULT_SPREADSHEET_ID)
        assertEquals(
            "https://docs.google.com/spreadsheets/d/1QvGqORvwZMhVD_jKPe4-JcemvmHRJFOtsQIWoP5lcCY/gviz/tq?tqx=out:csv&sheet=Users",
            com.example.data.model.RuntimeServerConfig().googleSheetCsvUrl
        )
        val normalized = AttendanceConfig.normalizeGoogleSheetCsvUrl("1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789")
        assertEquals(
            "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/gviz/tq?tqx=out:csv&sheet=Users",
            normalized
        )
    }

    @Test
    fun testCsvParser_parseEmployeesAndLogs_absensiSasFormat() {
        val sampleCsv = """
            Timestamp,ID Pegawai,Nama,Role,Jenis Absen,Lokasi/Keterangan,Status,URL Foto Drive,Diedit Oleh,Koordinat,Jarak (m),Latitude,Shift,Jarak dari Titik (m),Shift
            9/28/2026 15:35:12,SAS004,SUSILO,Petugas,Masuk,Pos Keluar P2,Hadir,,,,,-7.2728267,112.7409837,9,pagi,,
            12/9/2026 18:58:06,SAS001,CHENDRA AGUNG SUDASYAH,SPV,Pulang,-,Hadir,https://drive.google.com/file/d/1UjPsyZT7dQB9ZxSi1leSztS-ifAvbzbF/view?usp=drivesdk,,-7.2727536,112.7409855,12,shift1019,,
            12/9/2026 16:49:08,SAS002,MEDITYA DWI R.,Team Leader,Pulang,-,Hadir,https://drive.google.com/file/d/1AhjdUxPc5ptUbvxBw5ZxsgrrIUygde1j/view?usp=drivesdk,,-7.272644542,112.7410139,18,jdwmwa3y7a1,,
        """.trimIndent()

        val employees = CsvParser.parseEmployees(sampleCsv)
        assertEquals(3, employees.size)
        val sas001 = employees.first { it.idPegawai == "SAS001" }
        assertEquals("SPV", sas001.role)
        assertEquals("shift1019", sas001.defaultShift)
        assertEquals(-7.2727536, sas001.siteLatitude!!, 0.0001)
        assertEquals(112.7409855, sas001.siteLongitude!!, 0.0001)

        val logs = CsvParser.parseAttendanceLogs(sampleCsv)
        assertEquals(3, logs.size)
        assertEquals("2026-12-09", logs[0].dateKey)
        assertEquals("18:58:06", logs[0].timeLabel)
        assertEquals(12.0, logs[0].jarakMeter, 0.1)
        assertTrue(logs[0].isWithinRadius)
        assertEquals("-7.2727536, 112.7409855", logs[0].koordinat)
    }

    @Test
    fun testCsvParser_parseLocationsAndResolveEmployees() {
        val locationsCsv = """
            ID Lokasi,Nama Lokasi,Latitude,Longitude,Radius
            LOK01,Management Office,-7.272780,112.741040,100
            LOK02,Pos Keluar Plaza BRI,-7.273100,112.741800,120
        """.trimIndent()

        val usersCsv = """
            ID Pegawai,Nama,Role,ID Lokasi,Shift
            SAS001,CHENDRA AGUNG SUDASYAH,SPV,LOK01,shift1019
            SAS005,BHIMA ANANTA W.,Petugas,LOK02,malam
        """.trimIndent()

        val locations = CsvParser.parseLocations(locationsCsv)
        assertEquals(2, locations.size)
        assertEquals("Management Office", locations[0].namaLokasi)

        val employees = CsvParser.parseEmployees(usersCsv, locations)
        assertEquals(2, employees.size)
        assertEquals("LOK01", employees[0].idLokasi)
        assertEquals("Management Office", employees[0].siteName)
        assertEquals("Management Office", employees[0].defaultLocation)
        assertEquals("LOK02", employees[1].idLokasi)
        assertEquals("Pos Keluar Plaza BRI", employees[1].siteName)
    }

    @Test
    fun testBundledAbsensiSasCsv_parsesAllEmployeesAndLogs() {
        val candidates = listOf(
            File("src/main/assets/absensi_sas.csv"),
            File("app/src/main/assets/absensi_sas.csv")
        )
        val csvFile = candidates.firstOrNull { it.exists() }
        assertNotNull("absensi_sas.csv asset must exist", csvFile)

        val csvText = csvFile!!.readText()
        val employees = CsvParser.parseEmployees(csvText)
        val locations = CsvParser.inferLocationsFromEmployees(employees)
        val logs = CsvParser.parseAttendanceLogs(csvText)

        assertEquals(11, employees.size)
        assertEquals("SAS001", employees.first().idPegawai)
        assertEquals("SPV", employees.first().role)
        assertEquals("SAS011", employees.last().idPegawai)
        assertTrue(locations.isNotEmpty())
        assertTrue("Expected >= 1000 attendance logs", logs.size >= 1000)
        assertEquals("2026-12-15", logs.first().dateKey)
        assertEquals("SAS001", logs.first().idPegawai)
    }

    @Test
    fun testPerUserLocationRadiusResolution_checksRespectiveRadius() {
        val locationsCsv = """
            ID Lokasi,Nama Lokasi,Latitude,Longitude,Radius
            LOK01,Pos Masuk,-7.272780,112.741040,50
            LOK02,Pos Keluar Plaza BRI,-7.273100,112.741800,150
        """.trimIndent()

        val usersCsv = """
            ID Pegawai,Nama,Role,ID Lokasi,Shift
            SAS003,DIAN SAPUTRA,Petugas,LOK01,sore
            SAS005,BHIMA ANANTA W.,Petugas,LOK02,malam
        """.trimIndent()

        val locations = CsvParser.parseLocations(locationsCsv)
        val employees = CsvParser.parseEmployees(usersCsv, locations)

        val userA = employees.first { it.idPegawai == "SAS003" }
        val userB = employees.first { it.idPegawai == "SAS005" }

        assertEquals(50.0, userA.siteRadiusMeter ?: 0.0, 0.1)
        assertEquals(150.0, userB.siteRadiusMeter ?: 0.0, 0.1)

        // Point ~80m away from LOK01 and ~45m away from LOK02
        val currentLat = -7.273100
        val currentLng = 112.741400
        val distA = Haversine.distanceMeters(currentLat, currentLng, userA.siteLatitude!!, userA.siteLongitude!!)
        val distB = Haversine.distanceMeters(currentLat, currentLng, userB.siteLatitude!!, userB.siteLongitude!!)

        assertFalse("User A (50m radius) should be outside radius", distA <= userA.siteRadiusMeter!!)
        assertTrue("User B (150m radius) should be within radius", distB <= userB.siteRadiusMeter!!)
    }

    private fun createLog(
        id: String,
        dateKey: String,
        timeLabel: String,
        jenisAbsen: String,
        shift: String = "malam"
    ) = AttendanceLogEntry(
        id = id,
        dateKey = dateKey,
        timeLabel = timeLabel,
        idPegawai = "SAS005",
        nama = "BHIMA ANANTA W.",
        role = "Petugas",
        jenisAbsen = jenisAbsen,
        shift = shift,
        lokasiKeterangan = "Pos Keluar Plaza BRI",
        koordinat = "-7.273100, 112.741800",
        jarakMeter = 12.0,
        isWithinRadius = true
    )

    private fun parseDateTimeMs(dateTime: String): Long {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).parse(dateTime)!!.time
    }

    @Test
    fun testCrossDaySession_activePastMidnight_allowsPulangAndLocksMasuk() {
        val logs = listOf(
            createLog("1", "2026-12-10", "21:30:00", "Masuk", "malam")
        )
        val nowMs = parseDateTimeMs("2026-12-11 02:15:00")

        val status = AttendanceSessionResolver.resolveCurrentStatus(logs, nowMs)
        assertNotNull(status.activeMasuk)
        assertEquals("2026-12-10", status.activeMasuk?.dateKey)
        assertNull(status.displayPulang)
        assertTrue(status.isCrossDay)
        assertFalse("Masuk must stay locked while cross-day shift is open", status.canClockIn)
        assertTrue("Pulang must remain enabled across midnight", status.canClockOut)
    }

    @Test
    fun testCrossDaySession_completedToday_pairsWithMasukAndAllowsNextNightShift() {
        val logs = listOf(
            createLog("2", "2026-12-11", "06:05:00", "Pulang", "malam"),
            createLog("1", "2026-12-10", "21:30:00", "Masuk", "malam")
        )
        val sessions = AttendanceSessionResolver.pairSessions(logs)
        assertEquals(1, sessions.size)
        assertEquals("2026-12-10", sessions[0].sessionDateKey)
        assertTrue(sessions[0].isCrossDay)
        assertEquals("21:30:00", sessions[0].masuk?.timeLabel)
        assertEquals("06:05:00", sessions[0].pulang?.timeLabel)

        val nowMorning = parseDateTimeMs("2026-12-11 06:10:00")
        val statusMorning = AttendanceSessionResolver.resolveCurrentStatus(logs, nowMorning)
        assertNull(statusMorning.activeMasuk)
        assertEquals("2026-12-10", statusMorning.displayMasuk?.dateKey)
        assertEquals("2026-12-11", statusMorning.displayPulang?.dateKey)
        assertTrue(statusMorning.isCrossDay)
        assertEquals("20:00", statusMorning.kerjaBagusUntilLabel)
        assertFalse("Pulang should be disabled after cross-day Pulang", statusMorning.canClockOut)
        assertTrue("Masuk should be available for starting a consecutive night shift", statusMorning.canClockIn)

        val justBeforeCutoff = parseDateTimeMs("2026-12-11 19:59:59")
        val statusBeforeCutoff = AttendanceSessionResolver.resolveCurrentStatus(logs, justBeforeCutoff)
        assertNotNull("Kerja Bagus card should still appear before H-2h (20:00)", statusBeforeCutoff.displayPulang)
        assertTrue(statusBeforeCutoff.isCrossDay)

        val atCutoff = parseDateTimeMs("2026-12-11 20:00:00")
        val statusAtCutoff = AttendanceSessionResolver.resolveCurrentStatus(logs, atCutoff)
        assertNull("Kerja Bagus card should hide at H-2h (20:00) before 22:00 night shift", statusAtCutoff.displayPulang)
        assertNull(statusAtCutoff.displayMasuk)
        assertFalse(statusAtCutoff.isCrossDay)
        assertTrue(statusAtCutoff.canClockIn)
        assertTrue(statusAtCutoff.canClockOut)
    }

    @Test
    fun testCrossDaySession_customNightStartHour_usesTwoHourCutoff() {
        val logs = listOf(
            createLog("1", "2026-12-10", "20:00:00", "Masuk", "lembur_malam"),
            createLog("2", "2026-12-11", "04:00:00", "Pulang", "lembur_malam")
        )
        val beforeCutoff = parseDateTimeMs("2026-12-11 17:59:00")
        val statusVisible = AttendanceSessionResolver.resolveCurrentStatus(logs, beforeCutoff)
        assertNotNull(statusVisible.displayPulang)
        assertEquals("18:00", statusVisible.kerjaBagusUntilLabel)

        val atCutoff = parseDateTimeMs("2026-12-11 18:00:00")
        val statusHidden = AttendanceSessionResolver.resolveCurrentStatus(logs, atCutoff)
        assertNull(statusHidden.displayPulang)
        assertTrue(statusHidden.canClockIn)
    }

    @Test
    fun testCrossDaySession_over24Hours_doesNotPairOrLock() {
        val logs = listOf(
            createLog("1", "2026-12-09", "21:00:00", "Masuk", "malam"),
            createLog("2", "2026-12-11", "06:00:00", "Pulang", "malam")
        )
        val sessions = AttendanceSessionResolver.pairSessions(logs)
        assertEquals(2, sessions.size)
        assertNull(sessions[0].pulang)
        assertNull(sessions[1].masuk)
        assertFalse(sessions[0].isCrossDay)
        assertFalse(sessions[1].isCrossDay)
    }

    @Test
    fun testBundledCsv_sas005CrossDayNightShift_pairedCorrectly() {
        val candidates = listOf(
            File("src/main/assets/absensi_sas.csv"),
            File("app/src/main/assets/absensi_sas.csv")
        )
        val csvFile = candidates.first { it.exists() }
        val logs = CsvParser.parseAttendanceLogs(csvFile.readText())
            .filter { it.idPegawai == "SAS005" }

        val sessions = AttendanceSessionResolver.pairSessions(logs)
        val sep30Session = sessions.firstOrNull { it.sessionDateKey == "2026-09-30" }
        assertNotNull("Expected cross-day night shift session on 2026-09-30", sep30Session)
        assertTrue(sep30Session!!.isCrossDay)
        assertEquals("2026-09-30", sep30Session.masuk?.dateKey)
        assertEquals("2026-10-01", sep30Session.pulang?.dateKey)
    }

    @Test
    fun testLeaveQuotaSummary_calculatesTotalTakenAndRemaining() {
        val employee = SheetEmployee(
            idPegawai = "SAS005",
            nama = "BHIMA ANANTA W.",
            annualLeaveQuota = 12
        )
        val leaveRequests = listOf(
            LeaveRequestEntry(
                id = "lv1",
                leaveType = "Cuti Tahunan",
                startDate = "2026-12-01",
                endDate = "2026-12-03",
                totalDays = 3,
                idPegawai = "SAS005",
                nama = "BHIMA ANANTA W.",
                role = "Petugas",
                replacementOfficer = "",
                emergencyContact = "0812",
                reason = "Keperluan keluarga",
                approvalStatus = "Menunggu Persetujuan"
            ),
            LeaveRequestEntry(
                id = "lv2",
                leaveType = "Cuti Tahunan",
                startDate = "2026-12-05",
                endDate = "2026-12-06",
                totalDays = 2,
                idPegawai = "SAS005",
                nama = "BHIMA ANANTA W.",
                role = "Petugas",
                replacementOfficer = "",
                emergencyContact = "0812",
                reason = "Dibatalkan",
                approvalStatus = "Ditolak"
            ),
            LeaveRequestEntry(
                id = "lv3",
                leaveType = "Cuti Tahunan",
                startDate = "2026-12-07",
                endDate = "2026-12-08",
                totalDays = 2,
                idPegawai = "SAS003",
                nama = "DIAN SAPUTRA",
                role = "Petugas",
                replacementOfficer = "",
                emergencyContact = "0813",
                reason = "Lainnya",
                approvalStatus = "Disetujui"
            )
        )

        val summary = LeaveQuotaSummary.calculate("SAS005", employee, leaveRequests)
        assertEquals(12, summary.totalDays)
        assertEquals(3, summary.takenDays)
        assertEquals(9, summary.remainingDays)
        assertEquals(25, summary.usagePercent)
    }

    @Test
    fun testCsvParser_parsesOptionalLeaveQuotaColumns() {
        val usersCsv = """
            ID Pegawai,Nama,Role,ID Lokasi,Shift,Total Cuti,Cuti Diambil
            SAS001,CHENDRA AGUNG SUDASYAH,SPV,LOK01,shift1019,14,4
        """.trimIndent()

        val employees = CsvParser.parseEmployees(usersCsv)
        assertEquals(1, employees.size)
        assertEquals(14, employees[0].annualLeaveQuota)
        assertEquals(4, employees[0].takenLeaveDaysFromSheet)

        val summary = LeaveQuotaSummary.calculate("SAS001", employees[0], emptyList())
        assertEquals(14, summary.totalDays)
        assertEquals(4, summary.takenDays)
        assertEquals(10, summary.remainingDays)
    }

    @Test
    fun testCsvParser_parsesBundledJadwalShiftAndLocationFiltering() {
        val candidates = listOf(
            File("src/main/assets/jadwal_shift.csv"),
            File("app/src/main/assets/jadwal_shift.csv")
        )
        val csvFile = candidates.firstOrNull { it.exists() }
        assertNotNull("jadwal_shift.csv asset must exist", csvFile)

        val csvText = csvFile!!.readText()
        assertTrue(CsvParser.isShiftScheduleSheet(csvText))

        val schedules = CsvParser.parseShiftSchedules(csvText)
        assertTrue("Expected >= 10 active shift schedules", schedules.size >= 10)

        val jakartaNight = schedules.firstOrNull { it.idShift == "jdwmuqlepsj" }
        assertNotNull(jakartaNight)
        assertEquals("Malam Pagi", jakartaNight!!.namaShift)
        assertEquals("18:00 - 06:00 WIB", jakartaNight.timeRangeLabel)
        assertTrue(jakartaNight.matchesLocation("lokmuwn5pl9"))
        assertFalse(jakartaNight.matchesLocation("lokmuwnbg2d"))

        val dinasLuar = schedules.firstOrNull { it.idShift == "jdwmuw9rzgu" }
        assertNotNull(dinasLuar)
        assertTrue(dinasLuar!!.isFleksibel)
        assertTrue(AttendanceConfig.isShiftRadiusExempt("Petugas", dinasLuar.idShift, dinasLuar))
    }

    @Test
    fun testAttendancePayload_defaultsToTargetDriveFolder() {
        val payload = com.example.data.model.AttendancePayload(
            idPegawai = "SAS007",
            nama = "IRFAN",
            role = "Petugas",
            jenisAbsen = "Masuk",
            lokasiKeterangan = "Menara Bripens Jakarta",
            koordinat = "-6.224285,106.817017",
            jarak = 12.0,
            latitude = -6.224285,
            longitude = 106.817017,
            shift = "jdwmuqlenmz",
            shiftName = "Pagi Siang",
            imageBase64 = "data:image/jpeg;base64,abc",
            fileName = "masuk.jpg"
        )
        assertEquals("19Eng_-V0tmB4KG5mLh1TlVv2yRvJMQUw", payload.driveFolderId)
        assertTrue(payload.driveFolderUrl.contains("19Eng_-V0tmB4KG5mLh1TlVv2yRvJMQUw"))
        assertEquals("Pagi Siang", payload.shiftName)
    }

    @Test
    fun testClockOutShiftResolution_preservesActiveMasukAndSavedShift() {
        val activeMasuk = createLog("10", "2026-12-15", "06:00:00", "Masuk", "jdwmuqlenmz")
        val resolvedFromOpen = AttendanceSessionResolver.resolveClockOutShift(
            openMasuk = activeMasuk,
            savedMasukShift = "jdwmuxmvl13",
            savedMasukDateKey = "2026-12-15",
            currentUiShift = "pagi",
            defaultShift = "sore",
            todayDateKey = "2026-12-15"
        )
        assertEquals("jdwmuqlenmz", resolvedFromOpen)

        val openMasukBlankShift = createLog("11", "2026-12-14", "18:05:00", "Masuk", "")
        val resolvedFromSavedCrossDay = AttendanceSessionResolver.resolveClockOutShift(
            openMasuk = openMasukBlankShift,
            savedMasukShift = "jdwmuqlepsj",
            savedMasukDateKey = "2026-12-14",
            currentUiShift = "pagi",
            defaultShift = "pagi",
            todayDateKey = "2026-12-15"
        )
        assertEquals("jdwmuqlepsj", resolvedFromSavedCrossDay)

        val pulangPayload = com.example.data.model.AttendancePayload(
            idPegawai = "SAS007",
            nama = "IRFAN",
            role = "Petugas",
            jenisAbsen = "Pulang",
            lokasiKeterangan = "Menara Bripens Jakarta",
            koordinat = "-6.224285,106.817017",
            jarak = 10.0,
            latitude = -6.224285,
            longitude = 106.817017,
            shift = resolvedFromSavedCrossDay,
            shiftName = "Malam Pagi",
            imageBase64 = "data:image/jpeg;base64,abc",
            fileName = "pulang.jpg",
            isCrossDay = true,
            shiftDateKey = "2026-12-14"
        )
        assertEquals("jdwmuqlepsj", pulangPayload.shift)
        assertEquals("Malam Pagi", pulangPayload.shiftName)
        assertEquals("19Eng_-V0tmB4KG5mLh1TlVv2yRvJMQUw", pulangPayload.driveFolderId)
        assertTrue(pulangPayload.isCrossDay)
    }
}
