package ke.ac.strathmore.pathfinder.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.Metric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Frame timing over the flows the 4 Nov phone check timed with gfxinfo (picking skills, the Matches reveal, scrolling
 * Matches) plus the skill search, the Career family pager and Journey. Each run starts as a new user, so every pick and
 * reveal is a first one; Journey's start as a user with two runs.
 */
@LargeTest
@RunWith(Parameterized::class)
class FlowBenchmark(private val compilation: CompilationMode) {
    @get:Rule
    val rule = MacrobenchmarkRule()

    /** Six picks on Skills: chip springs, the picks tray, and from the third pick the live strip re-scoring. */
    @Test
    fun pickSkills() = frames(setup = { startAsNewUser(); openSkills() }) { pickSkills() }

    /** Six letters in the skill search, the chips changing at each one, then the search cleared. */
    @Test
    fun typeInSearch() = frames(setup = { startAsNewUser(); openSkills() }) { typeInSkillSearch() }

    /** "Find my matches" with three skills: the route draws itself and the rows count up. */
    @Test
    fun matchesReveal() = frames(
        setup = { startAsNewUser(); openSkills(); pickSkills(SKILLS.take(3)); openInterests() }
    ) { findMatches() }

    /** Matches after a six-skill run, flung down and back up. */
    @Test
    fun scrollMatches() = frames(setup = { matchAsNewUser() }) {
        scrollMatches()
    }

    /** The Career family pager, swiped three families on and back. */
    @Test
    fun swipeFamilies() = frames(setup = { matchAsNewUser(); openFamily() }) {
        swipeFamilies()
    }

    /** Journey's first opening since the app started, so Compose loads too; its chart draws itself in. */
    @Test
    fun openJourney() = frames(setup = { returnToMatches() }, JourneyOpenMetric()) { openJourney() }

    /** Journey's chart, replayed run by run. */
    @Test
    fun replayJourney() = frames(setup = { returnToMatches(); openJourney() }) { replayJourney() }

    /** Journey, flung down and back up. */
    @Test
    fun scrollJourney() = frames(setup = { returnToMatches(); openJourney() }) { scrollJourney() }

    private fun MacrobenchmarkScope.matchAsNewUser() {
        startAsNewUser()
        openSkills()
        pickSkills()
        openInterests()
        findMatches()
    }

    /** The same two runs for every iteration: made once, then the app is only started again. */
    private fun MacrobenchmarkScope.returnToMatches() {
        if (iteration == 0) seedTwoRuns()
        startOnMatches()
    }

    private fun frames(
        setup: MacrobenchmarkScope.() -> Unit,
        vararg extra: Metric,
        measure: MacrobenchmarkScope.() -> Unit
    ) =
        rule.measureRepeated(
            packageName = PACKAGE,
            metrics = listOf(FrameTimingMetric(), *extra),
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
