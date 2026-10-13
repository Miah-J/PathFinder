package ke.ac.strathmore.pathfinder.ui

/** How a stop on the Matches route is drawn. Size and line weight only ever mean match strength. */
enum class Strength { ORIGIN, TOP, STRONG, WEAK }

/** One stop as laid out on screen: its list position and the y of its centre in the list's coordinates. */
data class Stop(val position: Int, val centerY: Float, val strength: Strength)

/** The arithmetic behind the route, kept free of Android so JVM tests can pin it. */
object RouteGeometry {

    /** A family at or above this score is a strong stop; below it, a weak one. */
    const val STRONG_SCORE = 15

    /**
     * Where the drawn line ends when the reveal is [progress] (0..1) of the way from [originY] to [endY]. Written as a
     * blend so that progress 1 gives exactly [endY]: `originY + (endY - originY)` can land one float step short of it,
     * and the last stop would then count as not reached.
     */
    fun tipY(originY: Float, endY: Float, progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return originY * (1f - p) + endY * p
    }

    /**
     * Positions of the stops the tip passed between two frames, top to bottom. A centre exactly on [previousTip] was
     * already reported last frame, so the range is (previousTip, tip] and every stop is reported once.
     */
    fun newlyReached(previousTip: Float, tip: Float, stops: List<Stop>): List<Int> =
        stops.filter { it.centerY > previousTip && it.centerY <= tip }
            .sortedBy { it.centerY }
            .map { it.position }

    fun strengthFor(score: Int, isTop: Boolean): Strength = when {
        isTop -> Strength.TOP
        score >= STRONG_SCORE -> Strength.STRONG
        else -> Strength.WEAK
    }
}

/**
 * Remembers which stops a reveal has reported, so each stop is reported exactly once even when the layout moves between
 * frames: a scroll mid-reveal, the end of the route coming on screen, or a frame with no rows laid out. A stop the tip
 * jumped past is still reported, late, rather than never.
 */
class ReachTracker {
    private val reported = HashSet<Int>()

    /** Forgets every stop, for a fresh reveal. */
    fun reset() = reported.clear()

    fun isReported(position: Int) = position in reported

    /** Stops at or above [tip] that were not reported before, top to bottom. From now on they count as reported. */
    fun reach(tip: Float, stops: List<Stop>): List<Int> =
        RouteGeometry.newlyReached(Float.NEGATIVE_INFINITY, tip, stops).filter(reported::add)
}
