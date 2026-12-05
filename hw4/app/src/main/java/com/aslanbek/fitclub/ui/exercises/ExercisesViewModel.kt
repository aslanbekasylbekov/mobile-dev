package com.aslanbek.fitclub.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aslanbek.fitclub.data.ExerciseRepository
import com.aslanbek.fitclub.data.remote.ApiResult
import com.aslanbek.fitclub.model.ExerciseCategory
import com.aslanbek.fitclub.model.ExerciseSummary
import com.aslanbek.fitclub.ui.util.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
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

sealed interface ExerciseListState {
    data object Loading : ExerciseListState

    data class Error(val message: String) : ExerciseListState

    data class Success(
        val exercises: List<ExerciseSummary>,
        val loadedCount: Int,
        val nextOffset: Int?,
        val isRefreshing: Boolean = false,
        val isLoadingMore: Boolean = false,
        val loadMoreError: String? = null,
        val autoLoadMore: Boolean = false
    ) : ExerciseListState {
        val canLoadMore: Boolean get() = nextOffset != null
    }
}

data class ExercisesUiState(
    val categories: List<ExerciseCategory> = emptyList(),
    val selectedCategoryId: Int = ExercisesViewModel.ALL_CATEGORIES,
    val query: String = "",
    val list: ExerciseListState = ExerciseListState.Loading
)

class ExercisesViewModel(
    private val repository: ExerciseRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val selectedCategory = savedStateHandle.getStateFlow(KEY_CATEGORY, ALL_CATEGORIES)
    private val query = savedStateHandle.getStateFlow(KEY_QUERY, "")

    private val categories = MutableStateFlow<List<ExerciseCategory>>(emptyList())
    private val list = MutableStateFlow<ExerciseListState>(ExerciseListState.Loading)
    private var loadJob: Job? = null

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    val uiState: StateFlow<ExercisesUiState> =
        combine(categories, selectedCategory, query, list) { loadedCategories, categoryId, text, loaded ->
            buildState(loadedCategories, categoryId, text, loaded)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExercisesUiState())

    init {
        loadFirstPage(refresh = false)
    }

    fun onCategorySelected(categoryId: Int) {
        if (categoryId == selectedCategory.value) return
        savedStateHandle[KEY_CATEGORY] = categoryId
        loadFirstPage(refresh = false)
    }

    fun onQueryChange(value: String) {
        savedStateHandle[KEY_QUERY] = value
    }

    fun retry() = loadFirstPage(refresh = false)

    fun refresh() = loadFirstPage(refresh = true)

    fun loadMore() {
        val current = list.value as? ExerciseListState.Success ?: return
        val offset = current.nextOffset ?: return
        if (current.isLoadingMore || current.isRefreshing || loadJob?.isActive == true) return

        val categoryId = selectedCategoryOrNull()
        list.value = current.copy(isLoadingMore = true, loadMoreError = null)
        loadJob = viewModelScope.launch {
            val result = repository.getExercises(categoryId, offset)
            list.update { state ->
                if (state !is ExerciseListState.Success) return@update state
                when (result) {
                    is ApiResult.Success -> {
                        val all = (state.exercises + result.data.exercises).distinctBy { it.id }
                        state.copy(
                            exercises = all,
                            loadedCount = all.size,
                            nextOffset = result.data.nextOffset,
                            isLoadingMore = false
                        )
                    }
                    is ApiResult.Failure -> state.copy(isLoadingMore = false, loadMoreError = result.error.userMessage)
                }
            }
        }
    }

    private fun loadFirstPage(refresh: Boolean) {
        loadJob?.cancel()
        val previous = list.value
        list.value = if (refresh && previous is ExerciseListState.Success) {
            previous.copy(isRefreshing = true, isLoadingMore = false, loadMoreError = null)
        } else {
            ExerciseListState.Loading
        }

        val categoryId = selectedCategoryOrNull()
        loadJob = viewModelScope.launch {
            val categoriesRequest = if (refresh || categories.value.isEmpty()) {
                async { repository.getCategories(forceRefresh = refresh) }
            } else {
                null
            }
            val pageResult = repository.getExercises(categoryId, offset = 0, forceRefresh = refresh)
            val categoriesResult = categoriesRequest?.await()
            if (categoriesResult is ApiResult.Success) categories.value = categoriesResult.data

            list.value = when (pageResult) {
                is ApiResult.Success -> ExerciseListState.Success(
                    exercises = pageResult.data.exercises,
                    loadedCount = pageResult.data.exercises.size,
                    nextOffset = pageResult.data.nextOffset
                )
                is ApiResult.Failure -> if (refresh && previous is ExerciseListState.Success) {
                    _messages.send("Couldn't refresh. ${pageResult.error.userMessage}")
                    previous.copy(isRefreshing = false)
                } else {
                    ExerciseListState.Error(pageResult.error.userMessage)
                }
            }
        }
    }

    private fun selectedCategoryOrNull(): Int? = selectedCategory.value.takeIf { it != ALL_CATEGORIES }

    companion object {
        const val ALL_CATEGORIES = -1
        private const val KEY_CATEGORY = "exerciseCategory"
        private const val KEY_QUERY = "exerciseQuery"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { ExercisesViewModel(appContainer().exerciseRepository, createSavedStateHandle()) }
        }

        fun buildState(
            categories: List<ExerciseCategory>,
            selectedCategoryId: Int,
            query: String,
            list: ExerciseListState
        ): ExercisesUiState {
            val shownList = if (list is ExerciseListState.Success) {
                val filtered = filter(list.exercises, query)
                list.copy(
                    exercises = filtered,
                    loadedCount = list.exercises.size,
                    autoLoadMore = list.canLoadMore && query.isBlank() &&
                        !list.isLoadingMore && !list.isRefreshing && list.loadMoreError == null
                )
            } else {
                list
            }
            return ExercisesUiState(
                categories = categories,
                selectedCategoryId = selectedCategoryId,
                query = query,
                list = shownList
            )
        }

        fun filter(exercises: List<ExerciseSummary>, query: String): List<ExerciseSummary> {
            val q = query.trim()
            if (q.isEmpty()) return exercises
            return exercises.filter { exercise ->
                exercise.name.contains(q, ignoreCase = true) ||
                    exercise.primaryMuscles.any { it.contains(q, ignoreCase = true) } ||
                    exercise.equipment.any { it.contains(q, ignoreCase = true) }
            }
        }
    }
}
