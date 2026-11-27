package com.aslanbek.fitclub.data.local

import com.aslanbek.fitclub.model.ActivityEntry
import com.aslanbek.fitclub.model.Booking
import com.aslanbek.fitclub.model.Member
import com.aslanbek.fitclub.model.TrashedWorkout
import com.aslanbek.fitclub.model.Trainer
import com.aslanbek.fitclub.model.Workout

fun TrainerEntity.toModel() = Trainer(id, name, specialty, bio)
fun Trainer.toEntity() = TrainerEntity(id, name, specialty, bio)

fun MemberEntity.toModel() = Member(id, name, membership)
fun Member.toEntity() = MemberEntity(id, name, membership)

fun WorkoutEntity.toModel() = Workout(
    id = id,
    title = title,
    type = type,
    intensity = intensity,
    trainerId = trainerId,
    room = room,
    start = start,
    durationMinutes = durationMinutes,
    capacity = capacity,
    description = description
)

fun Workout.toEntity() = WorkoutEntity(
    id = id,
    title = title,
    type = type,
    intensity = intensity,
    trainerId = trainerId,
    room = room,
    start = start,
    durationMinutes = durationMinutes,
    capacity = capacity,
    description = description
)

fun BookingEntity.toModel() = Booking(id, workoutId, memberId, status, updatedAt)
fun Booking.toEntity() = BookingEntity(id, workoutId, memberId, status, updatedAt)

fun List<WaitlistEntity>.toWaitlists(): Map<Int, List<Int>> =
    groupBy { it.workoutId }.mapValues { (_, entries) -> entries.sortedBy { it.position }.map { it.memberId } }

fun waitlistEntities(workoutId: Int, memberIds: List<Int>): List<WaitlistEntity> =
    memberIds.mapIndexed { position, memberId -> WaitlistEntity(workoutId, memberId, position) }

fun ActivityEntity.toModel() = ActivityEntry(id, at, type, workoutId, title, details)

fun TrashedWorkoutRow.toModel() = TrashedWorkout(
    workout = workout.toModel(),
    deletedAt = checkNotNull(workout.deletedAt),
    bookedCount = bookedCount,
    waitlistCount = waitlistCount
)
