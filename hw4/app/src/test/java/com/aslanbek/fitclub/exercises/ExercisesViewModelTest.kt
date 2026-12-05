package com.aslanbek.fitclub.exercises

import androidx.lifecycle.SavedStateHandle
import com.aslanbek.fitclub.data.remote.ApiError
import com.aslanbek.fitclub.data.remote.ApiResult
import com.aslanbek.fitclub.model.ExerciseCategory
import com.aslanbek.fitclub.ui.exercises.ExerciseListState
import com.aslanbek.fitclub.ui.exercises.ExercisesUiState
import com.aslanbek.fitclub.ui.exercises.ExercisesViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExercisesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeExerciseRepository()

    private fun TestScope.observe(viewModel: ExercisesViewModel): () -> ExercisesUiState {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return {
            runCurrent()
            viewModel.uiState.value
        }
    }

    private fun ExercisesUiState.success() = list as ExerciseListState.Success

    @Test
    fun `shows loading, then the first page and the categories`() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.gate = gate
        repository.pages[null to 0] = page(summary(1, "Crunches"), summary(2, "Plank"), nextOffset = 20)

        val viewModel = ExercisesViewModel(repository, SavedStateHandle())
        val state = observe(viewModel)
        assertEquals(ExerciseListState.Loading, state().list)

        gate.complete(Unit)

        val list = state().success()
        assertEquals(listOf("Crunches", "Plank"), list.exercises.map { it.name })
        assertTrue(list.canLoadMore)
        assertTrue(list.autoLoadMore)
        assertEquals(listOf("Abs", "Chest"), state().categories.map { it.name })
        assertEquals(listOf<Pair<Int?, Int>>(null to 0), repository.pageRequests)
    }

    @Test
    fun `error state, then retry loads the list`() = runTest {
        repository.pages[null to 0] = ApiResult.Failure(ApiError.NoConnection)
        val viewModel = ExercisesViewModel(repository, SavedStateHandle())
        val state = observe(viewModel)

        assertEquals(ExerciseListState.Error(ApiError.NoConnection.userMessage), state().list)

        repository.pages[null to 0] = page(summary(1, "Crunches"))
        viewModel.retry()

        assertEquals(listOf("Crunches"), state().success().exercises.map { it.name })
    }

    @Test
    fun `load more appends the next page and stops at the end`() = runTest {
        repository.pages[null to 0] = page(summary(1, "Crunches"), summary(2, "Plank"), nextOffset = 2)
        repository.pages[null to 2] = page(summary(3, "Burpee"), nextOffset = null)
        val viewModel = ExercisesViewModel(repository, SavedStateHandle())
        val state = observe(viewModel)

        viewModel.loadMore()

        val list = state().success()
        assertEquals(listOf("Crunches", "Plank", "Burpee"), list.exercises.map { it.name })
        assertFalse(list.canLoadMore)
        assertFalse(list.autoLoadMore)

        viewModel.loadMore()
        assertEquals(2, repository.pageRequests.size)
    }

    @Test
    fun `failed load more keeps the loaded exercises and can be retried`() = runTest {
        repository.pages[null to 0] = page(summary(1, "Crunches"), summary(2, "Plank"), nextOffset = 2)
        repository.pages[null to 2] = ApiResult.Failure(ApiError.Timeout)
        val viewModel = ExercisesViewModel(repository, SavedStateHandle())
        val state = observe(viewModel)

        viewModel.loadMore()

        val failed = state().success()
        assertEquals(2, failed.exercises.size)
        assertEquals(ApiError.Timeout.userMessage, failed.loadMoreError)
        assertFalse("no automatic retries after an error", failed.autoLoadMore)

        repository.pages[null to 2] = page(summary(3, "Burpee"))
        viewModel.loadMore()

        val recovered = state().success()
        assertEquals(3, recovered.exercises.size)
        assertNull(recovered.loadMoreError)
    }

    @Test
    fun `selecting a category reloads from the first page`() = runTest {
        repository.pages[null to 0] = page(summary(1, "Crunches"))
        repository.pages[11 to 0] = page(summary(5, "Bench press"))
        val viewModel = ExercisesViewModel(repository, SavedStateHandle())
        val state = observe(viewModel)

        viewModel.onCategorySelected(11)

        assertEquals(11, state().selectedCategoryId)
        assertEquals(listOf("Bench press"), state().success().exercises.map { it.name })
        assertEquals(11 to 0, repository.pageRequests.last())

        viewModel.onCategorySelected(11)
        assertEquals("same category doesn't reload", 2, repository.pageRequests.size)
    }

    @Test
    fun `category saved before process death is used for the first request`() = runTest {
        repository.pages[10 to 0] = page(summary(1, "Crunches"))

        val viewModel = ExercisesViewModel(repository, SavedStateHandle(mapOf("exerciseCategory" to 10)))
        val state = observe(viewModel)

        assertEquals(listOf<Pair<Int?, Int>>(10 to 0), repository.pageRequests)
        assertEquals(10, state().selectedCategoryId)
    }

    @Test
    fun `search filters loaded exercises by name, muscle and equipment`() = runTest {
        repository.pages[null to 0] = page(
            summary(1, "Crunches", muscles = listOf("Obliques")),
            summary(2, "Bench press", equipment = listOf("Barbell")),
            summary(3, "Plank"),
            nextOffset = 3
        )
        val viewModel = ExercisesViewModel(repository, SavedStateHandle())
        val state = observe(viewModel)

        viewModel.onQueryChange("bar")
        assertEquals(listOf("Bench press"), state().success().exercises.map { it.name })
        assertEquals(3, state().success().loadedCount)
        assertFalse("searching doesn't page automatically", state().success().autoLoadMore)

        viewModel.onQueryChange("  OBLI ")
        assertEquals(listOf("Crunches"), state().success().exercises.map { it.name })

        viewModel.onQueryChange("plank")
        assertEquals(listOf("Plank"), state().success().exercises.map { it.name })

        viewModel.onQueryChange("")
        assertEquals(3, state().success().exercises.size)
        assertTrue(state().success().autoLoadMore)
    }

    @Test
    fun `empty category is a success with no exercises`() = runTest {
        repository.pages[null to 0] = page(nextOffset = null)
        val viewModel = ExercisesViewModel(repository, SavedStateHandle())
        val state = observe(viewModel)

        val list = state().success()
        assertTrue(list.exercises.isEmpty())
        assertFalse(list.canLoadMore)
    }

    @Test
    fun `failed refresh keeps the list and shows a message`() = runTest {
        repository.pages[null to 0] = page(summary(1, "Crunches"))
        val viewModel = ExercisesViewModel(repository, SavedStateHandle())
        val state = observe(viewModel)

        repository.pages[null to 0] = ApiResult.Failure(ApiError.NoConnection)
        viewModel.refresh()

        val list = state().success()
        assertEquals(listOf("Crunches"), list.exercises.map { it.name })
        assertFalse(list.isRefreshing)
        assertTrue(repository.forcedRefreshes.last())
        assertEquals("Couldn't refresh. ${ApiError.NoConnection.userMessage}", viewModel.messages.first())
    }

    @Test
    fun `exercises still load when categories fail, and categories are asked again on refresh`() = runTest {
        repository.categories = ApiResult.Failure(ApiError.Server(503))
        repository.pages[null to 0] = page(summary(1, "Crunches"))
        val viewModel = ExercisesViewModel(repository, SavedStateHandle())
        val state = observe(viewModel)

        assertTrue(state().categories.isEmpty())
        assertEquals(1, state().success().exercises.size)

        repository.categories = ApiResult.Success(listOf(ExerciseCategory(10, "Abs")))
        viewModel.refresh()

        assertEquals(2, repository.categoryRequests)
        assertEquals(listOf("Abs"), state().categories.map { it.name })
    }
}
