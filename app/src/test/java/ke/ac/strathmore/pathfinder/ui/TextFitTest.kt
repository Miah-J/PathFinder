package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TextFitTest {

    @Test
    fun aNameThatFitsKeepsItsSize() {
        assertEquals(52f, wholeWordTextSize(current = 52f, longestWord = 300f, available = 400f, min = 44f))
    }

    @Test
    fun aLongWordShrinksTheTextJustEnoughToFit() {
        // "development" is 500 px wide at 52 px but the card is 400 px wide: 52 * 400 / 500.
        assertEquals(41.6f, wholeWordTextSize(current = 52f, longestWord = 500f, available = 400f, min = 30f), 0.001f)
    }

    @Test
    fun theTextNeverShrinksBelowTheReadableMinimum() {
        assertEquals(44f, wholeWordTextSize(current = 52f, longestWord = 800f, available = 400f, min = 44f))
    }

    @Test
    fun ampersandStaysWithItsNeighboursInRunningText() {
        assertEquals("Data\u00A0&\u00A0AI", inlineName("Data & AI"))
        assertEquals("Systems\u00A0&\u00A0embedded", inlineName("Systems & embedded"))
        // Names without "&" still wrap between their words.
        assertEquals("Web development", inlineName("Web development"))
    }
}
