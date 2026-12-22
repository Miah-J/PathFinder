package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.StateListDrawable
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import ke.ac.strathmore.pathfinder.R
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A selector from XML (bg_option, radio_pf) starts its 150 ms fade as it is inflated. With animations removed,
 * gateSelectorFades sets the fade to 0, and DrawableContainer divided the rest of that first fade by 0 on the next
 * state change: About crashed when it opened with an education already chosen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SelectorFadeTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun removeAnimations() = setDurationScale(0f)

    @After
    fun restoreAnimations() = setDurationScale(1f)

    @Test
    fun aGatedOptionRowChangesStateWithAnimationsRemoved() {
        assertFalse(context.motionEnabled())
        val row = context.gateSelectorFades(ContextCompat.getDrawable(context, R.drawable.bg_option)!!.mutate())
        row.state = intArrayOf(android.R.attr.state_checked)
        row.state = intArrayOf()
    }

    @Test
    fun aGatedRadioCheckChangesStateWithAnimationsRemoved() {
        val check = context.gateSelectorFades(ContextCompat.getDrawable(context, R.drawable.radio_pf)!!.mutate())
        check.state = intArrayOf(android.R.attr.state_checked)
        check.state = intArrayOf()
    }

    @Test
    fun aSelectorFromCodeIsGatedToo() {
        val selector = StateListDrawable().apply { setEnterFadeDuration(FADE_MS) }
        context.gateSelectorFades(selector)
        selector.state = intArrayOf(android.R.attr.state_pressed)
    }

    private fun setDurationScale(scale: Float) {
        ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, scale)
    }

    private companion object {
        const val FADE_MS = 150
    }
}
