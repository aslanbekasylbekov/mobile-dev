package com.aslanbek.fitclub.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        TrainerEntity::class,
        MemberEntity::class,
        WorkoutEntity::class,
        BookingEntity::class,
        WaitlistEntity::class,
        SettingsEntity::class,
        ActivityEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class FitClubDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
    abstract fun bookingDao(): BookingDao
    abstract fun waitlistDao(): WaitlistDao
    abstract fun memberDao(): MemberDao
    abstract fun settingsDao(): SettingsDao
    abstract fun activityDao(): ActivityDao

    companion object {
        private const val NAME = "fitclub.db"

        @Volatile
        private var instance: FitClubDatabase? = null

        fun get(context: Context): FitClubDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, FitClubDatabase::class.java, NAME)
                .build()
                .also { instance = it }
        }
    }
}
