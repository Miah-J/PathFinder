package ke.ac.strathmore.pathfinder.ui.journey

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import ke.ac.strathmore.pathfinder.data.CareerCatalog
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity

@Preview(name = "Light", widthDp = 360, heightDp = 900)
@Preview(name = "Dark", widthDp = 360, heightDp = 900, uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", widthDp = 360, heightDp = 1400, fontScale = 2f)
@Composable
private fun SevenRuns() = PreviewJourney(runs = 7)

@Preview(name = "One run", widthDp = 360, heightDp = 900)
@Composable
private fun OneRun() = PreviewJourney(runs = 1)

@Preview(name = "Empty", widthDp = 360, heightDp = 640)
@Composable
private fun NoRuns() = PreviewJourney(runs = 0)

/** Sample scores, not a model's. */
@Composable
private fun PreviewJourney(runs: Int) = JourneyTheme {
    val context = LocalContext.current
    val results = List(runs) { i ->
        listOf(
            Recommendation("Data/AI", 30 + 2 * i), Recommendation("Web Developer", 38 - i),
            Recommendation("DevOps/Cloud", 12), Recommendation("Systems/Embedded", 8),
            Recommendation("Mobile Developer", 6), Recommendation("Game/Graphics", 2)
        ).sortedByDescending { it.score }
    }
    val rows = results.mapIndexed { i, families ->
        RunEntity(
            uuid = "$i", createdAt = FIRST_DAY + i * DAY, skillCount = 6, topLabel = families.first().label,
            topScore = families.first().score, resultsJson = "", profileJson = "", modelVersion = "sample"
        )
    }.reversed()
    val saved = if (runs == 0) emptyList() else listOf(SavedFamilyEntity("Data/AI", 30, FIRST_DAY))
    val catalog = CareerCatalog.load(context)
    Box(Modifier.background(MaterialTheme.colorScheme.background)) {
        JourneyScreen(
            JourneyUiState.of(saved, rows) { results[it.uuid.toInt()] }, JourneyText(context, catalog::displayName),
            motion = true, JourneyActions()
        )
    }
}

private const val DAY = 86_400_000L
private const val FIRST_DAY = 1_792_393_200_000L
