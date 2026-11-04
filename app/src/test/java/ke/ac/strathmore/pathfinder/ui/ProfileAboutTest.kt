package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileAboutTest {

    @Test
    fun theLatestRunsModelVersionIsShown() {
        assertEquals("2026-10-13-hgb-sqrt-2023-25-allq", aboutModelVersion("2026-10-13-hgb-sqrt-2023-25-allq"))
    }

    @Test
    fun noRunOrAnUnrecordedVersionHidesTheLine() {
        assertNull(aboutModelVersion(null))
        // A run whose API answer named no model is stored with an empty version.
        assertNull(aboutModelVersion(""))
        assertNull(aboutModelVersion("  "))
    }

    @Test
    fun nothingWaitingMeansEverythingIsSent() {
        assertEquals(SyncStatus.AllSent, syncStatus(runs = 0, answers = 0))
    }

    @Test
    fun waitingRowsKeepBothCounts() {
        assertEquals(SyncStatus.Waiting(runs = 2, answers = 1), syncStatus(runs = 2, answers = 1))
    }

    @Test
    fun aZeroPartIsStillWaitingOnTheOther() {
        assertEquals(SyncStatus.Waiting(runs = 0, answers = 1), syncStatus(runs = 0, answers = 1))
        assertEquals(SyncStatus.Waiting(runs = 3, answers = 0), syncStatus(runs = 3, answers = 0))
    }

    @Test
    fun theSentenceLeavesZeroPartsOut() {
        assertEquals(listOf(SyncPart.MATCHES to 2, SyncPart.ANSWERS to 1), SyncStatus.Waiting(2, 1).parts())
        assertEquals(listOf(SyncPart.ANSWERS to 1), SyncStatus.Waiting(0, 1).parts())
        assertEquals(listOf(SyncPart.MATCHES to 3), SyncStatus.Waiting(3, 0).parts())
    }
}
