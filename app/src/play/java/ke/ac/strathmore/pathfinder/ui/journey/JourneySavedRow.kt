package ke.ac.strathmore.pathfinder.ui.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.ui.FamilyLine

@Composable
internal fun SavedHint() = Text(
    stringResource(R.string.saved_hint),
    Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.medium)
        .padding(16.dp),
    color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium
)

/** A saved family. The row opens it; Compare and Remove are in its menu and in TalkBack's actions. */
@Composable
internal fun SavedFamilyRow(
    family: SavedFamily, text: RowText, actions: JourneyActions, modifier: Modifier = Modifier
) {
    val menu = buildList {
        if (family.comparable) add(stringResource(R.string.compare) to { actions.compareFamily(family.label) })
        add(stringResource(R.string.remove_from_saved) to { actions.removeFamily(family.entity) })
    }
    TapCard(
        { actions.openFamily(family.label) },
        modifier.semantics {
            customActions = menu.map { (label, act) -> CustomAccessibilityAction(label) { act(); true } }
        }
    ) {
        FamilyIcon(family.label, Modifier.padding(start = 14.dp, top = 14.dp, bottom = 14.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp, top = 14.dp, bottom = 14.dp)) {
            FamilyName(text.familyName(family.label))
            ScoreText(family.score, text, after = text.savedWhere(family))
            text.savedChange(family.change)?.let { Caption(it) }
        }
        MoreMenu(stringResource(R.string.saved_more, text.familyName(family.label)), menu)
    }
}

@Composable
private fun MoreMenu(description: String, entries: List<Pair<String, () -> Unit>>) = Box {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }, Modifier.size(48.dp)) {
        Icon(painterResource(R.drawable.ic_more_vert), description, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
        entries.forEach { (label, act) ->
            DropdownMenuItem(
                { Text(label, style = MaterialTheme.typography.bodyLarge) },
                { open = false; act() }
            )
        }
    }
}

@Composable
private fun FamilyIcon(label: String, modifier: Modifier) = Box(
    modifier.size(44.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.secondaryContainer),
    Alignment.Center
) {
    val line = FamilyLine.of(label)
    Icon(
        painterResource(line?.icon ?: R.drawable.ic_bookmark), null, Modifier.size(24.dp),
        tint = line?.let { colorResource(it.color) } ?: MaterialTheme.colorScheme.primary
    )
}
