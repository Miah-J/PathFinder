package ke.ac.strathmore.pathfinder.ui

/*
 * The Matches card to family screen container transform and its predictive back, decided without views.
 */

/** How much of the thumb's vertical travel the shrunk screen follows. */
private const val BACK_FOLLOW_Y = 0.1f

/**
 * Where the family screen sits while a predictive back gesture is under way: shrunk toward [Motion.BACK_SCALE], moved
 * away from the edge the thumb started at until its far side is [edgeMargin] from the screen's edge, nudged by a tenth
 * of the thumb's vertical travel [dy] (never more than [edgeMargin]), with corners rounding up to [maxRadius].
 */
internal data class BackPose(
    val scale: Float,
    val translationX: Float,
    val translationY: Float,
    val cornerRadius: Float,
)

internal fun backPose(
    progress: Float,
    fromLeft: Boolean,
    width: Int,
    dy: Float,
    edgeMargin: Float,
    maxRadius: Float,
): BackPose {
    val p = progress.coerceIn(0f, 1f)
    val scale = 1f - (1f - Motion.BACK_SCALE) * p
    val fullShift = (width - width * Motion.BACK_SCALE) / 2f - edgeMargin
    val x = fullShift.coerceAtLeast(0f) * p * if (fromLeft) 1f else -1f
    val y = (dy * BACK_FOLLOW_Y).coerceIn(-edgeMargin, edgeMargin) * p
    return BackPose(scale, x, y, maxRadius * p)
}

/**
 * The card-to-screen container transform runs only when it is switched on ([flag], R.bool.pf_container_transform),
 * animations are on, the family was opened from a Matches card, and the screen is new (rebuilt after process death,
 * there is no card to grow from).
 */
internal fun useContainerTransform(flag: Boolean, motion: Boolean, fromMatches: Boolean, restored: Boolean): Boolean =
    flag && motion && fromMatches && !restored

/** The shared transition name of a family's Matches card and of the family screen showing it. */
internal fun familyTransitionName(label: String): String = "family_$label"
