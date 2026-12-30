package ke.ac.strathmore.pathfinder.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test

/**
 * Writes the baseline profile: start, then a new user's way through About, Skills, Interests, a match, Matches and the
 * Career family pager, and Journey as a user with two runs. Run it against `nonMinifiedBenchmark` (source names) and
 * trim the result into app/src/play/baselineProfiles/baseline-prof.txt (see benchmark/build.gradle.kts).
 */
@LargeTest
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = PACKAGE) {
        startAsNewUser()
        openSkills()
        typeInSkillSearch()
        pickSkills()
        openInterests()
        findMatches()
        scrollMatches()
        openFamily()
        swipeFamilies()
        seedTwoRuns()
        startOnMatches()
        openJourney()
        replayJourney()
        scrollJourney()
    }
}
