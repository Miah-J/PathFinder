package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TextFitTest {

    @Test
    fun ampersandStaysWithItsNeighboursInRunningText() {
        assertEquals("Data\u00A0&\u00A0AI", inlineName("Data & AI"))
        assertEquals("Systems\u00A0&\u00A0embedded", inlineName("Systems & embedded"))
        // Names without "&" still wrap between their words.
        assertEquals("Web development", inlineName("Web development"))
    }
}
