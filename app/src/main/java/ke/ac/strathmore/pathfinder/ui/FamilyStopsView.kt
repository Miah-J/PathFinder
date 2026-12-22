package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.graphics.Canvas
import android.os.Bundle
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.widget.SeekBar
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.RangeInfoCompat
import ke.ac.strathmore.pathfinder.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The Career family pager's indicator: one stop per family on a faint line, in each family's shape, white on the
 * hero's fill. The current family's stop is filled; while the pager slides, the fill passes from one stop to the next
 * with the finger. One 48dp control: tapping a stop opens its family, and TalkBack treats the row as a slider
 * ("Data & AI, family 1 of 6", swipe up or down to change family).
 */
class FamilyStopsView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val painter = RoutePainter(context, draft4 = true)
    private val white = ContextCompat.getColor(context, R.color.pf_on_primary)
    private val hollow = ContextCompat.getColor(context, R.color.pf_hero_bottom)
    private val track = ColorUtils.setAlphaComponent(white, TRACK_ALPHA)
    private val density = resources.displayMetrics.density

    private var lines: List<FamilyLine?> = emptyList()
    private var names: List<String> = emptyList()
    /** The pager's position, fractional while it slides. */
    private var position = 0f
    var onPick: ((Int) -> Unit)? = null

    init {
        isFocusable = true
        ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = SeekBar::class.java.name
                if (lines.isEmpty()) return
                val current = current()
                info.rangeInfo = RangeInfoCompat.obtain(
                    RangeInfoCompat.RANGE_TYPE_INT, 0f, lines.lastIndex.toFloat(), current.toFloat()
                )
                if (current > 0) info.addAction(AccessibilityActionCompat.ACTION_SCROLL_BACKWARD)
                if (current < lines.lastIndex) info.addAction(AccessibilityActionCompat.ACTION_SCROLL_FORWARD)
            }

            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                val target = when (action) {
                    AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD -> current() + 1
                    AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD -> current() - 1
                    else -> null
                }
                if (target == null) return super.performAccessibilityAction(host, action, args)
                val inRange = target in lines.indices
                if (inRange) onPick?.invoke(target)
                return inRange
            }
        })
    }

    /** The families in pager order, with their display names for TalkBack. */
    fun setFamilies(labels: List<String>, displayNames: List<String>) {
        lines = labels.map { FamilyLine.of(it) }
        names = displayNames
        describe()
        invalidate()
    }

    /** Follows the pager: [page] plus [offset] toward the next page. */
    fun setPosition(page: Int, offset: Float) {
        val before = current()
        position = page + offset
        if (current() != before) describe()
        invalidate()
    }

    private fun current(): Int = position.roundToInt().coerceIn(0, (lines.size - 1).coerceAtLeast(0))

    private fun describe() {
        if (names.isEmpty()) return
        val i = current()
        contentDescription = context.getString(R.string.family_position, names[i], i + 1, names.size)
    }

    private fun stopX(i: Int): Float {
        val start = paddingStart + EDGE * density
        val end = width - paddingEnd - EDGE * density
        val x = if (lines.size < 2) start else start + (end - start) * i / (lines.size - 1)
        return if (layoutDirection == LAYOUT_DIRECTION_RTL) width - x else x
    }

    override fun onDraw(canvas: Canvas) {
        if (lines.isEmpty()) return
        val y = height / 2f
        painter.drawStraight(canvas, stopX(0), y, stopX(lines.lastIndex), y, track, TRACK_WIDTH)
        lines.forEachIndexed { i, line ->
            val filled = (1f - abs(position - i)).coerceIn(0f, 1f)
            val fill = ColorUtils.blendARGB(hollow, white, filled)
            painter.drawMarker(canvas, stopX(i), y, line?.shape ?: StopShape.CIRCLE, RADIUS, fill, white, RING)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (lines.isNotEmpty() && event.actionMasked == MotionEvent.ACTION_UP) {
            val nearest = lines.indices.minBy { abs(stopX(it) - event.x) }
            performClick()
            onPick?.invoke(nearest)
        }
        return lines.isNotEmpty()
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = resolveSize((WIDTH * density).toInt(), widthMeasureSpec)
        val h = resolveSize((HEIGHT * density).toInt(), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    private companion object {
        const val WIDTH = 200f
        const val HEIGHT = 48f
        const val EDGE = 14f
        const val RADIUS = 5f
        const val RING = 2.2f
        const val TRACK_WIDTH = 2f
        const val TRACK_ALPHA = 89 // 35%
    }
}
