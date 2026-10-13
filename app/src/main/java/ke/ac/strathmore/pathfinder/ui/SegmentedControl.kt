package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.TextView
import ke.ac.strathmore.pathfinder.R
import kotlin.math.abs

/**
 * Row of equal-width segments (see view_segment.xml). When the user's font size makes a label too wide for its
 * segment, every label shrinks to the same size, the largest at which all of them fit, so no label is cut off
 * and the row stays even. At normal font sizes nothing changes.
 */
class SegmentedControl @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private var baseSize = 0f
    private val floor = 9f.dpF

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
        if (labels.any { abs(it.textSize - target) > 0.5f }) {
            labels.forEach { it.setTextSize(TypedValue.COMPLEX_UNIT_PX, target) }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }
}
