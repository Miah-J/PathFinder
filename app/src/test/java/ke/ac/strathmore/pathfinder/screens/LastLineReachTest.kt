package ke.ac.strathmore.pathfinder.screens

import android.graphics.Rect
import android.view.View
import ke.ac.strathmore.pathfinder.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * TalkBack and the keyboard bring a control on screen with requestRectangleOnScreen. At 200% text the last control of
 * Saved and Profile starts below the fold, and it must stop above the bottom navigation, not behind it.
 */
@RunWith(RobolectricTestRunner::class)
class LastLineReachTest : ScreenTest(Look.LIGHT_200) {

    @Test
    fun savedLastControlClearsTheBottomBar() = lastControlClears(R.id.savedFragment, R.id.btn_update)

    @Test
    fun profileLastControlClearsTheBottomBar() = lastControlClears(R.id.profileFragment, R.id.btn_scores)

    private fun lastControlClears(screen: Int, control: Int) {
        seedRun()
        seedSaved("Data/AI", SCORE)
        launch()
        navigate(R.id.matchesFragment)
        navigate(screen)
        onActivity { activity ->
            val view = activity.findViewById<View>(control)
            assertTrue(view.isShown)
            view.requestRectangleOnScreen(Rect(0, 0, view.width, view.height), true)
        }
        onActivity { activity ->
            val view = activity.findViewById<View>(control)
            val visible = Rect()
            assertTrue("nothing of it is on screen", view.getGlobalVisibleRect(visible))
            assertEquals("part of it is cut off", view.height, visible.height())
            val bar = IntArray(2).also { activity.findViewById<View>(R.id.nav_bar).getLocationOnScreen(it) }
            assertTrue("it is behind the bottom bar", visible.bottom <= bar[1])
        }
    }

    private companion object {
        const val SCORE = 44
    }
}
