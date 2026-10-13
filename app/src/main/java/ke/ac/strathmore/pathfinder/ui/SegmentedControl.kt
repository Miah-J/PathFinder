package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isVisible
import ke.ac.strathmore.pathfinder.R
import kotlin.math.abs

/**
 * Row of equal-width segments (see view_segment.xml). When the user's font size makes a label too wide for its
 * segment, every label shrinks to the same size, the largest at which all of them fit, so no label is cut off
 * and the row stays even. At normal font sizes nothing changes.
 *
 * Screen readers hear each segment as a tab with its position, e.g. "Languages, tab 1 of 4, 3 picked".
 */
class SegmentedControl @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private var baseSize = 0f
    private var countBaseSize = 0f
    private val floor = 9f.dpF

    override fun onViewAdded(child: View) {
        super.onViewAdded(child)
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
    }
}
