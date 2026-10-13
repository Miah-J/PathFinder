package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.recyclerview.widget.RecyclerView
import ke.ac.strathmore.pathfinder.R

/**
 * Draws the whole Matches route from one [progress] value: the pale track, the trunk growing down from "You", a short
 * spur from the trunk to each family's card (so families read as alternatives, not a sequence) and the stops.
 *
 * Drawing it in one place means a stop can pop exactly when the line reaches it: as [progress] rises the decoration
 * reports each stop the tip crosses through [onStopReached], once. The rows keep a 44dp empty column on their start
 * side for it.
 *
 * @param strengthAt how to draw the stop at an adapter position, or null where there is no stop (header, note, or a
 *   position past the end). Route positions must be contiguous.
 */
class RouteDecoration(
    context: Context,
    private val strengthAt: (position: Int) -> Strength?
) : RecyclerView.ItemDecoration() {

    private val appContext = context.applicationContext
    private val accent = context.getColor(R.color.pf_accent)
    private val mid = context.getColor(R.color.pf_mid)
    private val soft = context.getColor(R.color.pf_soft)
    private val ink = context.getColor(R.color.pf_ink)
    private val halo = context.getColor(R.color.pf_bg)
    private val surface = context.getColor(R.color.pf_surface)

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    /** The list this decoration is drawn on, known from its first layout pass. */
    private var list: RecyclerView? = null

    /** Stops that popped in, by position. A stop with no entry here is drawn at full size once reached. */
    private val pops = HashMap<Int, SpringValue>()
    /** The expanded row's stop grows a little; it shrinks back when the row closes. */
    private val grows = HashMap<Int, SpringValue>()
    private var expanded: Int? = null

    /** Called once for each stop as the tip of the trunk reaches its centre, top to bottom. */
    var onStopReached: ((position: Int) -> Unit)? = null

    /**
     * How far the trunk has grown, 0 (only "You") to 1 (the whole route, the resting state). Setting 0 starts a fresh
     * reveal: no stop shows until the line reaches it. Stops below the screen are not reported; they are drawn in
     * full when scrolled to after the reveal.
     */
    var progress: Float = 1f
        set(value) {
            val old = field
            field = value
            if (value <= 0f) {
                pops.values.forEach { it.cancel() }
                pops.clear()
            }
            val parent = list ?: return
            val route = if (value > old && value > 0f) layout(parent) else null
            parent.invalidate()
            if (route != null) {
                // Coming from 0, "You" itself sits on the tip and has not been reported yet.
                val previousTip = if (old <= 0f) Float.NEGATIVE_INFINITY else route.tipAt(old)
                RouteGeometry.newlyReached(previousTip, route.tipAt(value), route.stops.map { it.stop })
                    .forEach { onStopReached?.invoke(it) }
            }
        }

    /** While matching runs: the track and every stop in the pale `pf_soft`, no trunk and no spurs. */
    var skeleton: Boolean = false
        set(value) {
            field = value
            list?.invalidate()
        }

    /** Pops the stop at [position] in on the POP spring. Call it from [onStopReached]. */
    fun popStop(position: Int) {
        pops.getOrPut(position) { SpringValue(POP_FROM) }.restart(POP_FROM, 1f, Motion.POP)
    }

    /** Grows the stop of the expanded row (null when none is open) and shrinks the one that closed. */
    fun setExpanded(position: Int?) {
        if (position == expanded) return
        expanded?.let { grows[it]?.springTo(1f, Motion.EXPAND) }
        position?.let { grows.getOrPut(it) { SpringValue(1f) }.springTo(EXPANDED_SCALE, Motion.EXPAND) }
        expanded = position
    }

    /** Stops every running spring. Call it when the list's view is destroyed. */
    fun cancel() {
        pops.values.forEach { it.cancel() }
        grows.values.forEach { it.cancel() }
    }

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        list = parent
        outRect.setEmpty()
    }

    override fun onDraw(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        list = parent
        val route = layout(parent) ?: return

        line.strokeWidth = LINE_WIDTH
        line.color = soft
        c.drawLine(route.x, route.originY, route.x, route.endY, line)

        val tip = route.tipAt(progress)
        if (!skeleton) {
            if (progress > 0f && tip > route.originY) {
                line.color = accent
                c.drawLine(route.x, route.originY, route.x, tip, line)
            }
            route.stops.forEach { placed ->
                if (placed.stop.strength != Strength.ORIGIN && reached(placed.stop, tip)) drawSpur(c, route, placed)
            }
        }
        route.stops.forEach { placed ->
            val stop = placed.stop
            val scale = when {
                skeleton -> 1f
                !reached(stop, tip) -> 0f
                else -> (pops[stop.position]?.value ?: 1f) * (grows[stop.position]?.value ?: 1f)
            }
            if (scale > 0f) drawStop(c, route.x, stop, scale)
        }
    }

    private fun reached(stop: Stop, tip: Float) = progress > 0f && stop.centerY <= tip

    /** The spur grows out of the stop as the stop pops, so the two arrive together. */
    private fun drawSpur(c: Canvas, route: Route, placed: Placed) {
        val growth = pops[placed.stop.position]?.let { ((it.value - POP_FROM) / (1f - POP_FROM)).coerceIn(0f, 1f) } ?: 1f
        if (growth <= 0f) return
        val (width, color) = when (placed.stop.strength) {
            Strength.TOP -> SPUR_TOP to accent
            Strength.STRONG -> SPUR_STRONG to accent
            else -> SPUR_WEAK to mid
        }
        line.strokeWidth = width
        line.color = color
        val y = placed.stop.centerY
        c.drawLine(route.x, y, route.x + (placed.cardEdgeX - route.x) * growth, y, line)
    }

    /**
     * Each stop sits in a 5dp halo of the screen colour, so the lines pass behind it. Sizes include the halo: "You" is a
     * 22dp ink node with an 8dp dot, then 40, 32 and 26dp stops with 6, 6 and 5dp rings (U8 in the UI plan).
     */
    private fun drawStop(c: Canvas, x: Float, stop: Stop, scale: Float) {
        val y = stop.centerY
        val (outer, inner, ringWidth) = when (stop.strength) {
            Strength.ORIGIN -> Triple(32f, 22f, 0f)
            Strength.TOP -> Triple(40f, 30f, 6f)
            Strength.STRONG -> Triple(32f, 22f, 6f)
            Strength.WEAK -> Triple(26f, 16f, 5f)
        }
        fill.color = halo
        c.drawCircle(x, y, outer.dpF / 2f * scale, fill)

        if (skeleton) {
            fill.color = soft
            c.drawCircle(x, y, inner.dpF / 2f * scale, fill)
            return
        }
        if (stop.strength == Strength.ORIGIN) {
            fill.color = ink
            c.drawCircle(x, y, inner.dpF / 2f * scale, fill)
            fill.color = surface
            c.drawCircle(x, y, ORIGIN_DOT.dpF / 2f * scale, fill)
            return
        }
        fill.color = surface
        c.drawCircle(x, y, inner.dpF / 2f * scale, fill)
        ring.color = if (stop.strength == Strength.WEAK) mid else accent
        ring.strokeWidth = ringWidth.dpF * scale
        c.drawCircle(x, y, (inner - ringWidth).dpF / 2f * scale, ring)
    }

    /** Where the route runs on screen right now, from the laid-out rows. Null when no row with a stop is showing. */
    private fun layout(parent: RecyclerView): Route? {
        val rtl = parent.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val stops = ArrayList<Placed>()
        var x = Float.NaN
        var lastPosition = -1
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION) continue
            val strength = strengthAt(position) ?: continue
            if (x.isNaN()) x = if (rtl) child.right - COLUMN / 2f else child.left + COLUMN / 2f
            val row = child.findViewById<View>(R.id.row)
            val cardEdge = when {
                row == null -> x
                rtl -> child.left + row.x + row.width
                else -> child.left + row.x
            }
            stops += Placed(Stop(position, child.y + centerOffset(child, strength), strength), cardEdge)
            lastPosition = maxOf(lastPosition, position)
        }
        if (stops.isEmpty()) return null
        stops.sortBy { it.stop.centerY }

        val first = stops.first().stop
        val lowest = stops.last().stop.centerY
        // A route scrolled partly off screen runs on past the edge it leaves by.
        val originY = if (first.strength == Strength.ORIGIN) first.centerY else minOf(0f, first.centerY)
        val endY = if (strengthAt(lastPosition + 1) == null) lowest else maxOf(lowest, parent.height.toFloat())
        return Route(x, originY, endY, stops)
    }

    /** Distance from a row's top to its stop centre: the middle of "You are here", the closest-match card's name, or a
     * family row's header (measured, so the stop stays centred when large text makes the header taller). */
    private fun centerOffset(child: View, strength: Strength): Float = when (strength) {
        Strength.ORIGIN -> child.height / 2f
        Strength.TOP -> TOP_CENTER
        else -> child.findViewById<View>(R.id.row_header)?.let { topWithin(child, it) + it.height / 2f } ?: OTHER_CENTER
    }

    private fun topWithin(ancestor: View, view: View): Float {
        var y = 0f
        var v: View = view
        while (v !== ancestor) {
            y += v.top
            v = v.parent as? View ?: break
        }
        return y
    }

    private class Placed(val stop: Stop, val cardEdgeX: Float)

    private class Route(val x: Float, val originY: Float, val endY: Float, val stops: List<Placed>) {
        fun tipAt(progress: Float) = RouteGeometry.tipY(originY, endY, progress)
    }

    /** A float driven by a spring, for drawing; each change redraws the list. Motion off sets the target at once. */
    private inner class SpringValue(start: Float) {
        private val holder = FloatValueHolder(start)
        private val animation = SpringAnimation(holder).apply {
            spring = SpringForce()
            setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE)
            addUpdateListener { _, _, _ -> list?.invalidate() }
        }

        val value: Float get() = holder.value

        fun springTo(target: Float, spring: Spring) {
            if (!appContext.motionEnabled()) {
                animation.cancel()
                holder.value = target
                list?.invalidate()
                return
            }
            animation.spring.setStiffness(spring.stiffness).setDampingRatio(spring.damping)
            animation.animateToFinalPosition(target)
        }

        fun restart(from: Float, target: Float, spring: Spring) {
            animation.cancel()
            holder.value = from
            springTo(target, spring)
        }

        fun cancel() = animation.cancel()
    }

    private companion object {
        /** The 44dp column each route row leaves free on its start side. */
        val COLUMN = 44f.dpF
        val LINE_WIDTH = 4f.dpF
        val SPUR_TOP = 6f.dpF
        val SPUR_STRONG = 4f.dpF
        val SPUR_WEAK = 3f.dpF
        /** The closest-match stop centre: level with the card's first lines. */
        val TOP_CENTER = 47f.dpF
        /** Fallback family stop centre: 10dp row padding plus half the 66dp header. */
        val OTHER_CENTER = 43f.dpF
        const val ORIGIN_DOT = 8f
        const val POP_FROM = 0.4f
        const val EXPANDED_SCALE = 1.15f
    }
}
