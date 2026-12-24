package ke.ac.strathmore.pathfinder.ui.journey

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.ui.Motion

/** The number style at the size of the text around it. */
internal fun TextStyle.small(): TextStyle = copy(fontSize = 16.sp)

/**
 * A card that is one button: the whole of it takes the tap, dips a little under the finger and shows a ripple.
 * [semantics] goes on the part that takes the tap, the only one TalkBack stops at.
 */
@Composable
internal fun TapCard(
    onClick: () -> Unit, modifier: Modifier = Modifier, clickLabel: String? = null, picked: Boolean = false,
    semantics: SemanticsPropertyReceiver.() -> Unit = {}, content: @Composable RowScope.() -> Unit
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) Motion.PRESSED_SCALE else 1f, label = "press")
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale },
        MaterialTheme.shapes.large, colors.surface,
        border = if (picked) BorderStroke(2.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Row(
            Modifier
                .clickable(touch, LocalIndication.current, onClickLabel = clickLabel, onClick = onClick)
                .semantics(properties = semantics),
            verticalAlignment = Alignment.CenterVertically, content = content
        )
    }
}

/** "44% Partial": the number, then its word. */
@Composable
internal fun ScoreText(score: Int, text: RowText, after: String? = null) {
    val number = MaterialTheme.typography.titleMedium.small().toSpanStyle()
        .copy(color = MaterialTheme.colorScheme.onSurface)
    Text(
        buildAnnotatedString {
            withStyle(number) { append(text.percent(score)) }
            text.scoreWord(score)?.let { append("\u00A0$it") }
            after?.let { append(", $it") }
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
    )
}

/** Where a run's row is on the timeline's line. */
internal data class RailPlace(val first: Boolean, val last: Boolean)

/**
 * A run on the timeline: a stop on the line, and a card that opens the run. The run picked on the chart has a heavier
 * outline and a ring around its stop, and TalkBack says it is selected.
 */
@Composable
internal fun RunRow(run: TimelineRun, text: RowText, place: RailPlace, picked: Boolean, onOpen: () -> Unit) = Row(
    Modifier.rail(place, picked).padding(start = 32.dp, bottom = 8.dp)
) {
    TapCard(
        onOpen, clickLabel = stringResource(R.string.run_open), picked = picked,
        semantics = { if (picked) selected = true }
    ) {
        Column(Modifier.weight(1f).padding(start = 16.dp, top = 12.dp, bottom = 12.dp)) {
            Text(
                text.runHeader(run),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FamilyName(text.familyName(run.top), Modifier.alignByBaseline())
                Box(Modifier.alignByBaseline()) { ScoreText(run.topScore, text) }
            }
            Caption(text.runStory(run))
            run.movement?.let { Movement(it, text) }
        }
        Icon(
            painterResource(R.drawable.ic_chevron_right), null, Modifier.padding(horizontal = 10.dp).size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Movement(points: Int, text: RowText) = Row(
    Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically
) {
    val accent = MaterialTheme.colorScheme.primary
    Icon(
        painterResource(if (points > 0) R.drawable.ic_move_up else R.drawable.ic_move_down), null,
        Modifier.size(16.dp), tint = accent
    )
    Text(text.movement(points), color = accent, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun FamilyName(name: String, modifier: Modifier = Modifier) =
    Text(name, modifier, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)

@Composable
internal fun Caption(words: String) = Text(
    words, Modifier.padding(top = 2.dp),
    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall
)

/** The timeline's line down the start of the rows, from the first stop to the last. The newest stop is filled. */
@Composable
private fun Modifier.rail(place: RailPlace, picked: Boolean): Modifier {
    val line = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.primary
    val inside = if (place.first) accent else MaterialTheme.colorScheme.surface
    return drawBehind {
        val x = if (layoutDirection == LayoutDirection.Ltr) RAIL_X.toPx() else size.width - RAIL_X.toPx()
        val stop = Offset(x, RAIL_STOP_Y.toPx())
        val from = if (place.first) stop.y else 0f
        val to = if (place.last) stop.y else size.height
        if (from < to) drawLine(line, Offset(x, from), Offset(x, to), RAIL_WIDTH.toPx())
        val ring = RAIL_WIDTH.toPx()
        val radius = RAIL_STOP.toPx()
        drawCircle(inside, radius, stop)
        drawCircle(accent, radius - ring / 2f, stop, style = Stroke(ring))
        if (picked) drawCircle(accent, radius + ring, stop, style = Stroke(ring / 2f))
    }
}

private val RAIL_X = 11.dp
private val RAIL_STOP_Y = 24.dp
private val RAIL_STOP = 7.dp
private val RAIL_WIDTH = 3.dp
