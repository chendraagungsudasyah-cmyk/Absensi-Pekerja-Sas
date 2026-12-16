package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.AttendanceLogEntry
import com.example.data.model.SheetEmployee
import com.example.data.model.ShiftSchedule
import com.example.data.model.SiteLocation

@Entity(tableName = "employees")
data class EmployeeEntity(
    @PrimaryKey val idPegawai: String,
    val nama: String,
    val role: String,
    val defaultShift: String,
    val defaultLocation: String,
    val idLokasi: String,
    val siteLatitude: Double?,
    val siteLongitude: Double?,
    val siteName: String?,
    val siteRadiusMeter: Double?,
    val attendanceCount: Int,
    val password: String?
) {
    fun toModel(): SheetEmployee = SheetEmployee(
        idPegawai = idPegawai,
        nama = nama,
        role = role,
        defaultShift = defaultShift,
        defaultLocation = defaultLocation,
        idLokasi = idLokasi,
        siteLatitude = siteLatitude,
        siteLongitude = siteLongitude,
        siteName = siteName,
        siteRadiusMeter = siteRadiusMeter,
        attendanceCount = attendanceCount,
        password = password
    )

    companion object {
        fun fromModel(emp: SheetEmployee): EmployeeEntity = EmployeeEntity(
            idPegawai = emp.idPegawai.trim().uppercase(),
            nama = emp.nama,
            role = emp.role,
            defaultShift = emp.defaultShift,
            defaultLocation = emp.defaultLocation,
            idLokasi = emp.idLokasi,
            siteLatitude = emp.siteLatitude,
            siteLongitude = emp.siteLongitude,
            siteName = emp.siteName,
            siteRadiusMeter = emp.siteRadiusMeter,
            attendanceCount = emp.attendanceCount,
            password = emp.password
        )
    }
}

@Entity(tableName = "site_locations")
data class SiteLocationEntity(
    @PrimaryKey val idLokasi: String,
    val namaLokasi: String,
    val latitude: Double?,
    val longitude: Double?,
    val radiusMeter: Double?
) {
    fun toModel(): SiteLocation = SiteLocation(
        idLokasi = idLokasi,
        namaLokasi = namaLokasi,
        latitude = latitude,
        longitude = longitude,
        radiusMeter = radiusMeter
    )

    companion object {
        fun fromModel(site: SiteLocation): SiteLocationEntity = SiteLocationEntity(
            idLokasi = site.idLokasi.trim(),
            namaLokasi = site.namaLokasi,
            latitude = site.latitude,
            longitude = site.longitude,
            radiusMeter = site.radiusMeter
        )
    }
}

@Entity(tableName = "shift_schedules")
data class ShiftScheduleEntity(
    @PrimaryKey val idShift: String,
    val namaShift: String,
    val jamMulai: String,
    val jamSelesai: String,
    val status: String,
    val isFleksibel: Boolean,
    val locationIdsCsv: String
) {
    fun toModel(): ShiftSchedule = ShiftSchedule(
        idShift = idShift,
        namaShift = namaShift,
        jamMulai = jamMulai,
        jamSelesai = jamSelesai,
        status = status,
        isFleksibel = isFleksibel,
        locationIds = locationIdsCsv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    )

    companion object {
        fun fromModel(schedule: ShiftSchedule): ShiftScheduleEntity = ShiftScheduleEntity(
            idShift = schedule.idShift.trim(),
            namaShift = schedule.namaShift,
            jamMulai = schedule.jamMulai,
            jamSelesai = schedule.jamSelesai,
            status = schedule.status,
            isFleksibel = schedule.isFleksibel,
            locationIdsCsv = schedule.locationIds.joinToString(",") { it.trim() }
        )
    }
}

@Entity(tableName = "attendance_logs")
data class AttendanceLogEntity(
    @PrimaryKey val id: String,
    val dateKey: String,
    val timeLabel: String,
    val idPegawai: String,
    val nama: String,
    val role: String,
    val jenisAbsen: String,
    val shift: String,
    val lokasiKeterangan: String,
    val status: String,
    val koordinat: String,
    val jarakMeter: Double,
    val isWithinRadius: Boolean,
    val fileName: String,
    val serverMessage: String,
    val driveUrl: String,
    val sortTimestamp: Long,
    val isUserSubmitted: Boolean
) {
    fun toModel(): AttendanceLogEntry = AttendanceLogEntry(
        id = id,
        dateKey = dateKey,
        timeLabel = timeLabel,
        idPegawai = idPegawai,
        nama = nama,
        role = role,
        jenisAbsen = jenisAbsen,
        shift = shift,
        lokasiKeterangan = lokasiKeterangan,
        status = status,
        koordinat = koordinat,
        jarakMeter = jarakMeter,
        isWithinRadius = isWithinRadius,
        fileName = fileName,
        serverMessage = serverMessage,
        driveUrl = driveUrl
    )

    companion object {
        fun fromModel(
            entry: AttendanceLogEntry,
            sortTimestamp: Long,
            isUserSubmitted: Boolean = false
        ): AttendanceLogEntity = AttendanceLogEntity(
            id = entry.id,
            dateKey = entry.dateKey,
            timeLabel = entry.timeLabel,
            idPegawai = entry.idPegawai.trim().uppercase(),
            nama = entry.nama,
            role = entry.role,
            jenisAbsen = entry.jenisAbsen,
            shift = entry.shift,
            lokasiKeterangan = entry.lokasiKeterangan,
            status = entry.status,
            koordinat = entry.koordinat,
            jarakMeter = entry.jarakMeter,
            isWithinRadius = entry.isWithinRadius,
            fileName = entry.fileName,
            serverMessage = entry.serverMessage,
            driveUrl = entry.driveUrl,
            sortTimestamp = sortTimestamp,
            isUserSubmitted = isUserSubmitted
        )
    }
}
