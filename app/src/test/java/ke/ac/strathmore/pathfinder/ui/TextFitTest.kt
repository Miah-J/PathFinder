package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun aNameThatFitsBesideItsScoreStaysThereAtFullSize() {
        assertEquals(
            NameFit(stacked = false, size = 52f),
            fitName(base = 52f, longestWord = 300f, beside = 400f, full = 600f, min = 44f)
        )
    }

    @Test
    fun aNameShrinksALittleToStayBesideItsScore() {
        // 52 * 450 / 500 = 46.8 px, above the 44 px floor.
        val fit = fitName(base = 52f, longestWord = 500f, beside = 450f, full = 600f, min = 44f)
        assertFalse(fit.stacked)
        assertEquals(46.8f, fit.size, 0.001f)
    }

    @Test
    fun aNameThatWouldShrinkPastTheFloorStacksAtItsFullSize() {
        assertEquals(
            NameFit(stacked = true, size = 52f),
            fitName(base = 52f, longestWord = 500f, beside = 300f, full = 600f, min = 44f)
        )
    }

    @Test
    fun aRowStacksWhenATextUnderTheNameWouldSplitBesideTheScore() {
        // The name fits, but the reason's "PostgreSQL" doesn't: the score moves under them, the name keeps its size.
        assertEquals(
            NameFit(stacked = true, size = 52f),
            fitName(base = 52f, longestWord = 300f, beside = 400f, full = 600f, min = 44f, restFits = false)
        )
    }

    @Test
    fun aStackedNameStillShrinksToFitTheFullWidth() {
        // A 360dp phone at 200% text: even the card's full width needs the name 7% smaller.
        val fit = fitName(base = 52f, longestWord = 500f, beside = 300f, full = 465f, min = 44f)
        assertTrue(fit.stacked)
        assertEquals(48.36f, fit.size, 0.001f)
    }

    @Test
    fun ampersandStaysWithTheWordBeforeIt() {
        // A line never starts with "&", but it can still break after it: one unbreakable "Systems & embedded" was
        // wider than a 360dp line at 200% text, so it split mid-word.
        assertEquals("Data\u00A0& AI", inlineName("Data & AI"))
        assertEquals("Systems\u00A0& embedded", inlineName("Systems & embedded"))
        // Names without "&" still wrap between their words.
        assertEquals("Web development", inlineName("Web development"))
    }
    @Test
    fun aNameJoinedToItsAmpersandIsMeasuredAsOneWord() {
        // The line breaker can't break at a no-break space, so "Data\u00A0&" is one unit: measured as two, it could be
        // wider than the line it was fitted to and split mid-word.
        assertEquals(listOf("Data\u00A0&", "AI"), words(inlineName("Data & AI")))
        assertEquals(listOf("Systems\u00A0&", "embedded"), words(inlineName("Systems & embedded")))
        assertEquals(listOf("Web", "development"), words("Web development"))
        assertEquals(listOf("Game\u00A0&", "graphics"), words("Game\u00A0& graphics\n"))
    }

    @Test
    fun noFamilyNameStartsALineWithAnAmpersand() {
        val names = listOf("Data & AI", "DevOps & cloud", "Game & graphics", "Mobile development",
            "Systems & embedded", "Web development")
        for (name in names) {
            assertFalse(name, words(inlineName(name)).any { it.startsWith("&") })
        }
    }
}
