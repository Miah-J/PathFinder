package ke.ac.strathmore.pathfinder.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Frame timing over the flows the 4 Nov phone check timed with gfxinfo (picking skills, the Matches reveal, scrolling
 * Matches) plus the Career family pager. Each run starts as a new user, so every pick and reveal is a first one.
 */
@LargeTest
@RunWith(Parameterized::class)
class FlowBenchmark(private val compilation: CompilationMode) {
    @get:Rule
    val rule = MacrobenchmarkRule()

    /** Six picks on Skills: chip springs, the picks tray, and from the third pick the live strip re-scoring. */
    @Test
    fun pickSkills() = frames(setup = { startAsNewUser(); openSkills() }) { pickSkills() }

    /** "Find my matches" with three skills: the route draws itself and the rows count up. */
    @Test
    fun matchesReveal() = frames(setup = { startAsNewUser(); openSkills(); pickSkills(SKILLS.take(3)) }) {
        findMatches()
    }

    /** Matches after a six-skill run, flung down and back up. */
    @Test
    fun scrollMatches() = frames(setup = { startAsNewUser(); openSkills(); pickSkills(); findMatches() }) {
        scrollMatches()
    }

    /** The Career family pager, swiped three families on and back. */
    @Test
    fun swipeFamilies() = frames(setup = { startAsNewUser(); openSkills(); pickSkills(); findMatches(); openFamily() }) {
        swipeFamilies()
    }

    private fun frames(setup: MacrobenchmarkScope.() -> Unit, measure: MacrobenchmarkScope.() -> Unit) =
        rule.measureRepeated(
            packageName = PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = compilation,
            startupMode = null,
            iterations = ITERATIONS,
            setupBlock = setup,
            measureBlock = measure
        )

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun modes(): List<CompilationMode> = compilationModes()
    }
}
