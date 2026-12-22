package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.PathMeasure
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
 * reports each stop the tip reaches through [onStopReached], once. The rows keep a 44dp empty column on their start
 * side for it.
 *
 * Where the rows are is measured once per frame, in [onDraw], into objects that are reused; the [progress] setter
 * checks the tip against the latest measurement, so callbacks never run inside a draw pass.
 *
 * Every line and stop is drawn through [RoutePainter]. In Draft 3 (study) the trunk is the accent and stops sit on it,
 * sized by strength. In Draft 4 (play) the trunk is the student's own neutral line and each family leaves it on a
 * short cased spur in its own colour, ending in a stop of its shape beside the card; stops are one size and only the
 * closest is filled (Draft 4 README, "Components", Matches route).
 *
 * @param strengthAt how to draw the stop at an adapter position, or null where there is no stop (header, note, or a
 *   position past the end). Route positions must be contiguous.
 * @param lineAt the family line at an adapter position, for Draft 4's colours and shapes; null for "You".
 */
class RouteDecoration(
    context: Context,
    private val strengthAt: (position: Int) -> Strength?,
    private val lineAt: (position: Int) -> FamilyLine? = { null }
) : RecyclerView.ItemDecoration() {

    private val appContext = context.applicationContext
    private val density = context.resources.displayMetrics.density
    private val painter = RoutePainter(context)
    private val accent = painter.draft3Accent
    private val mid = painter.draft3Mid
    private val soft = painter.softColor

    /** The 44dp column each route row leaves free on its start side. */
    private val column = 44f * density
    /** The closest-match stop centre: level with the card's first lines. */
    private val topCenter = 47f * density
    /** Fallback family stop centre: 10dp row padding plus half the 66dp header. */
    private val otherCenter = 43f * density

    /** Draft 4: how far right of the trunk a family's stop sits, and the paths reused for the trunk and spurs. */
    private val branch = BRANCH * density
    private val trunkPath = Path()
    private val spurPath = Path()
    private val spurPart = Path()
    private val spurMeasure = PathMeasure()

    /** The list this decoration is drawn on, known from its first layout pass. */
    private var list: RecyclerView? = null

    /** The route as last measured. Only the first [count] entries of [placed] are live; the objects are reused. */
    private val placed = ArrayList<Placed>()
    private var count = 0
    private var lineX = 0f
    private var originY = 0f
    private var endY = 0f
    private val byCenter = Comparator<Placed> { a, b -> a.centerY.compareTo(b.centerY) }

    private val reach = ReachTracker()
    /** Stops that popped in, by position. A reported stop with no entry here is drawn at full size. */
    private val pops = HashMap<Int, SpringValue>()
    /** The expanded row's stop grows a little; it shrinks back when the row closes. */
    private val grows = HashMap<Int, SpringValue>()
    private var expanded: Int? = null

    /** Called once for each stop as the tip of the trunk reaches its centre, top to bottom. */
    var onStopReached: ((position: Int) -> Unit)? = null

    /**
     * How far the trunk has grown, 0 (only "You") to 1 (the whole route, the resting state). Setting 0 starts a fresh
     * reveal: "You" stays drawn throughout, since the line grows from it, and every other stop shows only once it has
     * been reported. Stops the line passes below the screen are not reported; after the reveal every stop is drawn in
     * full.
     */
    var progress: Float = 1f
        set(value) {
            val old = field
            field = value
            if (value <= 0f) {
                reach.reset()
                pops.values.forEach { it.cancel() }
                pops.clear()
            }
            val parent = list ?: return
            parent.invalidate()
            if (value > old && value > 0f && count > 0) {
                val tip = RouteGeometry.tipY(originY, endY, value)
                val stops = ArrayList<Stop>(count)
                for (i in 0 until count) placed[i].let { stops += Stop(it.position, it.centerY, it.strength) }
                reach.reach(tip, stops).forEach { onStopReached?.invoke(it) }
            }
        }

    /** While matching runs: the track and every stop in the pale `pf_soft`, no trunk and no spurs. */
    var skeleton: Boolean = false
        set(value) {
            field = value
            list?.invalidate()
        }

    /** Pops the stop at [position] in on the POP spring. Call it from [onStopReached]. "You" is already in place. */
    fun popStop(position: Int) {
        if (strengthAt(position) == Strength.ORIGIN) return
        pops.getOrPut(position) { SpringValue(POP_FROM) }.restart(POP_FROM, 1f, Motion.POP)
    }

    /**
     * Grows the stop of the expanded row (null when none is open) and shrinks the one that closed. Positions are
     * adapter positions, so call it again after the list's data changes. Pass [animate] false for that: it forgets
     * every grown stop and draws the open one grown at once.
     */
    fun setExpanded(position: Int?, animate: Boolean = true) {
        if (!animate) {
            grows.values.forEach { it.cancel() }
            grows.clear()
            expanded = null
        }
        if (position == expanded) return
        expanded?.let { grows[it]?.moveTo(1f, animate) }
        position?.let { grows.getOrPut(it) { SpringValue(1f) }.moveTo(EXPANDED_SCALE, animate) }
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
        if (!measure(parent)) return

        val draft4 = painter.draft4
        painter.drawStraight(c, lineX, originY, lineX, endY, soft, if (draft4) TRUNK_WIDTH else LINE_WIDTH)

        val tip = RouteGeometry.tipY(originY, endY, progress)
        if (!skeleton) {
            if (progress > 0f && tip > originY) {
                if (draft4) {
                    trunkPath.rewind()
                    trunkPath.moveTo(lineX, originY)
                    trunkPath.lineTo(lineX, tip)
                    painter.drawLine(c, trunkPath, null, TRUNK_WIDTH)
                } else {
                    painter.drawStraight(c, lineX, originY, lineX, tip, accent, LINE_WIDTH)
                }
            }
            for (i in 0 until count) {
                val p = placed[i]
                if (p.strength != Strength.ORIGIN && shows(p)) drawSpur(c, p)
            }
        }
        for (i in 0 until count) {
            val p = placed[i]
            val scale = when {
                skeleton -> 1f
                !shows(p) -> 0f
                else -> (pops[p.position]?.value ?: 1f) * (grows[p.position]?.value ?: 1f)
            }
            if (scale > 0f) drawStop(c, p, scale)
        }
    }

    /**
     * At rest every stop shows. During a reveal "You" shows from the start, before the trunk sets off, and the others
     * only once reported, so none appears before its pop.
     */
    private fun shows(p: Placed) =
        progress >= 1f || p.strength == Strength.ORIGIN || (progress > 0f && reach.isReported(p.position))

    /** The spur grows out of the stop as the stop pops, so the two arrive together. */
    private fun drawSpur(c: Canvas, p: Placed) {
        val growth = pops[p.position]?.let { ((it.value - POP_FROM) / (1f - POP_FROM)).coerceIn(0f, 1f) } ?: 1f
        if (growth <= 0f) return
        if (painter.draft4) return drawBranch(c, p, growth)
        val width = when (p.strength) {
            Strength.TOP -> 6f
            Strength.STRONG -> 4f
            else -> 3f
        }
        val color = if (p.strength == Strength.WEAK) mid else accent
        painter.drawStraight(c, lineX, p.centerY, lineX + (p.cardEdgeX - lineX) * growth, p.centerY, color, width)
    }

    /**
     * Draft 4: the family leaves the trunk above its row and curves out to its stop, then runs on to the card, as on
     * the artboard (`matches.html`). [growth] draws that much of it, from the trunk.
     */
    private fun drawBranch(c: Canvas, p: Placed, growth: Float) {
        val dir = if (p.rtl) -1f else 1f
        val y = p.centerY
        val stopX = lineX + dir * branch
        spurPath.rewind()
        spurPath.moveTo(lineX, y - BRANCH_RISE * density)
        spurPath.cubicTo(lineX, y - BRANCH_PULL * density, lineX + dir * BRANCH_EASE * density, y, stopX, y)
        spurPath.lineTo(p.cardEdgeX, y)
        val path = if (growth >= 1f) spurPath else {
            spurMeasure.setPath(spurPath, false)
            spurPart.rewind()
            spurMeasure.getSegment(0f, spurMeasure.length * growth, spurPart, true)
            spurPart
        }
        painter.drawLine(c, path, lineAt(p.position), SPUR_WIDTH)
    }

    /**
     * Draft 3: each stop sits in a 5dp halo of the screen colour, so the lines pass behind it. Sizes include the halo:
     * "You" is a 22dp ink node with an 8dp dot, then 40, 32 and 26dp stops with 6, 6 and 5dp rings (U8 in the UI plan).
     * Draft 4: "You" on the trunk, each family's stop on its branch, one size, the closest filled.
     */
    private fun drawStop(c: Canvas, p: Placed, scale: Float) = when {
        skeleton -> painter.drawSkeletonStop(c, lineX, p.centerY, outerOf(p.strength), innerOf(p.strength))
        painter.draft4 -> drawLineStop(c, p, scale)
        else -> drawHalo(c, p, scale)
    }

    /** Draft 4: "You" on the trunk, every family's shaped stop at the end of its branch, the closest filled. */
    private fun drawLineStop(c: Canvas, p: Placed, scale: Float) {
        val y = p.centerY
        if (p.strength == Strength.ORIGIN) {
            painter.drawOrigin(c, lineX, y, scale, radius = YOU_RADIUS)
            return
        }
        val top = p.strength == Strength.TOP
        val stopX = lineX + (if (p.rtl) -1f else 1f) * branch
        painter.drawStop(
            c, stopX, y, lineAt(p.position), scale, filled = top,
            radius = if (top) TOP_RADIUS else RoutePainter.STOP_RADIUS, ringWidth = STOP_RING
        )
    }

    /** Draft 3: haloed stops on the trunk, sized by strength. */
    private fun drawHalo(c: Canvas, p: Placed, scale: Float) {
        val outer = outerOf(p.strength)
        val inner = innerOf(p.strength)
        if (p.strength == Strength.ORIGIN) {
            painter.drawHaloOrigin(c, lineX, p.centerY, outer, inner, ORIGIN_DOT, scale)
            return
        }
        val ringWidth = if (p.strength == Strength.WEAK) 5f else 6f
        val ring = if (p.strength == Strength.WEAK) mid else accent
        painter.drawHaloStop(c, lineX, p.centerY, outer, inner, ringWidth, ring, scale)
    }

    /** A Draft 3 stop's halo diameter in px, by strength. */
    private fun outerOf(strength: Strength): Float = when (strength) {
        Strength.TOP -> 40f
        Strength.WEAK -> 26f
        else -> 32f
    }

    /** A Draft 3 stop's inner disc diameter in px, by strength. */
    private fun innerOf(strength: Strength): Float = when (strength) {
        Strength.TOP -> 30f
        Strength.WEAK -> 16f
        else -> 22f
    }

    /**
     * Measures where the route runs from the laid-out rows into [placed], [lineX], [originY] and [endY]. Returns false
     * when no row with a stop is showing.
     */
    private fun measure(parent: RecyclerView): Boolean {
        val rtl = parent.layoutDirection == View.LAYOUT_DIRECTION_RTL
        count = 0
        var lastPosition = -1
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION) continue
            val strength = strengthAt(position) ?: continue
            if (count == 0) lineX = if (rtl) child.right - column / 2f else child.left + column / 2f
            val row = child.findViewById<View>(R.id.row)
            val p = if (count < placed.size) placed[count] else Placed().also { placed += it }
            p.position = position
            p.strength = strength
            p.rtl = rtl
            p.centerY = child.y + centerOffset(child, strength)
            p.cardEdgeX = when {
                row == null -> lineX
                rtl -> child.left + row.x + row.width
                else -> child.left + row.x
            }
            count++
            if (position > lastPosition) lastPosition = position
        }
        if (count == 0) return false
        // Rows are laid out top to bottom, but an animation can move one past another for a frame.
        if (!inCenterOrder()) placed.subList(0, count).sortWith(byCenter)

        val first = placed[0]
        val lowest = placed[count - 1].centerY
        // A route scrolled partly off screen runs on past the edge it leaves by.
        originY = if (first.strength == Strength.ORIGIN) first.centerY else minOf(0f, first.centerY)
        endY = if (strengthAt(lastPosition + 1) == null) lowest else maxOf(lowest, parent.height.toFloat())
        return true
    }

    private fun inCenterOrder(): Boolean {
        for (i in 1 until count) if (placed[i].centerY < placed[i - 1].centerY) return false
        return true
    }

    /** Distance from a row's top to its stop centre: the middle of "You are here", the closest-match card's name, or a
     * family row's header (measured, so the stop stays centred when large text makes the header taller). */
    private fun centerOffset(child: View, strength: Strength): Float = when (strength) {
        Strength.ORIGIN -> child.height / 2f
        Strength.TOP -> topCenter
        else -> child.findViewById<View>(R.id.row_header)?.let { topWithin(child, it) + it.height / 2f } ?: otherCenter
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

    /** One stop as measured this frame. Reused from frame to frame. */
    private class Placed {
        var position = 0
        var strength = Strength.WEAK
        var centerY = 0f
        var cardEdgeX = 0f
        var rtl = false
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
                snapTo(target)
                return
            }
            animation.spring.setStiffness(spring.stiffness).setDampingRatio(spring.damping)
            animation.animateToFinalPosition(target)
        }

        fun moveTo(target: Float, animate: Boolean) = if (animate) springTo(target, Motion.EXPAND) else snapTo(target)

        fun restart(from: Float, target: Float, spring: Spring) {
            animation.cancel()
            holder.value = from
            springTo(target, spring)
        }

        fun cancel() = animation.cancel()

        private fun snapTo(target: Float) {
            animation.cancel()
            holder.value = target
            list?.invalidate()
        }
    }

    private companion object {
        const val LINE_WIDTH = 4f
        // Draft 4, in dp: the neutral trunk, a family's spur, its stop and the closest stop.
        const val TRUNK_WIDTH = 3f
        const val SPUR_WIDTH = 4f
        const val BRANCH = 20f
        const val BRANCH_RISE = 26f
        /** The branch curve's control points: up the trunk, then out along the row, in dp. */
        const val BRANCH_PULL = 8f
        const val BRANCH_EASE = 4f
        const val STOP_RING = 2.8f
        const val TOP_RADIUS = 8f
        const val YOU_RADIUS = 9f
        const val ORIGIN_DOT = 8f
        const val POP_FROM = 0.4f
        const val EXPANDED_SCALE = 1.15f
    }
}
