package ke.ac.strathmore.pathfinder.ui.journey

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.ui.FamilyLine
import ke.ac.strathmore.pathfinder.ui.RoutePainter
import kotlin.math.roundToInt

/** What the chart is asked to show: the lines drawn up to [lines], and the stops at [stops], both counted in runs. */
internal data class ChartView(val lines: Float, val stops: Float, val marked: Boolean)

/** What a touch or TalkBack does with the chart. */
internal class ChartActions(
    /** A tap on a run: highlight it and bring the timeline to it. */
    val onOpen: (Int) -> Unit,
    /** TalkBack's swipe up or down moved the chart to another run. */
    val onMove: (Int) -> Unit
)

/**
 * One line per family over the runs, each in its colour and ending in its stop shape, drawn by the same [RoutePainter]
 * as the Matches route. The whole chart is one touch target: a tap picks the closest run. For TalkBack it is one
 * control that steps through the runs and reads each one's scores.
 */
@Composable
internal fun JourneyChart(
    history: JourneyHistory, shown: Int, view: () -> ChartView, text: ChartText, actions: ChartActions,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val painter = remember(context, LocalConfiguration.current) { RoutePainter(context) }
    val density = LocalDensity.current
    val labels = rememberAxisLabels(history, text)
    val line = MaterialTheme.colorScheme.outlineVariant
    val marker = MaterialTheme.colorScheme.onSurfaceVariant
    val latestActions by rememberUpdatedState(actions)
    val description = text.spokenRun(history, shown)
    val name = stringResource(R.string.journey_chart_desc)
    val openLabel = stringResource(R.string.journey_chart_open)
    val last = history.runs.lastIndex
    Canvas(
        modifier
            .fillMaxWidth()
            .height(PLOT_HEIGHT + with(density) { labels.height.toDp() })
            .pointerInput(history, labels) {
                val scale = labels.scale(history, size.width, size.height, this)
                detectTapGestures { latestActions.onOpen(scale.runAt(it.x)) }
            }
            .semantics {
                contentDescription = name
                stateDescription = description
                onClick(openLabel) { latestActions.onOpen(shown); true }
                if (last > 0) {
                    progressBarRangeInfo = ProgressBarRangeInfo(shown.toFloat(), 0f..last.toFloat(), last - 1)
                    setProgress { target ->
                        val run = target.roundToInt().coerceIn(0, last)
                        (run != shown).also { if (it) latestActions.onMove(run) }
                    }
                }
            }
    ) {
        val scale = labels.scale(history, size.width.toInt(), size.height.toInt(), this)
        drawAxis(scale, labels, line)
        val now = view()
        if (now.marked) drawMarker(scale.x(now.stops), scale, marker)
        drawIntoCanvas { ChartInk(it.nativeCanvas, painter, scale, history).draw(now) }
    }
}

/** A family's stop on its own, for the legend. */
@Composable
internal fun StopGlyph(label: String, leads: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val painter = remember(context, LocalConfiguration.current) { RoutePainter(context) }
    Canvas(modifier.size(GLYPH)) {
        drawIntoCanvas {
            painter.drawStop(
                it.nativeCanvas, center.x, center.y, FamilyLine.of(label), 1f, leads, GLYPH_RADIUS, GLYPH_RING
            )
        }
    }
}

/** The axis text, measured once: the score at each step of the grid, and the first and last run's dates. */
private class AxisLabels(val scores: List<Pair<Int, TextLayoutResult>>, val dates: List<TextLayoutResult>) {
    private val gutter = scores.maxOf { it.second.size.width }
    val height = dates.maxOf { it.size.height } + scores.maxOf { it.second.size.height } / 2

    fun scale(history: JourneyHistory, width: Int, fullHeight: Int, density: Density): ChartScale = with(density) {
        // Half a score label above the top line and a stop's glow at the end of the lines.
        val top = maxOf(scores.maxOf { it.second.size.height } / 2f, EDGE.toPx())
        ChartScale(
            history.runs.size, scores.last().first,
            left = gutter + AXIS_GAP.toPx() + EDGE.toPx(), top = top, right = width - EDGE.toPx(),
            bottom = fullHeight - dates.maxOf { it.size.height } - DATE_GAP.toPx()
        )
    }
}

@Composable
private fun rememberAxisLabels(history: JourneyHistory, text: ChartText): AxisLabels {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    return remember(history, text, style, measurer, LocalDensity.current) {
        val dates = listOf(history.runs.first(), history.runs.last()).map { text.axisDate(it.createdAt) }.distinct()
        AxisLabels(
            (0..axisTop(history) step SCORE_STEP).map { it to measurer.measure(text.percent(it), style, maxLines = 1) },
            dates.map { measurer.measure(it, style, maxLines = 1) }
        )
    }
}

private fun DrawScope.drawAxis(scale: ChartScale, labels: AxisLabels, color: Color) {
    val start = scale.left - EDGE.toPx()
    labels.scores.forEach { (score, label) ->
        val y = scale.y(score.toFloat())
        drawLine(color, Offset(start, y), Offset(size.width, y), 1.dp.toPx())
        drawText(label, topLeft = Offset(start - AXIS_GAP.toPx() - label.size.width, y - label.size.height / 2f))
    }
    val y = scale.bottom + DATE_GAP.toPx()
    val end = labels.dates.last()
    if (labels.dates.size == 1) {
        // One run, or every run on one day.
        val middle = (scale.left + scale.right - end.size.width) / 2f
        drawText(end, topLeft = Offset(middle, y))
        return
    }
    val first = labels.dates.first()
    val endLeft = size.width - end.size.width
    drawText(end, topLeft = Offset(endLeft, y))
    // At the largest text both may not fit; the last run is the one the sentence ends on.
    if (start + first.size.width + EDGE.toPx() <= endLeft) drawText(first, topLeft = Offset(start, y))
}

private fun DrawScope.drawMarker(x: Float, scale: ChartScale, color: Color) {
    val dash = DASH.toPx()
    drawLine(
        color, Offset(x, scale.top), Offset(x, scale.bottom), MARKER.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))
    )
}

/** Draws the families' lines and stops for one frame. */
private class ChartInk(
    private val canvas: AndroidCanvas, private val painter: RoutePainter,
    private val scale: ChartScale, private val history: JourneyHistory
) {
    private val path = AndroidPath()

    fun draw(view: ChartView) {
        val reached = history.runs[history.runReached(view.stops)]
        // The weakest first, so where lines and stops meet the closest match is on top.
        val order = history.families.sortedBy { reached.scores[it] ?: -1 }
        order.forEach { drawLines(it, view.lines, leads = it == reached.top) }
        order.forEach { label ->
            val at = history.stopAt(label, view.stops) ?: return@forEach
            painter.drawStop(
                canvas, scale.x(at.first), scale.y(at.second), FamilyLine.of(label), 1f, filled = label == reached.top
            )
        }
    }

    private fun drawLines(label: String, position: Float, leads: Boolean) {
        val family = FamilyLine.of(label)
        history.linePieces(label, position).forEach { piece ->
            if (piece.points.size == 1) {
                // A run on its own between two changes of model has no line, so it keeps a small stop.
                val (x, y) = piece.points.single()
                painter.drawStop(canvas, scale.x(x), scale.y(y), family, 1f, false, LONE_RADIUS, LONE_RING)
                return@forEach
            }
            path.rewind()
            piece.points.forEachIndexed { i, (x, y) ->
                if (i == 0) path.moveTo(scale.x(x), scale.y(y)) else path.lineTo(scale.x(x), scale.y(y))
            }
            painter.drawLine(canvas, path, family, if (leads) LEAD_WEIGHT else LINE_WEIGHT, cornerDp = 0f)
        }
    }
}

private val PLOT_HEIGHT = 180.dp
/** Between the score labels and the grid. */
private val AXIS_GAP = 6.dp
/** Room for a stop at the first and last run. */
private val EDGE = 10.dp
private val DATE_GAP = 12.dp
private val DASH = 4.dp
private val MARKER = 1.5.dp
private val GLYPH = 22.dp
private const val GLYPH_RADIUS = 6f
private const val GLYPH_RING = 2.5f
private const val LEAD_WEIGHT = 4f
private const val LINE_WEIGHT = 3f
private const val LONE_RADIUS = 4f
private const val LONE_RING = 2f
