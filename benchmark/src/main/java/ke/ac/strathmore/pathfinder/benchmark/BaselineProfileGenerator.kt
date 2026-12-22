package ke.ac.strathmore.pathfinder.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test

/**
 * Writes the baseline profile: start, then a new user's way through About, Skills, a match, Matches and the Career
 * family pager. Run it against `nonMinifiedBenchmark` (source names) and copy the result into
 * app/src/play/baselineProfiles/baseline-prof.txt (see benchmark/build.gradle.kts).
 */
@LargeTest
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = PACKAGE) {
        startAsNewUser()
        openSkills()
        pickSkills()
        findMatches()
        scrollMatches()
        openFamily()
        swipeFamilies()
    }
}
