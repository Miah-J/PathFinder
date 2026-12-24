package ke.ac.strathmore.pathfinder.data

import androidx.lifecycle.SavedStateHandle
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.ui.keepGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProfileStateTest {

    private val ran = Profile("bach", 3, linkedSetOf("Python", "SQL", "Django"))

    @Test
    fun yearsStartUnset() {
        val state = ProfileState(SavedStateHandle())

        assertNull(state.draft.value.years)
        assertNull(state.draft.value.educationId)
        assertFalse(state.canContinue)

        // Education alone is not enough; zero years is a real answer.
        state.setEducation("some")
        assertFalse(state.canContinue)
        state.setYears(0)
        assertTrue(state.canContinue)
    }

    @Test
    fun headerUsesRunProfileNotDraft() {
        val state = ProfileState(SavedStateHandle())
        state.recordRun(ran)

        // The user goes back and edits their answers; the results on screen still describe the run that made them.
        state.setSkill("Kotlin", picked = true)
        state.setYears(7)

        val header = state.header()!!
        assertEquals(3, header.skillCount)
        assertEquals(3, header.years)
        assertEquals(R.string.edu_phrase_bach, header.educationPhrase)
        assertEquals(ran, state.runProfile.value)
    }

    @Test
    fun draftChangedFlagsDifference() {
        val state = ProfileState(SavedStateHandle())
        assertFalse(state.draftChanged.value) // nothing to compare with before the first run

        state.recordRun(ran)
        assertFalse(state.draftChanged.value)

        state.setSkill("Kotlin", picked = true)
        assertTrue(state.draftChanged.value)
        state.setSkill("Kotlin", picked = false)
        assertFalse(state.draftChanged.value)

        // Same skills picked in a different order are the same answers.
        state.setSkill("Python", picked = false)
        state.setSkill("Python", picked = true)
        assertFalse(state.draftChanged.value)

        state.setEducation("mast")
        assertTrue(state.draftChanged.value)
    }

    @Test
    fun draftSurvivesProcessDeathInPickOrder() {
        val handle = SavedStateHandle()
        ProfileState(handle).apply {
            setEducation("some")
            setYears(2)
            listOf("SQL", "Python", "Kotlin").forEach { setSkill(it, picked = true) }
        }

        val restored = ProfileState(restoredAfterProcessDeath(handle)).draft.value

        assertEquals("some", restored.educationId)
        assertEquals(2, restored.years)
        assertEquals(listOf("SQL", "Python", "Kotlin"), restored.skills.toList())
    }

    @Test
    fun wantsSurviveProcessDeathInPickOrder() {
        val handle = SavedStateHandle()
        ProfileState(handle).setWants(linkedSetOf("Rust", "Python"))

        val restored = ProfileState(restoredAfterProcessDeath(handle)).draft.value

        assertEquals(listOf("Rust", "Python"), restored.wants.toList())
    }

    @Test
    fun changedWantsCountAsChangedAnswers() {
        val state = ProfileState(SavedStateHandle())
        state.recordRun(ran)
        state.setWants(setOf("Rust"))
        assertTrue(state.draftChanged.value)
        state.setWants(emptySet())
        assertFalse(state.draftChanged.value)
    }

    @Test
    fun aRunWithWantsBringsThemBackAsTheDraft() {
        val withWants = ran.copy(wants = linkedSetOf("Rust"))
        val state = ProfileState(SavedStateHandle())
        state.restoreRun(withWants)
        assertEquals(setOf("Rust"), state.draft.value.wants)
    }

    // ---- Skills added after the Interests step was answered ----

    /** Python kept, SQL and Django left behind, Rust to try. */
    private fun answered(handle: SavedStateHandle = SavedStateHandle()) =
        ProfileState(handle).apply { recordRun(ran.copy(wants = linkedSetOf("Python", "Rust"))) }

    @Test
    fun aNewPickIsTickedAndALeftBehindOneStaysUnticked() {
        val state = answered()
        state.setSkill("Kotlin", picked = true)

        assertEquals(listOf("Python", "Rust", "Kotlin"), state.draft.value.wants.toList())
        val keep = keepGroup(state.draft.value.skills.toList(), state.draft.value.wants)
        assertEquals(mapOf("Python" to true, "SQL" to false, "Django" to false, "Kotlin" to true),
            keep.associate { it.name to it.ticked })
    }

    @Test
    fun aRemovedPickAddedAgainCountsAsNew() {
        val state = answered()
        state.setSkill("SQL", picked = false)
        assertFalse("SQL" in state.draft.value.wants)
        state.setSkill("SQL", picked = true)
        assertTrue("SQL" in state.draft.value.wants)
    }

    @Test
    fun pickingASkillAlreadyPickedLeavesItsTickAlone() {
        val state = answered()
        state.setSkill("SQL", picked = true)
        assertFalse("SQL" in state.draft.value.wants)
        assertFalse(state.draftChanged.value)
    }

    @Test
    fun aSkippedStepStaysSkipped() {
        val state = ProfileState(SavedStateHandle())
        state.recordRun(ran)
        state.setSkill("Kotlin", picked = true)
        assertTrue(state.draft.value.wants.isEmpty())
    }

    @Test
    fun undoingANewPickUndoesItsTickToo() {
        val handle = SavedStateHandle()
        answered(handle).setSkill("Kotlin", picked = true)

        // The app may be killed between the two taps.
        val state = ProfileState(restoredAfterProcessDeath(handle))
        state.restoreRun(ran.copy(wants = linkedSetOf("Python", "Rust")))
        state.setSkill("Kotlin", picked = false)
        assertEquals(setOf("Python", "Rust"), state.draft.value.wants)
        assertFalse(state.draftChanged.value)
    }

    @Test
    fun aWantTheStudentChoseOutlivesItsSkill() {
        val state = answered()
        state.setSkill("Rust", picked = true)
        state.setSkill("Rust", picked = false)
        assertTrue("Rust" in state.draft.value.wants)

        // Ticked for them first, then kept by them on Interests: from then on it is their choice.
        state.setSkill("Kotlin", picked = true)
        state.setWants(state.draft.value.wants)
        state.setSkill("Kotlin", picked = false)
        assertTrue("Kotlin" in state.draft.value.wants)
    }

    @Test
    fun appStartRestoresLatestRunWithoutOverwritingAnUnsavedDraft() {
        val fresh = ProfileState(SavedStateHandle())
        fresh.restoreRun(ran)
        assertEquals(ran, fresh.draft.value)
        assertEquals(ran, fresh.runProfile.value)

        // After process death the handle still holds what the user was editing; the latest run must not replace it.
        val handle = SavedStateHandle()
        ProfileState(handle).setSkill("Rust", picked = true)
        val resumed = ProfileState(restoredAfterProcessDeath(handle))
        resumed.restoreRun(ran)
        assertEquals(setOf("Rust"), resumed.draft.value.skills)
        assertEquals(ran, resumed.runProfile.value)
        assertTrue(resumed.draftChanged.value)
    }

    @Test
    fun educationPhraseForEveryOption() {
        val phrases = SkillCatalog.education.map { MatchesHeader.educationPhrase(it.id) }
        assertEquals(
            listOf(
                R.string.edu_phrase_sec, R.string.edu_phrase_some, R.string.edu_phrase_assoc,
                R.string.edu_phrase_bach, R.string.edu_phrase_mast, R.string.edu_phrase_other
            ),
            phrases
        )
        assertEquals(R.string.edu_phrase_other, MatchesHeader.educationPhrase(null))
    }

    @Test
    fun requestNeedsYears() {
        val catalog = SkillCatalog(File("src/main/assets/skill_catalog.json").readText())
        val error = runCatching { Profile("bach", null, setOf("Python")).toRequest(catalog) }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals("years not chosen", error!!.message)
        assertEquals(0, Profile("bach", 0, setOf("Python")).toRequest(catalog).yearsCode)
    }

    @Test
    fun runSavedBeforeYearsBecameOptionalStillRestores() {
        val catalog = SkillCatalog(File("src/main/assets/skill_catalog.json").readText())
        // profileJson as earlier app versions stored it: years is a plain number.
        val old = """{"educationId":"some","years":4,"skills":["Python","SQL"]}"""

        val restored = decodeProfile(old, catalog)

        assertEquals(Profile("some", 4, linkedSetOf("Python", "SQL")), restored)
        assertEquals(old, encodeProfile(restored))
    }

    /**
     * A new handle holding only the values the old one stored, as the system builds after process death; reusing the
     * old handle would also hand back its live flows.
     */
    private fun restoredAfterProcessDeath(handle: SavedStateHandle) =
        SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })

    @Test
    fun clearForgetsTheAnswersTheRunAndTheHandle() {
        val handle = SavedStateHandle()
        val state = ProfileState(handle)
        state.recordRun(ran)
        state.setWants(setOf("SQL"))
        state.setSkill("Kotlin", picked = true)

        state.clear()

        assertEquals(Profile(null, null, emptySet()), state.draft.value)
        assertNull(state.runProfile.value)
        assertFalse(state.draftChanged.value)
        assertFalse(state.canContinue)
        assertEquals(emptySet<String>(), handle.keys())
        // A later run is restored as on any start: nothing says the draft was edited.
        state.restoreRun(ran)
        assertEquals(ran, state.draft.value)
    }
}
