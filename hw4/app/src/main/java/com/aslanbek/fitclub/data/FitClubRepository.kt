package com.aslanbek.fitclub.data

import com.aslanbek.fitclub.domain.ActivityEvent
import com.aslanbek.fitclub.domain.ClubActivity
import com.aslanbek.fitclub.domain.ClubRules
import com.aslanbek.fitclub.domain.ClubState
import com.aslanbek.fitclub.domain.NewWorkoutInput
import com.aslanbek.fitclub.domain.Outcome
import com.aslanbek.fitclub.domain.WorkoutField
import com.aslanbek.fitclub.domain.WorkoutValidation
import com.aslanbek.fitclub.domain.WorkoutValidator
import com.aslanbek.fitclub.model.ActivityEntry
import com.aslanbek.fitclub.model.ActivityType
import com.aslanbek.fitclub.model.Booking
import com.aslanbek.fitclub.model.BookingResult
import com.aslanbek.fitclub.model.BookingStatus
import com.aslanbek.fitclub.model.CancelResult
import com.aslanbek.fitclub.model.CheckInResult
import com.aslanbek.fitclub.model.DeleteResult
import com.aslanbek.fitclub.model.Membership
import com.aslanbek.fitclub.model.RestoreResult
import com.aslanbek.fitclub.model.TrashedWorkout
import com.aslanbek.fitclub.model.Workout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

interface FitClubRepository {
    val club: Flow<ClubState>
    val activity: Flow<List<ActivityEntry>>
    val trash: Flow<List<TrashedWorkout>>
    val notifications: SharedFlow<String>

    suspend fun initialize()

    suspend fun snapshot(): ClubState

    suspend fun book(workoutId: Int): BookingResult
    suspend fun cancel(workoutId: Int): CancelResult
    suspend fun leaveWaitlist(workoutId: Int): Boolean
    suspend fun checkIn(workoutId: Int): CheckInResult

    suspend fun saveWorkout(input: NewWorkoutInput, editingId: Int?): WorkoutValidation
    suspend fun deleteWorkout(workoutId: Int): DeleteResult
    suspend fun restoreWorkout(workoutId: Int): RestoreResult
    suspend fun deleteForever(workoutId: Int): Boolean
    suspend fun clearActivity()

    suspend fun setMembership(membership: Membership)
    suspend fun setWeeklyGoal(goal: Int)
    suspend fun setLiveActivity(enabled: Boolean)
    suspend fun advanceTime(now: LocalDateTime)
    suspend fun simulateOtherMembers(random: Random)
}

class DefaultFitClubRepository(
    private val dataSource: ClubDataSource,
    scope: CoroutineScope,
    private val clock: () -> LocalDateTime = { LocalDateTime.now() },
    private val sampleClub: (LocalDateTime) -> ClubState = { SampleData.create(it) }
) : FitClubRepository {

    private val mutex = Mutex()
    private val now = MutableStateFlow(clock())
    private val _notifications = MutableSharedFlow<String>(extraBufferCapacity = 16)

    override val club: Flow<ClubState> =
        combine(dataSource.observeClub().filterNotNull(), now) { data, time -> data.at(time) }
            .shareIn(scope, SharingStarted.Eagerly, replay = 1)

    override val activity: Flow<List<ActivityEntry>> = dataSource.observeActivity()

    override val trash: Flow<List<TrashedWorkout>> = dataSource.observeTrash()

    override val notifications: SharedFlow<String> = _notifications.asSharedFlow()

    private suspend fun <T> locked(block: suspend () -> T): T =
        mutex.withLock { dataSource.transaction { block() } }

    private suspend fun loadOrSeed(): ClubData = dataSource.load() ?: run {
        val time = now.value
        val scheduledUntil = time.toLocalDate().plusDays(SampleData.DAYS_AHEAD - 1)
        dataSource.seed(sampleClub(time).toData(scheduledUntil))
        checkNotNull(dataSource.load()) { "Seeding the database failed" }
    }

    private suspend fun <T> mutate(
        change: (ClubState) -> Outcome<T>,
        describe: (before: ClubState, result: T) -> List<NewActivity> = { _, _ -> emptyList() }
    ): T = locked {
        val data = loadOrSeed()
        val before = data.at(now.value)
        val outcome = change(before)
        dataSource.save(data, outcome.state.toData(data.scheduledUntil))
        describe(before, outcome.result).forEach { dataSource.log(it) }
        outcome.result
    }

    private fun entry(type: ActivityType, workout: Workout?, details: String = "") = NewActivity(
        at = now.value,
        type = type,
        workoutId = workout?.id,
        title = workout?.title.orEmpty(),
        details = details
    )

    override suspend fun initialize() {
        val time = clock()
        now.value = time
        val purged = locked {
            loadOrSeed()
            val removed = dataSource.purgeTrash(time)
            for (workout in removed) {
                dataSource.log(entry(ActivityType.CLASS_PURGED, workout, "Removed from the trash because the class has started"))
            }
            removed
        }
        advanceTime(time)
        if (purged.isNotEmpty()) _notifications.tryEmit("${purged.size} deleted classes already started and were removed from the trash")
    }

    override suspend fun snapshot(): ClubState = locked { loadOrSeed().at(now.value) }

    override suspend fun book(workoutId: Int): BookingResult = mutate(
        change = { ClubRules.book(it, it.currentMemberId, workoutId) },
        describe = { _, result ->
            when (result) {
                is BookingResult.Booked -> listOf(entry(ActivityType.BOOKED, result.workout, whenText(result.workout)))
                is BookingResult.Waitlisted ->
                    listOf(entry(ActivityType.WAITLISTED, result.workout, "#${result.position} in the queue · ${whenText(result.workout)}"))
                else -> emptyList()
            }
        }
    )

    override suspend fun cancel(workoutId: Int): CancelResult = mutate(
        change = { ClubRules.cancel(it, it.currentMemberId, workoutId) },
        describe = { _, result ->
            if (result is CancelResult.Cancelled) listOf(cancelEntry(result)) else emptyList()
        }
    )

    private fun cancelEntry(result: CancelResult.Cancelled): NewActivity {
        val type = if (result.late) ActivityType.LATE_CANCELLED else ActivityType.CANCELLED
        val details = buildString {
            append(if (result.late) "Less than ${ClubRules.FREE_CANCEL_HOURS} h before the start: counts as a strike" else "Free cancellation")
            result.promoted?.let { append(" · ${it.name} got the spot from the waitlist") }
        }
        return entry(type, result.workout, details)
    }

    override suspend fun leaveWaitlist(workoutId: Int): Boolean = mutate(
        change = { ClubRules.leaveWaitlist(it, it.currentMemberId, workoutId) },
        describe = { before, left ->
            if (left) listOf(entry(ActivityType.LEFT_WAITLIST, before.workout(workoutId))) else emptyList()
        }
    )

    override suspend fun checkIn(workoutId: Int): CheckInResult = mutate(
        change = { ClubRules.checkIn(it, it.currentMemberId, workoutId) },
        describe = { _, result ->
            if (result is CheckInResult.CheckedIn) {
                listOf(entry(ActivityType.CHECKED_IN, result.workout, "About ${result.workout.estimatedCalories} kcal"))
            } else {
                emptyList()
            }
        }
    )

    override suspend fun saveWorkout(input: NewWorkoutInput, editingId: Int?): WorkoutValidation {
        var promotedYou: Workout? = null
        val result = locked {
            val data = loadOrSeed()
            val state = data.at(now.value)
            if (editingId == null) {
                createWorkout(state, input)
            } else {
                val (validation, youGotSpot) = updateWorkout(data, state, input, editingId)
                if (youGotSpot && validation is WorkoutValidation.Valid) promotedYou = validation.workout
                validation
            }
        }
        promotedYou?.let { _notifications.tryEmit("A spot opened in \"${it.title}\" (${whenText(it)}). You're booked!") }
        return result
    }

    private suspend fun createWorkout(state: ClubState, input: NewWorkoutInput): WorkoutValidation =
        when (val validation = WorkoutValidator.validate(input, state.now, state.workouts)) {
            is WorkoutValidation.Valid -> {
                val created = dataSource.insertWorkout(validation.workout)
                dataSource.log(entry(ActivityType.CLASS_CREATED, created, "${whenText(created)} · ${created.room}"))
                WorkoutValidation.Valid(created)
            }
            is WorkoutValidation.Invalid -> validation
        }

    private suspend fun updateWorkout(
        data: ClubData,
        state: ClubState,
        input: NewWorkoutInput,
        id: Int
    ): Pair<WorkoutValidation, Boolean> {
        val original = state.workout(id)
            ?: return WorkoutValidation.Invalid(WorkoutField.TITLE, "This class no longer exists") to false
        if (!ClubRules.canChange(state, original)) {
            return WorkoutValidation.Invalid(WorkoutField.TIME, "The class has already started and can't be edited") to false
        }
        val booked = state.takenSpots(id)
        val validation = WorkoutValidator.validate(
            input = input,
            now = state.now,
            existing = state.workouts,
            editingId = id,
            minCapacity = maxOf(WorkoutValidator.CAPACITY_RANGE.first, booked)
        )
        if (validation !is WorkoutValidation.Valid) return validation to false

        val updated = validation.workout
        val outcome = ClubRules.updateWorkout(state, updated)
        dataSource.save(data, outcome.state.toData(data.scheduledUntil))
        dataSource.log(entry(ActivityType.CLASS_UPDATED, updated, describeChanges(original, updated)))
        val youGotSpot = outcome.result.any { it.id == state.currentMemberId }
        if (youGotSpot) dataSource.log(entry(ActivityType.PROMOTED, updated, "The class got more spots"))
        return validation to youGotSpot
    }

    override suspend fun deleteWorkout(workoutId: Int): DeleteResult = locked { moveToTrash(workoutId) }

    private suspend fun moveToTrash(workoutId: Int): DeleteResult {
        val state = loadOrSeed().at(now.value)
        val workout = state.workout(workoutId) ?: return DeleteResult.WorkoutNotFound
        if (!ClubRules.canChange(state, workout)) return DeleteResult.AlreadyStarted(workout)

        val booked = state.bookings.count { it.workoutId == workoutId && it.status == BookingStatus.BOOKED }
        dataSource.moveToTrash(workoutId, now.value)
        val details = when (booked) {
            0 -> "Nobody was booked · ${whenText(workout)}"
            1 -> "1 booking moved to the trash with it · ${whenText(workout)}"
            else -> "$booked bookings moved to the trash with it · ${whenText(workout)}"
        }
        dataSource.log(entry(ActivityType.CLASS_DELETED, workout, details))
        return DeleteResult.Deleted(workout, booked)
    }

    override suspend fun restoreWorkout(workoutId: Int): RestoreResult = locked { restoreFromTrash(workoutId) }

    private suspend fun restoreFromTrash(workoutId: Int): RestoreResult {
        val trashed = dataSource.trashed(workoutId) ?: return RestoreResult.NotInTrash
        val workout = trashed.workout
        val state = loadOrSeed().at(now.value)
        if (state.now >= workout.start) return RestoreResult.AlreadyStarted(workout)
        WorkoutValidator.conflict(workout, state.workouts)?.let { return RestoreResult.Conflict(it.message) }

        dataSource.restoreFromTrash(workoutId)
        val restored = checkNotNull(dataSource.load())
        val outcome = ClubRules.dropConflictingBookings(restored.at(now.value), workoutId)
        dataSource.save(restored, outcome.state.toData(restored.scheduledUntil))

        val kept = trashed.bookedCount - outcome.result.size
        val details = buildString {
            append(if (kept == 1) "1 booking is back" else "$kept bookings are back")
            if (outcome.result.isNotEmpty()) {
                append(" · ${outcome.result.size} cancelled: those members booked another class at that time")
            }
        }
        dataSource.log(entry(ActivityType.CLASS_RESTORED, workout, details))
        return RestoreResult.Restored(workout)
    }

    override suspend fun deleteForever(workoutId: Int): Boolean = locked {
        val trashed = dataSource.trashed(workoutId)
        if (trashed != null && dataSource.deleteForever(workoutId)) {
            dataSource.log(entry(ActivityType.CLASS_PURGED, trashed.workout, "Deleted with ${trashed.bookedCount} bookings, can't be restored"))
            true
        } else {
            false
        }
    }

    override suspend fun clearActivity() = locked { dataSource.clearActivity() }

    override suspend fun setMembership(membership: Membership) = mutate(
        change = { state ->
            val members = state.members.map { if (it.id == state.currentMemberId) it.copy(membership = membership) else it }
            Outcome(state.copy(members = members), Unit)
        },
        describe = { before, _ ->
            val old = before.currentMember.membership
            if (old != membership) {
                listOf(entry(ActivityType.MEMBERSHIP_CHANGED, null, "${old.label} → ${membership.label} · ${membership.limitText}"))
            } else {
                emptyList()
            }
        }
    )

    override suspend fun setWeeklyGoal(goal: Int) = mutate({ Outcome(it.copy(weeklyGoal = goal.coerceIn(1, 7)), Unit) })

    override suspend fun setLiveActivity(enabled: Boolean) = mutate({ Outcome(it.copy(liveActivity = enabled), Unit) })

    override suspend fun advanceTime(now: LocalDateTime) {
        this.now.value = now
        locked { extendSchedule(now) }
        val report = mutate(
            change = { ClubRules.settle(it) },
            describe = { _, settled ->
                settled.newNoShows.map { entry(ActivityType.NO_SHOW, it, "Not checked in · counts as a strike") }
            }
        )
        report.newNoShows.forEach { workout ->
            _notifications.tryEmit("You missed \"${workout.title}\". A no-show counts as a strike.")
        }
    }

    private suspend fun extendSchedule(time: LocalDateTime) {
        val data = loadOrSeed()
        val today = time.toLocalDate()
        val lastDay = today.plusDays(SampleData.DAYS_AHEAD - 1)
        val from = maxOf(data.scheduledUntil.plusDays(1), today)
        if (from > lastDay) return

        val random = Random(from.toEpochDay())
        val existing = data.workouts.toMutableList()
        SampleData.scheduleFor(from, lastDay.plusDays(1))
            .filter { WorkoutValidator.conflict(it, existing) == null }
            .forEach { template ->
                val workout = dataSource.insertWorkout(template)
                existing += workout
                val status = if (workout.end <= time) BookingStatus.ATTENDED else BookingStatus.BOOKED
                val others = SampleData.otherMembersFor(workout, data.members, data.currentMemberId, random)
                dataSource.insertBookings(others.map { Booking(0, workout.id, it, status, minOf(time, workout.start)) })
            }
        dataSource.save(data, data.copy(scheduledUntil = lastDay))
    }

    override suspend fun simulateOtherMembers(random: Random) {
        val event = mutate<ActivityEvent?>(
            change = { state ->
                if (state.liveActivity) ClubActivity.simulateOtherMember(state, random) else Outcome(state, null)
            },
            describe = { _, event -> describeSimulation(event) }
        )
        if (event !is ActivityEvent.OtherMemberCancelled) return
        val time = whenText(event.workout)
        when {
            event.youWerePromoted ->
                _notifications.tryEmit("A spot opened in \"${event.workout.title}\" ($time). You're booked!")
            event.youWereSkipped ->
                _notifications.tryEmit("A spot opened in \"${event.workout.title}\" ($time), but your weekly limit or another class blocked it. You left the waitlist.")
        }
    }

    private fun describeSimulation(event: ActivityEvent?): List<NewActivity> {
        if (event !is ActivityEvent.OtherMemberCancelled) return emptyList()
        return when {
            event.youWerePromoted ->
                listOf(entry(ActivityType.PROMOTED, event.workout, "Another member cancelled · ${whenText(event.workout)}"))
            event.youWereSkipped ->
                listOf(entry(ActivityType.SKIPPED, event.workout, "Your weekly limit or another class blocked the spot"))
            else -> emptyList()
        }
    }

    private companion object {
        val WHEN: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.ENGLISH)
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

        fun whenText(workout: Workout): String = workout.start.format(WHEN)

        fun describeChanges(old: Workout, new: Workout): String {
            val changes = buildList {
                if (old.title != new.title) add("title")
                if (old.type != new.type) add("type ${old.type.label} → ${new.type.label}")
                if (old.intensity != new.intensity) add("intensity ${old.intensity.label} → ${new.intensity.label}")
                if (old.trainerId != new.trainerId) add("trainer")
                if (old.start != new.start) add("start ${old.start.format(WHEN)} → ${new.start.format(TIME)}")
                if (old.durationMinutes != new.durationMinutes) add("duration ${old.durationMinutes} → ${new.durationMinutes} min")
                if (old.capacity != new.capacity) add("capacity ${old.capacity} → ${new.capacity}")
                if (old.room != new.room) add("room ${old.room} → ${new.room}")
                if (old.description != new.description) add("description")
            }
            return if (changes.isEmpty()) "No changes" else changes.joinToString(", ").replaceFirstChar { it.uppercase() }
        }
    }
}
