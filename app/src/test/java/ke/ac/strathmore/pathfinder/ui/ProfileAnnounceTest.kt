package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileAnnounceTest {

    @Test
    fun aNewTitleIsTheOneAnnouncementEvenWhenTheReasonChangesToo() {
        assertEquals(ProfileAnnounce.TITLE, profileAnnounce(titleChanges = true, reasonChanges = true, arrival = false))
        assertEquals(ProfileAnnounce.TITLE, profileAnnounce(titleChanges = true, reasonChanges = false, arrival = false))
    }

    @Test
    fun aNewReasonAloneIsAnnouncedByTheReason() {
        assertEquals(ProfileAnnounce.REASON, profileAnnounce(titleChanges = false, reasonChanges = true, arrival = false))
    }

    @Test
    fun nothingNewSaysNothing() {
        assertEquals(ProfileAnnounce.NONE, profileAnnounce(titleChanges = false, reasonChanges = false, arrival = false))
    }

    @Test
    fun arrivingOnProfileSaysNothingEvenWhenTheRowFillsInLate() {
        assertEquals(ProfileAnnounce.NONE, profileAnnounce(titleChanges = true, reasonChanges = true, arrival = true))
    }
}
