package ke.ac.strathmore.pathfinder.ui.journey

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ke.ac.strathmore.pathfinder.ui.Motion
import kotlinx.coroutines.delay

/** One run of the replay. */
internal const val REPLAY_STEP = 400L

/**
 * How far the chart is drawn, counted in runs: [position] rests at [last] with every line whole. [draw] draws it in
 * once, when it first appears, and [replay] steps through it run by run, with the stops riding the ends of the lines.
 */
@Stable
internal class JourneyPlayback(private val last: Int, drawn: Boolean) {
    private val extent = Animatable(if (drawn) last.toFloat() else 0f)
    val position: Float get() = extent.value

    var replaying by mutableStateOf(false)
        private set

    suspend fun draw() {
        if (extent.value < last) extent.animateTo(last.toFloat(), tween(Motion.TRUNK.toInt(), easing = Decelerate))
    }

    /** Runs until the last run or until cancelled; either way the chart ends whole. [onRun] is called at each run. */
    suspend fun replay(onRun: () -> Unit) {
        replaying = true
        try {
            extent.snapTo(0f)
            delay(REPLAY_STEP)
            for (run in 1..last) {
                extent.animateTo(run.toFloat(), tween(REPLAY_STEP.toInt(), easing = Decelerate))
                onRun()
            }
        } finally {
            replaying = false
        }
    }

    suspend fun finish() {
        extent.snapTo(last.toFloat())
    }

    private companion object {
        val Decelerate = Easing { Motion.EMPHASIZED_DECELERATE.getInterpolation(it) }
    }
}
