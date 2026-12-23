package ke.ac.strathmore.pathfinder.ui

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.provider.Settings
import android.text.Layout
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.TextView
import androidx.appcompat.graphics.drawable.DrawableWrapperCompat
import androidx.core.animation.doOnEnd
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import ke.ac.strathmore.pathfinder.R
import kotlin.math.ceil

/**
 * A cubic Bezier easing curve from (0,0) to (1,1) with control points (x1,y1) and (x2,y2), the same maths as CSS
 * `cubic-bezier()` and the platform's PathInterpolator. Both x control points lie in 0..1, so x only ever rises as the
 * curve parameter t rises, and a bisection search finds the t for a given x.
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
    /** Gap between small details arriving inside an opening row or card. */
    const val STAGGER_DETAIL = 30L
    /**
     * Something leaving so that its replacement can take the same place: a chip's plus before its check, a hint or a
     * tab's chips before the new ones fade in over [EFFECT]. Quicker than [EXIT], so the swap reads as one change.
     */
    const val QUICK_EXIT = 100L
    /** Neighbours closing the gap a removed pick leaves. */
    const val CLOSE_GAP = 250L
    /** Scale of a control while a finger is on it; the press_scale StateListAnimator uses the same value. */
    const val PRESSED_SCALE = 0.97f
    /** Scale of a small control (a skill chip, the Save button) while pressed: it squeezes a little further. */
    const val SMALL_PRESSED_SCALE = 0.96f
    /** One breath of the loading skeleton, out and back in. */
    const val PULSE = 1200L
    /** Matching handing over to results: the skeleton route sliding up into the place the results take. */
    const val ROUTE_SETTLE = 500L
    /** "Your matches" arrives this long after the loading header starts to leave, so the two never overlap much. */
    const val HEADER_HANDOVER = 150L
    /** The trunk starts to grow once the old header has gone and the route has mostly settled. */
    const val TRUNK_DELAY = 350L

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
    /** A live strip stop on Skills growing or shrinking with its family's score as skills are picked. */
    val LIVE = Spring(stiffness = 500f, damping = 0.85f)

    // Value stepper (years)
    /** A new value rolling in. */
    const val VALUE_IN = 200L
    /** A quick pick counting to its value. */
    const val VALUE_COUNT = 250L
    /** How long a +/- press is held before it starts repeating. */
    const val HOLD_DELAY = 400L
    /** Gap between repeats while +/- is held. */
    const val HOLD_REPEAT = 100L

    // Career family pager (Draft 4, play)
    /** The hero's name and score move at this share of the page's speed while the pager slides. */
    const val PARALLAX = 0.5f
    /** A Matches card growing into the Career family hero (container transform, behind a flag). */
    const val CONTAINER = 400L
    /** The scale a page shrinks to while a back swipe previews the screen behind. */
    const val BACK_SCALE = 0.9f
}

/**
 * False when the user has turned animations off (Settings > Accessibility > Remove animations) or the phone is saving
 * battery. Every motion in the app checks this; with it false the screen shows its final state at once.
 */
fun Context.motionEnabled(): Boolean =
    if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
    else Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

/** How long an XML selector fades between states: [Motion.EFFECT], or not at all with motion off. */
internal fun selectorFadeDuration(enabled: Boolean): Int = if (enabled) Motion.EFFECT.toInt() else 0

/**
 * Sets every selector inside [drawable] (through ripples, layers, insets and wrappers) to fade over [Motion.EFFECT], or
 * to switch at once with motion off. A selector's `enterFadeDuration` / `exitFadeDuration` run on the clock, not the
 * animator scale, so without this they would still play with animations removed. Pass a mutated drawable, so the copy
 * other views share from the resource cache is left alone. With [fadeIn] false the new state appears at once and only
 * the old one fades (a pressed tint should show the moment a finger lands). Returns [drawable] for chaining.
 */
fun <D : Drawable> Context.gateSelectorFades(drawable: D, fadeIn: Boolean = true): D {
    val fade = selectorFadeDuration(motionEnabled())
    fun gate(d: Drawable?) {
        when (d) {
            is StateListDrawable -> {
                d.setEnterFadeDuration(if (fadeIn) fade else 0)
                d.setExitFadeDuration(fade)
                // A selector from XML starts its own fade as it is inflated. Finish it now: DrawableContainer divides
                // the time left of a running fade by the fade duration, which may have just become 0.
                d.jumpToCurrentState()
            }
            is LayerDrawable -> for (i in 0 until d.numberOfLayers) gate(d.getDrawable(i)) // RippleDrawable too
            is InsetDrawable -> gate(d.drawable)
            is DrawableWrapperCompat -> gate(d.drawable)
        }
    }
    gate(drawable)
    return drawable
}

/** The springs running on one view, one per animated property. */
private class SpringSet {
    val byProperty = HashMap<FloatPropertyCompat<View>, SpringAnimation>()
}

/**
 * Moves a view property to [target] with a spring. The view keeps one spring per property, so a second call mid-flight
 * redirects the same spring and keeps its speed instead of starting a new one. Pass [from] to restart from a given
 * value instead (a pop that starts small); it drops any spring still running. With motion off the value is set at once.
 * Do not also animate the same property with a StateListAnimator or ViewPropertyAnimator. [property] is usually one of
 * DynamicAnimation's (SCALE_X, TRANSLATION_X); a view can also pass its own, like the segment indicator's position.
 */
fun View.springTo(property: FloatPropertyCompat<View>, target: Float, spring: Spring, from: Float? = null) {
    val springs = getTag(R.id.pf_springs) as? SpringSet ?: SpringSet().also { setTag(R.id.pf_springs, it) }
    if (!context.motionEnabled()) {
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
 * Squeezes this view to [pressedScale] while a finger is down and springs it back when the finger lifts, slides off or
 * the gesture is cancelled, on one [Motion.SETTLE] spring per axis, so another spring on its scale hands over smoothly.
 * Sliding back does not press again, as with the platform's pressed state. Removes the style's press
 * StateListAnimator, which would drive the same property. For views outside scrolling lists: inside one, a drag that
 * starts on the view would squeeze it (SkillChip follows the pressed state instead).
 */
@SuppressLint("ClickableViewAccessibility")
fun View.springOnPress(pressedScale: Float = Motion.PRESSED_SCALE) {
    stateListAnimator = null
    val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    setOnTouchListener { v, event ->
        val target = when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> pressedScale
            MotionEvent.ACTION_MOVE -> if (touchLeftView(event.x, event.y, v.width, v.height, slop)) 1f else null
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> 1f
            else -> null
        }
        if (target != null) {
            v.springTo(DynamicAnimation.SCALE_X, target, Motion.SETTLE)
            v.springTo(DynamicAnimation.SCALE_Y, target, Motion.SETTLE)
        }
        false // the click still goes through
    }
}

/**
 * True when a finger at ([x], [y]) inside a view's own coordinates has moved more than [slop] past the view's edges,
 * the same test the platform uses to drop the pressed state.
 */
internal fun touchLeftView(x: Float, y: Float, width: Int, height: Int, slop: Float): Boolean =
    x < -slop || y < -slop || x >= width + slop || y >= height + slop

/** Sets [property] to [value] at once, stopping any spring [springTo] has running on it. */
fun View.jumpTo(property: FloatPropertyCompat<View>, value: Float) {
    (getTag(R.id.pf_springs) as? SpringSet)?.byProperty?.get(property)?.cancel()
    property.setValue(this, value)
}

/**
 * Counts a number up from 0 to [to] with [suffix] after it. TalkBack gets the final value straight away ([spoken]) so
 * it never reads a half-counted number. With motion off the final text is set at once. While it counts, the view keeps
 * the final number's width, so the text beside it neither moves nor re-wraps on every frame; give it `gravity="end"`
 * where its end edge should stay put.
 */
fun TextView.countUp(to: Int, suffix: CharSequence = "%", spoken: String = "$to$suffix") {
    (getTag(R.id.pf_count_animator) as? ValueAnimator)?.cancel()
    contentDescription = spoken
    if (!context.motionEnabled()) {
        text = TextUtils.concat("$to", suffix)
        return
    }
    val restWidth = minWidth.coerceAtLeast(0)
    // Measured with its spans (a smaller word after the number, see ScoreWords).
    minWidth = ceil(Layout.getDesiredWidth(TextUtils.concat("$to", suffix), paint)).toInt() +
        compoundPaddingLeft + compoundPaddingRight
    val counter = ValueAnimator.ofInt(0, to).apply {
        duration = Motion.COUNT
        interpolator = Motion.STANDARD_DECELERATE
        addUpdateListener { text = TextUtils.concat("${it.animatedValue}", suffix) }
        doOnEnd { minWidth = restWidth } // also runs when a new count cancels this one
    }
    setTag(R.id.pf_count_animator, counter)
    counter.start()
}

/**
 * Swaps this text for [next] by fading the old text out and the new one in, so a hint or count changes in place
 * instead of flicking. Calls during the fade keep only the latest text. A live region still announces the change.
 * With [animate] false, motion off, or before the view is laid out, the text is set at once and any fade is dropped.
 */
fun TextView.crossFadeText(next: CharSequence, animate: Boolean = true) {
    val pending = getTag(R.id.pf_pending_text) as? CharSequence
    if (pending == null && text.toString() == next.toString()) return
    if (!animate || !context.motionEnabled() || !isLaidOut) {
        animate().cancel()
        setTag(R.id.pf_pending_text, null)
        alpha = 1f
        text = next
        return
    }
    if (pending != null && pending.toString() == next.toString()) return
    setTag(R.id.pf_pending_text, next)
    animate().alpha(0f).setStartDelay(0).setDuration(Motion.QUICK_EXIT).setInterpolator(Motion.EMPHASIZED_ACCELERATE)
        .withEndAction {
            text = getTag(R.id.pf_pending_text) as? CharSequence ?: next
            setTag(R.id.pf_pending_text, null)
            animate().alpha(1f).setStartDelay(0).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD).start()
        }
        .start()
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
