package com.aslanbek.fitclub.ui.activity

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aslanbek.fitclub.data.FitClubRepository
import com.aslanbek.fitclub.domain.ClubState
import com.aslanbek.fitclub.domain.startOfWeek
import com.aslanbek.fitclub.model.ActivityEntry
import com.aslanbek.fitclub.model.ActivityType
import com.aslanbek.fitclub.model.TrashedWorkout
import com.aslanbek.fitclub.model.Workout
import com.aslanbek.fitclub.ui.util.Formats
import com.aslanbek.fitclub.ui.util.appContainer
import com.aslanbek.fitclub.ui.util.toMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

enum class ActivityFilter(val label: String, val types: Set<ActivityType>) {
    ALL("All", ActivityType.entries.toSet()),
    BOOKINGS(
        "My bookings",
        setOf(
            ActivityType.BOOKED, ActivityType.WAITLISTED, ActivityType.LEFT_WAITLIST, ActivityType.PROMOTED,
            ActivityType.SKIPPED, ActivityType.CANCELLED, ActivityType.LATE_CANCELLED, ActivityType.CHECKED_IN,
            ActivityType.NO_SHOW, ActivityType.MEMBERSHIP_CHANGED
        )
    ),
    SCHEDULE(
        "Schedule changes",
        setOf(
            ActivityType.CLASS_CREATED, ActivityType.CLASS_UPDATED, ActivityType.CLASS_DELETED,
            ActivityType.CLASS_RESTORED, ActivityType.CLASS_PURGED
        )
    )
}

data class TrashRow(
    val workout: Workout,
    val trainerName: String,
    val whenText: String,
    val deletedText: String,
    val bookedCount: Int,
    val waitlistCount: Int,
    val canRestore: Boolean
)

data class ActivityRow(
    val entry: ActivityEntry,
    val time: String,
    val canOpen: Boolean
)

data class ActivityDay(val date: LocalDate, val label: String, val rows: List<ActivityRow>)

data class WeekSummary(val booked: Int, val attended: Int, val cancelled: Int, val strikes: Int)

data class ActivityUiState(
    val isLoading: Boolean = true,
    val filter: ActivityFilter = ActivityFilter.ALL,
    val trash: List<TrashRow> = emptyList(),
    val days: List<ActivityDay> = emptyList(),
    val week: WeekSummary = WeekSummary(0, 0, 0, 0),
    val hasHistory: Boolean = false,
    val isBusy: Boolean = false
)

class ActivityViewModel(
    private val repository: FitClubRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val filter = savedStateHandle.getStateFlow(KEY_FILTER, ActivityFilter.ALL)
    private val busy = MutableStateFlow(false)
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    val uiState: StateFlow<ActivityUiState> =
        combine(repository.club, repository.activity, repository.trash, filter, busy) { club, entries, trash, selected, isBusy ->
            buildState(club, entries, trash, selected).copy(isBusy = isBusy)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityUiState())

    fun onFilterChange(value: ActivityFilter) {
        savedStateHandle[KEY_FILTER] = value
    }

    fun restore(workoutId: Int) = launchOnce {
        _messages.send(repository.restoreWorkout(workoutId).toMessage())
    }

    fun deleteForever(workoutId: Int) = launchOnce {
        val message = if (repository.deleteForever(workoutId)) "Deleted forever" else "This class is no longer in the trash"
        _messages.send(message)
    }

    fun clearHistory() = launchOnce {
        repository.clearActivity()
        _messages.send("History cleared")
    }

    private fun launchOnce(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                busy.value = false
            }
        }
    }

    companion object {
        private const val KEY_FILTER = "filter"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { ActivityViewModel(appContainer().repository, createSavedStateHandle()) }
        }

        fun buildState(
            club: ClubState,
            entries: List<ActivityEntry>,
            trash: List<TrashedWorkout>,
            filter: ActivityFilter
        ): ActivityUiState {
            val today = club.today
            val activeIds = club.workouts.mapTo(HashSet()) { it.id }

            val trashRows = trash.map { item ->
                TrashRow(
                    workout = item.workout,
                    trainerName = club.trainer(item.workout.trainerId)?.name ?: "Trainer",
                    whenText = Formats.whenText(item.workout, today),
                    deletedText = "Deleted ${relativeTime(item.deletedAt, club.now)}",
                    bookedCount = item.bookedCount,
                    waitlistCount = item.waitlistCount,
                    canRestore = item.workout.start > club.now
                )
            }

            val days = entries
                .filter { it.type in filter.types }
                .sortedWith(compareByDescending<ActivityEntry> { it.at }.thenByDescending { it.id })
                .groupBy { it.at.toLocalDate() }
                .map { (date, dayEntries) ->
                    ActivityDay(
                        date = date,
                        label = Formats.relativeDay(date, today),
                        rows = dayEntries.map { entry ->
                            ActivityRow(
                                entry = entry,
                                time = Formats.time(entry.at),
                                canOpen = entry.workoutId != null && entry.workoutId in activeIds
                            )
                        }
                    )
                }

            val weekStart = today.startOfWeek()
            val thisWeek = entries.filter { it.at.toLocalDate() >= weekStart }
            fun count(vararg types: ActivityType) = thisWeek.count { it.type in types }

            return ActivityUiState(
                isLoading = false,
                filter = filter,
                trash = trashRows,
                days = days,
                week = WeekSummary(
                    booked = count(ActivityType.BOOKED, ActivityType.PROMOTED),
                    attended = count(ActivityType.CHECKED_IN),
                    cancelled = count(ActivityType.CANCELLED, ActivityType.LATE_CANCELLED),
                    strikes = count(ActivityType.LATE_CANCELLED, ActivityType.NO_SHOW)
                ),
                hasHistory = entries.isNotEmpty()
            )
        }

        fun relativeTime(at: LocalDateTime, now: LocalDateTime): String {
            val minutes = Duration.between(at, now).toMinutes()
            return when {
                minutes < 1 -> "just now"
                minutes < 60 -> "$minutes min ago"
                minutes < 24 * 60 -> "${minutes / 60} h ago"
                else -> "on ${Formats.dayMonth(at.toLocalDate())}"
            }
        }
    }
}
