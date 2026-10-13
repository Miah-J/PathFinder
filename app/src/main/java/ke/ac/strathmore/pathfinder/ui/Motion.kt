package ke.ac.strathmore.pathfinder.ui

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import ke.ac.strathmore.pathfinder.R

/**
 * A cubic Bezier easing curve from (0,0) to (1,1) with control points (x1,y1) and (x2,y2), the same maths as CSS
 * `cubic-bezier()` and the platform's PathInterpolator. Both x control points lie in 0..1, so x and y only ever rise as
 * the curve parameter t rises, and a bisection search finds the t for a given x or y.
 */
class CubicBezier(
    private val x1: Float,
    private val y1: Float,
    private val x2: Float,
    private val y2: Float
) : TimeInterpolator {

    /** The eased output for a time fraction (0..1). */
    override fun getInterpolation(input: Float): Float {
        if (input <= 0f) return 0f
        if (input >= 1f) return 1f
        return point(y1, y2, parameterAt(x1, x2, input))
    }

    /** The time fraction at which the eased output reaches [y]. The route uses it to time each stop to the line. */
    fun inverse(y: Float): Float {
        if (y <= 0f) return 0f
        if (y >= 1f) return 1f
        return point(x1, x2, parameterAt(y1, y2, y))
    }

    /** One axis of the curve at parameter t. The end points are 0 and 1. */
    private fun point(p1: Float, p2: Float, t: Float): Float {
        val u = 1f - t
        return 3f * u * u * t * p1 + 3f * u * t * t * p2 + t * t * t
    }

    /** The curve parameter t at which one axis equals [target]. */
    private fun parameterAt(p1: Float, p2: Float, target: Float): Float {
        var low = 0f
        var high = 1f
        repeat(SEARCH_STEPS) {
            val mid = (low + high) / 2f
            if (point(p1, p2, mid) < target) low = mid else high = mid
        }
        return (low + high) / 2f
    }

    private companion object {
        const val SEARCH_STEPS = 20
    }
}

/** A spring: higher [stiffness] is snappier, [damping] is a ratio (1 settles without overshoot, below 1 overshoots). */
data class Spring(val stiffness: Float, val damping: Float)

/** Every duration, curve and spring the app animates with. Nothing else should hold a literal duration. */
object Motion {
    /** Finger down on anything tappable. */
    const val PRESS = 100L
    /** Colour, fill and label cross-fades. Never overshoots. */
    const val EFFECT = 150L
    /** Anything leaving. Faster than [ENTER]. */
    const val EXIT = 200L
    /** Anything arriving. */
    const val ENTER = 300L
    /** Shared axis and fade through between screens. */
    const val SCREEN = 300L
    /** The route line growing. */
    const val TRUNK = 900L
    /** One Welcome route drawing out from "You". */
    const val ROUTE_DRAW = 600L
    /** Gap between Welcome routes setting off. */
    const val ROUTE_STAGGER = 120L
    /** The system splash fading out. Welcome's intro starts once it has gone. */
    const val SPLASH_FADE = 200L
    /** Welcome's button and note are fully in by this long after the splash. */
    const val WELCOME_CTA_BY = 900L
    /** A percentage counting up. */
    const val COUNT = 600L
    /** Gap between neighbours arriving one after another. */
    const val STAGGER = 50L
    /** Only this many neighbours are staggered; later ones arrive with the last. */
    const val MAX_STAGGERED = 8

    val EMPHASIZED_DECELERATE = CubicBezier(0.05f, 0.7f, 0.1f, 1f)
    val EMPHASIZED_ACCELERATE = CubicBezier(0.3f, 0f, 0.8f, 0.15f)
    val STANDARD = CubicBezier(0.2f, 0f, 0f, 1f)
    val STANDARD_DECELERATE = CubicBezier(0f, 0f, 0f, 1f)

    /** Stops, check icons, the bookmark. Overshoots and rings. */
    val POP = Spring(800f, 0.6f)
    /** Chips, buttons, a cancelled back gesture. */
    val SETTLE = Spring(700f, 0.9f)
    /** The segment indicator and tray neighbours. */
    val SLIDE = Spring(1400f, 0.9f)
    /** An expanded row's stop growing. */
    val EXPAND = Spring(380f, 0.8f)
}

/**
 * False when the user has turned animations off (Settings > Accessibility > Remove animations) or the phone is saving
 * battery. Every motion in the app checks this; with it false the screen shows its final state at once.
 */
fun Context.motionEnabled(): Boolean =
    if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
    else Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

/** Kept as a plain function so a JVM test can check that no spring runs when motion is off. */
internal fun shouldAnimate(enabled: Boolean): Boolean = enabled

/** The springs running on one view, one per animated property. */
private class SpringSet {
    val byProperty = HashMap<DynamicAnimation.ViewProperty, SpringAnimation>()
}

/**
 * Moves a view property to [target] with a spring. The view keeps one spring per property, so a second call mid-flight
 * redirects the same spring and keeps its speed instead of starting a new one. Pass [from] to restart from a given
 * value instead (a pop that starts small); it drops any spring still running. With motion off the value is set at once.
 * Do not also animate the same property with a StateListAnimator or ViewPropertyAnimator.
 */
fun View.springTo(property: DynamicAnimation.ViewProperty, target: Float, spring: Spring, from: Float? = null) {
    val springs = getTag(R.id.pf_springs) as? SpringSet ?: SpringSet().also { setTag(R.id.pf_springs, it) }
    if (!shouldAnimate(context.motionEnabled())) {
        springs.byProperty[property]?.cancel()
        property.setValue(this, target)
        return
    }
    val animation = springs.byProperty.getOrPut(property) { SpringAnimation(this, property).setSpring(SpringForce()) }
    if (from != null) {
        animation.cancel()
        property.setValue(this, from)
    }
    animation.spring.setStiffness(spring.stiffness).setDampingRatio(spring.damping)
    animation.animateToFinalPosition(target)
}

/**
 * Counts a number up from 0 to [to] with [suffix] after it. TalkBack gets the final value straight away so it never
 * reads a half-counted number. With motion off the final text is set at once.
 */
fun TextView.countUp(to: Int, suffix: String = "%") {
    (getTag(R.id.pf_count_animator) as? ValueAnimator)?.cancel()
    contentDescription = "$to$suffix"
    if (!shouldAnimate(context.motionEnabled())) {
        text = "$to$suffix"
        return
    }
    val counter = ValueAnimator.ofInt(0, to).apply {
        duration = Motion.COUNT
        interpolator = Motion.STANDARD_DECELERATE
        addUpdateListener { text = "${it.animatedValue}$suffix" }
    }
    setTag(R.id.pf_count_animator, counter)
    counter.start()
}

/** Start delay of the item at [index]: one [stagger] apart, but never later than the last staggered item. */
internal fun staggerDelay(index: Int, startDelay: Long, stagger: Long): Long =
    startDelay + index.coerceAtMost(Motion.MAX_STAGGERED - 1) * stagger

/** Fades and lifts views in one after another. Decorative: never blocks interaction. */
fun rise(
    views: List<View>,
    startDelay: Long = 0,
    stagger: Long = Motion.STAGGER,
    distance: Float = 12f.dpF
) {
    if (views.isEmpty() || !views.first().context.motionEnabled()) return
    views.forEachIndexed { i, v ->
        v.alpha = 0f
        v.translationY = distance
        v.animate().alpha(1f).translationY(0f)
            .setStartDelay(staggerDelay(i, startDelay, stagger))
            .setDuration(Motion.ENTER)
            .setInterpolator(Motion.EMPHASIZED_DECELERATE)
            .start()
    }
}
