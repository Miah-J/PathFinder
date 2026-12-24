package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity

/**
 * What a saved family's row shows. [latest] is true when the family is in the latest run: [score] is then its score
 * there and [change] the points gained (or lost, negative) since it was saved. Otherwise [score] is the saved score.
 */
internal data class SavedLine(val score: Int, val latest: Boolean, val change: Int?)

/** Picks [SavedLine] for a family saved at [savedScore], given the latest run's results (null when there is no run). */
internal fun savedLine(savedScore: Int, label: String, latest: List<Recommendation>?): SavedLine {
    val now = latest?.firstOrNull { it.label == label }?.score ?: return SavedLine(savedScore, latest = false, change = null)
    return SavedLine(now, latest = true, change = now - savedScore)
}

/** Runs shown before "Show all N runs". */
internal const val RUN_CUT = 5

/** How many runs the timeline shows: all of them up to [RUN_CUT], then the newest [RUN_CUT] until expanded. */
internal fun runsShown(total: Int, expanded: Boolean): Int = if (expanded || total <= RUN_CUT) total else RUN_CUT

internal fun runsNeedToggle(total: Int): Boolean = total > RUN_CUT

/**
 * Points the top family of [run] moved since [older], the run before it, or null for no movement line. When the top
 * family changed, it is compared with that family's own score in the older run (null if it wasn't there or that run
 * can't be read); the sentence above already says the family moved. No change is null too: "Still your closest match,
 * 44% last time" already says it held.
 */
internal fun topMovement(run: RunEntity, older: RunEntity?, results: (RunEntity) -> List<Recommendation>?): Int? {
    if (older == null) return null
    val before = if (older.topLabel == run.topLabel) {
        older.topScore
    } else {
        try {
            results(older)?.firstOrNull { it.label == run.topLabel }?.score
        } catch (e: RuntimeException) {
            null
        }
    } ?: return null
    return (run.topScore - before).takeIf { it != 0 }
}
