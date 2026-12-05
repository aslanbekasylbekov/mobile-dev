package com.aslanbek.fitclub.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.aslanbek.fitclub.model.ActivityType
import com.aslanbek.fitclub.model.BookingStatus
import com.aslanbek.fitclub.model.Intensity
import com.aslanbek.fitclub.model.Membership
import com.aslanbek.fitclub.model.WorkoutType
import java.time.LocalDate
import java.time.LocalDateTime

@Entity(tableName = "trainers")
data class TrainerEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val specialty: WorkoutType,
    val bio: String
)

@Entity(tableName = "members")
data class MemberEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val membership: Membership
)

@Entity(tableName = "workouts", indices = [Index("start"), Index("deletedAt")])
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val type: WorkoutType,
    val intensity: Intensity,
    val trainerId: Int,
    val room: String,
    val start: LocalDateTime,
    val durationMinutes: Int,
    val capacity: Int,
    val description: String,
    val deletedAt: LocalDateTime? = null
)

@Entity(tableName = "bookings", indices = [Index("workoutId"), Index("memberId")])
data class BookingEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val workoutId: Int,
    val memberId: Int,
    val status: BookingStatus,
    val updatedAt: LocalDateTime
)

@Entity(tableName = "waitlist", primaryKeys = ["workoutId", "memberId"], indices = [Index("memberId")])
data class WaitlistEntity(
    val workoutId: Int,
    val memberId: Int,
    val position: Int
)

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = SINGLE_ROW,
    val currentMemberId: Int,
    val weeklyGoal: Int,
    val liveActivity: Boolean,
    val scheduledUntil: LocalDate
) {
    companion object {
        const val SINGLE_ROW = 0
    }
}

@Entity(tableName = "activity", indices = [Index("at")])
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: LocalDateTime,
    val type: ActivityType,
    val workoutId: Int?,
    val title: String,
    val details: String
)

data class TrashedWorkoutRow(
    @Embedded val workout: WorkoutEntity,
    @ColumnInfo(name = "bookedCount") val bookedCount: Int,
    @ColumnInfo(name = "waitlistCount") val waitlistCount: Int
)
