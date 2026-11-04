package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusScrimTest {

    // A 900 px hero under a 100 px status bar, blending over the last 60 px.
    private fun t(scrollY: Int) = scrimToScreen(scrollY, heroHeight = 900, scrimHeight = 100, fade = 60f)

    @Test
    fun atTheTopTheScrimHasTheHerosColour() {
        assertEquals(0f, t(0))
    }

    @Test
    fun whileTheHeroIsStillUnderTheBarTheScrimKeepsItsColour() {
        // About 160 px scrolled: Back and Save pass under the bar, which hides them in the hero's colour.
        assertEquals(0f, t(160))
        assertEquals(0f, t(740))
    }

    @Test
    fun asTheHerosEndPassesUnderTheBarTheScrimTurnsToTheScreenColour() {
        assertEquals(0.5f, t(770), 0.001f)
        assertEquals(1f, t(800))
        assertEquals(1f, t(2000))
    }

    @Test
    fun beforeTheHeroIsLaidOutTheScrimHasTheHerosColour() {
        assertEquals(0f, scrimToScreen(500, heroHeight = 0, scrimHeight = 100, fade = 60f))
    }
}
