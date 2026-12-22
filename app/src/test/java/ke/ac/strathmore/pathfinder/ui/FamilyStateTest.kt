package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.Recommendation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyStateTest {

    private val common = listOf("Python", "SQL", "Pandas", "Docker", "R")

    @Test
    fun onlyTheFirstResultIsTheClosestMatch() {
        val results = listOf(Recommendation("Data/AI", 44), Recommendation("Web Developer", 31))
        assertTrue(isClosestFamily(results, "Data/AI"))
        assertFalse(isClosestFamily(results, "Web Developer"))
        assertFalse(isClosestFamily(emptyList(), "Data/AI"))
    }

    @Test
    fun fitsAreTheFamilysCommonSkillsTheRunHad() {
        assertEquals(listOf("Python", "SQL"), fitSkills(common, setOf("SQL", "Python", "Go"), reasons = listOf("Go")))
    }

    @Test
    fun withNoCommonSkillTheModelsReasonsStandIn() {
        assertEquals(listOf("Go", "Rust"), fitSkills(common, setOf("Go", "Rust"), reasons = listOf("Go", "Rust")))
        assertEquals(emptyList<String>(), fitSkills(common, setOf("Go"), reasons = emptyList()))
    }

    @Test
    fun gapsAreTheFirstThreeCommonSkillsTheRunLacked() {
        assertEquals(listOf("Pandas", "Docker", "R"), gapSkills(common, setOf("Python", "SQL")))
        assertEquals(listOf("SQL", "Pandas", "Docker"), gapSkills(common, setOf("Python")))
        assertEquals(emptyList<String>(), gapSkills(common, common.toSet()))
    }

    @Test
    fun theFeedbackReasonsKeepTheirStoredWording() {
        // These strings are stored in Room and synced to the study database: they must never change.
        assertEquals(
            listOf(
                "I would not enjoy this work",
                "I am missing too many of the skills",
                "These jobs seem hard to find in Kenya",
                "Something else"
            ),
            FEEDBACK_REASONS
        )
    }
}
