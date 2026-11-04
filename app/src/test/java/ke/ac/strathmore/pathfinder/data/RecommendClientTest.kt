package ke.ac.strathmore.pathfinder.data

import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class RecommendClientTest {

    private val catalog = SkillCatalog(File("src/main/assets/skill_catalog.json").readText())
    private val profile = Profile("bach", 3, setOf("C#", "Unity 3D"))
    private lateinit var server: MockWebServer

    @Before
    fun start() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun stop() {
        server.shutdown()
    }

    private fun client(readTimeoutMs: Long = 30_000) =
        RecommendClient(server.url("/").toString(), catalog, readTimeoutMs = readTimeoutMs)

    @Test
    fun parsesAndSortsRecommendations() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {"model_version": "test-version",
                 "recommendations": [
                   {"career": "Web Developer", "match_score": 6.4, "reasons": ["C#"]},
                   {"career": "Game/Graphics", "match_score": 90.4, "reasons": ["Unity 3D", "C#"]},
                   {"career": "Data/AI", "match_score": 0.6, "reasons": []},
                   {"career": "Systems/Embedded", "match_score": 2.1},
                   {"career": "Mobile Developer", "match_score": 0.4, "reasons": []},
                   {"career": "DevOps/Cloud", "match_score": 0.1, "reasons": []}
                 ],
                 "ignored": []}
                """.trimIndent()
            )
        )

        val result = runBlocking { client().recommend(profile) }

        assertEquals("test-version", result.modelVersion)
        assertEquals(
            listOf("Game/Graphics", "Web Developer", "Systems/Embedded", "Data/AI", "Mobile Developer", "DevOps/Cloud"),
            result.recommendations.map { it.label }
        )
        assertEquals(90, result.recommendations.first().score)
        assertEquals(listOf("Unity 3D", "C#"), result.recommendations.first().reasons)
        assertEquals(emptyList<String>(), result.recommendations.first { it.label == "Systems/Embedded" }.reasons)

        // The request is the profile in the API's shape: survey names under their questions.
        val sent = server.takeRequest()
        assertEquals("POST", sent.method)
        assertEquals("/recommend", sent.path)
        val body = Gson().fromJson(sent.body.readUtf8(), JsonObject::class.java)
        val answers = body.getAsJsonObject("answers")
        assertEquals("C#", answers.getAsJsonArray("LanguageHaveWorkedWith")[0].asString)
        assertEquals("Unity 3D", answers.getAsJsonArray("PlatformHaveWorkedWith")[0].asString)
        assertEquals(3, body["years_code"].asInt)
    }

    @Test
    fun serverErrorSurfacesAsFailure() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"detail": "boom"}"""))

        try {
            runBlocking { client().recommend(profile) }
            fail("A 500 must not produce recommendations")
        } catch (e: HttpException) {
            assertEquals(500, e.code())
        }
    }

    @Test
    fun emptyAnswerSurfacesAsFailure() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"model_version": "v", "recommendations": []}"""))

        try {
            runBlocking { client().recommend(profile) }
            fail("An answer with no recommendations must fail")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().isNotEmpty())
        }
    }

    @Test
    fun timeoutSurfacesAsFailure() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        val started = System.nanoTime()
        try {
            runBlocking { client(readTimeoutMs = 500).recommend(profile) }
            fail("A server that never answers must time out")
        } catch (e: IOException) {
            // SocketTimeoutException, thrown once the read timeout passes.
        }
        assertTrue(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - started) < 10)
    }

    @Test
    fun warmUpAsksForHealthAndSendsNothingAboutTheStudent() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok": true}"""))

        runBlocking { client().warmUp() }

        val sent = server.takeRequest()
        assertEquals("GET", sent.method)
        assertEquals("/health", sent.path)
        assertEquals(0L, sent.bodySize)
    }

    @Test
    fun theMatchAfterAWarmUpUsesTheSameConnection() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok": true}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"model_version": "v", "recommendations": [{"career": "Data/AI", "match_score": 50.0}]}"""
            )
        )
        val client = client()

        runBlocking {
            client.warmUp()
            client.recommend(profile)
        }

        // The second request on one connection has sequence number 1: no new lookup or handshake for the match.
        assertEquals(0, server.takeRequest().sequenceNumber)
        assertEquals(1, server.takeRequest().sequenceNumber)
    }

    @Test
    fun aFailedWarmUpThrowsForItsCallerToIgnore() {
        server.enqueue(MockResponse().setResponseCode(503))

        try {
            runBlocking { client().warmUp() }
            fail("expected the warm-up to throw")
        } catch (e: HttpException) {
            assertEquals(503, e.code())
        }
    }
}
