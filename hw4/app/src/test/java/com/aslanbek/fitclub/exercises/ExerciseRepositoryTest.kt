package com.aslanbek.fitclub.exercises

import com.aslanbek.fitclub.data.NetworkExerciseRepository
import com.aslanbek.fitclub.data.remote.ApiError
import com.aslanbek.fitclub.data.remote.ApiResult
import com.aslanbek.fitclub.data.remote.WgerNetwork
import com.aslanbek.fitclub.model.ExerciseDetails
import com.aslanbek.fitclub.model.ExercisePage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class ExerciseRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: NetworkExerciseRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = OkHttpClient.Builder()
            .readTimeout(300, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
        val api = WgerNetwork.createApi(baseUrl = server.url("/api/v2/").toString(), client = client)
        repository = NetworkExerciseRepository(api, dispatcher = Dispatchers.Unconfined, pageSize = 20)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun <T> ApiResult<T>.data(): T = (this as ApiResult.Success<T>).data
    private fun ApiResult<*>.error(): ApiError = (this as ApiResult.Failure).error

    @Test
    fun `page is mapped to app models`() = runTest {
        server.enqueue(MockResponse().setBody(ApiFixtures.exercisePage(next = "https://wger.de/api/v2/exerciseinfo/?offset=20")))

        val page: ExercisePage = repository.getExercises(categoryId = 10, offset = 0).data()

        assertEquals(listOf("Crunches", "Bauchpresse"), page.exercises.map { it.name })
        val crunches = page.exercises.first()
        assertEquals("Abs", crunches.category)
        assertEquals(listOf("Obliques", "Rectus abdominis"), crunches.primaryMuscles)
        assertEquals(listOf("Gym mat"), crunches.equipment)
        assertEquals("https://wger.de/media/t/Crunches-1.medium.png", crunches.imageUrl)
        assertNull(page.exercises[1].imageUrl)
        assertEquals(3, page.nextOffset)
        assertEquals(45, page.totalCount)
    }

    @Test
    fun `last page has no next offset`() = runTest {
        server.enqueue(MockResponse().setBody(ApiFixtures.exercisePage(next = null)))

        val page = repository.getExercises(categoryId = null, offset = 40).data()

        assertNull(page.nextOffset)
    }

    @Test
    fun `details are mapped and the html description becomes plain text`() = runTest {
        server.enqueue(MockResponse().setBody(ApiFixtures.exercise))

        val details: ExerciseDetails = repository.getExercise(91).data()

        assertEquals("Crunches", details.name)
        assertEquals("Lie on your back & bend your knees.\n\n• Lift your shoulders\n• Lower slowly", details.description)
        assertEquals(listOf("Sit-up light"), details.aliases)
        assertEquals(listOf("Serratus anterior"), details.secondaryMuscles)
        assertEquals(
            listOf("https://wger.de/media/exercise-images/91/Crunches-1.png", "https://wger.de/media/exercise-images/91/Crunches-2.png"),
            details.imageUrls
        )
        assertEquals("wger.de", details.author)
    }

    @Test
    fun `exercise from a loaded page opens without another request`() = runTest {
        server.enqueue(MockResponse().setBody(ApiFixtures.exercisePage(next = null)))
        repository.getExercises(categoryId = null, offset = 0)

        val details = repository.getExercise(91).data()

        assertEquals("Crunches", details.name)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `categories are sorted and cached until a forced refresh`() = runTest {
        server.enqueue(MockResponse().setBody(ApiFixtures.categories))
        server.enqueue(MockResponse().setBody(ApiFixtures.categories))

        val first = repository.getCategories().data()
        repository.getCategories()
        assertEquals(listOf("Abs", "Cardio", "Chest"), first.map { it.name })
        assertEquals(1, server.requestCount)

        repository.getCategories(forceRefresh = true)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `first page is cached per category, refresh goes to the server`() = runTest {
        repeat(3) { server.enqueue(MockResponse().setBody(ApiFixtures.exercisePage(next = null))) }

        repository.getExercises(categoryId = 10, offset = 0)
        repository.getExercises(categoryId = 10, offset = 0)
        assertEquals(1, server.requestCount)

        repository.getExercises(categoryId = 11, offset = 0)
        repository.getExercises(categoryId = 10, offset = 0, forceRefresh = true)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `server error is reported with its code`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))

        assertEquals(ApiError.Server(500), repository.getExercises(null, 0).error())
    }

    @Test
    fun `missing exercise is reported as not found`() = runTest {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"detail":"Not found."}"""))

        assertEquals(ApiError.NotFound, repository.getExercise(12345).error())
    }

    @Test
    fun `broken json is reported as a bad response`() = runTest {
        server.enqueue(MockResponse().setBody("""{ "count": 1, "results": [ { "name": "no id" } ] }"""))

        assertEquals(ApiError.BadResponse, repository.getExercises(null, 0).error())
    }

    @Test
    fun `dropped connection is reported as no connection`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertEquals(ApiError.NoConnection, repository.getCategories().error())
    }

    @Test
    fun `server that never answers is reported as a timeout`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        assertEquals(ApiError.Timeout, repository.getCategories().error())
    }

    @Test
    fun `failed request is not cached`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setBody(ApiFixtures.categories))

        assertTrue(repository.getCategories() is ApiResult.Failure)
        assertEquals(3, repository.getCategories().data().size)
    }
}
