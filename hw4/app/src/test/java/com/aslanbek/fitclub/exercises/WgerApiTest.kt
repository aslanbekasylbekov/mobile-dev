package com.aslanbek.fitclub.exercises

import com.aslanbek.fitclub.data.remote.WgerApi
import com.aslanbek.fitclub.data.remote.WgerNetwork
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class WgerApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: WgerApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = WgerNetwork.createApi(baseUrl = server.url("/api/v2/").toString(), client = OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `categories are parsed from a paginated response`() = runTest {
        server.enqueue(MockResponse().setBody(ApiFixtures.categories))

        val page = api.getCategories()

        assertEquals("/api/v2/exercisecategory/", server.takeRequest().path)
        assertEquals(3, page.count)
        assertEquals(listOf("Chest", "Abs", "Cardio"), page.results.map { it.name })
    }

    @Test
    fun `exercise list sends category, paging and language as query parameters`() = runTest {
        server.enqueue(MockResponse().setBody(ApiFixtures.exercisePage(next = "https://wger.de/api/v2/exerciseinfo/?offset=20")))

        val page = api.getExercises(categoryId = 10, limit = 20, offset = 40)

        val url = server.takeRequest().requestUrl!!
        assertEquals("/api/v2/exerciseinfo/", url.encodedPath)
        assertEquals("10", url.queryParameter("category"))
        assertEquals("20", url.queryParameter("limit"))
        assertEquals("40", url.queryParameter("offset"))
        assertEquals("en", url.queryParameter("language__code"))

        val crunches = page.results.first()
        assertEquals(91, crunches.id)
        assertEquals("Abs", crunches.category?.name)
        assertEquals("Obliques", crunches.muscles.first().nameEn)
        assertEquals(2, crunches.images.size)
        assertEquals("https://wger.de/media/t/Crunches-1.medium.png", crunches.images[1].thumbnails?.medium)
        assertEquals(2, crunches.translations[1].language)
        assertEquals("", page.results[1].translations.first().description)
    }

    @Test
    fun `no category means the parameter is left out`() = runTest {
        server.enqueue(MockResponse().setBody(ApiFixtures.emptyPage))

        api.getExercises(categoryId = null, limit = 20, offset = 0)

        assertNull(server.takeRequest().requestUrl!!.queryParameter("category"))
    }

    @Test
    fun `single exercise is loaded by id`() = runTest {
        server.enqueue(MockResponse().setBody(ApiFixtures.exercise))

        val exercise = api.getExercise(91)

        assertEquals("/api/v2/exerciseinfo/91/", server.takeRequest().path)
        assertEquals("wger.de", exercise.licenseAuthor)
    }
}
