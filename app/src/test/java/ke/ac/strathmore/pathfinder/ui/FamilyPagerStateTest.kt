package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.engine.SkillEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyPagerStateTest {

    private val ranked = listOf(
        "Data/AI", "Web Developer", "Systems/Embedded", "DevOps/Cloud", "Mobile Developer", "Game/Graphics"
    )

    @Test
    fun thePagerOffersTheSixFamiliesInRankOrder() {
        assertEquals(ranked, pagerFamilies(ranked, "Web Developer"))
        assertEquals(1, pagerStart(ranked, "Web Developer"))
    }

    @Test
    fun aFamilyTheRunLacksIsStillOffered() {
        // Opened from Saved before any run is on screen, or after a restart before the run has loaded.
        assertEquals(listOf("Game/Graphics"), pagerFamilies(emptyList(), "Game/Graphics"))
        assertEquals(listOf("Game/Graphics", "Data/AI"), pagerFamilies(listOf("Data/AI"), "Game/Graphics"))
        assertEquals(0, pagerStart(listOf("Data/AI"), "Game/Graphics"))
    }

    @Test
    fun effectsSplitIntoWhatAddsAndWhatPullsElsewhere() {
        val rows = effectRows(
            listOf(
                SkillEffect("Python", 13.6), SkillEffect("Pandas", 11.2), SkillEffect("SQL", 7.4),
                SkillEffect("Bash", 0.3), SkillEffect("Go", -0.4), SkillEffect("JavaScript", -4.2)
            )
        )
        assertEquals(listOf("Python" to 14, "Pandas" to 11, "SQL" to 7), rows.adds.map { it.skill to it.points })
        // Under half a point either way rounds to nothing and is left out.
        assertEquals(listOf("JavaScript" to -4), rows.pulls.map { it.skill to it.points })
    }

    @Test
    fun barsAreScaledToTheLargestEffectShownEitherWay() {
        val rows = effectRows(
            listOf(SkillEffect("Python", 10.0), SkillEffect("SQL", 5.0), SkillEffect("JavaScript", -20.0))
        )
        assertEquals(0.5f, rows.adds[0].fraction, 1e-6f)
        assertEquals(0.25f, rows.adds[1].fraction, 1e-6f)
        assertEquals(1f, rows.pulls[0].fraction, 1e-6f)
    }

    @Test
    fun theLargestPullComesFirstAndEachListIsCapped() {
        val effects = (1..9).map { SkillEffect("Up$it", it.toDouble()) } +
            (1..5).map { SkillEffect("Down$it", -it.toDouble()) }
        val rows = effectRows(effects)
        assertEquals(MAX_EFFECT_ADDS, rows.adds.size)
        assertEquals("Up9", rows.adds.first().skill)
        assertEquals(MAX_EFFECT_PULLS, rows.pulls.size)
        assertEquals(listOf("Down5", "Down4", "Down3"), rows.pulls.map { it.skill })
    }

    @Test
    fun noEffectsMeansNothingToShow() {
        val rows = effectRows(listOf(SkillEffect("Bash", 0.2)))
        assertTrue(rows.isEmpty)
    }

    @Test
    fun theFactIsTheAddingSkillMostOfTheFamilyUses() {
        val fact = familyFact(
            listOf(
                FactCandidate("Python", 0.62, listOf("LanguageHaveWorkedWith")),
                FactCandidate("SQL", 0.71, listOf("LanguageHaveWorkedWith")),
                FactCandidate("Docker", 0.40, listOf("PlatformHaveWorkedWith"))
            )
        )
        assertEquals(FamilyFactRow("SQL", 71), fact)
    }

    @Test
    fun aFactNeverComesFromAQuestionSomeYearsDidNotAsk() {
        // Libraries were asked in 2023 and 2024 only, so the family's training n would overstate their sample.
        val fact = familyFact(
            listOf(
                FactCandidate("Pandas", 0.80, listOf("MiscTechHaveWorkedWith")),
                FactCandidate("Python", 0.62, listOf("LanguageHaveWorkedWith"))
            )
        )
        assertEquals(FamilyFactRow("Python", 62), fact)
        assertNull(familyFact(listOf(FactCandidate("Pandas", 0.8, listOf("MiscTechHaveWorkedWith")))))
    }

    @Test
    fun aShareUnderOnePercentIsNoFact() {
        assertNull(familyFact(listOf(FactCandidate("Ada", 0.004, listOf("LanguageHaveWorkedWith")))))
        assertNull(familyFact(emptyList()))
    }

    @Test
    fun theHeroTextMovesAtHalfThePagesSpeed() {
        assertEquals(0f, heroParallax(0f, 1000), 0f)
        // The page is half off to the left: its text lags 250 px behind it, toward the screen's centre.
        assertEquals(250f, heroParallax(-0.5f, 1000), 1e-3f)
        assertEquals(-500f, heroParallax(1f, 1000), 1e-3f)
        // Pages further away are off screen and clamped.
        assertEquals(-500f, heroParallax(3f, 1000), 1e-3f)
    }

    // Review focus 2: a run scored by the 0.5 study build's remote model, opened in a build with the engine.
    @Test
    fun aRunFromAnEarlierModelKeepsItsStoredScoreAndSaysSo() {
        val labels = pageLabels(
            storedScore = 44,
            runModel = "2026-10-13-hgb-sqrt-2023-25-allq",
            engineModel = "2026-12-20-hgb-plain-prior"
        )
        assertEquals(44, labels.score)
        assertTrue(labels.earlierModel)
        assertTrue(labels.effectsToday)
    }

    @Test
    fun aRunFromTheSameModelNeedsNoNote() {
        val labels = pageLabels(storedScore = 44, runModel = "m1", engineModel = "m1")
        assertEquals(PageLabels(44, earlierModel = false, effectsToday = true), labels)
    }

    @Test
    fun withoutTheEngineThereAreNoEffectsAndNoComparison() {
        assertEquals(
            PageLabels(44, earlierModel = false, effectsToday = false),
            pageLabels(44, "m1", engineModel = null)
        )
        // A run that recorded no model is unknown, not earlier.
        assertEquals(PageLabels(44, earlierModel = false, effectsToday = true), pageLabels(44, null, "m2"))
        // No stored score (a family opened before the run loaded): nothing to label.
        assertEquals(PageLabels(null, earlierModel = false, effectsToday = true), pageLabels(null, "m1", "m2"))
    }
}
