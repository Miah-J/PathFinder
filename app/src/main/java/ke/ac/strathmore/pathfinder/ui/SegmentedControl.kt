package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isNotEmpty
import androidx.core.view.isVisible
import androidx.dynamicanimation.animation.FloatPropertyCompat
import ke.ac.strathmore.pathfinder.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Row of equal-width segments (see view_segment.xml). When the user's font size makes a label too wide for its
 * segment, every label shrinks to the same size, the largest at which all of them fit, so no label is cut off
 * and the row stays even. At normal font sizes nothing changes.
 *
 * Screen readers hear each segment as a tab with its position, e.g. "Languages, tab 1 of 4, 3 picked".
 *
 * The active segment sits on a white tile that slides to a newly chosen segment on a spring ([select]). Every segment
 * keeps room for its "n picked" line, so the row never grows when the first skill in a category is picked.
 */
class SegmentedControl @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private var baseSize = 0f
    private var countBaseSize = 0f
    private val floor = 9f.dpF
    /** Each segment's minimum height from view_segment.xml, before room for the count line is added. */
    private var baseMinHeight = -1

    private val indicator = ContextCompat.getDrawable(context, R.drawable.bg_segment_indicator)!!
    /** Left edge of the white tile. A spring moves it through [INDICATOR_X]. */
    private var indicatorX = 0f
    /** 0 while no segment is active (during a search), 1 otherwise. */
    private var indicatorAlpha = 0f
    private var indicatorFade: ValueAnimator? = null
    private var selected = NONE
    /** False until a layout pass has given the tile a position. */
    private var placed = false

    override fun onViewAdded(child: View) {
        super.onViewAdded(child)
        // bg_segment_item's release fade would otherwise still run with animations removed. The pressed tint shows
        // at once.
        child.background?.mutate()?.let { context.gateSelectorFades(it, fadeIn = false) }
        ViewCompat.setAccessibilityDelegate(child, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                val label = host.findViewById<TextView>(R.id.seg_label)?.text ?: return
                val count = host.findViewById<TextView>(R.id.seg_count)?.takeIf { it.isVisible }?.text
                val position = indexOfChild(host) + 1
                info.contentDescription = if (count.isNullOrEmpty()) {
                    context.getString(R.string.segment_tab, label, position, childCount)
                } else {
                    context.getString(R.string.segment_tab_count, label, position, childCount, count)
                }
            }
        })
    }

    /**
     * Makes segment [index] the active one, or none when [index] is null. The tile slides over from the old segment on
     * the [Motion.SLIDE] spring, and fades in or out when there was or will be no active segment. Before the first
     * layout, and with motion off, it is placed at once.
     */
    fun select(index: Int?) {
        val next = index ?: NONE
        if (next == selected) return
        val wasNone = selected == NONE
        selected = next
        if (!placed) return // onLayout places it
        if (next == NONE) {
            fadeIndicator(0f)
            return
        }
        val x = getChildAt(next).left.toFloat()
        if (wasNone) jumpTo(INDICATOR_X, x) else springTo(INDICATOR_X, x, Motion.SLIDE)
        fadeIndicator(1f)
    }

    private fun fadeIndicator(to: Float) {
        indicatorFade?.cancel()
        if (indicatorAlpha == to) return
        if (!context.motionEnabled()) {
            indicatorAlpha = to
            invalidate()
            return
        }
        indicatorFade = ValueAnimator.ofFloat(indicatorAlpha, to).apply {
            duration = Motion.EFFECT
            interpolator = Motion.STANDARD
            addUpdateListener {
                indicatorAlpha = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        // First layout, or the row changed size (font size, rotation): put the tile under the active segment.
        if ((changed || !placed) && isNotEmpty()) {
            placed = true
            if (selected != NONE) {
                jumpTo(INDICATOR_X, getChildAt(selected).left.toFloat())
                indicatorFade?.cancel()
                indicatorAlpha = 1f
            }
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        // Drawn before the segments, so it sits behind their labels. All segments share one size.
        val first = getChildAt(0)
        if (indicatorAlpha > 0f && first != null) {
            val left = indicatorX.roundToInt()
            indicator.setBounds(left, first.top, left + first.width, first.bottom)
            indicator.alpha = (indicatorAlpha * 255).roundToInt()
            indicator.draw(canvas)
        }
        super.dispatchDraw(canvas)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val labels = (0 until childCount).mapNotNull { getChildAt(it).findViewById<TextView>(R.id.seg_label) }
        if (labels.isEmpty()) return
        if (baseSize == 0f) baseSize = labels.first().textSize

        // Widths at the base size, using each label's own typeface (the active one is SemiBold, so wider).
        var scale = 1f
        labels.forEach { label ->
            val available = label.measuredWidth - label.compoundPaddingLeft - label.compoundPaddingRight
            val needed = TextPaint(label.paint).apply { textSize = baseSize }.measureText(label.text.toString())
            if (available > 0 && needed > available) scale = minOf(scale, available / needed)
        }
        val target = maxOf(baseSize * scale, floor)
        // The "n picked" line shrinks by the same factor, so it never ends up larger than its label.
        val counts = (0 until childCount).mapNotNull { getChildAt(it).findViewById<TextView>(R.id.seg_count) }
        if (countBaseSize == 0f) countBaseSize = counts.firstOrNull()?.textSize ?: 0f
        val countTarget = countBaseSize * (target / baseSize)
        if (labels.any { abs(it.textSize - target) > 0.5f } || counts.any { abs(it.textSize - countTarget) > 0.5f }) {
            labels.forEach { it.setTextSize(TypedValue.COMPLEX_UNIT_PX, target) }
            counts.forEach { it.setTextSize(TypedValue.COMPLEX_UNIT_PX, countTarget) }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
        if (reserveCountLine()) super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /**
     * Gives every segment the height of its label plus the "n picked" line, even while the count is hidden.
     * Otherwise, at large text, the first pick in a category would make the row taller and push the chips down under
     * the user's finger. At normal sizes the 48 dp minimum already fits both lines. Returns true if a height changed.
     */
    private fun reserveCountLine(): Boolean {
        val segments = (0 until childCount).map { getChildAt(it) }
        if (segments.isEmpty()) return false
        if (baseMinHeight < 0) baseMinHeight = segments.first().minimumHeight
        val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        var needed = baseMinHeight
        segments.forEach { segment ->
            val label = segment.findViewById<TextView>(R.id.seg_label) ?: return false
            val count = segment.findViewById<TextView>(R.id.seg_count) ?: return false
            // The layout skips a hidden count, so measure it here at its current text size.
            count.measure(unspecified, unspecified)
            needed = maxOf(
                needed, segment.paddingTop + label.measuredHeight + count.measuredHeight + segment.paddingBottom
            )
        }
        if (segments.all { it.minimumHeight == needed }) return false
        segments.forEach { it.minimumHeight = needed }
        return true
    }

    private companion object {
        const val NONE = -1

        val INDICATOR_X = object : FloatPropertyCompat<View>("indicatorX") {
            override fun getValue(view: View) = (view as SegmentedControl).indicatorX
            override fun setValue(view: View, value: Float) {
                val control = view as SegmentedControl
                control.indicatorX = value
                control.invalidate()
            }
        }
    }
}
