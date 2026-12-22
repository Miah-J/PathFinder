package ke.ac.strathmore.pathfinder.flows

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.Gson
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.MainActivity
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.AppDatabase
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
import ke.ac.strathmore.pathfinder.data.TestOverrides
import ke.ac.strathmore.pathfinder.data.encodeProfile
import ke.ac.strathmore.pathfinder.shell
import kotlinx.coroutines.runBlocking
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File

/**
 * Base of the flow tests: one user journey per test class, each run three times ([Look]): as the phone is set, with
 * animations removed, and at font scale 2.0. The flavour decides how a match succeeds, fails or hangs ([Flavour]).
 *
 * The app's database is set aside before each test and put back after it, so a run on a phone that has the app in use
 * leaves its data as it was; the device settings a look changes are put back too.
 */
@RunWith(Parameterized::class)
abstract class FlowTest(private val look: Look) {

    enum class Look { STANDARD, NO_ANIMATIONS, FONT_200 }

    @get:Rule
    val flavourRule: TestRule = Flavour.rule()

    protected val app: Context = ApplicationProvider.getApplicationContext()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private var scenario: ActivityScenario<MainActivity>? = null
    private var activity: MainActivity? = null
    private val savedSettings = mutableMapOf<String, String>()

    @Before
    fun setUpFlow() {
        applyLook()
        setAsideDatabase()
    }

    @After
    fun tearDownFlow() {
        scenario?.close()
        TestOverrides.matcher = null
        putDatabaseBack()
        restoreLook()
    }

    // ---- Device settings for the look ----

    private fun applyLook() {
        when (look) {
            Look.STANDARD -> Unit
            Look.NO_ANIMATIONS -> ANIMATION_SCALES.forEach { set("global", it, "0") }
            Look.FONT_200 -> set("system", "font_scale", "2.0")
        }
        if (look != Look.STANDARD) Thread.sleep(SETTINGS_SETTLE_MS)
    }

    private fun set(namespace: String, key: String, value: String) {
        savedSettings["$namespace $key"] = shell("settings get $namespace $key")
        shell("settings put $namespace $key $value")
    }

    private fun restoreLook() {
        savedSettings.forEach { (namespaceKey, old) ->
            if (old == "null" || old.isEmpty()) shell("settings delete $namespaceKey")
            else shell("settings put $namespaceKey $old")
        }
        savedSettings.clear()
    }

    // ---- The database ----

    private val backupDir get() = File(app.cacheDir, "flow-test-db")
    private val dbFiles get() = DB_SUFFIXES.map { app.getDatabasePath("$DB_NAME$it") }

    private fun closeDatabase() {
        val field = AppDatabase::class.java.getDeclaredField("instance").apply { isAccessible = true }
        (field.get(null) as AppDatabase?)?.close()
        field.set(null, null)
    }

    private fun setAsideDatabase() {
        closeDatabase()
        backupDir.deleteRecursively()
        backupDir.mkdirs()
        dbFiles.filter { it.exists() }.forEach { it.copyTo(File(backupDir, it.name), overwrite = true) }
        app.deleteDatabase(DB_NAME)
    }

    private fun putDatabaseBack() {
        closeDatabase()
        app.deleteDatabase(DB_NAME)
        backupDir.listFiles().orEmpty().forEach { it.copyTo(app.getDatabasePath(it.name), overwrite = true) }
        backupDir.deleteRecursively()
    }

    /** Stores a finished run before the app starts, so it opens as a returning user's. */
    protected fun seedRun(profile: Profile = PROFILE, results: List<Recommendation> = RESULTS) = runBlocking {
        val run = RunEntity(
            uuid = "flow-test-run",
            createdAt = System.currentTimeMillis() - DAY_MS,
            skillCount = profile.skills.size,
            topLabel = results.first().label,
            topScore = results.first().score,
            resultsJson = Gson().toJson(results),
            profileJson = encodeProfile(profile),
            modelVersion = null,
        )
        AppDatabase.get(app).dao().insertRun(run)
    }

    protected fun seedSaved(label: String, score: Int) = runBlocking {
        AppDatabase.get(app).dao().save(SavedFamilyEntity(label, score, System.currentTimeMillis() - DAY_MS))
    }

    // ---- The app ----

    protected fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java).also { s -> s.onActivity { activity = it } }
    }

    protected val vm: AppViewModel
        get() {
            var model: AppViewModel? = null
            instrumentation.runOnMainSync {
                model = ViewModelProvider(activity!!)[AppViewModel::class.java]
            }
            return model!!
        }

    /** What the app calls the family the latest run ranked first ("Data & AI"). */
    protected fun topName(): String = vm.results.value.first().label.let { vm.repo.catalog.displayName(it) }

    /** Whether the app's activity is still in front: false once back has left the app. */
    protected val appInFront: Boolean get() = scenario?.state?.isAtLeast(Lifecycle.State.RESUMED) == true

    protected fun str(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    /** Scrolls [id] into view if a scroll parent hides it (needed at 200% text), then taps it. */
    protected fun tap(@IdRes id: Int) {
        onView(withId(id)).perform(reveal(), click())
    }

    protected fun tapText(text: String, @IdRes inside: Int? = null) {
        onView(inside?.let { allOf(withText(text), isDescendantOfA(withId(it))) } ?: withText(text))
            .perform(reveal(), click())
    }

    protected fun tapText(@StringRes text: Int) = tapText(str(text))

    protected fun tapTab(@StringRes label: Int) = tapText(str(label), inside = R.id.bottom_nav)

    protected fun seeText(text: String, @IdRes inside: Int? = null) {
        onView(inside?.let { allOf(withText(text), isDescendantOfA(withId(it))) } ?: withText(text))
            .perform(reveal())
            .check(matches(isDisplayed()))
    }

    protected fun seeText(@StringRes text: Int) = seeText(str(text))

    protected fun see(@IdRes id: Int) {
        onView(withId(id)).perform(reveal()).check(matches(isDisplayed()))
    }

    /**
     * Waits for [text] to be on screen, checking the views directly instead of through Espresso: while Matches loads,
     * its skeleton breathes on a repeating animator and Espresso would wait for the main thread to go idle.
     */
    protected fun waitForText(text: String, timeoutMs: Long = WAIT_MS) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            var found = false
            instrumentation.runOnMainSync { found = activity?.window?.decorView?.showsText(text) == true }
            if (found) return
            Thread.sleep(POLL_MS)
        }
        fail("\"$text\" did not appear within $timeoutMs ms")
    }

    protected fun waitForText(@StringRes text: Int, timeoutMs: Long = WAIT_MS) = waitForText(str(text), timeoutMs)

    /** System back, sent straight to the activity so it works while an animation keeps the main thread busy. */
    protected fun pressBackNow() {
        instrumentation.runOnMainSync { activity?.onBackPressedDispatcher?.onBackPressed() }
    }

    // ---- Journeys several flows share ----

    /** Welcome, About and Skills as a new user: some university, 2 years, Python, SQL and JavaScript. */
    protected fun buildProfile() {
        seeText(R.string.welcome_cta)
        tap(R.id.btn_start)
        seeText(R.string.about_title)
        tapText(EDUCATION)
        tap(R.id.btn_plus)
        tap(R.id.btn_plus)
        tap(R.id.btn_continue)
        seeText(R.string.skills_title)
        listOf("Python", "SQL", "JavaScript").forEach { tapText(it, inside = R.id.chips) }
    }

    /** Opens a returning user's earlier results from Welcome. */
    protected fun openEarlierResults() {
        seeText(R.string.welcome_cta_returning)
        tap(R.id.btn_start)
        waitForText(R.string.matches_title)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun looks(): List<Array<Any>> = Look.entries.map { arrayOf<Any>(it) }

        const val EDUCATION = "At university, no degree yet"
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
        /** How the app names the seeded run's closest match. */
        const val SEEDED_TOP_NAME = "Data & AI"

        private val ANIMATION_SCALES =
            listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
        private const val DB_NAME = "pathfinder.db"
        private val DB_SUFFIXES = listOf("", "-wal", "-shm")
        private const val DAY_MS = 86_400_000L
        private const val SETTINGS_SETTLE_MS = 1_500L
        private const val WAIT_MS = 20_000L
        private const val POLL_MS = 100L
    }
}

/** Asks every scroll parent to bring the view on screen, then lets the scroll finish (NestedScrollView too). */
fun reveal(): ViewAction = object : ViewAction {
    override fun getConstraints(): Matcher<View> = isAssignableFrom(View::class.java)
    override fun getDescription() = "scroll into view"
    override fun perform(uiController: UiController, view: View) {
        view.requestRectangleOnScreen(Rect(0, 0, view.width, view.height), true)
        uiController.loopMainThreadUntilIdle()
    }
}

private fun View.showsText(text: String): Boolean = when {
    !isShown -> false
    this is TextView && this.text?.toString() == text -> true
    this is ViewGroup -> (0 until childCount).any { getChildAt(it).showsText(text) }
    else -> false
}
