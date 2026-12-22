package ke.ac.strathmore.pathfinder.flows

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.matcher.ViewMatchers.withId
import ke.ac.strathmore.pathfinder.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Interests step (play): after Skills, untick a pick and add one to try, and the run is scored by the wants model
 * with exactly those wants; skipped, it stores none and the model without wants scores it; and Profile's row opens
 * the step to change them.
 */
class InterestsFlowTest(look: Look) : FlowTest(look) {

    @Test
    fun keepSomeAddOneAndFindMatches() {
        launch()
        buildProfile()
        tap(R.id.btn_find)
        seeText(R.string.interests_title)
        seeText(str(R.string.step_of, INTERESTS_STEP))
        seeText(kept(PICKS))

        tapText("SQL", inside = R.id.keep_chips)
        seeText(kept(PICKS - 1))
        onView(onPage(withId(R.id.search))).perform(reveal(), replaceText("Rust"))
        tapText("Rust", inside = R.id.try_chips)
        // Turning the phone (or any rebuild) keeps the ticks.
        recreate()
        seeText(kept(PICKS - 1))
        assertEquals(listOf("Python", "JavaScript", "Rust"), vm.draft.value.wants.toList())

        tap(R.id.btn_interests_find)
        waitForText(R.string.matches_title)
        assertEquals(setOf("Python", "JavaScript", "Rust"), vm.runProfile.value?.wants)
        assertEquals(vm.repo.wantsCalibration.modelVersion, latestRunModel())
    }

    @Test
    fun skipStoresNoWantsAndUsesTheModelWithoutThem() {
        launch()
        buildProfile()
        tap(R.id.btn_find)
        seeText(R.string.interests_title)
        tap(R.id.btn_skip)
        waitForText(R.string.matches_title)
        assertTrue(vm.runProfile.value?.wants.orEmpty().isEmpty())
        assertEquals(vm.repo.calibration.modelVersion, latestRunModel())
    }

    @Test
    fun profileRowOpensTheStepToChangeTheWants() {
        seedRun(PROFILE.copy(wants = linkedSetOf("Python", "Rust")))
        launch()
        openEarlierResults()
        tapTab(R.string.nav_profile)
        seeText(R.string.profile_wants)
        tap(R.id.wants_item)
        seeText(R.string.interests_title)
        tapText("Rust", inside = R.id.try_chips)
        tap(R.id.btn_interests_find) // reads "Done" when opened from Profile
        seeText(R.string.profile_wants)
        assertEquals(setOf("Python"), vm.draft.value.wants)
        assertTrue(vm.draftChanged.value)
    }

    @Test
    fun aSkillAddedFromProfileIsWantedWithoutOpeningTheStep() {
        seedRun(PROFILE.copy(wants = linkedSetOf("Python", "Rust")))
        launch()
        openEarlierResults()
        tapTab(R.string.nav_profile)
        tap(R.id.skills_header)
        seeText(R.string.skills_title)
        tapText("TypeScript", inside = R.id.chips)
        tap(R.id.btn_find) // reads "Done" when opened from Profile
        seeText("TypeScript", inside = R.id.wants_chips)
        assertEquals(setOf("Python", "Rust", "TypeScript"), vm.draft.value.wants)

        // Interests agrees: the new pick is ticked, the ones left behind are not.
        tap(R.id.wants_item)
        val picks = PROFILE.skills.size + 1
        seeText(app.resources.getQuantityString(R.plurals.interests_kept, picks, 2, picks))
    }

    private fun latestRunModel(): String? {
        val deadline = System.currentTimeMillis() + WAIT_RUN_MS
        while (System.currentTimeMillis() < deadline) {
            vm.runs.value.firstOrNull()?.let { return it.modelVersion }
            Thread.sleep(POLL_MS)
        }
        return null
    }

    private fun kept(count: Int): String =
        app.resources.getQuantityString(R.plurals.interests_kept, PICKS, count, PICKS)

    private companion object {
        const val INTERESTS_STEP = 3
        /** buildProfile() picks Python, SQL and JavaScript. */
        const val PICKS = 3
        const val WAIT_RUN_MS = 5_000L
        const val POLL_MS = 100L
    }
}
