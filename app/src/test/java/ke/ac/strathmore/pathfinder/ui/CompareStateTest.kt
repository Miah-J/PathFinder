package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.engine.SkillEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompareStateTest {

    private fun effects(vararg p: Pair<String, Double>) = p.map { SkillEffect(it.first, it.second) }

    private fun compare(
        first: List<SkillEffect> = emptyList(),
        second: List<SkillEffect> = emptyList(),
        firstGains: List<SkillEffect> = emptyList(),
        secondGains: List<SkillEffect> = emptyList(),
    ) = compareModel(FamilyEffects("a", first, firstGains), FamilyEffects("b", second, secondGains))

    @Test
    fun aSkillThatAddsToBothIsSharedAndOneThatAddsToOneBelongsToThatBranch() {
        val m = compare(
            first = effects("Python" to 9.0, "SQL" to 3.0, "Pandas" to 6.0),
            second = effects("SQL" to 8.0, "Python" to 1.0, "JavaScript" to 7.0),
        )
        assertEquals(listOf("SQL", "Python"), m.shared) // most points over both families first
        assertEquals(listOf("Pandas"), m.first.own)
        assertEquals(listOf("JavaScript"), m.second.own)
    }

    @Test
    fun aSkillThatPullsAwayFromOneFamilyBelongsOnlyToTheOther() {
        val m = compare(first = effects("Pandas" to 6.0), second = effects("Pandas" to -4.0))
        assertTrue(m.shared.isEmpty())
        assertEquals(listOf("Pandas"), m.first.own)
        assertTrue(m.second.own.isEmpty())
    }

    @Test
    fun anEffectThatRoundsToNothingCountsTowardNeither() {
        val m = compare(first = effects("Git" to 0.4, "SQL" to 0.6), second = effects("Git" to 0.2, "SQL" to 0.4))
        assertTrue(m.shared.isEmpty())
        assertEquals(listOf("SQL"), m.first.own)
        assertTrue(m.second.own.isEmpty())
    }

    @Test
    fun ownSkillsRunLargestFirst() {
        val m = compare(first = effects("A" to 2.0, "B" to 5.0, "C" to 3.0))
        assertEquals(listOf("B", "C", "A"), m.first.own)
    }

    @Test
    fun eachBranchKeepsItsThreeBestGainsInWholePoints() {
        val m = compare(
            firstGains = effects("A" to 11.4, "B" to 2.0, "C" to 5.6, "D" to 1.0),
            secondGains = effects("A" to 0.3, "E" to -2.0),
        )
        assertEquals(listOf(CompareGain("A", 11), CompareGain("C", 6), CompareGain("B", 2)), m.first.gains)
        assertTrue(m.second.gains.isEmpty())
    }

    @Test
    fun nothingInCommonAndNothingOfItsOwnAreEmptyNotInvented() {
        val m = compare()
        assertTrue(m.shared.isEmpty() && m.first.own.isEmpty() && m.first.gains.isEmpty())
    }

    @Test
    fun theScoreIsTheRunsOwnThenTheSavedOneThenNone() {
        val results = listOf(Recommendation("a", 44))
        assertEquals(CompareScore.OnRun(44), compareScore("a", results, savedScore = 30))
        assertEquals(CompareScore.WhenSaved(64), compareScore("b", results, savedScore = 64))
        assertEquals(CompareScore.Unknown, compareScore("b", results, savedScore = null))
    }

    @Test
    fun theSecondFamilyIsAnyOtherOneInRankOrder() {
        assertEquals(listOf("a", "c"), compareChoices(listOf("a", "b", "c"), first = "b"))
        assertEquals(listOf("a", "b"), compareChoices(listOf("a", "b"), first = "gone"))
        assertTrue(compareChoices(emptyList(), first = "a").isEmpty())
    }

    @Test
    fun theBranchesStandSideBySideOnlyWhileEveryWordFitsItsColumn() {
        assertTrue(!stackBranches(fontScale = 1f, longestWord = 90f, column = 100f))
        assertTrue(stackBranches(fontScale = 1f, longestWord = 101f, column = 100f))
        assertTrue(stackBranches(fontScale = 1.5f, longestWord = 10f, column = 100f))
    }
}
