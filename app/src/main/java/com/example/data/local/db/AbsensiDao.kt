package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AbsensiDao {
    @Query("SELECT * FROM employees ORDER BY idPegawai ASC")
    fun observeEmployees(): Flow<List<EmployeeEntity>>

    @Query("SELECT * FROM employees ORDER BY idPegawai ASC")
    suspend fun getAllEmployees(): List<EmployeeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmployees(employees: List<EmployeeEntity>)

    @Query("DELETE FROM employees")
    suspend fun clearEmployees()

    @Transaction
    suspend fun replaceEmployees(employees: List<EmployeeEntity>) {
        clearEmployees()
        if (employees.isNotEmpty()) {
            insertEmployees(employees)
        }
    }

    @Query("SELECT * FROM site_locations ORDER BY idLokasi ASC")
    fun observeLocations(): Flow<List<SiteLocationEntity>>

    @Query("SELECT * FROM site_locations ORDER BY idLokasi ASC")
    suspend fun getAllLocations(): List<SiteLocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocations(locations: List<SiteLocationEntity>)

    @Query("DELETE FROM site_locations")
    suspend fun clearLocations()

    @Transaction
    suspend fun replaceLocations(locations: List<SiteLocationEntity>) {
        clearLocations()
        if (locations.isNotEmpty()) {
            insertLocations(locations)
        }
    }

    @Query("SELECT * FROM attendance_logs ORDER BY sortTimestamp DESC, rowid ASC")
    fun observeAttendanceLogs(): Flow<List<AttendanceLogEntity>>

    @Query("SELECT * FROM attendance_logs ORDER BY sortTimestamp DESC, rowid ASC")
    suspend fun getAllAttendanceLogs(): List<AttendanceLogEntity>

    @Query("SELECT COUNT(*) FROM attendance_logs")
    suspend fun countAttendanceLogs(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendanceLog(log: AttendanceLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendanceLogs(logs: List<AttendanceLogEntity>)

    @Query("DELETE FROM attendance_logs WHERE isUserSubmitted = 0")
    suspend fun clearSyncedAttendanceLogs()

    @Transaction
    suspend fun replaceSyncedAttendanceLogs(logs: List<AttendanceLogEntity>) {
        clearSyncedAttendanceLogs()
        if (logs.isNotEmpty()) {
            insertAttendanceLogs(logs)
        }
    }

    @Query("SELECT * FROM shift_schedules ORDER BY rowid ASC")
    suspend fun getAllShiftSchedules(): List<ShiftScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShiftSchedules(schedules: List<ShiftScheduleEntity>)

    @Query("DELETE FROM shift_schedules")
    suspend fun clearShiftSchedules()

    @Transaction
    suspend fun replaceShiftSchedules(schedules: List<ShiftScheduleEntity>) {
        clearShiftSchedules()
        if (schedules.isNotEmpty()) {
            insertShiftSchedules(schedules)
        }
    }
}
