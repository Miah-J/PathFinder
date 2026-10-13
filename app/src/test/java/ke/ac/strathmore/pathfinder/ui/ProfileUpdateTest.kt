package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileUpdateTest {

    private val complete = Profile("bach", 3, setOf("Python", "SQL", "Java"))

    @Test
    fun changedAnswersOnlineCanUpdate() {
        assertNull(updateBlocker(complete, hasRun = true, changed = true, online = true))
    }

    @Test
    fun unchangedAnswersSayTheMatchesAreCurrent() {
        assertEquals(R.string.profile_up_to_date, updateBlocker(complete, hasRun = true, changed = false, online = true))
    }

    @Test
    fun offlineWaitsForAConnection() {
        assertEquals(R.string.profile_offline, updateBlocker(complete, hasRun = true, changed = true, online = false))
    }

    @Test
    fun unchangedWinsOverOfflineBecauseThereIsNothingToSend() {
        assertEquals(R.string.profile_up_to_date, updateBlocker(complete, hasRun = true, changed = false, online = false))
    }

    @Test
    fun tooFewSkillsComesFirst() {
        val two = complete.copy(skills = setOf("Python", "SQL"))
        assertEquals(R.string.profile_need_skills, updateBlocker(two, hasRun = true, changed = true, online = false))
    }

    @Test
    fun missingEducationOrYearsComesBeforeSkills() {
        val noYears = complete.copy(years = null, skills = emptySet())
        assertEquals(R.string.profile_need_answers, updateBlocker(noYears, hasRun = false, changed = false, online = true))
        val noEducation = complete.copy(educationId = null)
        assertEquals(R.string.profile_need_answers, updateBlocker(noEducation, hasRun = true, changed = true, online = true))
    }

    @Test
    fun withoutAnEarlierRunCompleteAnswersCanBeMatched() {
        assertNull(updateBlocker(complete, hasRun = false, changed = false, online = true))
    }

    @Test
    fun zeroYearsIsAnAnswer() {
        assertNull(updateBlocker(complete.copy(years = 0), hasRun = true, changed = true, online = true))
    }
}
