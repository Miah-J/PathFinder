package ke.ac.strathmore.pathfinder.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.PathMeasure
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.withClip
import androidx.core.view.children
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import ke.ac.strathmore.pathfinder.R
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * The Welcome map: equal routes from "You" to one stop per career family. No route is emphasised, because nothing is
 * known about the user yet.
 *
 * Children (from XML): a vertical column of family labels (@id/route_labels) and the "You" caption (@id/route_you).
 * The column sits on the right; each route bends transit-style (45 degrees, then a vertical lane if the diagonal
 * runs out of room) to the measured centre of its label, so labels can never sit on a line and the drawing follows
 * the text at any font size. Routes leave a shared trunk one by one, farthest first, so lanes never cross.
 */
class RouteMapView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val painter = RoutePainter(context)
    private val ghostColor = ContextCompat.getColor(context, R.color.pf_grid)

    private var routes: List<Path> = emptyList()
    private var lengths: FloatArray = FloatArray(0)
    private var stops: List<Pair<Float, Float>> = emptyList()
    /** The order routes are drawn in: farthest from "You" first, so in Draft 4 the nearer lines' casings sit on top. */
    private var drawOrder: IntArray = IntArray(0)
    private var ghosts: List<Path> = emptyList()
    private var originX = 0f
    private var originY = 0f
    private val segment = Path()
    private val measure = PathMeasure()

    /** Draw-in state per route: how much of the line is drawn (0..1), the stop's scale, and whether it has arrived. */
    private var progress = FloatArray(0)
    private var stopScale = FloatArray(0)
    private var arrived = BooleanArray(0)
    private val animators = mutableListOf<ValueAnimator>()
    private val springs = mutableListOf<SpringAnimation>()

    private val labelColumn: LinearLayout get() = findViewById(R.id.route_labels)
    private val youLabel: TextView get() = findViewById(R.id.route_you)
    private val labels: List<View> get() = labelColumn.children.toList()

    init {
        setWillNotDraw(false)
    }

    // ---------------------------------------------------------------- layout

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val inner = width - paddingLeft - paddingRight
        // The label column takes at most a bit over half the card; long names wrap instead of squeezing the routes.
        // It widens for the longest single word, so a name wraps between words and never inside one.
        val longestWord = labels.maxOfOrNull { label ->
            label as TextView
            label.text.split(' ').maxOf { label.paint.measureText(it) } + label.totalPaddingLeft + label.totalPaddingRight
        } ?: 0f
        val columnWidth = min(max(inner * COLUMN_SHARE, ceil(longestWord)), inner * MAX_COLUMN_SHARE)
        labelColumn.measure(
            MeasureSpec.makeMeasureSpec(columnWidth.toInt(), MeasureSpec.AT_MOST),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        youLabel.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        // Room under the origin for the "You" caption when the column is short.
        val content = max(labelColumn.measuredHeight, (2 * (ORIGIN_R.dpF + YOU_GAP.dpF + youLabel.measuredHeight)).toInt())
        setMeasuredDimension(width, resolveSize(content + paddingTop + paddingBottom, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val contentTop = paddingTop
        val contentHeight = height - paddingTop - paddingBottom
        val colLeft = width - paddingRight - labelColumn.measuredWidth
        val colTop = contentTop + (contentHeight - labelColumn.measuredHeight) / 2
        labelColumn.layout(colLeft, colTop, colLeft + labelColumn.measuredWidth, colTop + labelColumn.measuredHeight)

        originX = paddingLeft + ORIGIN_R.dpF
        originY = contentTop + contentHeight / 2f
        val youLeft = paddingLeft
        val youTop = (originY + ORIGIN_R.dpF + YOU_GAP.dpF).toInt()
        youLabel.layout(youLeft, youTop, youLeft + youLabel.measuredWidth, youTop + youLabel.measuredHeight)
        buildRoutes(colLeft, colTop)
    }

    private fun buildRoutes(colLeft: Int, colTop: Int) {
        val stopX = colLeft + STOP_X.dpF
        val targets = labels.map { colTop + it.top + it.height / 2f }
        val run = stopX - originX
        // Branch only once past the "You" caption, so no route crosses it at large text.
        val pastCaption = paddingLeft + youLabel.measuredWidth + CAPTION_CLEAR.dpF - originX
        val trunk = max(run * TRUNK_SHARE, pastCaption)
        val gap = min(run * GAP_SHARE, MAX_GAP.dpF)
        val lastBend = stopX - MIN_LEG.dpF

        // Rank routes outward-first within each side, so the farthest leaves the trunk first and takes the outer lane.
        val rank = IntArray(targets.size)
        val laneCount = IntArray(2)
        listOf(targets.indices.filter { targets[it] < originY }, targets.indices.filter { targets[it] >= originY })
            .forEachIndexed { side, group ->
                group.sortedByDescending { abs(targets[it] - originY) }.forEachIndexed { k, i -> rank[i] = k }
                laneCount[side] = group.size
            }

        routes = targets.mapIndexed { i, ty ->
            val up = ty < originY
            val k = rank[i]
            val lanes = laneCount[if (up) 0 else 1]
            val branchX = originX + trunk + k * gap
            // Outer routes bend into their vertical lane further left, so lanes stay apart.
            val laneX = lastBend - (lanes - 1 - k) * gap
            val rise = abs(ty - originY)
            val diagonal = max(0f, min(rise, laneX - branchX))
            val sign = if (up) -1f else 1f
            Path().apply {
                moveTo(originX, originY)
                lineTo(branchX, originY)
                lineTo(branchX + diagonal, originY + sign * diagonal)
                if (diagonal < rise) lineTo(branchX + diagonal, ty)
                lineTo(stopX, ty)
            }
        }
        lengths = FloatArray(routes.size) { measure.run { setPath(routes[it], false); length } }
        drawOrder = if (painter.draft4) {
            targets.indices.sortedByDescending { abs(targets[it] - originY) }.toIntArray()
        } else {
            IntArray(targets.size) { it }
        }
        stops = targets.map { stopX to it }

        ghosts = ghostLines(targets, run, stopX)
        if (progress.size != routes.size) {
            progress = FloatArray(routes.size) { 1f }
            stopScale = FloatArray(routes.size) { 1f }
        }
    }

    /**
     * Two faint lines of a wider network, running in from the card's edges. They stay above the top stop and below
     * the bottom one, where no route goes, so a ghost never lies along a real route at any size.
     */
    private fun ghostLines(targets: List<Float>, run: Float, stopX: Float): List<Path> {
        val drawLeft = paddingLeft.toFloat()
        val bottom = height.toFloat()
        val topY = (targets.minOrNull() ?: 0f) * GHOST_BAND
        val bottomY = bottom - (bottom - (targets.maxOrNull() ?: bottom)) * GHOST_BAND
        return listOf(
            Path().apply {
                moveTo(drawLeft + run * 0.28f, 0f)
                lineTo(drawLeft + run * 0.28f + topY, topY)
                lineTo(stopX - 18f.dpF, topY)
            },
            Path().apply {
                moveTo(drawLeft + run * 0.12f, bottom)
                lineTo(drawLeft + run * 0.12f + (bottom - bottomY), bottomY)
                lineTo(drawLeft + run * 0.62f, bottomY)
            }
        )
    }

    // ---------------------------------------------------------------- drawing

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // The ghosts come in from under the card's 1dp outline, which stays unbroken.
        // Index loops: this runs every frame of the intro, and a for-each would allocate an iterator each time.
        canvas.withClip(0f, OUTLINE.dpF, width.toFloat(), height - OUTLINE.dpF) {
            for (i in ghosts.indices) painter.drawGhost(this, ghosts[i], ghostColor, GHOST_WIDTH, CORNER)
        }
        for (k in drawOrder.indices) {
            val i = drawOrder[k]
            val p = progress.getOrElse(i) { 1f }
            if (p <= 0f) continue
            if (p >= 1f) {
                painter.drawLine(canvas, routes[i], lineOf(i), ROUTE_WIDTH, CORNER)
            } else {
                segment.reset()
                measure.setPath(routes[i], false)
                measure.getSegment(0f, lengths[i] * p, segment, true)
                painter.drawLine(canvas, segment, lineOf(i), ROUTE_WIDTH, CORNER)
            }
        }
        for (i in stops.indices) {
            val s = stopScale.getOrElse(i) { 1f }
            if (s <= 0f) continue
            val (x, y) = stops[i]
            painter.drawStop(canvas, x, y, lineOf(i), s, filled = false, radius = STOP_R, ringWidth = STOP_RING)
        }
        painter.drawOrigin(canvas, originX, originY, radius = ORIGIN_R, dotRadius = ORIGIN_DOT)
    }

    /** The family of the [i]th label: the column lists all six in [FamilyLine] order. */
    private fun lineOf(i: Int): FamilyLine? =
        if (stops.size == FamilyLine.entries.size) FamilyLine.entries[i] else null

    // ---------------------------------------------------------------- draw-in

    /** The first frame of the intro: only "You" shows. Call before the screen is visible, then [play]. */
    fun prepare() {
        stopAll()
        progress = FloatArray(labels.size)
        stopScale = FloatArray(labels.size)
        arrived = BooleanArray(labels.size)
        labels.forEach { it.alpha = 0f }
        invalidate()
    }

    /**
     * Routes draw out one after another; each stop pops and its label fades in as its line arrives.
     * [finish] completes everything at once (any touch on the screen, or motion turned off).
     */
    fun play(startDelay: Long = 0) {
        if (!context.motionEnabled()) return finish()
        prepare()
        repeat(labels.size) { i ->
            animators += ValueAnimator.ofFloat(0f, 1f).apply {
                this.startDelay = startDelay + i * Motion.ROUTE_STAGGER
                duration = Motion.ROUTE_DRAW
                interpolator = Motion.EMPHASIZED_DECELERATE
                addUpdateListener {
                    val drawn = it.animatedValue as Float
                    progress[i] = drawn
                    // The curve's tail is too slow to see, so the stop pops once the line looks done.
                    if (drawn >= ARRIVE_AT) arrive(i)
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        progress[i] = 1f
                        arrive(i)
                        invalidate()
                    }
                })
                start()
            }
        }
        invalidate()
    }

    /** Shows the finished map at once. */
    fun finish() {
        stopAll()
        progress = FloatArray(labels.size) { 1f }
        stopScale = FloatArray(labels.size) { 1f }
        arrived = BooleanArray(labels.size) { true }
        labels.forEach { it.animate().cancel(); it.alpha = 1f }
        invalidate()
    }

    /** Route [i] has reached its stop: the stop pops and the label fades in. Once per intro. */
    private fun arrive(i: Int) {
        if (i !in arrived.indices || arrived[i]) return
        arrived[i] = true
        labels.getOrNull(i)?.animate()?.alpha(1f)?.setDuration(Motion.EFFECT)?.setInterpolator(Motion.STANDARD)?.start()
        val holder = FloatValueHolder(STOP_POP_FROM)
        springs += SpringAnimation(holder).apply {
            spring = SpringForce(1f).setStiffness(Motion.POP.stiffness).setDampingRatio(Motion.POP.damping)
            // A bare value is treated as pixels and would count as settled within 0.75 of 1, snapping without a pop.
            setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE)
            addUpdateListener { _, value, _ -> if (i in stopScale.indices) { stopScale[i] = value; invalidate() } }
            start()
        }
    }

    private fun stopAll() {
        animators.toList().forEach { it.removeAllListeners(); it.cancel() }
        animators.clear()
        springs.toList().forEach { it.cancel() }
        springs.clear()
    }

    override fun onDetachedFromWindow() {
        stopAll()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val COLUMN_SHARE = 0.56f
        /** The column may widen to this share for a long word; past it the routes would have no room to bend. */
        const val MAX_COLUMN_SHARE = 0.66f
        const val TRUNK_SHARE = 0.16f
        const val GAP_SHARE = 0.08f
        /** A ghost line sits this far from the card edge towards the nearest stop. */
        const val GHOST_BAND = 0.4f
        // Sizes in dp
        const val MAX_GAP = 14f
        const val MIN_LEG = 14f
        const val STOP_X = 9f
        const val STOP_R = 7f
        const val STOP_RING = 3f
        const val ROUTE_WIDTH = 4f
        const val GHOST_WIDTH = 6f
        const val ORIGIN_R = 10f
        const val ORIGIN_DOT = 4f
        const val YOU_GAP = 6f
        const val CAPTION_CLEAR = 8f
        const val CORNER = 10f
        /** The card outline's width in bg_route_card. */
        const val OUTLINE = 1f
        const val STOP_POP_FROM = 0.4f
        /** How much of a line is drawn when its stop pops: about 65% of ROUTE_DRAW on EMPHASIZED_DECELERATE. */
        const val ARRIVE_AT = 0.98f
    }
}
