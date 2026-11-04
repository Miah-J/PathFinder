package ke.ac.strathmore.pathfinder.data

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenRowTest {

    @Test
    fun startsWithNoRowOpen() {
        assertNull(OpenRow(SavedStateHandle()).family.value)
    }

    @Test
    fun remembersTheOpenRow() {
        val row = OpenRow(SavedStateHandle())
        row.set("Data/AI")
        assertEquals("Data/AI", row.family.value)
        row.set(null)
        assertNull(row.family.value)
    }

    @Test
    fun newRunClosesTheOpenRow() {
        // The old open family may now rank elsewhere, or be the closest match, which has no row to open.
        val row = OpenRow(SavedStateHandle())
        row.set("DevOps/Cloud")
        row.closeForNewRun()
        assertNull(row.family.value)
    }

    @Test
    fun openRowSurvivesProcessDeath() {
        val before = SavedStateHandle()
        OpenRow(before).set("DevOps/Cloud")
        // The system restores saved state into a new handle with the same keys and values.
        val restored = SavedStateHandle(before.keys().associateWith { before.get<Any?>(it) })
        assertEquals("DevOps/Cloud", OpenRow(restored).family.value)
    }
}
