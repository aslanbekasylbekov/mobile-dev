package com.aslanbek.fitclub.data

import com.aslanbek.fitclub.domain.ClubState
import com.aslanbek.fitclub.model.ActivityEntry
import com.aslanbek.fitclub.model.ActivityType
import com.aslanbek.fitclub.model.Booking
import com.aslanbek.fitclub.model.Member
import com.aslanbek.fitclub.model.TrashedWorkout
import com.aslanbek.fitclub.model.Trainer
import com.aslanbek.fitclub.model.Workout
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalDateTime

data class ClubData(
    val currentMemberId: Int,
    val members: List<Member>,
    val trainers: List<Trainer>,
    val workouts: List<Workout>,
    val bookings: List<Booking>,
    val waitlists: Map<Int, List<Int>>,
    val weeklyGoal: Int,
    val liveActivity: Boolean,
    val scheduledUntil: LocalDate
) {
    fun at(now: LocalDateTime): ClubState = ClubState(
        now = now,
        currentMemberId = currentMemberId,
        members = members,
        trainers = trainers,
        workouts = workouts.sortedBy { it.start },
        bookings = bookings,
        waitlists = waitlists.filterValues { it.isNotEmpty() },
        weeklyGoal = weeklyGoal,
        liveActivity = liveActivity
    )
}

fun ClubState.toData(scheduledUntil: LocalDate): ClubData = ClubData(
    currentMemberId = currentMemberId,
    members = members,
    trainers = trainers,
    workouts = workouts,
    bookings = bookings,
    waitlists = waitlists,
    weeklyGoal = weeklyGoal,
    liveActivity = liveActivity,
    scheduledUntil = scheduledUntil
)

data class NewActivity(
    val at: LocalDateTime,
    val type: ActivityType,
    val workoutId: Int?,
    val title: String,
    val details: String
)

interface ClubDataSource {

    fun observeClub(): Flow<ClubData?>
    fun observeActivity(): Flow<List<ActivityEntry>>
    fun observeTrash(): Flow<List<TrashedWorkout>>

    suspend fun <T> transaction(block: suspend () -> T): T

    suspend fun load(): ClubData?

    suspend fun save(before: ClubData, after: ClubData)

    suspend fun seed(data: ClubData)

    suspend fun insertWorkout(workout: Workout): Workout
    suspend fun insertBookings(bookings: List<Booking>)

    suspend fun moveToTrash(workoutId: Int, at: LocalDateTime)
    suspend fun trashed(workoutId: Int): TrashedWorkout?
    suspend fun restoreFromTrash(workoutId: Int)

    suspend fun deleteForever(workoutId: Int): Boolean

    suspend fun purgeTrash(now: LocalDateTime): List<Workout>

    suspend fun log(entry: NewActivity)
    suspend fun clearActivity()
}
