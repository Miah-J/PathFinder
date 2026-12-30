package ke.ac.strathmore.pathfinder.screens

import android.animation.ValueAnimator
import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.findNavController
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.gson.Gson
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.BuildConfig
import ke.ac.strathmore.pathfinder.MainActivity
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.AppDatabase
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
import ke.ac.strathmore.pathfinder.data.encodeProfile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.time.Duration
import java.util.TimeZone

/**
 * The four looks every screen is recorded in: light and dark, at 100% and 200% text. Each golden's name ends with the
 * look's [tag].
 */
enum class Look(val night: Boolean, val fontScale: Float, val tag: String) {
    LIGHT_100(false, 1f, "light_100"),
    DARK_100(true, 1f, "dark_100"),
    LIGHT_200(false, 2f, "light_200"),
    DARK_200(true, 2f, "dark_200"),
}

/**
 * Base for the screenshot tests: launches the real app (MainActivity, its navigation graph and Room) under Robolectric
 * on a 360 x 800 dp phone, with animations removed so every screen shows its final state at once (the app's own
 * "remove animations" path). Each test seeds Room, opens a screen, sets the state through the shared [AppViewModel] and
 * calls [shot]. No test reaches the network: every connection is refused (see [NoNetwork]).
 *
 * Goldens live in app/src/test/snapshots. Tests in app/src/test run in both flavours. A screen that should look the
 * same in study and play is compared against one golden ([shot]), which also checks that it does; a screen that
 * differs (Welcome's name and note, Profile's version line) has one per flavour ([flavourShot]). States only one
 * flavour can reach are in app/src/testStudy and app/src/testPlay.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-hdpi")
abstract class ScreenTest(private val look: Look) {

    protected val app: Application get() = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null
    private var proxies: ProxySelector? = null

    @Before
    fun setUpLook() {
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Nairobi"))
        if (look.night) RuntimeEnvironment.setQualifiers("+night")
        RuntimeEnvironment.setFontScale(look.fontScale)
        // Removing animations is the app's own reduced-motion path: screens show their final state at once.
        setAnimatorScale(0f)
        proxies = ProxySelector.getDefault()
        ProxySelector.setDefault(NoNetwork)
        setOnline(true)
        resetDatabase()
    }

    @After
    fun tearDown() {
        scenario?.close()
        scenario = null
        resetDatabase()
        setAnimatorScale(1f)
        // It is the whole JVM's: left in place, the network tests that run after this one could not reach their server.
        ProxySelector.setDefault(proxies)
    }

    /** What "Remove animations" sets: at 0 [ke.ac.strathmore.pathfinder.ui.motionEnabled] is false. */
    protected fun setAnimatorScale(scale: Float) {
        ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, scale)
    }

    /** Whether the phone reports a working internet connection (the study flavour reads it; play ignores it). */
    protected fun setOnline(online: Boolean) {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val caps = ShadowNetworkCapabilities.newInstance()
        if (online) {
            shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
    }

    // ---- Room ----

    protected fun seedRun(
        createdAt: Long = OCT_19,
        profile: Profile = PROFILE,
        results: List<Recommendation> = RESULTS,
        uuid: String = "run-$createdAt",
        modelVersion: String = MODEL_VERSION,
    ): RunEntity = runBlocking {
        val run = RunEntity(
            uuid = uuid,
            createdAt = createdAt,
            skillCount = profile.skills.size,
            topLabel = results.first().label,
            topScore = results.first().score,
            resultsJson = Gson().toJson(results),
            profileJson = encodeProfile(profile),
            modelVersion = modelVersion,
        )
        run.copy(id = AppDatabase.get(app).dao().insertRun(run))
    }

    protected fun seedSaved(label: String, score: Int, savedAt: Long = OCT_19) = runBlocking {
        AppDatabase.get(app).dao().save(SavedFamilyEntity(label, score, savedAt))
    }

    /** The database is a process-wide singleton; each test starts with an empty one. */
    private fun resetDatabase() {
        val field = AppDatabase::class.java.getDeclaredField("instance").apply { isAccessible = true }
        (field.get(null) as AppDatabase?)?.close()
        field.set(null, null)
        app.deleteDatabase("pathfinder.db")
    }

    // ---- The app ----

    protected fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        settle()
    }

    protected val vm: AppViewModel
        get() {
            var model: AppViewModel? = null
            requireNotNull(scenario).onActivity { model = ViewModelProvider(it)[AppViewModel::class.java] }
            return requireNotNull(model)
        }

    protected fun onActivity(block: (MainActivity) -> Unit) {
        requireNotNull(scenario).onActivity(block)
        settle()
    }

    protected fun navigate(destination: Int, args: Bundle? = null) = onActivity {
        it.findNavController(R.id.nav_host).navigate(destination, args)
    }

    /** Taps the view showing [text] (a string resource), or its nearest clickable parent, like a finger would. */
    protected fun tap(text: Int) = tapText(app.getString(text))

    /** Taps the view showing exactly [text], or its nearest clickable parent. */
    protected fun tapText(text: String) = onActivity {
        val view = allViews().firstOrNull { it is TextView && it.isShown && it.text.toString() == text }
        var target: View = requireNotNull(view) { "Nothing on screen shows \"$text\"" }
        while (!target.isClickable) target = target.parent as? View ?: break
        target.performClick()
    }

    /** Scrolls the screen so the view with [id] sits at the top of its scrolling parent. */
    protected fun scrollTo(id: Int) = onActivity { activity ->
        val view = requireNotNull(activity.findViewById<View>(id)) { "No view with id $id" }
        var parent = view.parent
        var offset = view.top
        while (parent is View && parent !is ScrollView && parent !is NestedScrollView) {
            offset += parent.top
            parent = parent.parent
        }
        (parent as? View)?.scrollTo(0, offset)
    }

    /** Puts [text] in the first editable field on screen (the Skills search). */
    protected fun type(text: String) = onActivity { _ ->
        val field = allViews().firstOrNull { it is EditText && it.isShown } as EditText?
        requireNotNull(field) { "No text field" }.setText(text)
    }

    /** Every view in every window on screen: the activity and any sheet or dialog above it. */
    private fun allViews(): List<View> = WindowRoots.views().reversed().flatMap { it.descendants() }

    private fun View.descendants(): List<View> =
        listOf(this) + if (this is ViewGroup) {
            (0 until childCount).flatMap { getChildAt(it).descendants() }
        } else {
            emptyList()
        }

    /**
     * Lets Room's background queries, the flows that read them and the main thread catch up. Room works on its own
     * threads, so the main looper is idled a few times with short real pauses in between.
     */
    protected fun settle() {
        repeat(SETTLE_ROUNDS) {
            Thread.sleep(SETTLE_PAUSE_MS)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SETTLE_CLOCK_MS))
        }
    }

    /** Records or compares app/src/test/snapshots/<name>_<look>.png, including any sheet or dialog on screen. */
    @OptIn(ExperimentalRoborazziApi::class)
    protected fun shot(name: String) {
        settle()
        captureScreenRoboImage("src/test/snapshots/${name}_${look.tag}.png", roborazziOptions = OPTIONS)
    }

    /** Like [shot], for a screen that differs by flavour (its name, a note, the version): the golden is per flavour. */
    protected fun flavourShot(name: String) = shot("${BuildConfig.FLAVOR}_$name")

    companion object {
        /** 19 Oct 2026, 10:00 in Nairobi: every seeded run's date, so the goldens never change with the day. */
        const val OCT_19 = 1_792_393_200_000L
        const val DAY = 86_400_000L
        const val MODEL_VERSION = "2026-10-13-hgb-sqrt-2023-25-allq"

        val PROFILE = Profile(
            educationId = "some",
            years = 2,
            skills = linkedSetOf("Python", "SQL", "JavaScript", "HTML/CSS", "PostgreSQL", "Pandas"),
        )
        val RESULTS = listOf(
            Recommendation("Data/AI", 44, listOf("Python", "Pandas", "SQL")),
            Recommendation("Web Developer", 31, listOf("JavaScript", "HTML/CSS")),
            Recommendation("DevOps/Cloud", 11, listOf("PostgreSQL")),
            Recommendation("Systems/Embedded", 7, listOf("Python")),
            Recommendation("Mobile Developer", 5, listOf("JavaScript")),
            Recommendation("Game/Graphics", 2, emptyList()),
        )

        /** Lists every look; each test class runs once per look (ParameterizedRobolectricTestRunner). */
        @JvmStatic
        fun looks(): List<Array<Any>> = Look.entries.map { arrayOf<Any>(it) }

        private const val SETTLE_ROUNDS = 8
        private const val SETTLE_PAUSE_MS = 25L
        private const val SETTLE_CLOCK_MS = 500L

        /**
         * Exact comparison: rendering is deterministic, and a tolerance of 0.1% let a changed version line through.
         * Lazy: the test runner reads [looks] outside Robolectric's sandbox, where RoborazziOptions can't be built.
         */
        @OptIn(ExperimentalRoborazziApi::class)
        private val OPTIONS by lazy {
            RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f))
        }
    }
}

/** Refuses every connection, so a screenshot test can never reach a real server (the study flavour's warm-up). */
private object NoNetwork : ProxySelector() {
    override fun select(uri: URI?): List<Proxy> = throw IOException("Screenshot tests have no network")
    override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
}
