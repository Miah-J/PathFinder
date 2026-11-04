package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.data.SkillOption
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileSkillsTest {

    private fun cat(key: String, vararg names: String) =
        SkillCatalog.Category(key, key, names.map { SkillOption(it, columns = listOf("Q")) })

    private val categories = listOf(
        cat("lang", "Python", "Java", "SQL"),
        cat("db", "PostgreSQL", "SQLite"),
        cat("plat", "Docker", "npm"),
        cat("fw", "React", "Pandas")
    )

    @Test
    fun picksAreCountedByTabInTabOrder() {
        val picks = listOf("Docker", "Python", "PostgreSQL", "SQL", "Pandas", "npm")
        assertEquals(listOf("lang" to 2, "db" to 1, "plat" to 2, "fw" to 1), picksByTab(picks, categories))
    }

    @Test
    fun tabsWithNoPicksAreLeftOut() {
        assertEquals(listOf("lang" to 1, "fw" to 1), picksByTab(listOf("React", "Java"), categories))
    }

    @Test
    fun aNameTheCatalogDoesNotKnowIsNotCounted() {
        assertEquals(listOf("lang" to 1), picksByTab(listOf("Python", "Bash/Shell"), categories))
    }

    @Test
    fun noPicksGiveNoCounts() {
        assertEquals(emptyList<Pair<String, Int>>(), picksByTab(emptyList(), categories))
    }

    @Test
    fun collapsedShowsTheFirstPicksAndCountsTheRest() {
        val labels = (1..14).map { "S$it" }
        assertEquals(ProfileChips(labels.take(12), hidden = 2, expandable = true), profileChips(labels, expanded = false, max = 12))
    }

    @Test
    fun expandedShowsEveryPickInPickOrder() {
        val labels = (1..14).map { "S$it" }
        assertEquals(ProfileChips(labels, hidden = 0, expandable = true), profileChips(labels, expanded = true, max = 12))
    }

    @Test
    fun aShortListHasNothingToExpand() {
        val labels = listOf("A", "B", "C")
        assertEquals(ProfileChips(labels, hidden = 0, expandable = false), profileChips(labels, expanded = false, max = 12))
        assertEquals(false, profileChips(labels, expanded = false, max = 12).expandable)
        // Expanded, the toggle stays so "Show fewer" can fold the list again.
        assertEquals(true, profileChips((1..13).map { "S$it" }, expanded = true, max = 12).expandable)
    }
}
