package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.MIN_SKILLS
import ke.ac.strathmore.pathfinder.data.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileUpdateTest {

    private val complete = Profile("bach", 3, setOf("Python", "SQL", "Java"))

    @Test
    fun changedAnswersOnlineCanUpdate() {
        assertNull(updateBlocker(complete, hasRun = true, changed = true, online = true))
    }

    @Test
    fun unchangedAnswersSayTheMatchesAreCurrent() {
        assertEquals(UpdateBlocker.UP_TO_DATE, updateBlocker(complete, hasRun = true, changed = false, online = true))
    }

    @Test
    fun offlineWaitsForAConnection() {
        assertEquals(UpdateBlocker.OFFLINE, updateBlocker(complete, hasRun = true, changed = true, online = false))
    }

    @Test
    fun unchangedWinsOverOfflineBecauseThereIsNothingToSend() {
        assertEquals(UpdateBlocker.UP_TO_DATE, updateBlocker(complete, hasRun = true, changed = false, online = false))
    }

    @Test
    fun tooFewSkillsComesFirst() {
        val two = complete.copy(skills = setOf("Python", "SQL"))
        assertEquals(UpdateBlocker.NEED_SKILLS, updateBlocker(two, hasRun = true, changed = true, online = false))
    }

    @Test
    fun missingEducationOrYearsComesBeforeSkills() {
        val noYears = complete.copy(years = null, skills = emptySet())
        assertEquals(UpdateBlocker.NEED_ANSWERS, updateBlocker(noYears, hasRun = false, changed = false, online = true))
        val noEducation = complete.copy(educationId = null)
        assertEquals(UpdateBlocker.NEED_ANSWERS, updateBlocker(noEducation, hasRun = true, changed = true, online = true))
    }

    @Test
    fun withoutAnEarlierRunCompleteAnswersCanBeMatched() {
        assertNull(updateBlocker(complete, hasRun = false, changed = false, online = true))
    }

    @Test
    fun aRunFromBeforeJoiningTheStudyCanBeRedoneUnchanged() {
        assertNull(updateBlocker(complete, hasRun = true, changed = false, online = true, runBeforeStudy = true))
        assertEquals(
            UpdateBlocker.OFFLINE,
            updateBlocker(complete, hasRun = true, changed = false, online = false, runBeforeStudy = true)
        )
    }

    @Test
    fun theSkillMinimumIsTheSharedOne() {
        val justEnough = complete.copy(skills = (1..MIN_SKILLS).map { "S$it" }.toSet())
        assertNull(updateBlocker(justEnough, hasRun = true, changed = true, online = true))
        val oneShort = complete.copy(skills = (1 until MIN_SKILLS).map { "S$it" }.toSet())
        assertEquals(UpdateBlocker.NEED_SKILLS, updateBlocker(oneShort, hasRun = true, changed = true, online = true))
    }

    @Test
    fun noStudyCodeMeansNoStudyRunIsOwed() {
        assertFalse(runPredatesStudy(studyCode = null, latestRunCode = null))
        // Stopped sharing after a coded run: nothing more is owed.
        assertFalse(runPredatesStudy(studyCode = null, latestRunCode = "P07"))
    }

    @Test
    fun joiningAfterTheRunOnScreenOwesACodedRun() {
        assertTrue(runPredatesStudy(studyCode = "P07", latestRunCode = null))
    }

    @Test
    fun aRunUnderTheCurrentCodeOwesNothing() {
        assertFalse(runPredatesStudy(studyCode = "P07", latestRunCode = "P07"))
    }

    @Test
    fun aRunUnderAnotherCodeOwesARunUnderTheNewOne() {
        assertTrue(runPredatesStudy(studyCode = "P08", latestRunCode = "P07"))
    }

    @Test
    fun zeroYearsIsAnAnswer() {
        assertNull(updateBlocker(complete.copy(years = 0), hasRun = true, changed = true, online = true))
    }
}
