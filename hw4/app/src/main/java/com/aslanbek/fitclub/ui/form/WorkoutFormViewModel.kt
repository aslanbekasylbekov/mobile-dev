package com.aslanbek.fitclub.ui.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aslanbek.fitclub.data.FitClubRepository
import com.aslanbek.fitclub.data.SampleData
import com.aslanbek.fitclub.domain.ClubRules
import com.aslanbek.fitclub.domain.ClubState
import com.aslanbek.fitclub.domain.NewWorkoutInput
import com.aslanbek.fitclub.domain.WorkoutField
import com.aslanbek.fitclub.domain.WorkoutValidation
import com.aslanbek.fitclub.model.Intensity
import com.aslanbek.fitclub.model.Trainer
import com.aslanbek.fitclub.model.Workout
import com.aslanbek.fitclub.model.WorkoutType
import com.aslanbek.fitclub.ui.navigation.Routes
import com.aslanbek.fitclub.ui.util.Formats
import com.aslanbek.fitclub.ui.util.appContainer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class WorkoutFormFields(
    val title: String = "",
    val type: WorkoutType = WorkoutType.YOGA,
    val intensity: Intensity = Intensity.MEDIUM,
    val trainerId: Int? = null,
    val dayIndex: Int = 1,
    val time: String = "18:00",
    val duration: String = "60",
    val capacity: String = "12",
    val room: String = "",
    val description: String = ""
)

sealed interface FormAction {
    data class Title(val value: String) : FormAction
    data class Type(val value: WorkoutType) : FormAction
    data class IntensityChanged(val value: Intensity) : FormAction
    data class TrainerChanged(val id: Int) : FormAction
    data class Day(val index: Int) : FormAction
    data class Time(val value: String) : FormAction
    data class Duration(val value: String) : FormAction
    data class Capacity(val value: String) : FormAction
    data class Room(val value: String) : FormAction
    data class Description(val value: String) : FormAction
    data object Save : FormAction
}

data class WorkoutFormUiState(
    val isLoading: Boolean = true,
    val isEditing: Boolean = false,
    val unavailable: String? = null,
    val today: LocalDate = LocalDate.now(),
    val days: List<LocalDate> = emptyList(),
    val trainers: List<Trainer> = emptyList(),
    val fields: WorkoutFormFields = WorkoutFormFields(),
    val errorField: WorkoutField? = null,
    val errorMessage: String? = null,
    val bookedCount: Int = 0,
    val isSaving: Boolean = false
) {
    fun errorFor(field: WorkoutField): String? = errorMessage.takeIf { errorField == field }
}

private data class FormState(
    val loaded: Boolean = false,
    val fields: WorkoutFormFields = WorkoutFormFields(),
    val errorField: WorkoutField? = null,
    val errorMessage: String? = null,
    val isSaving: Boolean = false
)

class WorkoutFormViewModel(
    private val repository: FitClubRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val editingId: Int? = savedStateHandle.get<Int>(Routes.WORKOUT_ID)?.takeIf { it != Routes.NO_WORKOUT }
    private val form = MutableStateFlow(FormState())
    private val _saved = Channel<String>(Channel.BUFFERED)

    val saved: Flow<String> = _saved.receiveAsFlow()

    val uiState: StateFlow<WorkoutFormUiState> = combine(repository.club, form) { club, state ->
        buildState(club, state, editingId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutFormUiState(isEditing = editingId != null))

    init {
        viewModelScope.launch {
            val club = repository.snapshot()
            val workout = editingId?.let { club.workout(it) }
            val fields = if (workout != null) workout.toFields(SampleData.upcomingDays(club.today)) else WorkoutFormFields()
            form.update { it.copy(loaded = true, fields = fields) }
        }
    }

    fun onAction(action: FormAction) {
        when (action) {
            is FormAction.Title -> edit(WorkoutField.TITLE) { it.copy(title = action.value) }
            is FormAction.Type -> edit(null) { fields ->
                val trainers = uiState.value.trainers
                val trainerId = fields.trainerId ?: trainers.firstOrNull { it.specialty == action.value }?.id
                fields.copy(type = action.value, trainerId = trainerId)
            }
            is FormAction.IntensityChanged -> edit(null) { it.copy(intensity = action.value) }
            is FormAction.TrainerChanged -> edit(WorkoutField.TRAINER) { it.copy(trainerId = action.id) }
            is FormAction.Day -> edit(WorkoutField.TIME) { it.copy(dayIndex = action.index) }
            is FormAction.Time -> edit(WorkoutField.TIME) { it.copy(time = action.value) }
            is FormAction.Duration -> edit(WorkoutField.DURATION) { it.copy(duration = action.value.filter(Char::isDigit)) }
            is FormAction.Capacity -> edit(WorkoutField.CAPACITY) { it.copy(capacity = action.value.filter(Char::isDigit)) }
            is FormAction.Room -> edit(WorkoutField.ROOM) { it.copy(room = action.value) }
            is FormAction.Description -> edit(null) { it.copy(description = action.value) }
            FormAction.Save -> save()
        }
    }

    private fun edit(field: WorkoutField?, change: (WorkoutFormFields) -> WorkoutFormFields) {
        form.update { state ->
            val clearError = field != null && state.errorField == field
            state.copy(
                fields = change(state.fields),
                errorField = if (clearError) null else state.errorField,
                errorMessage = if (clearError) null else state.errorMessage
            )
        }
    }

    private fun save() {
        val current = form.value
        if (current.isSaving || !current.loaded) return
        form.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val ui = uiState.value
            val input = current.fields.toInput(ui.days, ui.today)
            when (val result = repository.saveWorkout(input, editingId)) {
                is WorkoutValidation.Valid -> {
                    val workout = result.workout
                    val message = if (editingId == null) {
                        "Added \"${workout.title}\" · ${Formats.whenText(workout, ui.today)}"
                    } else {
                        "Saved changes to \"${workout.title}\""
                    }
                    form.update { it.copy(isSaving = false, errorField = null, errorMessage = null) }
                    _saved.send(message)
                }
                is WorkoutValidation.Invalid -> form.update {
                    it.copy(isSaving = false, errorField = result.field, errorMessage = result.message)
                }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { WorkoutFormViewModel(appContainer().repository, createSavedStateHandle()) }
        }

        private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

        private fun buildState(club: ClubState, form: FormState, editingId: Int?): WorkoutFormUiState {
            val days = SampleData.upcomingDays(club.today)
            val editing = editingId?.let { club.workout(it) }
            val unavailable = when {
                editingId == null || !form.loaded -> null
                editing == null -> "This class was deleted."
                !ClubRules.canChange(club, editing) -> "This class has already started, so it can't be edited."
                else -> null
            }
            return WorkoutFormUiState(
                isLoading = !form.loaded,
                isEditing = editingId != null,
                unavailable = unavailable,
                today = club.today,
                days = days,
                trainers = club.trainers,
                fields = form.fields,
                errorField = form.errorField,
                errorMessage = form.errorMessage,
                bookedCount = editingId?.let { club.takenSpots(it) } ?: 0,
                isSaving = form.isSaving
            )
        }

        fun Workout.toFields(days: List<LocalDate>): WorkoutFormFields = WorkoutFormFields(
            title = title,
            type = type,
            intensity = intensity,
            trainerId = trainerId,
            dayIndex = days.indexOf(start.toLocalDate()).coerceAtLeast(0),
            time = start.format(TIME),
            duration = durationMinutes.toString(),
            capacity = capacity.toString(),
            room = room,
            description = description
        )

        fun WorkoutFormFields.toInput(days: List<LocalDate>, today: LocalDate): NewWorkoutInput = NewWorkoutInput(
            title = title,
            type = type,
            intensity = intensity,
            trainerId = trainerId,
            date = days.getOrElse(dayIndex) { today },
            time = time,
            duration = duration,
            capacity = capacity,
            room = room,
            description = description
        )
    }
}
