package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withTranslation
import ke.ac.strathmore.pathfinder.R

/**
 * The one place that draws route lines and stops: Welcome's map ([RouteMapView]) and the Matches route
 * ([RouteDecoration]) both draw through it.
 *
 * [draft4] picks the look. Off (the study build, `R.bool.pf_draft4` false in main) it draws Draft 3 exactly as the
 * views drew it before: accent lines, round stops, the haloed Matches stops sized by strength. On (the play build) it
 * draws Draft 4: each family's line in its own colour with a casing under it, stops in the family's shape, a neutral
 * trunk, the closest stop filled with a glow, and "You" as a ringed node with a glow (Draft 4 README, "Family lines"
 * and "Type, shape and depth").
 *
 * Sizes are in dp. Nothing here allocates per frame: paths and shaders are built once and reused.
 */
class RoutePainter(
    context: Context,
    val draft4: Boolean = context.resources.getBoolean(R.bool.pf_draft4)
) {
    private val density = context.resources.displayMetrics.density
    private val res = context

    private val accent = color(R.color.pf_accent)
    private val mid = color(R.color.pf_mid)
    private val soft = color(R.color.pf_soft)
    private val ink = color(R.color.pf_ink)
    private val bg = color(R.color.pf_bg)
    private val surface = color(R.color.pf_surface)
    private val trunk = color(R.color.pf_trunk)
    private val casing = color(R.color.pf_casing)
    private val lineColors = IntArray(FamilyLine.entries.size) { color(FamilyLine.entries[it].color) }

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shapePath = Path()
    private val corners = HashMap<Float, CornerPathEffect>()

    /** A unit-radius glow per family (and one for "You"), scaled into place, so a pop never builds a new shader. */
    private val glows = Array(FamilyLine.entries.size + 1) { i ->
        val c = if (i < lineColors.size) lineColors[i] else accent
        val alpha = if (i < lineColors.size) LINE_GLOW_ALPHA else YOU_GLOW_ALPHA
        RadialGradient(
            0f, 0f, 1f, ColorUtils.setAlphaComponent(c, (alpha * OPAQUE).toInt()),
            ColorUtils.setAlphaComponent(c, 0), Shader.TileMode.CLAMP
        )
    }

    /** A family's line colour in the current theme. */
    fun colorOf(line: FamilyLine): Int = lineColors[line.ordinal]

    // ------------------------------------------------------------------ lines

    /**
     * A route along [path], [weight] dp wide with round ends and joins, rounded at corners by [cornerDp]. In Draft 4 a
     * [line] draws in its family's colour over a casing 2dp wider on each side; with no line it is the neutral trunk.
     * In Draft 3 every line is the accent, uncased.
     */
    fun drawLine(canvas: Canvas, path: Path, line: FamilyLine?, weight: Float, cornerDp: Float = 0f) {
        roundStroke(cornerDp)
        if (draft4 && line != null) {
            stroke.color = casing
            stroke.strokeWidth = (weight + CASING * 2) * density
            canvas.drawPath(path, stroke)
        }
        stroke.color = when {
            !draft4 -> accent
            line != null -> colorOf(line)
            else -> trunk
        }
        stroke.strokeWidth = weight * density
        canvas.drawPath(path, stroke)
    }

    /** A faint line of the wider network (Welcome's ghost lines), in [color]. */
    fun drawGhost(canvas: Canvas, path: Path, color: Int, weight: Float, cornerDp: Float) {
        roundStroke(cornerDp)
        stroke.color = color
        stroke.strokeWidth = weight * density
        canvas.drawPath(path, stroke)
    }

    /**
     * A straight stretch of the Matches route, square-ended, [weight] dp wide, in [color]. Used for the Draft 3 track,
     * trunk and spurs, and the Draft 4 track.
     */
    fun drawStraight(canvas: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, color: Int, weight: Float) {
        stroke.pathEffect = null
        stroke.strokeCap = Paint.Cap.BUTT
        stroke.strokeJoin = Paint.Join.MITER
        stroke.color = color
        stroke.strokeWidth = weight * density
        canvas.drawLine(x0, y0, x1, y1, stroke)
    }

    private fun roundStroke(cornerDp: Float) {
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        stroke.pathEffect =
            if (cornerDp > 0f) corners.getOrPut(cornerDp) { CornerPathEffect(cornerDp * density) } else null
    }

    // ------------------------------------------------------------------ stops

    /**
     * A stop of radius [radius] dp at ([x], [y]), times [scale] (a pop or a grow). In Draft 4 it takes the family's
     * shape and colour, filled solid and glowing when [filled] (the closest family); with no line it is an accent
     * circle. In Draft 3 it is a surface disc with an accent ring.
     */
    fun drawStop(
        canvas: Canvas, x: Float, y: Float, line: FamilyLine?, scale: Float, filled: Boolean,
        radius: Float = STOP_RADIUS, ringWidth: Float = STOP_RING
    ) {
        if (scale <= 0f) return
        val r = radius * density * scale
        if (!draft4) {
            fill.color = surface
            canvas.drawCircle(x, y, r, fill)
            stroke.pathEffect = null
            stroke.strokeCap = Paint.Cap.ROUND
            stroke.strokeJoin = Paint.Join.ROUND
            stroke.color = accent
            stroke.strokeWidth = ringWidth * density
            canvas.drawCircle(x, y, r, stroke)
            return
        }
        val c = line?.let(::colorOf) ?: accent
        if (filled && line != null) drawGlow(canvas, x, y, r * GLOW_SPREAD, line.ordinal)
        outlinePath(line?.shape ?: StopShape.CIRCLE, x, y, r)
        fill.color = if (filled) c else surface
        canvas.drawPath(shapePath, fill)
        stroke.pathEffect = null
        stroke.strokeJoin = Paint.Join.ROUND
        stroke.color = c
        stroke.strokeWidth = ringWidth * density * scale
        canvas.drawPath(shapePath, stroke)
    }

    /**
     * Where the student starts. Draft 3: an ink disc of [radius] dp with a surface dot of [dotRadius] dp. Draft 4: a
     * surface disc ringed in ink with an ink dot, in a soft accent glow.
     */
    fun drawOrigin(
        canvas: Canvas, x: Float, y: Float, scale: Float = 1f,
        radius: Float = ORIGIN_RADIUS, dotRadius: Float = ORIGIN_DOT
    ) {
        if (scale <= 0f) return
        val r = radius * density * scale
        if (!draft4) {
            fill.color = ink
            canvas.drawCircle(x, y, r, fill)
            fill.color = surface
            canvas.drawCircle(x, y, dotRadius * density * scale, fill)
            return
        }
        drawGlow(canvas, x, y, r * YOU_GLOW_SPREAD, glows.size - 1)
        fill.color = surface
        canvas.drawCircle(x, y, r, fill)
        stroke.pathEffect = null
        stroke.color = ink
        stroke.strokeWidth = YOU_RING * density * scale
        canvas.drawCircle(x, y, r - stroke.strokeWidth / 2f, stroke)
        fill.color = ink
        canvas.drawCircle(x, y, r * YOU_DOT_SHARE, fill)
    }

    private fun drawGlow(canvas: Canvas, x: Float, y: Float, radius: Float, index: Int) {
        glow.shader = glows[index]
        canvas.withTranslation(x, y) {
            scale(radius, radius)
            drawCircle(0f, 0f, 1f, glow)
        }
    }

    /**
     * A pager marker (Career family): [shape] of radius [radius] dp at ([x], [y]), filled with [fillColor] and ringed
     * in [ringColor] [ringWidth] dp wide. The same outline as a stop, in colours the caller picks for the hero's fill.
     */
    fun drawMarker(
        canvas: Canvas,
        x: Float,
        y: Float,
        shape: StopShape,
        radius: Float,
        fillColor: Int,
        ringColor: Int,
        ringWidth: Float,
    ) {
        outlinePath(shape, x, y, radius * density)
        fill.color = fillColor
        canvas.drawPath(shapePath, fill)
        stroke.pathEffect = null
        stroke.strokeJoin = Paint.Join.ROUND
        stroke.color = ringColor
        stroke.strokeWidth = ringWidth * density
        canvas.drawPath(shapePath, stroke)
    }

    /** A stop two lines share (Compare's double line): a surface disc ringed in ink, in neither family's colour. */
    fun drawInterchange(canvas: Canvas, x: Float, y: Float) =
        drawMarker(canvas, x, y, StopShape.CIRCLE, STOP_RADIUS, surface, ink, INTERCHANGE_RING)

    private fun outlinePath(shape: StopShape, x: Float, y: Float, r: Float) {
        shapePath.rewind()
        when (val o = StopGeometry.outline(shape, x, y, r)) {
            is StopOutline.Circle -> shapePath.addCircle(o.cx, o.cy, o.r, Path.Direction.CW)
            is StopOutline.RoundRect ->
                shapePath.addRoundRect(o.left, o.top, o.right, o.bottom, o.radius, o.radius, Path.Direction.CW)
            is StopOutline.Polygon -> {
                val p = o.points
                shapePath.moveTo(p[0], p[1])
                var i = 2
                while (i < p.size) { shapePath.lineTo(p[i], p[i + 1]); i += 2 }
                shapePath.close()
            }
        }
    }

    // ------------------------------------------------------------------ the Draft 3 Matches stops

    /**
     * A Draft 3 Matches stop: a halo of the screen colour [outer] dp across, so the lines pass behind it, then a
     * surface disc [inner] dp across with a ring of [ringWidth] dp in [ringColor]. Exactly what RouteDecoration drew
     * before the painter existed (U8 in the UI plan).
     */
    fun drawHaloStop(
        canvas: Canvas, x: Float, y: Float, outer: Float, inner: Float, ringWidth: Float, ringColor: Int, scale: Float
    ) {
        val unit = density * scale
        fill.color = bg
        canvas.drawCircle(x, y, outer / 2f * unit, fill)
        fill.color = surface
        canvas.drawCircle(x, y, inner / 2f * unit, fill)
        stroke.pathEffect = null
        stroke.color = ringColor
        stroke.strokeWidth = ringWidth * unit
        canvas.drawCircle(x, y, (inner - ringWidth) / 2f * unit, stroke)
    }

    /** "You" on the Draft 3 Matches route: a halo, an ink disc [inner] dp across and a surface dot. */
    fun drawHaloOrigin(canvas: Canvas, x: Float, y: Float, outer: Float, inner: Float, dot: Float, scale: Float) {
        val unit = density * scale
        fill.color = bg
        canvas.drawCircle(x, y, outer / 2f * unit, fill)
        fill.color = ink
        canvas.drawCircle(x, y, inner / 2f * unit, fill)
        fill.color = surface
        canvas.drawCircle(x, y, dot / 2f * unit, fill)
    }

    /** A stop while matching runs: the halo and a pale disc, the same in both drafts. */
    fun drawSkeletonStop(canvas: Canvas, x: Float, y: Float, outer: Float, inner: Float) {
        fill.color = bg
        canvas.drawCircle(x, y, outer / 2f * density, fill)
        fill.color = soft
        canvas.drawCircle(x, y, inner / 2f * density, fill)
    }

    /** The colours the Draft 3 Matches route uses: [accent] for strong stops and the trunk, [mid] for weak ones. */
    val draft3Accent get() = accent
    val draft3Mid get() = mid
    val softColor get() = soft

    private fun color(id: Int) = res.getColor(id)

    companion object {
        /** Draft 4 stop: one size everywhere (README, "Family lines"); the closest is a little larger and filled. */
        const val STOP_RADIUS = 7f
        const val STOP_RING = 3f
        const val INTERCHANGE_RING = 2.5f
        const val ORIGIN_RADIUS = 10f
        const val ORIGIN_DOT = 4f
        /** Casing on each side of a Draft 4 line. */
        const val CASING = 2f
        const val GLOW_SPREAD = 2.4f
        const val LINE_GLOW_ALPHA = 0.42f
        const val YOU_GLOW_SPREAD = 2.6f
        const val YOU_GLOW_ALPHA = 0.35f
        const val YOU_RING = 3.5f
        const val YOU_DOT_SHARE = 0.42f
        /** Full alpha for [ColorUtils.setAlphaComponent]. */
        private const val OPAQUE = 255
    }
}
