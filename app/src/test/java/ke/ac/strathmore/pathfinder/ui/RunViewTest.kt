package ke.ac.strathmore.pathfinder.ui

import com.google.gson.Gson
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.ProfileSnapshot
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunViewTest {

    private val gson = Gson()
    private val results: (String) -> List<Recommendation> = { gson.fromJson(it, Array<Recommendation>::class.java).toList() }
    /**
     * A simple stand-in, not the repository's decodeProfile: it keeps every skill instead of filtering by the catalog.
     * Like the real one, a missing skills list makes it throw.
     */
    private val profile: (String) -> Profile = {
        val p = gson.fromJson(it, ProfileSnapshot::class.java)
        Profile(p.educationId, p.years, p.skills.toCollection(linkedSetOf()))
    }

    private fun run(resultsJson: String, profileJson: String) = RunEntity(
        uuid = "u", createdAt = 0, skillCount = 2, topLabel = "Data/AI", topScore = 44,
        resultsJson = resultsJson, profileJson = profileJson
    )

    private val goodResults =
        """[{"label":"Web Developer","score":31},{"label":"Data/AI","score":44},{"label":"Mobile Developer","score":9}]"""
    private val goodProfile = """{"educationId":"bach","years":2,"skills":["Python","SQL"]}"""

    @Test
    fun aStoredRunShowsItsFamiliesInScoreOrder() {
        val view = readRun(run(goodResults, goodProfile), results, profile) as RunView.Shown
        assertEquals(listOf("Data/AI", "Web Developer", "Mobile Developer"), view.families.map { it.label })
        assertEquals(listOf("Python", "SQL"), view.profile.skills.toList())
        assertEquals(2, view.profile.years)
    }

    @Test
    fun brokenResultsCannotBeShown() {
        assertTrue(readRun(run("not json", goodProfile), results, profile) is RunView.Unreadable)
    }

    @Test
    fun aDamagedProfileCannotBeShown() {
        // A damaged row with no skills list.
        assertTrue(readRun(run(goodResults, """{"educationId":"bach"}"""), results, profile) is RunView.Unreadable)
    }

    @Test
    fun anEmptyResultListCannotBeShown() {
        assertTrue(readRun(run("[]", goodProfile), results, profile) is RunView.Unreadable)
    }

    @Test
    fun aResultWithNoLabelCannotBeShown() {
        // Gson skips Kotlin's null checks, so a damaged row can hold a Recommendation whose label is null.
        val damaged = """[{"label":"Data/AI","score":44},{"score":40}]"""
        assertTrue(readRun(run(damaged, goodProfile), results, profile) is RunView.Unreadable)
    }

    @Test
    fun aNullJsonDocumentCannotBeShown() {
        assertTrue(readRun(run("null", "null"), results, profile) is RunView.Unreadable)
    }
}

class EarlierModelTest {

    @Test
    fun aRunFromTheShippedModelSaysNothing() {
        assertEquals(false, scoredByEarlierModel("2026-10-13-hgb-sqrt-2023-25-allq", "2026-10-13-hgb-sqrt-2023-25-allq"))
    }

    @Test
    fun aRunFromAnotherModelIsFlagged() {
        assertEquals(true, scoredByEarlierModel("2026-09-01-hgb", "2026-10-13-hgb-sqrt-2023-25-allq"))
    }

    @Test
    fun aRunWithNoRecordedModelIsNotFlagged() {
        // Unknown is not the same as earlier, so the sheet claims nothing.
        assertEquals(false, scoredByEarlierModel(null, "2026-10-13-hgb-sqrt-2023-25-allq"))
        assertEquals(false, scoredByEarlierModel("", "2026-10-13-hgb-sqrt-2023-25-allq"))
    }

    @Test
    fun aRunFromEitherOfThePlayModelsIsNotAnEarlierOne() {
        val current = setOf("pair-plain", "pair-wants")
        assertEquals(false, scoredByEarlierModel("pair-plain", current::contains))
        assertEquals(false, scoredByEarlierModel("pair-wants", current::contains))
        assertEquals(true, scoredByEarlierModel("2026-10-13-hgb-sqrt-2023-25-allq", current::contains))
        assertEquals(false, scoredByEarlierModel(null, current::contains))
    }
}
