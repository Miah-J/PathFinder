package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.graphics.Canvas
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import ke.ac.strathmore.pathfinder.R

/**
 * The Skills live strip (play): the six family stops on one line, each sized by its family's live score, the leader's
 * stop filled and its short name under it (the others go unnamed: colour and shape say which they are). No
 * numbers: numbers belong to a run. Its height never changes, so nothing above or below it moves when a stop
 * grows. Every stop has one spring ([Motion.LIVE]); nothing is allocated while drawing. TalkBack reads the
 * strip's container, not this view.
 */
class LiveRouteStrip @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val painter = RoutePainter(context)
    private val density = resources.displayMetrics.density
    private val trunk = context.getColor(R.color.pf_trunk)
    private val names: Array<String> = FamilyLine.entries.map { context.getString(it.shortName) }.toTypedArray()
    private val label = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, LABEL_SP, resources.displayMetrics)
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.dm_sans_regular)
    }
    private val ink = context.getColor(R.color.pf_ink)
    /** Each name's width, measured once, so a name at either end can be kept inside the view. */
    private val nameWidths = FloatArray(names.size)
    private val sizes = FloatArray(FamilyLine.entries.size) { STRIP_EQUAL_SIZE }
    private val springs = Array(FamilyLine.entries.size) { i ->
        val holder = FloatValueHolder(STRIP_EQUAL_SIZE)
        SpringAnimation(holder).apply {
            spring = SpringForce().setStiffness(Motion.LIVE.stiffness).setDampingRatio(Motion.LIVE.damping)
            setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE)
            addUpdateListener { _, value, _ ->
                sizes[i] = value
                invalidate()
            }
        }
    }
    private var leader: FamilyLine? = null
    private var labelled: FamilyLine? = null
    private val xs = FloatArray(FamilyLine.entries.size)
    private var firstX = 0f
    private var lastX = 0f
    private var stopY = 0f
    private var labelY = 0f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        label.color = ink
        names.forEachIndexed { i, name -> nameWidths[i] = label.measureText(name) }
    }

    /** Shows [state]: each stop springs to its size ([animate] and motion on) or jumps to it. */
    fun show(state: StripState, animate: Boolean) {
        leader = state.leader
        labelled = state.labelled
        val spring = animate && context.motionEnabled()
        state.sizes.forEachIndexed { i, target ->
            if (spring) {
                springs[i].animateToFinalPosition(target)
            } else {
                springs[i].cancel()
                sizes[i] = target
            }
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val fm = label.fontMetrics
        val height = (2 * MAX_RADIUS * density + GAP * density + (fm.descent - fm.ascent)).toInt() +
            paddingTop + paddingBottom
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val n = xs.size
        val column = (w - paddingLeft - paddingRight) / n.toFloat()
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        for (i in 0 until n) {
            val slot = if (rtl) n - 1 - i else i
            xs[i] = paddingLeft + column * (slot + HALF)
        }
        firstX = xs.min()
        lastX = xs.max()
        stopY = paddingTop + MAX_RADIUS * density
        labelY = stopY + MAX_RADIUS * density + GAP * density - label.fontMetrics.ascent
    }

    override fun onDraw(canvas: Canvas) {
        painter.drawStraight(canvas, firstX, stopY, lastX, stopY, trunk, TRUNK_WIDTH)
        for (i in xs.indices) {
            val line = FamilyLine.entries[i]
            val scale = MIN_SCALE + (1f - MIN_SCALE) * sizes[i].coerceIn(0f, 1f)
            painter.drawStop(canvas, xs[i], stopY, line, scale, filled = line == leader, radius = MAX_RADIUS)
        }
        val named = labelled ?: return
        val i = named.ordinal
        // Centred under its stop, nudged in at the ends so "Data & AI" or "Web" never runs off the strip.
        val half = nameWidths[i] / 2f
        val x = xs[i].coerceIn(paddingLeft + half, (width - paddingRight - half).coerceAtLeast(paddingLeft + half))
        canvas.drawText(names[i], x, labelY, label)
    }

    override fun onDetachedFromWindow() {
        springs.forEach { it.cancel() }
        super.onDetachedFromWindow()
    }

    private companion object {
        /** A stop at full size, in dp. */
        const val MAX_RADIUS = 9f
        /** The smallest stop, as a share of the full size. */
        const val MIN_SCALE = 0.4f
        const val TRUNK_WIDTH = 2f
        /** Between a full-size stop and its name, in dp. */
        const val GAP = 4f
        const val LABEL_SP = 13f
        /** A stop sits in the middle of its column. */
        const val HALF = 0.5f
    }
}
