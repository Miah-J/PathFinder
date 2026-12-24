package ke.ac.strathmore.pathfinder.ui.journey

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val A = "Data/AI"
private const val B = "Web Developer"
private const val C = "DevOps/Cloud"

/** Journey's words, as they read on screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class JourneyTextTest {
    private val names = mapOf(A to "Data & AI", B to "Web development", C to "DevOps & cloud")
    private val text = JourneyText(ApplicationProvider.getApplicationContext<Application>(), names::getValue).chart

    private fun say(vararg runs: Pair<Map<String, Int>?, String?>): String = say(Runs(runs.toList()))

    private fun say(runs: Runs): String =
        // The names keep "&" with the word before it, with a space that does not break.
        text.summary(journeySummary(runs.history())).replace('\u00A0', ' ')

    @Test
    fun rises() = assertEquals(
        "Across 7 runs, Data & AI rose from 30% to 44%.",
        say(Runs(listOf(30, 31, 33, 36, 35, 41, 44).map { mapOf(A to it, B to 20) to "m" }))
    )

    @Test
    fun fallsAndHolds() {
        assertEquals(
            "Across 2 runs, Data & AI fell from 50% to 44%.", say(mapOf(A to 50) to "m", mapOf(A to 44) to "m")
        )
        assertEquals(
            "Across 2 runs, Data & AI started and ended at 44%.", say(mapOf(A to 44) to "m", mapOf(A to 44) to "m")
        )
    }

    @Test
    fun oneRun() = assertEquals(
        "Your first run put Data & AI closest, at 44%. Your next run adds a point here.", say(mapOf(A to 44) to "m")
    )

    @Test
    fun ties() {
        assertEquals(
            "Across 2 runs, Data & AI rose from 30% to 40%. Web development is level with it.",
            say(mapOf(A to 30, B to 20) to "m", mapOf(A to 40, B to 40) to "m")
        )
        assertEquals(
            "Across 2 runs, Data & AI rose from 30% to 40%. Web development and DevOps & cloud are level with it.",
            say(mapOf(A to 30) to "m", mapOf(A to 40, B to 40, C to 40) to "m")
        )
    }

    @Test
    fun anotherModel() {
        val runs = Runs(mapOf(A to 10) to "m1", mapOf(A to 40) to "m2", mapOf(A to 44) to "m2")
        assertEquals("Across your last 2 runs, Data & AI rose from 40% to 44%.", say(runs))
        assertEquals(
            "A gap in the lines means a different scoring model, so scores on either side aren’t compared.",
            text.chartNote(runs.history())
        )
        assertEquals(
            "Your latest run put Data & AI closest, at 40%.", say(mapOf(A to 10) to "m1", mapOf(A to 40) to "m2")
        )
    }

    @Test
    fun unreadableRuns() {
        val some = Runs(mapOf(A to 10) to "m", null to "m", mapOf(A to 44) to "m").history()
        assertEquals("1 run can’t be read, so it’s left out.", text.chartNote(some))
        assertEquals("PathFinder can’t read these runs, so there is no chart to show.", say(null to "m"))
        assertNull(text.chartNote(Runs(null to "m").history()))
        assertNull(text.chartNote(Runs(mapOf(A to 10) to "m").history()))
    }
}
