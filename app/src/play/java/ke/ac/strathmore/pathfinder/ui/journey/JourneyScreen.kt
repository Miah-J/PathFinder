package ke.ac.strathmore.pathfinder.ui.journey

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.ui.Feel
import ke.ac.strathmore.pathfinder.ui.feel
import ke.ac.strathmore.pathfinder.ui.runsNeedToggle
import ke.ac.strathmore.pathfinder.ui.runsShown
import kotlinx.coroutines.flow.first

/**
 * The Journey tab: the chart, the saved families and the runs. [motion] is false when animations are removed: the chart
 * is then whole at once and there is no replay.
 */
@Composable
internal fun JourneyScreen(state: JourneyUiState, text: JourneyText, motion: Boolean, actions: JourneyActions) {
    if (state.isEmpty) EmptyJourney(actions.buildProfile) else Journey(state, text, motion, actions)
}

@Composable
private fun Journey(state: JourneyUiState, text: JourneyText, motion: Boolean, actions: JourneyActions) {
    // The run picked on the chart, by id: a new run or a rotation leaves it where it was.
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val rows = remember(state) { RowPlan(state) }
    val timeline = remember(list) { TimelineScroll(list) }
    val view = LocalView.current
    LaunchedEffect(timeline.target) { timeline.follow(motion) }

    val gutter = dimensionResource(R.dimen.pf_gutter)
    LazyColumn(
        Modifier.fillMaxSize(), list,
        contentPadding = PaddingValues(start = gutter, top = 16.dp, end = gutter, bottom = 24.dp)
    ) {
        item(key = "title") { ScreenTitle() }
        if (state.runs.isNotEmpty()) {
            item(key = "chart") {
                ChartCard(
                    state.history, text.chart, motion, picked,
                    onPick = { uuid, open ->
                        picked = uuid
                        val run = state.runs.indexOfFirst { it.uuid == uuid }
                        if (open && run >= 0) {
                            if (run >= runsShown(state.runs.size, expanded)) expanded = true
                            timeline.target = RowTarget(rows.firstRun + run, rows.total(expanded))
                        }
                    },
                    Modifier.padding(top = 14.dp)
                )
            }
        }
        savedFamilies(state, text.rows, actions)
        runs(state, text.rows, expanded, picked, actions.openRun)
        if (runsNeedToggle(state.runs.size)) {
            item(key = "toggle") {
                RunsToggle(state.runs.size, expanded) {
                    view.feel(Feel.SEGMENT)
                    expanded = !expanded
                }
            }
        }
        item(key = "update") {
            PrimaryButton(stringResource(R.string.update_skills), actions.updateSkills, Modifier.padding(top = 16.dp))
        }
    }
}

/** Where the runs start in the list, so a run on the chart can be found there. Keep in step with [Journey]. */
private class RowPlan(state: JourneyUiState) {
    private val runs = state.runs.size
    private val chart = if (state.runs.isEmpty()) 0 else 1
    // With nothing saved, a hint stands where the families would.
    private val saved = state.saved.size.coerceAtLeast(1)

    /** After the title, the chart, the two headings and the families. */
    val firstRun = 1 + chart + 1 + saved + 1

    /** Every row of the list, down to "Show all N runs" and "Update my skills". */
    fun total(expanded: Boolean): Int =
        firstRun + runsShown(runs, expanded) + (if (runsNeedToggle(runs)) 1 else 0) + 1
}

/** A row to bring on screen, in a list that has [rows] rows by then. */
private class RowTarget(val row: Int, val rows: Int)

/** Brings a run's row into the lower half of the screen, so the chart above stays in view where it can. */
@Stable
private class TimelineScroll(private val list: LazyListState) {
    var target by mutableStateOf<RowTarget?>(null)

    suspend fun follow(motion: Boolean) {
        val goal = target ?: return
        // The rows past the cut join the list a frame after it is expanded.
        snapshotFlow { list.layoutInfo.totalItemsCount }.first { it >= goal.rows }
        val offset = -list.layoutInfo.viewportSize.height / 2
        if (motion) list.animateScrollToItem(goal.row, offset) else list.scrollToItem(goal.row, offset)
        target = null
    }
}

@Composable
private fun ScreenTitle() = Text(
    stringResource(R.string.saved_title), Modifier.semantics { heading() },
    color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.displaySmall
)

@Composable
internal fun SectionTitle(title: String, modifier: Modifier = Modifier) = Text(
    title, modifier.semantics { heading() },
    color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge
)

private fun LazyListScope.savedFamilies(state: JourneyUiState, text: RowText, actions: JourneyActions) {
    item(key = "saved") {
        SectionTitle(stringResource(R.string.saved_families_title), Modifier.padding(top = 24.dp, bottom = 12.dp))
    }
    if (state.saved.isEmpty()) {
        item(key = "saved_hint") { SavedHint() }
    } else {
        itemsIndexed(state.saved, key = { _, family -> "family_${family.label}" }) { _, family ->
            SavedFamilyRow(family, text, actions, Modifier.padding(bottom = 8.dp))
        }
    }
}

private fun LazyListScope.runs(
    state: JourneyUiState, text: RowText, expanded: Boolean, picked: String?, openRun: (String) -> Unit
) {
    if (state.runs.isEmpty()) return
    val count = runsShown(state.runs.size, expanded)
    item(key = "runs") {
        SectionTitle(stringResource(R.string.journey_runs_title), Modifier.padding(top = 18.dp, bottom = 12.dp))
    }
    itemsIndexed(state.runs.take(count), key = { _, run -> run.uuid }) { i, run ->
        RunRow(run, text, RailPlace(first = i == 0, last = i == count - 1), run.uuid == picked) { openRun(run.uuid) }
    }
}

@Composable
private fun RunsToggle(total: Int, expanded: Boolean, onToggle: () -> Unit) = Column {
    if (expanded) {
        Text(
            stringResource(R.string.runs_showing_all, total),
            Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall
        )
    }
    TextButton(
        onToggle, Modifier.heightIn(min = dimensionResource(R.dimen.pf_touch)),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        Text(
            if (expanded) stringResource(R.string.runs_show_fewer) else stringResource(R.string.runs_show_all, total),
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun PrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Button(
    onClick, modifier.fillMaxWidth().heightIn(min = dimensionResource(R.dimen.pf_button_h)),
    shape = MaterialTheme.shapes.medium,
    colors = ButtonDefaults.buttonColors(
        MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer
    )
) {
    Text(label, style = MaterialTheme.typography.labelLarge)
}

/** No runs and nothing saved. It fills the screen, and scrolls once large text makes it taller. */
@Composable
private fun EmptyJourney(onBuild: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight)
            .padding(horizontal = dimensionResource(R.dimen.pf_gutter), vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        ScreenTitle()
        Column(Modifier.padding(vertical = 24.dp), horizontalAlignment = Alignment.Start) {
            Image(painterResource(R.drawable.ic_empty_route), null, Modifier.size(120.dp, 64.dp))
            SectionTitle(stringResource(R.string.empty_title), Modifier.padding(top = 16.dp))
            Text(
                stringResource(R.string.empty_body), Modifier.padding(top = 8.dp, bottom = 24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge
            )
            PrimaryButton(stringResource(R.string.welcome_cta), onBuild)
        }
        Spacer(Modifier)
    }
}
