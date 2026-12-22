package ke.ac.strathmore.pathfinder.ui

import android.graphics.Path
import android.graphics.PathMeasure
import android.view.View
import androidx.appcompat.widget.AppCompatTextView
import kotlin.math.max

/** A stop on one branch: [filled] for a skill the student has and for the family itself, hollow for a gain. */
internal class CompareStop(val x: Float, val y: Float, val filled: Boolean, val radius: Float)

/** A route from "You" to its family: its labels, its line, and how much of the line is drawn (0..1). */
internal class CompareRoute(
    val branch: CompareBranch,
    val labels: List<AppCompatTextView>,
    val name: AppCompatTextView,
    val score: AppCompatTextView,
) {
    val path = Path()
    val measure = PathMeasure()
    val stops = mutableListOf<CompareStop>()
    var drawn = 1f

    /** How far down the drawn part reaches; a stop shows once the line is there. */
    var reach = 0f
}

/**
 * Where everything in [CompareRouteView] goes. The labels are measured and placed first ([places]); the lines and
 * stops follow them, so the drawing fits the text at any size.
 */
internal class CompareRouteLayout(
    private val you: AppCompatTextView,
    private val shared: List<AppCompatTextView>,
    val routes: List<CompareRoute>,
) {
    val places = mutableMapOf<View, Pair<Int, Int>>()
    var sharedStops: List<Pair<Float, Float>> = emptyList()
        private set
    var origin = 0f to 0f
        private set

    fun needsStacking(width: Int, fontScale: Float): Boolean {
        val column = width / 2f - (LINE_INSET + LABEL_GAP + CENTRE_GAP).dpF
        val paint = you.paint
        val longest = routes.maxOf { route ->
            val names = route.branch.own + route.branch.gains.map { it.skill }
            names.maxOfOrNull { paint.longestWord(it) } ?: 0f
        }
        return stackBranches(fontScale, longest, column)
    }

    /** Places everything for this [width], one branch under the other when [stack]; returns the height. */
    fun place(width: Int, stack: Boolean): Int {
        places.clear()
        val centre = if (stack) SHARED_X.dpF else width / 2f
        val textX = if (stack) STACKED_TEXT.dp else width / 2 + SHARED_TEXT.dp
        var y = put(you, textX, 0, width - textX)
        origin = centre to max(anchor(you), RoutePainter.ORIGIN_RADIUS.dpF)
        sharedStops = shared.map { text ->
            val top = y + SHARED_GAP.dp
            y = put(text, textX, top, width - textX)
            centre to top + anchor(text)
        }
        val split = max(y.toFloat(), origin.second + SPLIT_CLEAR.dpF)
        return if (stack) placeStacked(width, centre, split) else placeSideBySide(width, centre, split)
    }

    /** The routes part and run down the two edges, their labels between them; both end on one level. */
    private fun placeSideBySide(width: Int, centre: Float, split: Float): Int {
        val column = width / 2 - (LINE_INSET + LABEL_GAP + CENTRE_GAP).dpF.toInt()
        val rowsTop = (split + BEND.dpF).toInt()
        val lineX = listOf(LINE_INSET.dpF, width - LINE_INSET.dpF)
        val labelX = listOf((LINE_INSET + LABEL_GAP).dpF.toInt(), width / 2 + CENTRE_GAP.dpF.toInt())
        var rowsEnd = rowsTop
        routes.forEachIndexed { i, route ->
            rowsEnd = max(rowsEnd, placeRows(route, lineX[i], labelX[i], column, rowsTop))
        }
        val endY = rowsEnd + END_CLEAR.dpF
        val half = width / 2 - CENTRE_GAP.dpF.toInt()
        return routes.withIndex().maxOf { (i, route) ->
            route.stops += CompareStop(lineX[i], endY, filled = true, radius = END_RADIUS)
            val from = centre + laneOffset(i)
            trace(route, from, lineX[i], split, BEND.dpF, endY)
            val x = if (i == 0) 0 else width / 2 + CENTRE_GAP.dpF.toInt()
            val below = put(route.name, x, (endY + END_TEXT_GAP.dpF).toInt(), half)
            put(route.score, x, below, half)
        }
    }

    /** The first route steps aside to its stops and ends; the second runs on beside it to its own, below. */
    private fun placeStacked(width: Int, centre: Float, split: Float): Int {
        val textX = STACKED_TEXT.dp
        val lineX = listOf(STACKED_FIRST_X.dpF, centre + laneOffset(0))
        var y = (split + STACKED_BEND.dpF).toInt()
        routes.forEachIndexed { i, route ->
            if (i > 0) y += STACKED_BETWEEN.dp
            y = placeRows(route, lineX[i], textX, width - textX, y)
            val endY = y + anchor(route.name, width - textX)
            route.stops += CompareStop(lineX[i], endY, filled = true, radius = END_RADIUS)
            y = put(route.name, textX, y, width - textX)
            y = put(route.score, textX, y, width - textX)
            val from = centre + laneOffset(1 - i)
            trace(route, from, lineX[i], split, STACKED_BEND.dpF, endY)
        }
        return y
    }

    /** Lays a branch's labels under one another from [top], a stop level with each; returns where the next goes. */
    private fun placeRows(route: CompareRoute, lineX: Float, x: Int, width: Int, top: Int): Int {
        var y = top
        route.stops.clear()
        route.labels.forEachIndexed { i, view ->
            val below = put(view, x, y, width)
            val has = i < route.branch.own.size
            route.stops += CompareStop(lineX, y + anchor(view), filled = has, radius = ROW_RADIUS)
            y = below + ROW_GAP.dp
        }
        return y
    }

    /** Measures [view] at [width] and remembers its place; returns its bottom. */
    private fun put(view: AppCompatTextView, x: Int, y: Int, width: Int): Int {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        places[view] = x to y
        return y + view.measuredHeight
    }

    /** The middle of a measured label's first line, from its top; with [width] it is measured first. */
    private fun anchor(view: AppCompatTextView, width: Int? = null): Float {
        if (width != null) put(view, 0, 0, width)
        val layout = view.layout ?: return view.measuredHeight / 2f
        return view.paddingTop + (layout.getLineTop(0) + layout.getLineBottom(0)) / 2f
    }

    private fun laneOffset(lane: Int) = (if (lane == 0) -LANE else LANE).dpF

    /** The route's line: down the shared stretch at [from], a bend to [to] below [split], then down to [endY]. */
    private fun trace(route: CompareRoute, from: Float, to: Float, split: Float, bend: Float, endY: Float) {
        route.path.rewind()
        route.path.moveTo(from, origin.second)
        route.path.lineTo(from, split)
        route.path.cubicTo(from, split + bend * BEND_EASE, to, split + bend * (1 - BEND_EASE), to, split + bend)
        route.path.lineTo(to, endY)
        route.measure.setPath(route.path, false)
    }

    /** Sizes in dp, from the Draft 4 Compare artboard. */
    private companion object {
        /** Each line's distance from the middle of the shared stretch. */
        const val LANE = 4f
        const val ROW_RADIUS = 6.5f
        const val END_RADIUS = 9f
        const val SHARED_TEXT = 20
        const val SHARED_GAP = 18
        /** The routes part at least this far below "You". */
        const val SPLIT_CLEAR = 28f
        const val BEND = 72f
        const val BEND_EASE = 0.55f
        const val LINE_INSET = 12f
        const val LABEL_GAP = 18f
        const val CENTRE_GAP = 6f
        const val ROW_GAP = 14
        const val END_CLEAR = 10f
        const val END_TEXT_GAP = 16f
        const val SHARED_X = 18f
        const val STACKED_FIRST_X = 40f
        const val STACKED_TEXT = 64
        const val STACKED_BEND = 36f
        const val STACKED_BETWEEN = 24
    }
}
