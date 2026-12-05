package com.aslanbek.fitclub.exercises

import com.aslanbek.fitclub.data.ExerciseRepository
import com.aslanbek.fitclub.data.remote.ApiError
import com.aslanbek.fitclub.data.remote.ApiResult
import com.aslanbek.fitclub.model.ExerciseCategory
import com.aslanbek.fitclub.model.ExerciseDetails
import com.aslanbek.fitclub.model.ExercisePage
import com.aslanbek.fitclub.model.ExerciseSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

class FakeExerciseRepository : ExerciseRepository {
    var categories: ApiResult<List<ExerciseCategory>> = ApiResult.Success(
        listOf(ExerciseCategory(10, "Abs"), ExerciseCategory(11, "Chest"))
    )
    val pages = mutableMapOf<Pair<Int?, Int>, ApiResult<ExercisePage>>()
    val details = mutableMapOf<Int, ApiResult<ExerciseDetails>>()

    var gate: CompletableDeferred<Unit>? = null

    val pageRequests = mutableListOf<Pair<Int?, Int>>()
    var categoryRequests = 0
    val forcedRefreshes = mutableListOf<Boolean>()

    override suspend fun getCategories(forceRefresh: Boolean): ApiResult<List<ExerciseCategory>> {
        categoryRequests++
        return categories
    }

    override suspend fun getExercises(categoryId: Int?, offset: Int, forceRefresh: Boolean): ApiResult<ExercisePage> {
        pageRequests += categoryId to offset
        forcedRefreshes += forceRefresh
        gate?.await()
        return pages[categoryId to offset] ?: ApiResult.Failure(ApiError.NotFound)
    }

    override suspend fun getExercise(id: Int, forceRefresh: Boolean): ApiResult<ExerciseDetails> {
        gate?.await()
        return details[id] ?: ApiResult.Failure(ApiError.NotFound)
    }
}

fun summary(id: Int, name: String, muscles: List<String> = emptyList(), equipment: List<String> = emptyList()) =
    ExerciseSummary(
        id = id,
        name = name,
        category = "Abs",
        primaryMuscles = muscles,
        equipment = equipment,
        imageUrl = null
    )

fun page(vararg exercises: ExerciseSummary, nextOffset: Int? = null) =
    ApiResult.Success(ExercisePage(exercises.toList(), totalCount = 100, nextOffset = nextOffset))

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher()
) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}
