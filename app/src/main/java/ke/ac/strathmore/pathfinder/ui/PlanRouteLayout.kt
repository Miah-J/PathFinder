package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import ke.ac.strathmore.pathfinder.R

/**
 * The Route planner's route: a line in the family's colour down the start edge, from "You" ([R.id.origin]) through a
 * stop beside each skill's name (the [R.id.skill] of each child of [R.id.stops]) to the family ([R.id.family_stop]).
 * A stop marked Done is filled. Each stop sits level with the first line of its text, so the route follows the text
 * at any size. Everything is drawn by RoutePainter.
 */
class PlanRouteLayout @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val painter = RoutePainter(context)
    private val path = Path()
    private var line: FamilyLine? = null
    private var done: List<Boolean> = emptyList()

    init {
        setWillNotDraw(false)
        orientation = VERTICAL
    }

    /** The family's [line], and for each stop on screen whether it is marked Done. */
    fun setRoute(line: FamilyLine?, done: List<Boolean>) {
        this.line = line
        this.done = done
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val origin = findViewById<TextView>(R.id.origin) ?: return
        val family = findViewById<TextView>(R.id.family_stop) ?: return
        val stops = findViewById<LinearLayout>(R.id.stops)
        val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
        val x = if (rtl) width - paddingEnd / 2f else paddingStart / 2f
        val top = anchorY(origin)
        val bottom = anchorY(family)
        path.rewind()
        path.moveTo(x, top)
        path.lineTo(x, bottom)
        painter.drawLine(canvas, path, line, LINE_WIDTH)
        painter.drawOrigin(canvas, x, top)
        if (stops != null) {
            for (i in 0 until stops.childCount) {
                val skill = stops.getChildAt(i).findViewById<TextView>(R.id.skill) ?: continue
                painter.drawStop(canvas, x, anchorY(skill), line, scale = 1f, filled = done.getOrElse(i) { false })
            }
        }
        painter.drawStop(canvas, x, bottom, line, scale = 1f, filled = true, radius = FAMILY_RADIUS)
    }

    /** The middle of [view]'s first line, in this layout's coordinates. */
    private fun anchorY(view: TextView): Float {
        var y = 0f
        var v: View = view
        while (v !== this) {
            y += v.top
            v = v.parent as? View ?: break
        }
        val layout = view.layout
        val firstLine = if (layout != null && layout.lineCount > 0) {
            (layout.getLineTop(0) + layout.getLineBottom(0)) / 2f
        } else {
            view.height / 2f
        }
        return y + view.paddingTop + firstLine
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        invalidate()
    }

    private companion object {
        const val LINE_WIDTH = 4f
        const val FAMILY_RADIUS = 9f
    }
}
