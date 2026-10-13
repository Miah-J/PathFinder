package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PicksTrayTest {

    @Test
    fun newPickJoinsAtTheEnd() {
        val changes = trayChanges(shown = listOf("Python", "SQL"), picked = linkedSetOf("Python", "SQL", "Go"))

        assertEquals(emptyList<String>(), changes.removed)
        assertEquals(listOf("Go"), changes.added)
    }

    @Test
    fun unpickedSkillLeavesAndTheRestStay() {
        val changes = trayChanges(shown = listOf("Python", "SQL", "Go"), picked = linkedSetOf("Python", "Go"))

        assertEquals(listOf("SQL"), changes.removed)
        assertEquals(emptyList<String>(), changes.added)
    }

    @Test
    fun picksKeepTheOrderTheyWerePickedIn() {
        // Not alphabetical: the tray grows at the end, so earlier picks never shift.
        val changes = trayChanges(shown = emptyList(), picked = linkedSetOf("SQL", "C", "Python"))

        assertEquals(listOf("SQL", "C", "Python"), changes.added)
    }

    @Test
    fun repickingALeavingSkillAddsItAgainAtTheEnd() {
        // "SQL" is fading out (no longer counted as shown) when it is picked again.
        val changes = trayChanges(shown = listOf("Python"), picked = linkedSetOf("Python", "SQL"))

        assertEquals(listOf("SQL"), changes.added)
    }
}
