package com.aslanbek.fitclub.exercises

import androidx.lifecycle.SavedStateHandle
import com.aslanbek.fitclub.data.remote.ApiError
import com.aslanbek.fitclub.data.remote.ApiResult
import com.aslanbek.fitclub.model.ExerciseDetails
import com.aslanbek.fitclub.ui.exercises.ExerciseDetailsUiState
import com.aslanbek.fitclub.ui.exercises.ExerciseDetailsViewModel
import com.aslanbek.fitclub.ui.navigation.Routes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseDetailsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeExerciseRepository()

    private val crunches = ExerciseDetails(
        id = 91,
        name = "Crunches",
        category = "Abs",
        description = "Lie on your back.",
        aliases = emptyList(),
        primaryMuscles = listOf("Obliques"),
        secondaryMuscles = emptyList(),
        equipment = listOf("Gym mat"),
        imageUrls = emptyList(),
        author = null
    )

    private fun viewModelFor(id: Int) =
        ExerciseDetailsViewModel(repository, SavedStateHandle(mapOf(Routes.EXERCISE_ID to id)))

    @Test
    fun `shows loading, then the exercise`() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.gate = gate
        repository.details[91] = ApiResult.Success(crunches)

        val viewModel = viewModelFor(91)
        assertEquals(ExerciseDetailsUiState.Loading, viewModel.uiState.value)

        gate.complete(Unit)
        runCurrent()
        assertEquals(ExerciseDetailsUiState.Success(crunches), viewModel.uiState.value)
    }

    @Test
    fun `network error can be retried`() = runTest {
        repository.details[91] = ApiResult.Failure(ApiError.NoConnection)
        val viewModel = viewModelFor(91)

        assertEquals(ExerciseDetailsUiState.Error(ApiError.NoConnection.userMessage, canRetry = true), viewModel.uiState.value)

        repository.details[91] = ApiResult.Success(crunches)
        viewModel.retry()

        assertEquals(ExerciseDetailsUiState.Success(crunches), viewModel.uiState.value)
    }

    @Test
    fun `missing exercise has no retry`() = runTest {
        val viewModel = viewModelFor(404)

        assertEquals(ExerciseDetailsUiState.Error(ApiError.NotFound.userMessage, canRetry = false), viewModel.uiState.value)
    }
}
