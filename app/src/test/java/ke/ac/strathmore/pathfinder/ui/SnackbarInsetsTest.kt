package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SnackbarInsetsTest {

    @Test
    fun beforeAndroid11AnUnanchoredSnackbarClimbsAboveTheBar() {
        // Insets never reach the snackbar there, so it needs the whole bar height from us.
        assertEquals(144, snackbarLift(sdk = 29, anchored = false, barsBottom = 144))
        assertEquals(63, snackbarLift(sdk = 24, anchored = false, barsBottom = 63))
    }

    @Test
    fun fromAndroid11MaterialLiftsItAlready() {
        assertEquals(0, snackbarLift(sdk = 30, anchored = false, barsBottom = 144))
        assertEquals(0, snackbarLift(sdk = 37, anchored = false, barsBottom = 144))
    }

    @Test
    fun anAnchoredSnackbarSitsOnItsAnchor() {
        assertEquals(0, snackbarLift(sdk = 28, anchored = true, barsBottom = 144))
        assertEquals(0, snackbarLift(sdk = 35, anchored = true, barsBottom = 144))
    }

    @Test
    fun noBarMeansNoLift() {
        assertEquals(0, snackbarLift(sdk = 28, anchored = false, barsBottom = 0))
    }
}
