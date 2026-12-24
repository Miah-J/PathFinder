package ke.ac.strathmore.pathfinder.ui.journey

import android.content.Context
import android.content.res.Resources
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.ui.FamilyLine
import ke.ac.strathmore.pathfinder.ui.ScoreWords
import ke.ac.strathmore.pathfinder.ui.inlineName
import ke.ac.strathmore.pathfinder.ui.runDate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** Journey's words. [name] gives a family's display name for a model label. */
internal class JourneyText(context: Context, name: (String) -> String) {
    val chart = ChartText(context.resources, name)
    val rows = RowText(context, name)
}

/** The words of the chart's card. */
internal class ChartText(private val res: Resources, private val name: (String) -> String) {
    /** The name under a stop, for the legend: "DevOps". */
    fun shortName(label: String): String = FamilyLine.of(label)?.let { res.getString(it.shortName) } ?: name(label)

    /** The sentence that carries the chart: "Across 7 runs, Data & AI rose from 30% to 44%." */
    fun summary(summary: JourneySummary): String = when (summary) {
        JourneySummary.Unreadable -> res.getString(R.string.journey_unreadable)
        is JourneySummary.Single -> withLevel(
            res.getString(
                if (summary.only) R.string.journey_first_run else R.string.journey_latest_run,
                inlineName(name(summary.top)), summary.score
            ),
            summary.tiedWith
        )
        is JourneySummary.Trend -> withLevel(trend(summary), summary.tiedWith)
    }

    private fun trend(t: JourneySummary.Trend): String {
        val span = res.getString(if (t.all) R.string.journey_across else R.string.journey_across_last, t.runs)
        val top = inlineName(name(t.top))
        return when {
            t.to > t.from -> res.getString(R.string.journey_rose, span, top, t.from, t.to)
            t.to < t.from -> res.getString(R.string.journey_fell, span, top, t.from, t.to)
            else -> res.getString(R.string.journey_held, span, top, t.to)
        }
    }

    private fun withLevel(sentence: String, tied: List<String>): String {
        if (tied.isEmpty()) return sentence
        val level = res.getQuantityString(R.plurals.journey_level, tied.size, join(tied.map { inlineName(name(it)) }))
        return "$sentence $level"
    }

    /** "A", "A and B", "A, B and C". */
    private fun join(names: List<String>): String =
        if (names.size == 1) names.single()
        else res.getString(R.string.journey_and, names.dropLast(1).joinToString(), names.last())

    /** What the chart leaves out or keeps apart, or null when it shows everything. */
    fun chartNote(history: JourneyHistory): String? = listOfNotNull(
        res.getString(R.string.journey_models_differ).takeIf { history.modelChanged },
        res.getQuantityString(R.plurals.journey_left_out, history.unreadable, history.unreadable)
            .takeIf { history.unreadable > 0 && history.runs.isNotEmpty() }
    ).joinToString(" ").ifEmpty { null }

    /** Above the legend: which run its scores are from. */
    fun shownRun(history: JourneyHistory, index: Int): String {
        val date = runDate(history.runs[index].createdAt)
        return if (index == history.runs.lastIndex) res.getString(R.string.journey_shown_latest, date) else date
    }

    /** The chart for TalkBack: "Run 3 of 7, 13 Oct 2026. Data & AI 44 percent, Web development 31 percent, ..." */
    fun spokenRun(history: JourneyHistory, index: Int): String {
        val run = history.runs[index]
        val scores = run.scores.entries.sortedByDescending { it.value }
            .joinToString { res.getString(R.string.run_family_desc, name(it.key), it.value) }
        return res.getString(R.string.journey_run_desc, index + 1, history.runs.size, runDate(run.createdAt), scores)
    }

    /** A date on the chart's axis, without the year: "13 Oct". */
    fun axisDate(millis: Long): String = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(millis))

    fun percent(score: Int): String = res.getString(R.string.journey_percent, score)
}

/** The words of the saved families and the runs. */
internal class RowText(context: Context, private val name: (String) -> String) {
    private val res = context.resources
    private val scoreWords = ScoreWords(context)

    fun familyName(label: String): String = name(label)

    /** "Partial", for the score beside it. */
    fun scoreWord(score: Int): String? = scoreWords.short(score)

    fun percent(score: Int): String = res.getString(R.string.journey_percent, score)

    fun savedWhere(family: SavedFamily): String =
        res.getString(if (family.onLatestRun) R.string.journey_on_latest else R.string.journey_when_saved)

    fun savedChange(change: SavedChange): String? = when (change) {
        SavedChange.None -> null
        is SavedChange.DifferentModel -> res.getString(R.string.journey_saved_other_model, change.savedScore)
        is SavedChange.Points -> points(
            change.points, R.plurals.saved_change_up, R.plurals.saved_change_down, R.string.saved_change_same
        )
    }

    fun runHeader(run: TimelineRun): String = res.getString(
        R.string.journey_run_header, runDate(run.createdAt),
        res.getQuantityString(R.plurals.skills_count, run.skillCount, run.skillCount)
    )

    fun runStory(run: TimelineRun): String = when (val story = run.story) {
        RunStory.First -> res.getString(R.string.history_first)
        RunStory.DifferentModel -> res.getString(R.string.journey_run_other_model)
        is RunStory.NewTop ->
            res.getString(R.string.history_moved, inlineName(name(run.top)), inlineName(name(story.over)))
        is RunStory.SameTop -> res.getString(R.string.history_same, story.before)
    }

    fun movement(points: Int): String {
        val words = if (points > 0) R.plurals.run_move_up else R.plurals.run_move_down
        return res.getQuantityString(words, abs(points), abs(points))
    }

    private fun points(change: Int, up: Int, down: Int, same: Int): String = when {
        change > 0 -> res.getQuantityString(up, change, change)
        change < 0 -> res.getQuantityString(down, -change, -change)
        else -> res.getString(same)
    }
}
