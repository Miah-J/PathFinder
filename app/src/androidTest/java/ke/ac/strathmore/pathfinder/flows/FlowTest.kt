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
import androidx.test.espresso.matcher.ViewMatchers.Visibility
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.Gson
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.MainActivity
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.AppDatabase
import ke.ac.strathmore.pathfinder.data.DB_NAME
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
import ke.ac.strathmore.pathfinder.data.StudyPrefs
import ke.ac.strathmore.pathfinder.data.TestOverrides
import ke.ac.strathmore.pathfinder.data.encodeProfile
import ke.ac.strathmore.pathfinder.shell
import kotlinx.coroutines.runBlocking
import org.hamcrest.Description
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.hamcrest.TypeSafeMatcher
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
 * The tests keep their data in files of their own and never open the app's, so a run on a phone that has the app in
 * use leaves its data alone, even when the run is killed. The device settings a look changes are put back after each
 * test, or before the next one if a run was killed. tools/interrupted_run_check.py kills a run to prove both.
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

    init {
        // Before any set-up or tear-down can run: from here on this process never opens the user's own files.
        TestOverrides.filePrefix = TEST_PREFIX
    }

    @Before
    fun setUpFlow() {
        restoreLook()
        applyLook()
        startWithNoData()
    }

    @After
    fun tearDownFlow() {
        scenario?.close()
        TestOverrides.matcher = null
        closeDatabase()
        clearTestData()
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

    /** The settings a look changed, one "namespace key value" a line, kept in a file so a killed run can be undone. */
    private val settingsFile get() = File(app.noBackupFilesDir, "flow-test-settings")

    private fun set(namespace: String, key: String, value: String) {
        val old = shell("settings get $namespace $key")
        settingsFile.appendText("$namespace $key $old\n") // written down before it is changed
        shell("settings put $namespace $key $value")
    }

    /**
     * Puts the settings back, also those a killed run left behind. A deleted animation scale leaves the window manager
     * on the last value it read, so a setting that was not set before is first put to 1.0, its default, and deleted
     * once that has been read.
     */
    private fun restoreLook() {
        if (!settingsFile.exists()) return
        val old = settingsFile.readLines().map { it.split(' ', limit = 3) }.filter { it.size == 3 }
        val (unset, wasSet) = old.partition { it[2] == "null" || it[2].isEmpty() }
        wasSet.forEach { (namespace, key, value) -> shell("settings put $namespace $key $value") }
        if (unset.isNotEmpty()) {
            unset.forEach { (namespace, key) -> shell("settings put $namespace $key $DEFAULT_SCALE") }
            Thread.sleep(SETTINGS_SETTLE_MS)
            unset.forEach { (namespace, key) -> shell("settings delete $namespace $key") }
        }
        settingsFile.delete()
    }

    // ---- The test's own database ----

    private fun closeDatabase() {
        val field = AppDatabase::class.java.getDeclaredField("instance").apply { isAccessible = true }
        (field.get(null) as AppDatabase?)?.close()
        field.set(null, null)
    }

    /**
     * Starts the test with no data, in files of its own ([TestOverrides.filePrefix]). The prefix stays set for the
     * rest of the process, so nothing that outlives a test can reach the user's files either.
     */
    private fun startWithNoData() {
        closeDatabase()
        clearTestData()
    }

    private fun clearTestData() {
        app.deleteDatabase(TEST_PREFIX + DB_NAME)
        StudyPrefs(app).participantCode = null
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

    /** Rebuilds the activity as a configuration change does; the screen must come back where it was. */
    protected fun recreate() {
        scenario?.recreate()?.onActivity { activity = it }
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

    /**
     * [matcher] on the page in front, once a view matches it. Espresso does not wait for the app's own animations: the
     * Matches rows are hidden until the route reaches them, and a snackbar waits for the one before it to leave. If
     * nothing matches in time the caller's Espresso call fails as usual.
     */
    private fun shown(matcher: Matcher<View>): Matcher<View> {
        val onPage = onPage(matcher)
        val deadline = System.currentTimeMillis() + SHOWN_MS
        var found = false
        while (!found && System.currentTimeMillis() < deadline) {
            onView(onPage).check { view, _ -> found = view != null }
            if (!found) Thread.sleep(POLL_MS)
        }
        return onPage
    }

    /** Scrolls [id] into view if a scroll parent hides it (needed at 200% text), then taps it. */
    protected fun tap(@IdRes id: Int) {
        onView(shown(withId(id))).perform(reveal(), click())
    }

    protected fun tapText(text: String, @IdRes inside: Int? = null) {
        onView(shown(inside?.let { allOf(shows(text), isDescendantOfA(withId(it))) } ?: shows(text)))
            .perform(reveal(), click())
    }

    protected fun tapText(@StringRes text: Int) = tapText(str(text))

    protected fun tapTab(@StringRes label: Int) = tapText(str(label), inside = R.id.bottom_nav)

    protected fun seeText(text: String, @IdRes inside: Int? = null) {
        seeOnScreen(inside?.let { allOf(shows(text), isDescendantOfA(withId(it))) } ?: shows(text))
    }

    protected fun seeText(@StringRes text: Int) = seeText(str(text))

    protected fun see(@IdRes id: Int) {
        seeOnScreen(withId(id))
    }

    /**
     * Scrolls [matcher] into view and checks that it is on screen, trying again for a while: on a slow device the page
     * can still be moving (the offline banner pushes Saved down as it arrives) when the first look happens.
     */
    private fun seeOnScreen(matcher: Matcher<View>) {
        val view = onView(shown(matcher))
        val deadline = System.currentTimeMillis() + SHOWN_MS
        var displayed = false
        while (!displayed && System.currentTimeMillis() < deadline) {
            view.perform(reveal()).check { v, _ -> displayed = v != null && isDisplayed().matches(v) }
            if (!displayed) Thread.sleep(POLL_MS)
        }
        view.check(matches(isDisplayed()))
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

    /**
     * Skills' main button through to a match: in study it finds matches; in play it continues to Interests, whose
     * "Find my matches" keeps every pick as a want.
     */
    protected fun findMatches() {
        tap(R.id.btn_find)
        if (app.resources.getBoolean(R.bool.pf_interests)) {
            seeText(R.string.interests_title)
            tap(R.id.btn_interests_find)
        }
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
        private const val DEFAULT_SCALE = "1.0"
        private const val TEST_PREFIX = "flow-test-"
        private const val DAY_MS = 86_400_000L
        private const val SETTINGS_SETTLE_MS = 1_500L
        private const val WAIT_MS = 20_000L
        private const val SHOWN_MS = 5_000L
        private const val POLL_MS = 100L
    }
}

/**
 * Asks every scroll parent to bring the view on screen and lets the scroll finish (NestedScrollView too). The request
 * keeps a margin around the view, because a scroll view can run under a footer or the bottom bar, and a view brought
 * only to its edge would be tapped through whatever lies on top. Asks again while the view is still mostly off screen:
 * right after the font scale changes, the first ask can land before the larger layout has settled.
 */
fun reveal(): ViewAction = object : ViewAction {
    override fun getConstraints(): Matcher<View> = isAssignableFrom(View::class.java)
    override fun getDescription() = "scroll into view"
    override fun perform(uiController: UiController, view: View) {
        repeat(REVEAL_TRIES) { attempt ->
            // The margin only on the first ask: a scroll area shorter than the view plus its margin (the Skills chips
            // above the footer) would leave the view partly hidden, so later asks bring the view alone.
            val margin = if (attempt == 0) (REVEAL_MARGIN_DP * view.resources.displayMetrics.density).toInt() else 0
            view.requestRectangleOnScreen(Rect(0, -margin, view.width, view.height + margin), true)
            uiController.loopMainThreadUntilIdle()
            if (mostlyShown(view)) return
            uiController.loopMainThreadForAtLeast(REVEAL_WAIT_MS)
        }
    }
}

private fun mostlyShown(view: View): Boolean {
    val visible = Rect()
    if (!view.getGlobalVisibleRect(visible)) return false
    return visible.width().toLong() * visible.height() * 10 >= view.width.toLong() * view.height * 9
}

/**
 * Narrows [matcher] to views that are visible and sit across the screen's width: the pager keeps the families either
 * side of the one on screen, and the bottom bar keeps a hidden copy of each label, both with the same ids and text.
 */
fun onPage(matcher: Matcher<View>): Matcher<View> = allOf(matcher, withEffectiveVisibility(Visibility.VISIBLE),
    object : TypeSafeMatcher<View>() {
        override fun describeTo(description: Description) {
            description.appendText("is within the screen's width")
        }
        override fun matchesSafely(view: View): Boolean {
            val at = IntArray(2).also { view.getLocationOnScreen(it) }
            val middle = at[0] + view.width / 2
            return middle >= 0 && middle < view.rootView.width
        }
    })

private const val REVEAL_TRIES = 5
private const val REVEAL_WAIT_MS = 200L
private const val REVEAL_MARGIN_DP = 160

/**
 * A view whose text reads [text], counting a no-break space as a space: family names join "&" to the word before it
 * with one (inlineName), so "Data & AI" is set as "Data\u00A0& AI".
 */
fun shows(text: String): Matcher<View> = withText(object : TypeSafeMatcher<String>() {
    override fun describeTo(description: Description) {
        description.appendText("reads \"$text\" (a no-break space counts as a space)")
    }
    override fun matchesSafely(item: String) = plain(item) == plain(text)
})

private fun plain(text: String) = text.replace('\u00A0', ' ')

private fun View.showsText(text: String): Boolean = when {
    !isShown -> false
    this is TextView && this.text?.toString()?.let(::plain) == plain(text) -> true
    this is ViewGroup -> (0 until childCount).any { getChildAt(it).showsText(text) }
    else -> false
}
