package ke.ac.strathmore.pathfinder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudyPrefsTest {

    @Test
    fun codeInputIsTrimmedUpperCasedAndChecked() {
        assertEquals("P07", StudyPrefs.parseCode("P07"))
        assertEquals("P07", StudyPrefs.parseCode(" p07 "))
        assertEquals("P00", StudyPrefs.parseCode("P00"))
        assertEquals("P99", StudyPrefs.parseCode("p99"))

        listOf("", "P", "P7", "P100", "P123", "P1234", "07", "Q07", "P0A", "P 07", "P٠٧").forEach {
            assertNull("\"$it\" is not a study code", StudyPrefs.parseCode(it))
        }
    }

    /**
     * The case above passes with `\d` on the JVM, where `\d` means ASCII digits only. Android's ICU regex engine
     * matches Arabic-Indic, Devanagari and full-width digits with `\d`, and a unit test cannot run that engine. So pin
     * the pattern text: the server's pattern is `^P[0-9]{2}$`.
     */
    @Test
    fun codePatternSpellsOutTheDigitsInsteadOfUsingBackslashD() {
        assertEquals("^P[0-9]{2}$", StudyPrefs.CODE_PATTERN.pattern)
    }
}
