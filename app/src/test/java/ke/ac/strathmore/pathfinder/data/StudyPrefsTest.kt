package ke.ac.strathmore.pathfinder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudyPrefsTest {

    @Test
    fun codeInputIsTrimmedUpperCasedAndChecked() {
        assertEquals("P07", StudyPrefs.parseCode("P07"))
        assertEquals("P07", StudyPrefs.parseCode(" p07 "))
        assertEquals("P123", StudyPrefs.parseCode("p123"))
        assertEquals("P00", StudyPrefs.parseCode("P00"))

        listOf("", "P", "P7", "P1234", "07", "Q07", "P0A", "P 07", "P٠٧").forEach {
            assertNull("\"$it\" is not a study code", StudyPrefs.parseCode(it))
        }
    }
}
