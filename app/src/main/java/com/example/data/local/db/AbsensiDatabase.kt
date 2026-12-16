package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        EmployeeEntity::class,
        SiteLocationEntity::class,
        ShiftScheduleEntity::class,
        AttendanceLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AbsensiDatabase : RoomDatabase() {
    abstract fun absensiDao(): AbsensiDao

    companion object {
        @Volatile
        private var INSTANCE: AbsensiDatabase? = null

        fun getInstance(context: Context): AbsensiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AbsensiDatabase::class.java,
                    "absensi_sas.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
