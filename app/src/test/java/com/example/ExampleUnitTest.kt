package com.example

import com.example.data.config.AttendanceConfig
import com.example.data.util.CsvParser
import com.example.data.util.Haversine
import org.junit.Assert.*
import org.junit.Test
import java.io.File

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
        assertEquals("2026-12-09", logs.first().dateKey)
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
}

