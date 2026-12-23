package ke.ac.strathmore.pathfinder

import androidx.test.platform.app.InstrumentationRegistry
import ke.ac.strathmore.pathfinder.data.TestOverrides
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.rules.ExternalResource
import java.net.InetAddress
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The model API for the study flavour's flow tests: a MockWebServer on localhost (the debug network config lets
 * cleartext through to it), set as the app's base URL through [TestOverrides]. `GET /health` always answers; each
 * `POST /recommend` takes the next queued answer, or a 500 when nothing is queued.
 */
class FakeApi : ExternalResource() {
    private val server = MockWebServer()
    private val answers = ConcurrentLinkedQueue<() -> MockResponse>()
    private val testOver = CountDownLatch(1)
    private var offline = false

    /** Number of `POST /recommend` calls the app has made. */
    @Volatile
    var matchCalls = 0
        private set

    override fun before() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path.orEmpty().startsWith("/health") -> MockResponse().setBody(HEALTH)
                request.path.orEmpty().startsWith("/recommend") -> {
                    matchCalls++
                    answers.poll()?.invoke() ?: MockResponse().setResponseCode(SERVER_ERROR)
                }
                else -> MockResponse().setResponseCode(NOT_FOUND)
            }
        }
        server.start(InetAddress.getByName("localhost"), 0)
        TestOverrides.apiBaseUrl = "http://localhost:${server.port}/"
    }

    override fun after() {
        if (offline) setAirplaneMode(false)
        TestOverrides.apiBaseUrl = null
        // Lets a match that is still hanging go, or the server gives up waiting for it and fails the test.
        testOver.countDown()
        server.shutdown()
    }

    /** The next match ranks [top] first, then the other five families. */
    fun enqueueMatch(top: String = TOP) {
        val answer = match(top)
        answers += { answer }
    }

    private fun match(top: String): MockResponse {
        val others = FAMILIES.filter { it != top }
        val scores = listOf(TOP_SCORE) + OTHER_SCORES
        val rows = (listOf(top) + others).zip(scores) { career, score ->
            """{"career":"$career","match_score":$score,"reasons":["Python","SQL"]}"""
        }
        return MockResponse().setBody(
            """{"model_version":"$MODEL_VERSION","recommendations":[${rows.joinToString(",")}],"ignored":[]}"""
        )
    }

    /** The next match fails with HTTP [code]. A 5xx is retried once by the app, so queue two for a failed run. */
    fun enqueueFailure(code: Int) {
        answers += { MockResponse().setResponseCode(code) }
    }

    /** The next match answers only after [seconds]: long enough to cancel while Matches shows its loading state. */
    fun enqueueSlowMatch(seconds: Long = SLOW_SECONDS) {
        val answer = match(TOP)
        answers += {
            testOver.await(seconds, TimeUnit.SECONDS)
            answer
        }
    }

    /**
     * Turns airplane mode on, so the phone has no connection. It is turned off again after the test, also when the
     * test fails.
     */
    fun goOffline() {
        offline = true
        setAirplaneMode(true)
    }

    private fun setAirplaneMode(on: Boolean) {
        shell("cmd connectivity airplane-mode ${if (on) "enable" else "disable"}")
        // Android needs a moment to drop or validate the network.
        Thread.sleep(if (on) OFFLINE_SETTLE_MS else ONLINE_SETTLE_MS)
    }

    companion object {
        const val TOP = "Data/AI"
        const val MODEL_VERSION = "2026-10-13-hgb-sqrt-2023-25-allq"
        val FAMILIES = listOf(
            "Data/AI", "Web Developer", "DevOps/Cloud", "Systems/Embedded", "Mobile Developer", "Game/Graphics"
        )
        private const val TOP_SCORE = 44.0
        private val OTHER_SCORES = listOf(31.0, 11.0, 7.0, 5.0, 2.0)
        private const val HEALTH =
            """{"ok":true,"model_version":"$MODEL_VERSION","classes":[],"train_rows":120450}"""
        private const val SERVER_ERROR = 500
        private const val NOT_FOUND = 404
        private const val SLOW_SECONDS = 20L
        private const val OFFLINE_SETTLE_MS = 3_000L
        private const val ONLINE_SETTLE_MS = 5_000L
    }
}

/** Runs [command] as the shell user and returns what it printed. */
fun shell(command: String): String {
    val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }.trim()
}
