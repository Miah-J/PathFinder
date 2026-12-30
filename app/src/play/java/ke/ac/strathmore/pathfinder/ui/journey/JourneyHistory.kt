package ke.ac.strathmore.pathfinder.ui.journey

import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity

/** The most runs the chart shows; the timeline below it has them all. */
internal const val CHART_RUNS = 12

/** A run the chart can plot: every family's score, by model label, best first. */
internal data class ChartRun(
    val uuid: String,
    val createdAt: Long,
    val modelVersion: String?,
    val scores: Map<String, Int>
) {
    /** The closest match. Between equal scores it is the one the model listed first, as on Matches. */
    val top: String get() = requireNotNull(scores.maxByOrNull { it.value }).key
    val topScore: Int get() = scores.getValue(top)

    /** The families level with [top], in the model's order. */
    val tiedWithTop: List<String> get() = scores.filter { it.key != top && it.value == topScore }.keys.toList()
}

/**
 * What the chart shows: the newest [CHART_RUNS] runs that can be read, oldest first. [older] is true when there are
 * more runs than that, and [unreadable] counts the runs in the same span whose stored results can't be read.
 */
internal data class JourneyHistory(val runs: List<ChartRun>, val older: Boolean, val unreadable: Int) {

    /**
     * The runs cut into stretches scored by one model. Scores move when the model changes even if the answers don't,
     * so a line never crosses from one stretch to the next and nothing compares across them.
     */
    val stretches: List<IntRange> = buildList {
        var start = 0
        for (i in 1..runs.size) {
            if (i < runs.size && sameModel(runs[i - 1].modelVersion, runs[i].modelVersion)) continue
            add(start until i)
            start = i
        }
    }

    val modelChanged: Boolean get() = stretches.size > 1

    /** Every family on the chart, in the latest run's order; one that only older runs have comes last. */
    val families: List<String> = runs.asReversed().flatMap { it.scores.keys }.distinct()

    companion object {
        /** The chart's part of [runs], newest first as Room gives them. [read] is null or throws for a damaged run. */
        fun of(runs: List<RunEntity>, read: (RunEntity) -> List<Recommendation>?): JourneyHistory {
            val charted = mutableListOf<ChartRun>()
            var unreadable = 0
            var seen = 0
            for (run in runs) {
                if (charted.size == CHART_RUNS) break
                seen++
                val chartRun = chartRun(run, read)
                if (chartRun == null) unreadable++ else charted += chartRun
            }
            return JourneyHistory(charted.reversed(), older = seen < runs.size, unreadable = unreadable)
        }
    }
}

/** Whether two runs were scored by the same model. A run that does not record its model can't be shown to be. */
internal fun sameModel(first: String?, second: String?): Boolean = !first.isNullOrEmpty() && first == second

/** [read]'s results for a damaged row fail in many ways (a parse error, a missing field), and all mean one thing. */
internal fun readResults(run: RunEntity, read: (RunEntity) -> List<Recommendation>?): List<Recommendation>? =
    runCatching {
        // Gson fills fields without Kotlin's null checks, so a label typed non-null can still be null here.
        @Suppress("SENSELESS_COMPARISON")
        read(run)?.takeIf { results -> results.isNotEmpty() && results.none { it == null || it.label == null } }
    }.getOrNull()

private fun chartRun(run: RunEntity, read: (RunEntity) -> List<Recommendation>?): ChartRun? =
    readResults(run, read)?.let { results ->
        ChartRun(run.uuid, run.createdAt, run.modelVersion, results.associate { it.label to it.score })
    }

/** What the one sentence about the chart says. The words are in [ChartText.summary]. */
internal sealed interface JourneySummary {
    /** There are runs, but none can be read. */
    data object Unreadable : JourneySummary

    /**
     * One run that nothing can be compared with. [only] is true when it is the only run there is, and false when the
     * earlier ones were scored by another model or can't be read.
     */
    data class Single(val top: String, val score: Int, val tiedWith: List<String>, val only: Boolean) : JourneySummary

    /**
     * How the latest closest match moved over [runs] runs scored by the same model: from [from] to [to]. [all] is
     * true when those are all the runs there are.
     */
    data class Trend(
        val runs: Int, val all: Boolean, val top: String, val from: Int, val to: Int, val tiedWith: List<String>
    ) : JourneySummary
}

/** Sums up the last stretch of [history], the runs whose scores can be compared with the latest. */
internal fun journeySummary(history: JourneyHistory): JourneySummary {
    val latest = history.runs.lastOrNull() ?: return JourneySummary.Unreadable
    val top = latest.top
    // A family an older run doesn't have starts at the first run that does.
    val compared = history.stretches.last().map(history.runs::get).dropWhile { top !in it.scores }
    val others = history.older || history.unreadable > 0 || compared.size < history.runs.size
    return if (compared.size == 1) {
        JourneySummary.Single(top, latest.topScore, latest.tiedWithTop, only = !others)
    } else {
        JourneySummary.Trend(
            compared.size, all = !others, top = top, from = compared.first().scores.getValue(top),
            to = latest.topScore, tiedWith = latest.tiedWithTop
        )
    }
}
