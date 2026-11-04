package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileStatusTest {

    private fun ui(blocker: UpdateBlocker?, hasRun: Boolean = true, changed: Boolean = false, study: Boolean = false) =
        profileUpdateUi(blocker, hasRun, changed, study)

    @Test
    fun currentMatchesShowAStatusAndNoButton() {
        assertEquals(ProfileUpdateUi(ProfileStatus.CURRENT, showButton = false, reason = null), ui(UpdateBlocker.UP_TO_DATE))
    }

    @Test
    fun changedAnswersOnlineShowTheChangeAndAnEnabledButton() {
        val state = ui(null, changed = true)
        assertEquals(ProfileUpdateUi(ProfileStatus.CHANGED, showButton = true, reason = null), state)
        assertTrue(state.buttonEnabled)
    }

    @Test
    fun changedAnswersOfflineKeepTheChangeAndADisabledButtonWithItsReason() {
        val state = ui(UpdateBlocker.OFFLINE, changed = true)
        assertEquals(ProfileUpdateUi(ProfileStatus.CHANGED, showButton = true, reason = UpdateBlocker.OFFLINE), state)
        assertFalse(state.buttonEnabled)
    }

    @Test
    fun tooFewSkillsAfterAChangeKeepTheChangeAndTheReason() {
        assertEquals(
            ProfileUpdateUi(ProfileStatus.CHANGED, showButton = true, reason = UpdateBlocker.NEED_SKILLS),
            ui(UpdateBlocker.NEED_SKILLS, changed = true)
        )
    }

    @Test
    fun missingAnswersAfterAChangeKeepTheChangeAndTheReason() {
        assertEquals(
            ProfileUpdateUi(ProfileStatus.CHANGED, showButton = true, reason = UpdateBlocker.NEED_ANSWERS),
            ui(UpdateBlocker.NEED_ANSWERS, changed = true)
        )
    }

    @Test
    fun aStudyRunOwedOnlineShowsWhyAndAnEnabledButton() {
        assertEquals(ProfileUpdateUi(ProfileStatus.STUDY_OWED, showButton = true, reason = null), ui(null, study = true))
    }

    @Test
    fun aStudyRunOwedOfflineShowsWhyAndWaitsForAConnection() {
        assertEquals(
            ProfileUpdateUi(ProfileStatus.STUDY_OWED, showButton = true, reason = UpdateBlocker.OFFLINE),
            ui(UpdateBlocker.OFFLINE, study = true)
        )
    }

    @Test
    fun changedAnswersWinOverAStudyRunOwed() {
        assertEquals(ProfileStatus.CHANGED, ui(null, changed = true, study = true).status)
    }

    @Test
    fun withoutARunThereIsNoStatusRow() {
        assertEquals(ProfileUpdateUi(null, showButton = true, reason = null), ui(null, hasRun = false))
        for (blocker in listOf(UpdateBlocker.NEED_ANSWERS, UpdateBlocker.NEED_SKILLS, UpdateBlocker.OFFLINE)) {
            assertEquals(ProfileUpdateUi(null, showButton = true, reason = blocker), ui(blocker, hasRun = false))
            assertEquals(ProfileUpdateUi(null, showButton = true, reason = blocker), ui(blocker, hasRun = false, changed = true))
        }
    }

    @Test
    fun theDecisionFollowsUpdateBlocker() {
        val complete = ke.ac.strathmore.pathfinder.data.Profile("bach", 3, setOf("Python", "SQL", "Java"))
        val blocker = updateBlocker(complete, hasRun = true, changed = false, online = false)
        // Unchanged answers offline: nothing to send, so the matches read as current, not as waiting for a connection.
        assertEquals(ProfileStatus.CURRENT, ui(blocker).status)
        assertFalse(ui(blocker).showButton)
    }
}
