package ke.ac.strathmore.pathfinder.ui.journey

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.ui.Feel
import ke.ac.strathmore.pathfinder.ui.Motion
import ke.ac.strathmore.pathfinder.ui.feel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** From this text size the card's title and the legend stack instead of sharing a line. */
internal const val STACK_FROM = 1.5f

/**
 * "How your matches moved": the chart, the sentence that says the same in words, and every family's score on the run
 * the chart is on. [onPick] gets the run's id and whether to bring its row into view.
 */
@Composable
internal fun ChartCard(
    history: JourneyHistory, text: ChartText, motion: Boolean, picked: String?,
    onPick: (uuid: String, open: Boolean) -> Unit, modifier: Modifier = Modifier
) = Surface(
    modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
) {
    Column(Modifier.padding(16.dp)) {
        if (history.runs.isEmpty()) {
            SectionTitle(stringResource(R.string.history_title))
        } else {
            LiveChart(history, text, motion, picked, onPick)
        }
        Text(
            text.summary(remember(history) { journeySummary(history) }), Modifier.padding(top = 12.dp),
            color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge
        )
        text.chartNote(history)?.let {
            Text(
                it, Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

/** The title with Replay, the chart and its legend, all showing one run. */
@Composable
private fun LiveChart(
    history: JourneyHistory, text: ChartText, motion: Boolean, picked: String?, onPick: (String, Boolean) -> Unit
) {
    val last = history.runs.lastIndex
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var drawn by rememberSaveable { mutableStateOf(false) }
    val playback = remember(history) { JourneyPlayback(last, drawn = drawn || !motion) }
    var replay by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(playback) {
        drawn = true
        playback.draw()
    }
    val stop = {
        replay?.cancel()
        scope.launch { playback.finish() }
    }

    val pickedRun = history.runs.indexOfFirst { it.uuid == picked }
    val rest = if (pickedRun >= 0) pickedRun else last
    val shown by remember(history, rest) {
        derivedStateOf { if (playback.replaying) history.runReached(playback.position) else rest }
    }
    // The stops ride along the lines to the run picked.
    val ride by animateFloatAsState(
        rest.toFloat(), if (motion) tween(Motion.ENTER.toInt()) else snap(), label = "stops"
    )
    ChartHeader(
        canReplay = motion && last > 0, replaying = playback.replaying,
        onReplay = {
            if (playback.replaying) stop() else replay = scope.launch { playback.replay { view.feel(Feel.SEGMENT) } }
        }
    )
    JourneyChart(
        history, shown,
        view = {
            val at = playback.position
            ChartView(lines = at, stops = if (playback.replaying) at else minOf(at, ride), marked = pickedRun >= 0)
        },
        text,
        ChartActions(
            onOpen = { run ->
                view.feel(Feel.SEGMENT)
                stop()
                onPick(history.runs[run].uuid, true)
            },
            onMove = { run ->
                stop()
                onPick(history.runs[run].uuid, false)
            }
        ),
        Modifier.padding(top = 8.dp)
    )
    Legend(history, shown, text, Modifier.padding(top = 12.dp))
}

@Composable
private fun ChartHeader(canReplay: Boolean, replaying: Boolean, onReplay: () -> Unit) {
    val title = stringResource(R.string.history_title)
    when {
        !canReplay -> SectionTitle(title)
        LocalDensity.current.fontScale >= STACK_FROM -> Column {
            SectionTitle(title)
            ReplayButton(replaying, onReplay)
        }
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(title, Modifier.weight(1f))
            ReplayButton(replaying, onReplay)
        }
    }
}

/** As wide as the longer of its two words, so starting and stopping moves nothing around it. */
@Composable
private fun ReplayButton(replaying: Boolean, onClick: () -> Unit) {
    val spoken = stringResource(if (replaying) R.string.journey_replay_stop_desc else R.string.journey_replay_desc)
    TextButton(
        onClick,
        Modifier.heightIn(min = dimensionResource(R.dimen.pf_touch)).semantics { contentDescription = spoken },
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Icon(
            painterResource(if (replaying) R.drawable.ic_stop else R.drawable.ic_replay), null,
            Modifier.padding(end = 4.dp).size(18.dp)
        )
        Box {
            ButtonWord(R.string.journey_replay, shown = !replaying)
            ButtonWord(R.string.journey_replay_stop, shown = replaying)
        }
    }
}

/** A word that keeps its room when it isn't the one shown. The button's description speaks for both. */
@Composable
private fun ButtonWord(word: Int, shown: Boolean) = Text(
    stringResource(word), Modifier.alpha(if (shown) 1f else 0f).clearAndSetSemantics { },
    style = MaterialTheme.typography.labelMedium
)

/** Which line is which: each family's stop, short name and score on the run shown. */
@Composable
private fun Legend(history: JourneyHistory, shown: Int, text: ChartText, modifier: Modifier) = Column(modifier) {
    val run = history.runs[shown]
    Text(
        text.shownRun(history, shown), Modifier.padding(bottom = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall
    )
    val columns = if (LocalDensity.current.fontScale >= STACK_FROM) 1 else 2
    history.families.chunked(columns).forEach { line ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp)) {
            line.forEach { label -> LegendEntry(label, run, text, Modifier.weight(1f)) }
            repeat(columns - line.size) { Row(Modifier.weight(1f)) { } }
        }
    }
}

@Composable
private fun LegendEntry(label: String, run: ChartRun, text: ChartText, modifier: Modifier) = Row(
    modifier.padding(vertical = 3.dp).semantics(mergeDescendants = true) { },
    verticalAlignment = Alignment.CenterVertically
) {
    StopGlyph(label, leads = label == run.top)
    Text(
        text.shortName(label), Modifier.weight(1f).padding(horizontal = 6.dp),
        color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium
    )
    run.scores[label]?.let {
        Text(
            text.percent(it),
            color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium.small()
        )
    }
}
