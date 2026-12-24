package ke.ac.strathmore.pathfinder.screens

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.AppDatabase
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import kotlinx.coroutines.runBlocking
import org.junit.Rule

internal const val WAIT_MS = 10_000L

internal fun ComposeTestRule.isShown(text: String): Boolean =
    onAllNodes(hasText(text)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

internal fun ComposeTestRule.isDescribed(text: String): Boolean =
    onAllNodes(hasContentDescription(text)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

/** Results that move the way a student's might over [count] runs, ending on [ScreenTest.RESULTS]' scores. */
internal fun journeyResults(run: Int, count: Int): List<Recommendation> {
    val left = count - 1 - run
    return listOf(
        Recommendation("Data/AI", 44 - 7 * left / 3, listOf("Python", "Pandas", "SQL")),
        Recommendation("Web Developer", 31 + 4 * left / 3, listOf("JavaScript", "HTML/CSS")),
        Recommendation("DevOps/Cloud", 11 + left % 3, listOf("PostgreSQL")),
        Recommendation("Systems/Embedded", 7 + left % 2, listOf("Python")),
        Recommendation("Mobile Developer", 5 + left / 4, listOf("JavaScript")),
        Recommendation("Game/Graphics", 2, emptyList()),
    ).sortedByDescending { it.score }
}

/** A screenshot-style test of Journey: the app under Robolectric with a Compose rule to find and tap things with. */
abstract class JourneyScreenTest(look: Look) : ScreenTest(look) {

    @get:Rule
    val compose: ComposeTestRule = createEmptyComposeRule()

    /** [count] runs a day apart, the latest on 19 Oct 2026; the first [earlier] were scored by an older model. */
    protected fun seedJourney(count: Int, model: String, earlier: Int = 0) = repeat(count) { i ->
        seedRun(
            createdAt = OCT_19 - (count - 1 - i) * DAY, results = journeyResults(i, count),
            modelVersion = if (i < earlier) "2026-01-01-older" else model
        )
    }

    /** A run whose stored results can't be read. */
    protected fun seedDamagedRun(createdAt: Long, model: String) = runBlocking {
        AppDatabase.get(app).dao().insertRun(
            RunEntity(
                uuid = "damaged", createdAt = createdAt, skillCount = 6, topLabel = "Data/AI", topScore = 40,
                resultsJson = "{", profileJson = "{}", modelVersion = model
            )
        )
        Unit
    }

    /** Opens Journey from Matches and waits for its chart. */
    protected fun openJourney() {
        navigate(R.id.matchesFragment)
        navigate(R.id.savedFragment)
        waitForJourney()
    }

    protected fun waitForJourney() {
        compose.waitUntil(WAIT_MS) { compose.isShown(app.getString(R.string.history_title)) }
        compose.waitForIdle()
    }
}
