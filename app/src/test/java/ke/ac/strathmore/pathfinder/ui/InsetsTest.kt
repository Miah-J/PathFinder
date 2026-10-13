package ke.ac.strathmore.pathfinder.ui

import androidx.core.graphics.Insets
import org.junit.Assert.assertEquals
import org.junit.Test

class InsetsTest {

    /** Portrait phone: a 63px status bar on top and a 42px gesture bar at the bottom. */
    private val bars = Insets.of(0, 63, 0, 42)
    private val keyboard = Insets.of(0, 0, 0, 800)

    @Test
    fun stepScreenPadsForBothBars() {
        assertEquals(
            Insets.of(0, 63, 0, 42),
            screenInsets(bars, Insets.NONE, top = true, bottom = true, ime = false)
        )
    }

    @Test
    fun heroScreenLeavesTheTopToItsHero() {
        assertEquals(
            Insets.of(0, 0, 0, 42),
            screenInsets(bars, Insets.NONE, top = false, bottom = true, ime = false)
        )
    }

    @Test
    fun typingScreenMakesRoomForATallerKeyboard() {
        assertEquals(Insets.of(0, 63, 0, 800), screenInsets(bars, keyboard, top = true, bottom = true, ime = true))
    }

    @Test
    fun otherScreensIgnoreAKeyboardStillClosing() {
        assertEquals(Insets.of(0, 63, 0, 42), screenInsets(bars, keyboard, top = true, bottom = true, ime = false))
    }

    @Test
    fun topLevelScreenLeavesTheBottomToTheBottomNav() {
        assertEquals(Insets.of(0, 63, 0, 0), screenInsets(bars, keyboard, top = true, bottom = false, ime = false))
    }

    @Test
    fun sidesAreAlwaysPaddedForLandscapeBarsAndCutouts() {
        val landscape = Insets.of(96, 63, 42, 0)
        assertEquals(
            Insets.of(96, 0, 42, 0),
            screenInsets(landscape, Insets.NONE, top = false, bottom = false, ime = false)
        )
    }

    @Test
    fun hiddenNavBarSitsItsOwnHeightBelowTheScreen() {
        assertEquals(0f, navBarOffset(shown = true, height = 300), 0f)
        assertEquals(300f, navBarOffset(shown = false, height = 300), 0f)
    }

    @Test
    fun topLevelScreenPadsForTheBottomNavWhileItShows() {
        // The 210px bar includes the 42px gesture bar it pads for; the screen itself pads nothing for the system bar.
        assertEquals(210, bottomInset(bars = 0, bottomNav = 210, systemBottom = 42, navAway = false))
    }

    @Test
    fun withTheBottomNavAwayTheScreenReachesDownToTheGestureBar() {
        // The Matches error state: the bar is hidden, so its buttons sit just above the gesture bar, not 210px up.
        assertEquals(42, bottomInset(bars = 0, bottomNav = 210, systemBottom = 42, navAway = true))
        // A screen that already pads for the system bar keeps that padding.
        assertEquals(42, bottomInset(bars = 42, bottomNav = 210, systemBottom = 42, navAway = true))
    }

    @Test
    fun footerRidesOnTopOfTheKeyboard() {
        // Laid out above the 42px gesture bar, the footer rises by the part of the keyboard above that bar.
        assertEquals(758, keyboardLift(keyboard = 800, navigationBar = 42))
        assertEquals(0, keyboardLift(keyboard = 0, navigationBar = 42))
        // The first frames of an opening keyboard are shorter than the gesture bar: no lift yet.
        assertEquals(0, keyboardLift(keyboard = 30, navigationBar = 42))
    }
}
