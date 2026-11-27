package com.aslanbek.fitclub

import com.aslanbek.fitclub.data.ClubData
import com.aslanbek.fitclub.data.ClubDataSource
import com.aslanbek.fitclub.data.NewActivity
import com.aslanbek.fitclub.model.ActivityEntry
import com.aslanbek.fitclub.model.Booking
import com.aslanbek.fitclub.model.BookingStatus
import com.aslanbek.fitclub.model.TrashedWorkout
import com.aslanbek.fitclub.model.Workout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime

class InMemoryClubDataSource : ClubDataSource {
    private data class Store(
        val data: ClubData? = null,
        val allWorkouts: Map<Int, Workout> = emptyMap(),
        val allBookings: Map<Int, Booking> = emptyMap(),
        val allWaitlists: Map<Int, List<Int>> = emptyMap(),
        val deletedAt: Map<Int, LocalDateTime> = emptyMap(),
        val activity: List<ActivityEntry> = emptyList(),
        val nextWorkoutId: Int = 1,
        val nextBookingId: Int = 1,
        val nextActivityId: Long = 1
    )

    private val store = MutableStateFlow(Store())

    val activityLog: List<ActivityEntry> get() = store.value.activity

    private fun Store.active(): ClubData? = data?.let { base ->
        val trashed = deletedAt.keys
        base.copy(
            workouts = allWorkouts.values.filter { it.id !in trashed }.sortedBy { it.start },
            bookings = allBookings.values.filter { it.workoutId !in trashed }.sortedBy { it.id },
            waitlists = allWaitlists.filterKeys { it !in trashed }.filterValues { it.isNotEmpty() }
        )
    }

    private fun Store.trashList(): List<TrashedWorkout> = deletedAt.entries
        .sortedByDescending { it.value }
        .mapNotNull { (id, at) ->
            val workout = allWorkouts[id] ?: return@mapNotNull null
            TrashedWorkout(
                workout = workout,
                deletedAt = at,
                bookedCount = allBookings.values.count { it.workoutId == id && it.status == BookingStatus.BOOKED },
                waitlistCount = allWaitlists[id].orEmpty().size
            )
        }

    override fun observeClub(): Flow<ClubData?> = store.map { it.active() }
    override fun observeActivity(): Flow<List<ActivityEntry>> = store.map { it.activity }
    override fun observeTrash(): Flow<List<TrashedWorkout>> = store.map { it.trashList() }

    override suspend fun <T> transaction(block: suspend () -> T): T = block()

    override suspend fun load(): ClubData? = store.value.active()

    override suspend fun save(before: ClubData, after: ClubData) {
        val s = store.value
        var nextBookingId = s.nextBookingId
        val beforeIds = before.bookings.map { it.id }.toSet()
        val bookings = s.allBookings.toMutableMap()
        after.bookings.forEach { booking ->
            if (booking.id in beforeIds) {
                bookings[booking.id] = booking
            } else {
                val id = nextBookingId++
                bookings[id] = booking.copy(id = id)
            }
        }
        val workouts = s.allWorkouts.toMutableMap()
        after.workouts.forEach { workout ->
            require(workout.id in workouts) { "New classes must be added with insertWorkout()" }
            workouts[workout.id] = workout
        }
        val waitlists = s.allWaitlists.toMutableMap()
        (before.waitlists.keys + after.waitlists.keys).forEach { id -> waitlists[id] = after.waitlists[id].orEmpty() }
        store.value = s.copy(
            data = s.data?.copy(
                currentMemberId = after.currentMemberId,
                members = after.members,
                weeklyGoal = after.weeklyGoal,
                liveActivity = after.liveActivity,
                scheduledUntil = after.scheduledUntil
            ),
            allWorkouts = workouts,
            allBookings = bookings,
            allWaitlists = waitlists,
            nextBookingId = nextBookingId
        )
    }

    override suspend fun seed(data: ClubData) {
        store.value = Store(
            data = data,
            allWorkouts = data.workouts.associateBy { it.id },
            allBookings = data.bookings.associateBy { it.id },
            allWaitlists = data.waitlists,
            nextWorkoutId = (data.workouts.maxOfOrNull { it.id } ?: 0) + 1,
            nextBookingId = (data.bookings.maxOfOrNull { it.id } ?: 0) + 1
        )
    }

    override suspend fun insertWorkout(workout: Workout): Workout {
        val s = store.value
        val created = workout.copy(id = s.nextWorkoutId)
        store.value = s.copy(allWorkouts = s.allWorkouts + (created.id to created), nextWorkoutId = s.nextWorkoutId + 1)
        return created
    }

    override suspend fun insertBookings(bookings: List<Booking>) {
        val s = store.value
        val added = bookings.mapIndexed { index, booking ->
            val id = s.nextBookingId + index
            id to booking.copy(id = id)
        }
        store.value = s.copy(allBookings = s.allBookings + added, nextBookingId = s.nextBookingId + bookings.size)
    }

    override suspend fun moveToTrash(workoutId: Int, at: LocalDateTime) {
        val s = store.value
        store.value = s.copy(deletedAt = s.deletedAt + (workoutId to at))
    }

    override suspend fun trashed(workoutId: Int): TrashedWorkout? =
        store.value.trashList().firstOrNull { it.workout.id == workoutId }

    override suspend fun restoreFromTrash(workoutId: Int) {
        val s = store.value
        store.value = s.copy(deletedAt = s.deletedAt - workoutId)
    }

    override suspend fun deleteForever(workoutId: Int): Boolean {
        val s = store.value
        if (workoutId !in s.deletedAt) return false
        store.value = s.copy(
            allWorkouts = s.allWorkouts - workoutId,
            allBookings = s.allBookings.filterValues { it.workoutId != workoutId },
            allWaitlists = s.allWaitlists - workoutId,
            deletedAt = s.deletedAt - workoutId
        )
        return true
    }

    override suspend fun purgeTrash(now: LocalDateTime): List<Workout> {
        val started = store.value.trashList().map { it.workout }.filter { it.start <= now }
        started.forEach { deleteForever(it.id) }
        return started
    }

    override suspend fun log(entry: NewActivity) {
        val s = store.value
        val created = ActivityEntry(s.nextActivityId, entry.at, entry.type, entry.workoutId, entry.title, entry.details)
        store.value = s.copy(activity = listOf(created) + s.activity, nextActivityId = s.nextActivityId + 1)
    }

    override suspend fun clearActivity() {
        store.value = store.value.copy(activity = emptyList())
    }
}
