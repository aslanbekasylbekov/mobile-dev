package com.aslanbek.fitclub.data.local

import androidx.room.withTransaction
import com.aslanbek.fitclub.data.ClubData
import com.aslanbek.fitclub.data.ClubDataSource
import com.aslanbek.fitclub.data.NewActivity
import com.aslanbek.fitclub.model.ActivityEntry
import com.aslanbek.fitclub.model.Booking
import com.aslanbek.fitclub.model.TrashedWorkout
import com.aslanbek.fitclub.model.Workout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime

class RoomClubDataSource(private val db: FitClubDatabase) : ClubDataSource {
    private val workoutDao = db.workoutDao()
    private val bookingDao = db.bookingDao()
    private val waitlistDao = db.waitlistDao()
    private val memberDao = db.memberDao()
    private val settingsDao = db.settingsDao()
    private val activityDao = db.activityDao()

    private data class Tables(
        val workouts: List<WorkoutEntity>,
        val bookings: List<BookingEntity>,
        val waitlist: List<WaitlistEntity>,
        val members: List<MemberEntity>,
        val trainers: List<TrainerEntity>
    )

    override fun observeClub(): Flow<ClubData?> = combine(
        workoutDao.observeActive(),
        bookingDao.observeActive(),
        waitlistDao.observeActive(),
        memberDao.observeMembers(),
        memberDao.observeTrainers()
    ) { workouts, bookings, waitlist, members, trainers ->
        Tables(workouts, bookings, waitlist, members, trainers)
    }.combine(settingsDao.observe()) { tables, settings ->
        settings?.let { toData(tables, it) }
    }

    override fun observeActivity(): Flow<List<ActivityEntry>> =
        activityDao.observeRecent(ACTIVITY_LIMIT).map { rows -> rows.map { it.toModel() } }

    override fun observeTrash(): Flow<List<TrashedWorkout>> =
        workoutDao.observeTrash().map { rows -> rows.map { it.toModel() } }

    override suspend fun <T> transaction(block: suspend () -> T): T = db.withTransaction { block() }

    override suspend fun load(): ClubData? {
        val settings = settingsDao.get() ?: return null
        val tables = Tables(
            workouts = workoutDao.active(),
            bookings = bookingDao.active(),
            waitlist = waitlistDao.active(),
            members = memberDao.members(),
            trainers = memberDao.trainers()
        )
        return toData(tables, settings)
    }

    private fun toData(tables: Tables, settings: SettingsEntity): ClubData? {
        if (tables.members.isEmpty()) return null
        return ClubData(
            currentMemberId = settings.currentMemberId,
            members = tables.members.map { it.toModel() },
            trainers = tables.trainers.map { it.toModel() },
            workouts = tables.workouts.map { it.toModel() },
            bookings = tables.bookings.map { it.toModel() },
            waitlists = tables.waitlist.toWaitlists(),
            weeklyGoal = settings.weeklyGoal,
            liveActivity = settings.liveActivity,
            scheduledUntil = settings.scheduledUntil
        )
    }

    override suspend fun save(before: ClubData, after: ClubData) {
        val oldWorkouts = before.workouts.associateBy { it.id }
        val changedWorkouts = after.workouts.filter { workout ->
            val old = oldWorkouts[workout.id]
            require(old != null) { "New classes must be added with insertWorkout()" }
            old != workout
        }
        if (changedWorkouts.isNotEmpty()) workoutDao.update(changedWorkouts.map { it.toEntity() })

        val oldBookings = before.bookings.associateBy { it.id }
        val (existing, created) = after.bookings.partition { it.id in oldBookings }
        val changedBookings = existing.filter { oldBookings[it.id] != it }
        if (changedBookings.isNotEmpty()) bookingDao.update(changedBookings.map { it.toEntity() })
        if (created.isNotEmpty()) bookingDao.insert(created.map { it.copy(id = 0).toEntity() })

        (before.waitlists.keys + after.waitlists.keys).forEach { workoutId ->
            val oldQueue = before.waitlists[workoutId].orEmpty()
            val newQueue = after.waitlists[workoutId].orEmpty()
            if (oldQueue != newQueue) {
                waitlistDao.deleteForWorkout(workoutId)
                if (newQueue.isNotEmpty()) waitlistDao.insert(waitlistEntities(workoutId, newQueue))
            }
        }

        val oldMembers = before.members.associateBy { it.id }
        val changedMembers = after.members.filter { oldMembers[it.id] != it }
        if (changedMembers.isNotEmpty()) memberDao.updateMembers(changedMembers.map { it.toEntity() })

        if (before.weeklyGoal != after.weeklyGoal ||
            before.liveActivity != after.liveActivity ||
            before.currentMemberId != after.currentMemberId ||
            before.scheduledUntil != after.scheduledUntil
        ) {
            settingsDao.upsert(after.toSettings())
        }
    }

    override suspend fun seed(data: ClubData) {
        memberDao.insertTrainers(data.trainers.map { it.toEntity() })
        memberDao.insertMembers(data.members.map { it.toEntity() })
        workoutDao.insertAll(data.workouts.map { it.toEntity() })
        bookingDao.insert(data.bookings.map { it.toEntity() })
        data.waitlists.forEach { (workoutId, queue) -> waitlistDao.insert(waitlistEntities(workoutId, queue)) }
        settingsDao.upsert(data.toSettings())
    }

    override suspend fun insertWorkout(workout: Workout): Workout {
        val id = workoutDao.insert(workout.copy(id = 0).toEntity())
        return workout.copy(id = id.toInt())
    }

    override suspend fun insertBookings(bookings: List<Booking>) {
        if (bookings.isNotEmpty()) bookingDao.insert(bookings.map { it.copy(id = 0).toEntity() })
    }

    override suspend fun moveToTrash(workoutId: Int, at: LocalDateTime) {
        workoutDao.setDeletedAt(workoutId, at)
    }

    override suspend fun trashed(workoutId: Int): TrashedWorkout? = workoutDao.trashed(workoutId)?.toModel()

    override suspend fun restoreFromTrash(workoutId: Int) {
        workoutDao.setDeletedAt(workoutId, null)
    }

    override suspend fun deleteForever(workoutId: Int): Boolean {
        val row = workoutDao.trashed(workoutId) ?: return false
        deleteWithChildren(row.workout)
        return true
    }

    override suspend fun purgeTrash(now: LocalDateTime): List<Workout> =
        workoutDao.trashedStartedBefore(now).map { entity ->
            deleteWithChildren(entity)
            entity.toModel()
        }

    private suspend fun deleteWithChildren(workout: WorkoutEntity) {
        bookingDao.deleteForWorkout(workout.id)
        waitlistDao.deleteForWorkout(workout.id)
        workoutDao.delete(workout)
    }

    override suspend fun log(entry: NewActivity) {
        activityDao.insert(
            ActivityEntity(
                at = entry.at,
                type = entry.type,
                workoutId = entry.workoutId,
                title = entry.title,
                details = entry.details
            )
        )
    }

    override suspend fun clearActivity() = activityDao.clear()

    private fun ClubData.toSettings() = SettingsEntity(
        currentMemberId = currentMemberId,
        weeklyGoal = weeklyGoal,
        liveActivity = liveActivity,
        scheduledUntil = scheduledUntil
    )

    private companion object {
        const val ACTIVITY_LIMIT = 300
    }
}
