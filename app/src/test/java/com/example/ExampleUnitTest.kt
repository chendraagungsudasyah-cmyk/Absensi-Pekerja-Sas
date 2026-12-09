package com.example

import com.example.data.config.AttendanceConfig
import com.example.data.util.CsvParser
import com.example.data.util.Haversine
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun testHaversineDistance_samePoint_isZero() {
        val dist = Haversine.distanceMeters(-7.272780, 112.741040, -7.272780, 112.741040)
        assertEquals(0.0, dist, 0.1)
    }

    @Test
    fun testHaversineDistance_surabayaSite() {
        // Nearby pos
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
    fun testCsvParser_parseEmployees() {
        val sampleCsv = """
            Timestamp,ID Pegawai,Nama,Role,Jenis Absen,Lokasi/Keterangan,Status,URL Foto Drive,Diedit Oleh,Koordinat,Jarak (m),Latitude,Shift,Jarak dari Titik (m),Shift
            9/28/2026 15:35:12,SAS004,SUSILO,Petugas,Masuk,Pos Keluar P2,Hadir,,,,,-7.2728267,112.7409837,pagi,,
            9/28/2026 15:36:42,SAS002,MEDITYA DWI R.,Petugas,Masuk,Manajemen office,Hadir,,,,,-7.2727444,112.7409637,shift0716,,
        """.trimIndent()

        val employees = CsvParser.parseEmployees(sampleCsv)
        assertEquals(2, employees.size)
        assertEquals("SAS002", employees[0].idPegawai)
        assertEquals("MEDITYA DWI R.", employees[0].nama)
        assertEquals("SAS004", employees[1].idPegawai)
        assertEquals("SUSILO", employees[1].nama)
    }
}
