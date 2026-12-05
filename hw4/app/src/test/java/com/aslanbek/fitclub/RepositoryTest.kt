package com.aslanbek.fitclub

import com.aslanbek.fitclub.data.SampleData
import com.aslanbek.fitclub.domain.WorkoutField
import com.aslanbek.fitclub.domain.WorkoutValidation
import com.aslanbek.fitclub.model.ActivityType
import com.aslanbek.fitclub.model.BookingResult
import com.aslanbek.fitclub.model.BookingStatus
import com.aslanbek.fitclub.model.DeleteResult
import com.aslanbek.fitclub.model.Membership
import com.aslanbek.fitclub.model.Participation
import com.aslanbek.fitclub.model.RestoreResult
import com.aslanbek.fitclub.ui.activity.ActivityFilter
import com.aslanbek.fitclub.ui.activity.ActivityViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RepositoryTest {
    private val now = LocalDateTime.of(2026, 10, 28, 14, 7)

    @Test
    fun `create, edit, delete and restore a class`() = runBlocking<Unit> {
        val repository = testRepository({ now })
        val template = repository.snapshot().workouts.first { it.start > now.plusDays(2) }

        val created = repository.saveWorkout(
            template.toInput(title = "Sunset Yoga", start = now.plusDays(1).withHour(22).withMinute(0), room = "Roof"),
            editingId = null
        )
        assertTrue(created is WorkoutValidation.Valid)
        val id = (created as WorkoutValidation.Valid).workout.id
        assertEquals("Sunset Yoga", repository.snapshot().workout(id)?.title)

        val workout = repository.snapshot().workout(id)!!
        val edited = repository.saveWorkout(workout.toInput(title = "Sunset Stretch", capacity = 20), editingId = id)
        assertTrue(edited is WorkoutValidation.Valid)
        assertEquals("Sunset Stretch", repository.snapshot().workout(id)?.title)
        assertEquals(20, repository.snapshot().workout(id)?.capacity)

        assertTrue(repository.book(id) is BookingResult.Booked)
        val deleted = repository.deleteWorkout(id)
        assertEquals(1, (deleted as DeleteResult.Deleted).bookedCount)
        assertNull(repository.snapshot().workout(id))
        val trash = repository.trash.first()
        assertEquals(listOf(id), trash.map { it.workout.id })
        assertEquals(1, trash.single().bookedCount)

        assertTrue(repository.restoreWorkout(id) is RestoreResult.Restored)
        val restored = repository.snapshot()
        assertNotNull(restored.workout(id))
        assertEquals(Participation.Booked, restored.participation(id))
        assertTrue(repository.trash.first().isEmpty())
    }

    @Test
    fun `delete forever removes the class and its bookings`() = runBlocking<Unit> {
        val repository = testRepository({ now })
        val club = repository.snapshot()
        val target = club.workouts.first { it.start > now.plusDays(1) && club.takenSpots(it.id) > 0 }

        repository.deleteWorkout(target.id)
        assertTrue(repository.deleteForever(target.id))
        assertTrue(repository.trash.first().isEmpty())
        assertTrue(repository.restoreWorkout(target.id) is RestoreResult.NotInTrash)
        assertTrue(repository.snapshot().bookings.none { it.workoutId == target.id })
    }

    @Test
    fun `edit keeps booked members and can't go below them`() = runBlocking<Unit> {
        val repository = testRepository({ now })
        val club = repository.snapshot()
        val full = club.workouts.first { club.participation(it.id) is Participation.Waitlisted }
        val booked = club.takenSpots(full.id)

        val tooSmall = repository.saveWorkout(full.toInput(capacity = booked - 1), editingId = full.id)
        assertEquals(WorkoutField.CAPACITY, (tooSmall as WorkoutValidation.Invalid).field)

        assertTrue(repository.saveWorkout(full.toInput(), editingId = full.id) is WorkoutValidation.Valid)
    }

    @Test
    fun `more capacity books the first member from the waitlist`() = runBlocking<Unit> {
        val repository = testRepository({ now })
        repository.setMembership(Membership.PREMIUM)
        val club = repository.snapshot()
        val full = club.workouts.first { club.participation(it.id) is Participation.Waitlisted }
        assertEquals(Participation.Waitlisted(1), club.participation(full.id))

        repository.saveWorkout(full.toInput(capacity = full.capacity + 1), editingId = full.id)

        assertEquals(Participation.Booked, repository.snapshot().participation(full.id))
        val types = repository.activity.first().map { it.type }
        assertTrue(ActivityType.CLASS_UPDATED in types)
        assertTrue(ActivityType.PROMOTED in types)
    }

    @Test
    fun `restore is refused when the room was taken meanwhile`() = runBlocking<Unit> {
        val repository = testRepository({ now })
        val club = repository.snapshot()
        val target = club.workouts.first { it.start > now.plusDays(2) }
        repository.deleteWorkout(target.id)

        val replacement = repository.saveWorkout(target.toInput(title = "Replacement"), editingId = null)
        assertTrue(replacement is WorkoutValidation.Valid)

        assertTrue(repository.restoreWorkout(target.id) is RestoreResult.Conflict)
        assertEquals(1, repository.trash.first().size)
    }

    @Test
    fun `started classes can't be edited or deleted`() = runBlocking<Unit> {
        val repository = testRepository({ now })
        val past = repository.snapshot().workouts.first { it.end < now }
        assertTrue(repository.deleteWorkout(past.id) is DeleteResult.AlreadyStarted)
        val edit = repository.saveWorkout(past.toInput(start = now.plusDays(1)), editingId = past.id)
        assertTrue(edit is WorkoutValidation.Invalid)
    }

    @Test
    fun `every booking action is written to the history`() = runBlocking<Unit> {
        val repository = testRepository({ now })
        val club = repository.snapshot()
        val open = club.workouts.first {
            it.start > now.plusDays(3) && club.spotsLeft(it) > 0 && club.participation(it.id) == Participation.None
        }
        repository.setMembership(Membership.PREMIUM)
        repository.book(open.id)
        repository.cancel(open.id)
        val soon = club.workouts.first { it.title == "Core Blast" }
        repository.checkIn(soon.id)

        val history = repository.activity.first()
        assertEquals(
            listOf(ActivityType.CHECKED_IN, ActivityType.CANCELLED, ActivityType.BOOKED, ActivityType.MEMBERSHIP_CHANGED),
            history.map { it.type }
        )
        assertEquals(open.id, history[1].workoutId)

        val state = ActivityViewModel.buildState(repository.snapshot(), history, emptyList(), ActivityFilter.SCHEDULE)
        assertTrue(state.days.isEmpty())
        assertTrue(state.hasHistory)
        assertEquals(1, ActivityViewModel.buildState(repository.snapshot(), history, emptyList(), ActivityFilter.ALL).week.attended)
    }

    @Test
    fun `data survives a restart and the schedule is extended`() = runBlocking<Unit> {
        val dataSource = InMemoryClubDataSource()
        val first = testRepository({ now }, dataSource)
        val club = first.snapshot()
        val open = club.workouts.first { it.start > now.plusDays(3) && club.spotsLeft(it) > 0 && club.participation(it.id) == Participation.None }
        first.book(open.id)

        val later = now.plusDays(3)
        val second = testRepository({ later }, dataSource)
        second.initialize()
        val reopened = second.snapshot()

        assertEquals(Participation.Booked, reopened.participation(open.id))
        val lastDay = later.toLocalDate().plusDays(SampleData.DAYS_AHEAD - 1)
        assertTrue(reopened.workouts.any { it.start.toLocalDate() == lastDay })
        assertTrue(reopened.bookingsOf(SampleData.YOU).any { it.status == BookingStatus.NO_SHOW && it.updatedAt > now })
        assertFalse(second.activity.first().none { it.type == ActivityType.NO_SHOW })
    }
}
