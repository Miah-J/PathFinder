package ke.ac.strathmore.pathfinder.ui.journey

import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
import ke.ac.strathmore.pathfinder.ui.compareChoices
import ke.ac.strathmore.pathfinder.ui.savedLine
import ke.ac.strathmore.pathfinder.ui.topMovement

/** Everything Journey draws. Built from the two Room tables off the main thread; the screen only lays it out. */
internal data class JourneyUiState(
    val history: JourneyHistory,
    val saved: List<SavedFamily>,
    /** Every run, newest first. */
    val runs: List<TimelineRun>
) {
    val isEmpty: Boolean get() = saved.isEmpty() && runs.isEmpty()

    companion object {
        fun of(
            saved: List<SavedFamilyEntity>,
            runs: List<RunEntity>,
            read: (RunEntity) -> List<Recommendation>?
        ) = JourneyUiState(
            history = JourneyHistory.of(runs, read),
            saved = savedFamilies(saved, runs, read),
            runs = runs.mapIndexed { i, run -> timelineRun(run, runs.getOrNull(i + 1), read) }
        )
    }
}

/** A saved family's row. [comparable] is true when the latest run has another family to compare it with. */
internal data class SavedFamily(
    val entity: SavedFamilyEntity,
    /** Its score on the latest run, or the saved score when that run doesn't have it. */
    val score: Int,
    val onLatestRun: Boolean,
    val change: SavedChange,
    val comparable: Boolean
) {
    val label: String get() = entity.label
}

/** What a saved family's row says about its score since it was saved. */
internal sealed interface SavedChange {
    /** Not on the latest run: there is nothing to compare. */
    data object None : SavedChange
    data class Points(val points: Int) : SavedChange

    /** Saved from a run another model scored, so the difference would not be the student's. */
    data class DifferentModel(val savedScore: Int) : SavedChange
}

/** A run on the timeline. */
internal data class TimelineRun(
    val uuid: String,
    val createdAt: Long,
    val skillCount: Int,
    val top: String,
    val topScore: Int,
    val story: RunStory,
    /** Points the closest match moved since the run before, or null for no line about it. */
    val movement: Int?
)

/** How a run differs from the one before it. */
internal sealed interface RunStory {
    data object First : RunStory
    data object DifferentModel : RunStory
    data class NewTop(val over: String) : RunStory
    data class SameTop(val before: Int) : RunStory
}

private fun savedFamilies(
    saved: List<SavedFamilyEntity>, runs: List<RunEntity>, read: (RunEntity) -> List<Recommendation>?
): List<SavedFamily> {
    val latestRun = runs.firstOrNull()
    // A damaged latest run reads as "no run", so each family keeps the score it was saved with.
    val latest = latestRun?.let { readResults(it, read) }
    val labels = latest.orEmpty().map { it.label }
    return saved.map { family ->
        val line = savedLine(family.score, family.label, latest)
        // The score was copied from the run on screen when the family was saved: the newest one by then.
        val savedFrom = runs.firstOrNull { it.createdAt <= family.savedAt }
        val change = when {
            line.change == null -> SavedChange.None
            savedFrom?.uuid == latestRun?.uuid || sameModel(savedFrom?.modelVersion, latestRun?.modelVersion) ->
                SavedChange.Points(line.change)
            else -> SavedChange.DifferentModel(family.score)
        }
        SavedFamily(family, line.score, line.latest, change, compareChoices(labels, family.label).isNotEmpty())
    }
}

private fun timelineRun(
    run: RunEntity, older: RunEntity?, read: (RunEntity) -> List<Recommendation>?
): TimelineRun {
    val comparable = older != null && sameModel(run.modelVersion, older.modelVersion)
    val story = when {
        older == null -> RunStory.First
        !comparable -> RunStory.DifferentModel
        older.topLabel != run.topLabel -> RunStory.NewTop(older.topLabel)
        else -> RunStory.SameTop(older.topScore)
    }
    return TimelineRun(
        run.uuid, run.createdAt, run.skillCount, run.topLabel, run.topScore, story,
        movement = if (comparable) topMovement(run, older) { readResults(it, read) } else null
    )
}
