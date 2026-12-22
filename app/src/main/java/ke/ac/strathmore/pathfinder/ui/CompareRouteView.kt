package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StyleRes
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.widget.TextViewCompat
import ke.ac.strathmore.pathfinder.R

/**
 * One branch as drawn: the [line], the labels of the skills it alone rewards and of its gains,
 * and what stands at its end.
 */
internal class CompareBranch(
    val line: FamilyLine?,
    val own: List<String>,
    val gains: List<CompareGain>,
    val name: CharSequence,
    val score: CharSequence,
    /** False when [score] is a sentence (a saved score, or none), which is set as text rather than as a number. */
    val scoreIsNumber: Boolean,
)

/**
 * Two routes from "You" to two families. Skills that help both sit on a shared stretch, drawn as a double line; then
 * each route carries its own: filled stops for skills the student has, hollow ones for the gains, and a larger stop
 * at the end with the family's name and score.
 *
 * The branches stand side by side. Where their labels would not fit (large text, a long word on a narrow phone) they
 * run one under the other ([stackBranches]) with every label at full width. The labels are real text laid out first;
 * the routes follow them. RoutePainter draws everything. TalkBack reads the view as one item, so the labels are
 * hidden from it; CompareFragment writes the description.
 */
class CompareRouteView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : ViewGroup(context, attrs) {

    private val painter = RoutePainter(context)
    private val segment = Path()
    private val tip = FloatArray(2)
    private var layout: CompareRouteLayout? = null
    private var stacked: Boolean? = null
    private var animator: ValueAnimator? = null

    init {
        setWillNotDraw(false)
        clipChildren = false
    }

    /** Shows the two branches. With [draw] the lines draw themselves from "You"; otherwise they are simply there. */
    internal fun show(
        youText: String, sharedTexts: List<String>, first: CompareBranch, second: CompareBranch, draw: Boolean
    ) {
        animator?.cancel()
        removeAllViews()
        stacked = null
        val routes = listOf(first, second).map { branch ->
            CompareRoute(
                branch,
                List(branch.own.size + branch.gains.size) { label("", R.style.PF_Small) },
                name = label(branch.name, R.style.PF_Small, semibold = true),
                score = label(branch.score, if (branch.scoreIsNumber) R.style.PF_Number else R.style.PF_Small)
            )
        }
        val you = label(youText, R.style.PF_Small, semibold = true)
        layout = CompareRouteLayout(you, sharedTexts.map { label(it, R.style.PF_Small) }, routes)
        if (draw && context.motionEnabled()) startDraw(routes)
    }

    private fun label(text: CharSequence, @StyleRes style: Int, semibold: Boolean = false): AppCompatTextView {
        val view = AppCompatTextView(context)
        TextViewCompat.setTextAppearance(view, style)
        if (semibold) view.typeface = ResourcesCompat.getFont(context, R.font.dm_sans_semibold)
        view.setTextColor(context.getColor(R.color.pf_ink))
        if (style == R.style.PF_Number) view.textSize = END_SCORE_SP
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        view.text = text
        addView(view)
        return view
    }

    // ---------------------------------------------------------------- layout

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val layout = layout
        if (layout == null) {
            setMeasuredDimension(width, 0)
            return
        }
        val stack = layout.needsStacking(width, context.fontScale)
        if (stack != stacked) {
            stacked = stack
            layout.routes.forEachIndexed { i, route -> fill(route, mirrored = i == 1 && !stack) }
        }
        setMeasuredDimension(width, resolveSize(layout.place(width, stack), heightMeasureSpec))
    }

    /** Writes the branch's labels. [mirrored] puts the gain first and the text against the line on the right. */
    private fun fill(route: CompareRoute, mirrored: Boolean) {
        val branch = route.branch
        val texts = branch.own + branch.gains.map { gainText(context, it, mirrored) }
        val side = if (mirrored) Gravity.END else Gravity.START
        route.labels.forEachIndexed { i, view ->
            view.text = texts[i]
            view.gravity = side
        }
        route.name.gravity = side
        route.score.gravity = side
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        layout?.places?.forEach { (view, at) ->
            view.layout(at.first, at.second, at.first + view.measuredWidth, at.second + view.measuredHeight)
        }
        invalidate()
    }

    // ---------------------------------------------------------------- drawing

    /** Both lines draw out from "You", the second setting off a little later. */
    private fun startDraw(routes: List<CompareRoute>) {
        routes.forEach { it.drawn = 0f }
        val total = Motion.ROUTE_DRAW + Motion.ROUTE_STAGGER
        animator = ValueAnimator.ofFloat(0f, total.toFloat()).apply {
            duration = total
            interpolator = null
            addUpdateListener {
                val now = it.animatedValue as Float
                routes.forEachIndexed { i, route ->
                    val part = ((now - i * Motion.ROUTE_STAGGER) / Motion.ROUTE_DRAW).coerceIn(0f, 1f)
                    route.drawn = Motion.EMPHASIZED_DECELERATE.getInterpolation(part)
                }
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.end()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val layout = layout ?: return
        val routes = layout.routes
        routes.forEach { route ->
            segment.rewind()
            val length = route.measure.length * route.drawn
            route.measure.getSegment(0f, length, segment, true)
            route.reach = if (route.measure.getPosTan(length, tip, null)) tip[1] else 0f
            if (length > 0f) painter.drawLine(canvas, segment, route.branch.line, LINE_WIDTH)
        }
        val bothReach = routes.minOfOrNull { it.reach } ?: 0f
        layout.sharedStops.forEach { (x, y) -> if (y <= bothReach) painter.drawInterchange(canvas, x, y) }
        routes.forEach { route ->
            route.stops.forEach { stop ->
                if (stop.y <= route.reach + 1f) {
                    painter.drawStop(
                        canvas, stop.x, stop.y, route.branch.line,
                        scale = 1f, filled = stop.filled, radius = stop.radius
                    )
                }
            }
        }
        painter.drawOrigin(canvas, layout.origin.first, layout.origin.second)
    }

    private companion object {
        /** Sizes from the Draft 4 Compare artboard. */
        const val LINE_WIDTH = 5f
        const val END_SCORE_SP = 28f
    }
}

/** "Pandas +11", or "+11 Pandas" when [mirrored] so the points sit away from the line. */
private fun gainText(context: Context, gain: CompareGain, mirrored: Boolean): CharSequence {
    val points = "+${gain.points}"
    val text = SpannableStringBuilder(if (mirrored) "$points ${gain.skill}" else "${gain.skill} $points")
    val at = if (mirrored) 0 else gain.skill.length + 1
    val accent = ForegroundColorSpan(context.getColor(R.color.pf_accent))
    text.setSpan(accent, at, at + points.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return text
}
