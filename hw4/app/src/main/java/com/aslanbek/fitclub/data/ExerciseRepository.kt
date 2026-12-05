package com.aslanbek.fitclub.data

import com.aslanbek.fitclub.data.remote.ApiError
import com.aslanbek.fitclub.data.remote.ApiResult
import com.aslanbek.fitclub.data.remote.WgerApi
import com.aslanbek.fitclub.data.remote.safeApiCall
import com.aslanbek.fitclub.data.remote.toDetails
import com.aslanbek.fitclub.data.remote.toModel
import com.aslanbek.fitclub.data.remote.toSummary
import com.aslanbek.fitclub.model.ExerciseCategory
import com.aslanbek.fitclub.model.ExerciseDetails
import com.aslanbek.fitclub.model.ExercisePage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface ExerciseRepository {
    suspend fun getCategories(forceRefresh: Boolean = false): ApiResult<List<ExerciseCategory>>

    suspend fun getExercises(categoryId: Int?, offset: Int, forceRefresh: Boolean = false): ApiResult<ExercisePage>

    suspend fun getExercise(id: Int, forceRefresh: Boolean = false): ApiResult<ExerciseDetails>
}

class NetworkExerciseRepository(
    private val api: WgerApi,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val pageSize: Int = PAGE_SIZE
) : ExerciseRepository {

    private val mutex = Mutex()
    private var categoriesCache: List<ExerciseCategory>? = null
    private val firstPageCache = mutableMapOf<Int?, ExercisePage>()
    private val detailsCache = mutableMapOf<Int, ExerciseDetails>()

    override suspend fun getCategories(forceRefresh: Boolean): ApiResult<List<ExerciseCategory>> =
        withContext(dispatcher) {
            if (!forceRefresh) {
                mutex.withLock { categoriesCache }?.let { return@withContext ApiResult.Success(it) }
            }
            when (val result = safeApiCall { api.getCategories() }) {
                is ApiResult.Failure -> result
                is ApiResult.Success -> {
                    val categories = result.data.results
                        .map { it.toModel() }
                        .filter { it.name.isNotBlank() }
                        .sortedBy { it.name }
                    mutex.withLock { categoriesCache = categories }
                    ApiResult.Success(categories)
                }
            }
        }

    override suspend fun getExercises(categoryId: Int?, offset: Int, forceRefresh: Boolean): ApiResult<ExercisePage> =
        withContext(dispatcher) {
            if (offset == 0 && !forceRefresh) {
                mutex.withLock { firstPageCache[categoryId] }?.let { return@withContext ApiResult.Success(it) }
            }
            when (val result = safeApiCall { api.getExercises(categoryId = categoryId, limit = pageSize, offset = offset) }) {
                is ApiResult.Failure -> result
                is ApiResult.Success -> {
                    val dto = result.data
                    val page = ExercisePage(
                        exercises = dto.results.mapNotNull { it.toSummary() },
                        totalCount = dto.count,
                        nextOffset = if (dto.next != null && dto.results.isNotEmpty()) offset + dto.results.size else null
                    )
                    val details = dto.results.mapNotNull { it.toDetails() }
                    mutex.withLock {
                        details.forEach { detailsCache[it.id] = it }
                        if (offset == 0) firstPageCache[categoryId] = page
                    }
                    ApiResult.Success(page)
                }
            }
        }

    override suspend fun getExercise(id: Int, forceRefresh: Boolean): ApiResult<ExerciseDetails> =
        withContext(dispatcher) {
            if (!forceRefresh) {
                mutex.withLock { detailsCache[id] }?.let { return@withContext ApiResult.Success(it) }
            }
            when (val result = safeApiCall { api.getExercise(id) }) {
                is ApiResult.Failure -> result
                is ApiResult.Success -> {
                    val details = result.data.toDetails() ?: return@withContext ApiResult.Failure(ApiError.BadResponse)
                    mutex.withLock { detailsCache[id] = details }
                    ApiResult.Success(details)
                }
            }
        }

    companion object {
        const val PAGE_SIZE = 20
    }
}
