package com.aslanbek.fitclub.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aslanbek.fitclub.data.ExerciseRepository
import com.aslanbek.fitclub.data.remote.ApiError
import com.aslanbek.fitclub.data.remote.ApiResult
import com.aslanbek.fitclub.model.ExerciseDetails
import com.aslanbek.fitclub.ui.navigation.Routes
import com.aslanbek.fitclub.ui.util.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ExerciseDetailsUiState {
    data object Loading : ExerciseDetailsUiState
    data class Error(val message: String, val canRetry: Boolean) : ExerciseDetailsUiState
    data class Success(val exercise: ExerciseDetails) : ExerciseDetailsUiState
}

class ExerciseDetailsViewModel(
    private val repository: ExerciseRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val exerciseId: Int = checkNotNull(savedStateHandle.get<Int>(Routes.EXERCISE_ID)) { "exerciseId is missing" }

    private val _uiState = MutableStateFlow<ExerciseDetailsUiState>(ExerciseDetailsUiState.Loading)
    val uiState: StateFlow<ExerciseDetailsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        load(forceRefresh = false)
    }

    fun retry() = load(forceRefresh = false)

    fun refresh() = load(forceRefresh = true)

    private fun load(forceRefresh: Boolean) {
        loadJob?.cancel()
        _uiState.value = ExerciseDetailsUiState.Loading
        loadJob = viewModelScope.launch {
            _uiState.value = when (val result = repository.getExercise(exerciseId, forceRefresh)) {
                is ApiResult.Success -> ExerciseDetailsUiState.Success(result.data)
                is ApiResult.Failure -> ExerciseDetailsUiState.Error(
                    message = result.error.userMessage,
                    canRetry = result.error != ApiError.NotFound
                )
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { ExerciseDetailsViewModel(appContainer().exerciseRepository, createSavedStateHandle()) }
        }
    }
}
