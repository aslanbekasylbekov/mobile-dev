package com.aslanbek.fitclub.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

private const val TRASH_QUERY = """
    SELECT w.*,
        (SELECT COUNT(*) FROM bookings b WHERE b.workoutId = w.id AND b.status = 'BOOKED') AS bookedCount,
        (SELECT COUNT(*) FROM waitlist q WHERE q.workoutId = w.id) AS waitlistCount
    FROM workouts w
    WHERE w.deletedAt IS NOT NULL"""

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workouts WHERE deletedAt IS NULL ORDER BY start")
    fun observeActive(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts WHERE deletedAt IS NULL ORDER BY start")
    suspend fun active(): List<WorkoutEntity>

    @Query(TRASH_QUERY + " ORDER BY w.deletedAt DESC")
    fun observeTrash(): Flow<List<TrashedWorkoutRow>>

    @Query(TRASH_QUERY + " AND w.id = :id")
    suspend fun trashed(id: Int): TrashedWorkoutRow?

    @Query("SELECT * FROM workouts WHERE deletedAt IS NOT NULL AND start <= :now")
    suspend fun trashedStartedBefore(now: LocalDateTime): List<WorkoutEntity>

    @Query("SELECT COUNT(*) FROM workouts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(workout: WorkoutEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(workouts: List<WorkoutEntity>)

    @Update
    suspend fun update(workouts: List<WorkoutEntity>)

    @Query("UPDATE workouts SET deletedAt = :deletedAt WHERE id = :id")
    suspend fun setDeletedAt(id: Int, deletedAt: LocalDateTime?): Int

    @Delete
    suspend fun delete(workout: WorkoutEntity): Int
}

@Dao
interface BookingDao {
    @Query("SELECT * FROM bookings WHERE workoutId IN (SELECT id FROM workouts WHERE deletedAt IS NULL)")
    fun observeActive(): Flow<List<BookingEntity>>

    @Query("SELECT * FROM bookings WHERE workoutId IN (SELECT id FROM workouts WHERE deletedAt IS NULL)")
    suspend fun active(): List<BookingEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(bookings: List<BookingEntity>)

    @Update
    suspend fun update(bookings: List<BookingEntity>)

    @Query("DELETE FROM bookings WHERE workoutId = :workoutId")
    suspend fun deleteForWorkout(workoutId: Int)
}

@Dao
interface WaitlistDao {
    @Query("SELECT * FROM waitlist WHERE workoutId IN (SELECT id FROM workouts WHERE deletedAt IS NULL) ORDER BY workoutId, position")
    fun observeActive(): Flow<List<WaitlistEntity>>

    @Query("SELECT * FROM waitlist WHERE workoutId IN (SELECT id FROM workouts WHERE deletedAt IS NULL) ORDER BY workoutId, position")
    suspend fun active(): List<WaitlistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entries: List<WaitlistEntity>)

    @Query("DELETE FROM waitlist WHERE workoutId = :workoutId")
    suspend fun deleteForWorkout(workoutId: Int)
}

@Dao
interface MemberDao {
    @Query("SELECT * FROM members ORDER BY id")
    fun observeMembers(): Flow<List<MemberEntity>>

    @Query("SELECT * FROM members ORDER BY id")
    suspend fun members(): List<MemberEntity>

    @Query("SELECT * FROM trainers ORDER BY id")
    fun observeTrainers(): Flow<List<TrainerEntity>>

    @Query("SELECT * FROM trainers ORDER BY id")
    suspend fun trainers(): List<TrainerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMembers(members: List<MemberEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrainers(trainers: List<TrainerEntity>)

    @Update
    suspend fun updateMembers(members: List<MemberEntity>)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 0")
    fun observe(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 0")
    suspend fun get(): SettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: SettingsEntity)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity ORDER BY at DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ActivityEntity>>

    @Insert
    suspend fun insert(entry: ActivityEntity): Long

    @Query("DELETE FROM activity")
    suspend fun clear()
}
