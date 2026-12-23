package ke.ac.strathmore.pathfinder.screens

import android.view.View
import androidx.core.widget.NestedScrollView
import androidx.navigation.findNavController
import ke.ac.strathmore.pathfinder.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/** Privacy and your data, which only play shows: the way in on Profile, the screen, and the question before deleting. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class PlayPrivacyScreenshotTest(look: Look) : ScreenTest(look) {

    private fun openProfile() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.profileFragment)
    }

    private fun openPrivacy() {
        openProfile()
        tap(R.string.privacy_title)
    }

    private fun destination(): Int? {
        var id: Int? = null
        onActivity { id = it.findNavController(R.id.nav_host).currentDestination?.id }
        return id
    }

    @Test
    fun entryOnProfile() {
        openProfile()
        onActivity { activity ->
            val row = activity.findViewById<View>(R.id.privacy_item)
            row.requestRectangleOnScreen(android.graphics.Rect(0, 0, row.width, row.height), true)
        }
        shot("play_profile_privacy_row")
    }

    @Test
    fun screen() {
        openPrivacy()
        shot("play_privacy")
        onActivity { activity ->
            val scroll = activity.findViewById<NestedScrollView>(R.id.scroll)
            scroll.scrollTo(0, scroll.getChildAt(0).height)
        }
        shot("play_privacy_end")
    }

    @Test
    fun question() {
        openPrivacy()
        tap(R.string.privacy_delete)
        shot("play_privacy_question")
    }

    @Test
    fun deletingComesBackToWelcomeAsANewUser() {
        openPrivacy()
        tap(R.string.privacy_delete)
        tap(R.string.privacy_keep)
        assertEquals(R.id.privacyFragment, destination())
        assertEquals("Keep my data keeps it", 1, vm.runs.value.size)

        tap(R.string.privacy_delete)
        tap(R.string.privacy_delete) // the dialog's button: it is in front
        repeat(TRIES) { if (destination() != R.id.welcomeFragment) settle() }
        assertEquals(R.id.welcomeFragment, destination())
        assertTrue(vm.runs.value.isEmpty())
        onActivity {
            assertEquals(null, it.findNavController(R.id.nav_host).previousBackStackEntry)
        }
        settle() // the message has gone, so this must be the same picture as a first start
        shot("play_welcome_new")
    }

    companion object {
        private const val TRIES = 20

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
