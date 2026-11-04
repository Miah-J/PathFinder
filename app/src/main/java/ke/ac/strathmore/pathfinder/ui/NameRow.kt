package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.text.Layout
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.marginEnd
import androidx.core.view.marginStart
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged

/**
 * A family name's column with its score beside it, as on the Matches cards. While the name's longest word fits
 * beside the score at no less than the minimum size, and every word of the column's other text (a row's reason) fits
 * there too, the row stays side by side and the name shrinks just enough. When it can't (large text, a narrow phone),
 * the row stacks: the column takes the full width and the score moves under it, the gap it kept beside the name
 * becoming the gap above it. A word never splits in the middle.
 *
 * The first child is the column that holds the name; every other child sits beside it. Call [fit] once.
 */
class NameRow @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context, attrs) {

    private var name: TextView? = null
    /** The column's other texts, which keep their size. */
    private var rest = emptyList<TextView>()
    private var base = 0f
    private var min = 0f
    private val measure = TextPaint()
    private var stacked = false
    /** Each side child's start and top margins, its gravity, and the column's weight, as inflated. */
    private val restStart = mutableListOf<Int>()
    private val restTop = mutableListOf<Int>()
    private val restGravity = mutableListOf<Int>()
    private var restWeight = 0f

    /**
     * Fits [name], which sits in this row's first child, on every measure and whenever its text changes. It never
     * shrinks below [minSp] (scaled by the user's font size, like any sp).
     */
    fun fit(name: TextView, minSp: Float) {
        this.name = name
        base = name.textSize
        min = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, minSp, resources.displayMetrics)
        name.hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
        restWeight = (getChildAt(0).layoutParams as LayoutParams).weight
        for (i in 0 until childCount) {
            val lp = getChildAt(i).layoutParams as LayoutParams
            restStart += lp.marginStart
            restTop += lp.topMargin
            restGravity += (getChildAt(i) as? TextView)?.gravity ?: Gravity.NO_GRAVITY
        }
        rest = (getChildAt(0) as? ViewGroup)?.children?.filterIsInstance<TextView>()?.filter { it !== name }?.toList()
            .orEmpty()
        // A new text of the same height doesn't lay its view out again by itself.
        (rest + name).forEach { it.doAfterTextChanged { requestLayout() } }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val name = name
        if (name != null && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            arrange(name, MeasureSpec.getSize(widthMeasureSpec) - paddingStart - paddingEnd)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /** Chooses side by side or stacked for a row [width] px wide, and the name's size. Changes only what differs. */
    private fun arrange(name: TextView, width: Int) {
        var side = 0
        for (i in 1 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == View.GONE) continue
            child.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
            side += child.measuredWidth + restStart[i] + child.marginEnd
        }
        val column = getChildAt(0)
        val columnInsets = column.marginStart + column.marginEnd + column.paddingStart + column.paddingEnd
        val insets = columnInsets + name.horizontalInsets()
        measure.set(name.paint)
        measure.textSize = base
        val restFits = rest.all {
            it.visibility == View.GONE ||
                it.paint.longestWord(it.text) <= (width - side - columnInsets - it.horizontalInsets()) * FIT_SLACK
        }
        val fit = fitName(
            base = base,
            longestWord = measure.longestWord(name.text),
            beside = (width - side - insets) * FIT_SLACK,
            full = (width - insets) * FIT_SLACK,
            min = min,
            restFits = restFits
        )
        stack(fit.stacked)
        if (fit.size != name.textSize) name.setTextSize(TypedValue.COMPLEX_UNIT_PX, fit.size)
    }

    private fun TextView.horizontalInsets() = marginStart + marginEnd + compoundPaddingLeft + compoundPaddingRight

    private fun stack(stack: Boolean) {
        if (stack == stacked) return
        stacked = stack
        orientation = if (stack) VERTICAL else HORIZONTAL
        getChildAt(0).updateLayoutParams<LayoutParams> {
            width = if (stack) LayoutParams.MATCH_PARENT else 0
            weight = if (stack) 0f else restWeight
        }
        // Through setLayoutParams: a start margin changed in place keeps its old resolved left margin.
        for (i in 1 until childCount) {
            val child = getChildAt(i)
            child.updateLayoutParams<LayoutParams> {
                marginStart = if (stack) 0 else restStart[i]
                topMargin = if (stack) restTop[i] + restStart[i] else restTop[i]
            }
            // The score keeps its end edge beside the name; under it, it lines up with the name's start, so while it
            // counts up (at the final number's width, see countUp) the digits grow from the start edge.
            if (child is TextView) {
                child.gravity = if (stack) Gravity.START or (restGravity[i] and Gravity.VERTICAL_GRAVITY_MASK)
                else restGravity[i]
            }
        }
    }
}
