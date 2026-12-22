package ke.ac.strathmore.pathfinder.ui

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import ke.ac.strathmore.pathfinder.R
import kotlin.math.cos
import kotlin.math.sin

/**
 * The outline of a family's stop. Shape repeats what the line's colour says, for anyone who can't tell colours
 * apart.
 */
enum class StopShape { CIRCLE, DIAMOND, SQUARE, ROUNDED_SQUARE, CAPSULE, HEXAGON, TRIANGLE }

/**
 * One line per career family (Draft 4): a colour, a stop shape and an icon. Colour says which family, never how strong
 * the match is, and is used only for route lines, stop rings and small markers, never for text.
 *
 * Declared in the order the families are listed on Welcome (alphabetical by display name).
 *
 * The shapes are taste calls (Draft 4 README, "Taste calls"): change one here. Mobile uses the capsule the artboards
 * draw; the rounded square ([StopShape.ROUNDED_SQUARE]) read too close to DevOps's square at small stop sizes.
 *
 * @param label the model's class label, as in careers.json and the API's `career` field.
 */
enum class FamilyLine(
    val label: String,
    @ColorRes val color: Int,
    val shape: StopShape,
    @DrawableRes val icon: Int,
    /** The short name under its stop on the Skills live strip: "Data & AI", "DevOps", "Game". */
    @StringRes val shortName: Int
) {
    DATA(
        "Data/AI", R.color.pf_family_line_data, StopShape.DIAMOND, R.drawable.ic_family_data,
        R.string.family_short_data
    ),
    DEVOPS(
        "DevOps/Cloud", R.color.pf_family_line_devops, StopShape.SQUARE, R.drawable.ic_family_devops,
        R.string.family_short_devops
    ),
    GAME(
        "Game/Graphics", R.color.pf_family_line_game, StopShape.TRIANGLE, R.drawable.ic_family_game,
        R.string.family_short_game
    ),
    MOBILE(
        "Mobile Developer", R.color.pf_family_line_mobile, StopShape.CAPSULE, R.drawable.ic_family_mobile,
        R.string.family_short_mobile
    ),
    SYSTEMS(
        "Systems/Embedded", R.color.pf_family_line_systems, StopShape.HEXAGON, R.drawable.ic_family_systems,
        R.string.family_short_systems
    ),
    WEB(
        "Web Developer", R.color.pf_family_line_web, StopShape.CIRCLE, R.drawable.ic_family_web,
        R.string.family_short_web
    );

    companion object {
        /** The line for a model label, or null for a label this build doesn't know (a newer model's family). */
        fun of(label: String): FamilyLine? = entries.firstOrNull { it.label == label }
    }
}

/** A stop's outline in screen coordinates, free of Android so JVM tests can pin it. */
sealed interface StopOutline {
    data class Circle(val cx: Float, val cy: Float, val r: Float) : StopOutline
    data class RoundRect(
        val left: Float, val top: Float, val right: Float, val bottom: Float, val radius: Float
    ) : StopOutline
    /** Corner points as x0, y0, x1, y1, ... in drawing order; the outline closes back to the first point. */
    class Polygon(val points: FloatArray) : StopOutline
}

/**
 * The geometry of each [StopShape], from the Draft 4 kit (`docs/design-reference/draft4/_build/kit.py`, `stop`). [r] is
 * the radius of the circle the shape stands in for, so every shape reads as the same size.
 */
object StopGeometry {

    fun outline(shape: StopShape, cx: Float, cy: Float, r: Float): StopOutline = when (shape) {
        StopShape.CIRCLE -> StopOutline.Circle(cx, cy, r)
        StopShape.DIAMOND -> {
            val d = r * DIAMOND_REACH
            StopOutline.Polygon(floatArrayOf(cx, cy - d, cx + d, cy, cx, cy + d, cx - d, cy))
        }
        StopShape.SQUARE -> square(cx, cy, r, corner = SQUARE_CORNER)
        StopShape.ROUNDED_SQUARE -> square(cx, cy, r, corner = ROUNDED_CORNER)
        StopShape.CAPSULE -> {
            val w = r * CAPSULE_WIDTH
            val h = r * CAPSULE_HEIGHT
            StopOutline.RoundRect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f, w / 2f)
        }
        StopShape.HEXAGON -> regular(cx, cy, r * HEXAGON_REACH, sides = HEXAGON_SIDES)
        // Pointing up, nudged down so it sits optically centred on the line.
        StopShape.TRIANGLE -> regular(cx, cy + TRIANGLE_DROP * r, r * TRIANGLE_REACH, sides = TRIANGLE_SIDES)
    }

    private fun square(cx: Float, cy: Float, r: Float, corner: Float): StopOutline {
        val a = r * SQUARE_HALF
        return StopOutline.RoundRect(cx - a, cy - a, cx + a, cy + a, r * corner)
    }

    /** A regular polygon of [sides] corners on a circle of [radius], the first corner straight up. */
    private fun regular(cx: Float, cy: Float, radius: Float, sides: Int): StopOutline {
        val points = FloatArray(sides * 2)
        repeat(sides) { i ->
            val rad = Math.toRadians(STRAIGHT_UP + FULL_TURN * i / sides)
            points[2 * i] = cx + radius * cos(rad).toFloat()
            points[2 * i + 1] = cy + radius * sin(rad).toFloat()
        }
        return StopOutline.Polygon(points)
    }

    // Sizes as multiples of r, so every shape covers about the same area as a circle of radius r (kit.py, `stop`).
    private const val DIAMOND_REACH = 1.28f
    private const val SQUARE_HALF = 0.9f
    private const val SQUARE_CORNER = 0.12f
    private const val ROUNDED_CORNER = 0.45f
    private const val CAPSULE_WIDTH = 1.15f
    private const val CAPSULE_HEIGHT = 2.1f
    private const val HEXAGON_REACH = 1.1f
    private const val TRIANGLE_REACH = 1.32f
    /** How far the triangle sits below centre, so it looks centred on the line. */
    private const val TRIANGLE_DROP = 0.18f
    private const val HEXAGON_SIDES = 6
    private const val TRIANGLE_SIDES = 3
    /** Angles in degrees, clockwise from three o'clock on screen, where y grows downwards. */
    private const val STRAIGHT_UP = -90.0
    private const val FULL_TURN = 360.0
}
