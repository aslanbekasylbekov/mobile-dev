package com.aslanbek.fitclub

import com.aslanbek.fitclub.data.DefaultFitClubRepository
import com.aslanbek.fitclub.domain.NewWorkoutInput
import com.aslanbek.fitclub.model.Workout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

fun testRepository(
    now: () -> LocalDateTime,
    dataSource: InMemoryClubDataSource = InMemoryClubDataSource()
) = DefaultFitClubRepository(
    dataSource = dataSource,
    scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
    clock = now
)

fun Workout.toInput(
    title: String = this.title,
    start: LocalDateTime = this.start,
    duration: Int = durationMinutes,
    capacity: Int = this.capacity,
    room: String = this.room,
    trainerId: Int = this.trainerId
) = NewWorkoutInput(
    title = title,
    type = type,
    intensity = intensity,
    trainerId = trainerId,
    date = start.toLocalDate(),
    time = start.format(DateTimeFormatter.ofPattern("HH:mm")),
    duration = duration.toString(),
    capacity = capacity.toString(),
    room = room,
    description = description
)
