package ke.ac.strathmore.pathfinder.ui

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import ke.ac.strathmore.pathfinder.R
import kotlin.math.cos
import kotlin.math.sin

/** The outline of a family's stop. Shape repeats what the line's colour says, for anyone who can't tell colours apart. */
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
    DATA("Data/AI", R.color.pf_family_line_data, StopShape.DIAMOND, R.drawable.ic_family_data, R.string.family_short_data),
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
    WEB("Web Developer", R.color.pf_family_line_web, StopShape.CIRCLE, R.drawable.ic_family_web, R.string.family_short_web);

    companion object {
        /** The line for a model label, or null for a label this build doesn't know (a newer model's family). */
        fun of(label: String): FamilyLine? = entries.firstOrNull { it.label == label }
    }
}

/** A stop's outline in screen coordinates, free of Android so JVM tests can pin it. */
sealed interface StopOutline {
    data class Circle(val cx: Float, val cy: Float, val r: Float) : StopOutline
    data class RoundRect(val left: Float, val top: Float, val right: Float, val bottom: Float, val radius: Float) : StopOutline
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
            val d = r * 1.28f
            StopOutline.Polygon(floatArrayOf(cx, cy - d, cx + d, cy, cx, cy + d, cx - d, cy))
        }
        StopShape.SQUARE -> square(cx, cy, r, corner = 0.12f)
        StopShape.ROUNDED_SQUARE -> square(cx, cy, r, corner = 0.45f)
        StopShape.CAPSULE -> {
            val w = r * 1.15f
            val h = r * 2.1f
            StopOutline.RoundRect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f, w / 2f)
        }
        StopShape.HEXAGON -> regular(cx, cy, r * 1.1f, intArrayOf(-90, -30, 30, 90, 150, 210))
        // Pointing up, nudged down so it sits optically centred on the line.
        StopShape.TRIANGLE -> regular(cx, cy + 0.18f * r, r * 1.32f, intArrayOf(-90, 30, 150))
    }

    private fun square(cx: Float, cy: Float, r: Float, corner: Float): StopOutline {
        val a = r * 0.9f
        return StopOutline.RoundRect(cx - a, cy - a, cx + a, cy + a, r * corner)
    }

    private fun regular(cx: Float, cy: Float, radius: Float, degrees: IntArray): StopOutline {
        val points = FloatArray(degrees.size * 2)
        degrees.forEachIndexed { i, deg ->
            val rad = Math.toRadians(deg.toDouble())
            points[2 * i] = cx + radius * cos(rad).toFloat()
            points[2 * i + 1] = cy + radius * sin(rad).toFloat()
        }
        return StopOutline.Polygon(points)
    }
}
