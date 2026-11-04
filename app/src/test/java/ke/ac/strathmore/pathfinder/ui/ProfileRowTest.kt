package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileRowTest {

    @Test
    fun anAnswerRowReadsLabelValueThenAction() {
        assertEquals(
            "Education, At university, no degree yet, Change",
            profileRowDescription("Education", "At university, no degree yet", "Change")
        )
    }

    @Test
    fun aHeaderWithoutAValueReadsLabelThenAction() {
        assertEquals("Skills, Change", profileRowDescription("Skills", null, "Change"))
    }

    @Test
    fun aBlankValueIsLeftOut() {
        assertEquals("Years of coding, Change", profileRowDescription("Years of coding", " ", "Change"))
    }
}
