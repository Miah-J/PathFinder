package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.SkillLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InterestsStateTest {

    private val skills = listOf("Python", "SQL", "JavaScript")

    private fun links(vararg pairs: Pair<String, List<String>>): SkillLinks {
        val body = pairs.joinToString(",") { (from, to) ->
            val list = to.mapIndexed { i, o -> """{"column":"X_$o","lift":${10 - i}}""" }.joinToString(",")
            """"X_$from":[$list]"""
        }
        return SkillLinks("""{"links":{$body}}""")
    }

    // ---- The steps ----

    @Test
    fun withInterestsThereAreFourStepsAndMatchingIsTheLast() {
        assertEquals(listOf(Step.ABOUT, Step.SKILLS, Step.INTERESTS, Step.MATCHING), steps(interests = true))
        assertEquals(2, stepIndex(Step.INTERESTS, interests = true))
        assertEquals(3, stepIndex(Step.MATCHING, interests = true))
    }

    @Test
    fun withoutInterestsTheThreeStepsAreUnchanged() {
        assertEquals(listOf(Step.ABOUT, Step.SKILLS, Step.MATCHING), steps(interests = false))
        assertEquals(0, stepIndex(Step.ABOUT, interests = false))
        assertEquals(1, stepIndex(Step.SKILLS, interests = false))
        assertEquals(2, stepIndex(Step.MATCHING, interests = false))
    }

    // ---- Where Skills goes next ----

    @Test
    fun skillsFindsMatchesWhenThereIsNoInterestsStep() {
        assertEquals(SkillsNext.FIND_MATCHES, skillsNext(interests = false, editing = false))
    }

    @Test
    fun skillsContinuesToInterestsWhenTheStepExists() {
        assertEquals(SkillsNext.INTERESTS, skillsNext(interests = true, editing = false))
    }

    @Test
    fun skillsOpenedToEditGoesBackEitherWay() {
        assertEquals(SkillsNext.DONE, skillsNext(interests = true, editing = true))
        assertEquals(SkillsNext.DONE, skillsNext(interests = false, editing = true))
    }

    // ---- What the step starts with ----

    @Test
    fun withNoWantsEveryPickStartsTicked() {
        assertEquals(skills.toSet(), startingSelection(skills, emptySet()))
    }

    @Test
    fun storedWantsAreShownAsTheyWere() {
        val wants = linkedSetOf("Python", "Rust")
        assertEquals(wants, startingSelection(skills, wants))
    }

    // ---- Keep working with ----

    @Test
    fun keepListsThePicksInPickOrderWithTheirTicks() {
        val keep = keepGroup(skills, setOf("SQL", "Rust"))
        assertEquals(skills, keep.map { it.name })
        assertEquals(listOf(false, true, false), keep.map { it.ticked })
    }

    @Test
    fun keptCountCountsOnlyPicks() {
        assertEquals(KeptCount(kept = 2, of = 3), keptCount(skills, setOf("Python", "SQL", "Rust")))
    }

    // ---- Want to try ----

    @Test
    fun suggestionsComeFromEveryPickNewestFirstWithoutPicks() {
        val l = links(
            "Python" to listOf("Pandas", "SQL", "NumPy"),
            "SQL" to listOf("PostgreSQL", "Python"),
            "JavaScript" to listOf("TypeScript", "React")
        )
        // Rank by rank: each pick's strongest link first, newest pick first, then each pick's second.
        assertEquals(
            listOf("TypeScript", "PostgreSQL", "Pandas", "React", "NumPy"),
            trySuggestions(skills, emptySet(), l, familyOptions = emptyList())
        )
    }

    @Test
    fun theLeadingFamilysCommonOptionsFillTheRest() {
        val l = links("Python" to listOf("Pandas"))
        assertEquals(
            listOf("Pandas", "Docker", "Git"),
            trySuggestions(skills, emptySet(), l, familyOptions = listOf("Python", "Docker", "Pandas", "Git"))
        )
    }

    @Test
    fun aTriedWantStaysOnTheListFirstSoAPickNeverDisappears() {
        val l = links("Python" to listOf("Pandas"))
        assertEquals(
            listOf("Rust", "Pandas"),
            trySuggestions(skills, setOf("Python", "Rust"), l, familyOptions = emptyList())
        )
    }

    @Test
    fun suggestionsStopAtTheLimitButTriedWantsAlwaysShow() {
        val l = links("Python" to listOf("A", "B", "C", "D"))
        val tried = linkedSetOf("Y", "Z")
        val got = trySuggestions(skills, tried, l, familyOptions = emptyList(), limit = 3)
        assertEquals(listOf("Y", "Z", "A"), got)
        assertEquals(tried.toList(), trySuggestions(skills, tried, l, emptyList(), limit = 1))
    }

    @Test
    fun noLinksAndNoFamilyGiveNoSuggestions() {
        assertTrue(trySuggestions(skills, emptySet(), SkillLinks(""), emptyList()).isEmpty())
    }

    // ---- What the step stores ----

    @Test
    fun skippingStoresNoWants() {
        assertTrue(wantsToStore(setOf("Python", "Rust"), skipped = true).isEmpty())
    }

    @Test
    fun findingMatchesStoresTheSelection() {
        assertEquals(linkedSetOf("Python", "Rust"), wantsToStore(linkedSetOf("Python", "Rust"), skipped = false))
    }

    @Test
    fun toggleAddsAndRemovesKeepingOrder() {
        val s = toggled(linkedSetOf("Python", "SQL"), "Rust", on = true)
        assertEquals(listOf("Python", "SQL", "Rust"), s.toList())
        assertEquals(listOf("Python", "Rust"), toggled(s, "SQL", on = false).toList())
    }
}
