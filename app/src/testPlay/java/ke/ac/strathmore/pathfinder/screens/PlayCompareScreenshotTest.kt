package ke.ac.strathmore.pathfinder.screens

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.core.widget.NestedScrollView
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Repository
import ke.ac.strathmore.pathfinder.ui.CompareFragment
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/**
 * Compare two families, which only play shows: the pair, its groups in words, the longest family names, a side with no
 * skills in common, a saved family the latest run lacks on a run from an earlier model, the sheet that picks the second
 * family, and the way in from an open Matches row.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class PlayCompareScreenshotTest(look: Look) : ScreenTest(look) {

    private val currentModel get() = requireNotNull(Repository(app).calibration.modelVersion)

    private fun open(first: String, second: String) {
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.compareFragment, CompareFragment.args(first, second))
    }

    @Test
    fun pair() {
        seedRun(modelVersion = currentModel)
        open("Data/AI", "Web Developer")
        shot("play_compare_pair")
        scrollTo(R.id.group_shared)
        shot("play_compare_pair_groups")
    }

    @Test
    fun longNames() {
        seedRun(modelVersion = currentModel)
        open("Systems/Embedded", "DevOps/Cloud")
        shot("play_compare_long_names")
        // The end of both routes: at 200% the second runs on below the first.
        onActivity { activity ->
            val scroll = activity.findViewById<NestedScrollView>(R.id.scroll)
            val route = activity.findViewById<View>(R.id.route)
            val area = Rect(0, 0, route.width, route.height)
            scroll.offsetDescendantRectToMyCoords(route, area)
            scroll.scrollTo(0, area.bottom - scroll.height)
        }
        shot("play_compare_long_names_ends")
        scrollTo(R.id.group_shared)
        shot("play_compare_long_names_groups")
    }

    @Test
    fun nothingShared() {
        seedRun(
            profile = PROFILE.copy(skills = linkedSetOf("Pandas", "HTML/CSS", "Not a skill any more")),
            modelVersion = currentModel
        )
        open("Data/AI", "Web Developer")
        shot("play_compare_nothing_shared")
    }

    @Test
    fun savedFamilyMissingFromAnEarlierModelsRun() {
        seedRun(results = RESULTS.dropLast(1))
        seedSaved("Game/Graphics", 4)
        open("Game/Graphics", "Data/AI")
        shot("play_compare_saved_missing")
    }

    /** The foot of an open Matches row, where Compare sits beside "Open details" (under it at 200%). */
    @Test
    fun entryInAnOpenRow() {
        seedRun(modelVersion = currentModel)
        launch()
        navigate(R.id.matchesFragment)
        tapText("Web development")
        onActivity { activity ->
            val compare = requireNotNull(activity.findViewById<ViewGroup>(R.id.list).children
                .mapNotNull { it.findViewById<View>(R.id.btn_compare) }.firstOrNull { it.isShown })
            compare.requestRectangleOnScreen(Rect(0, 0, compare.width, compare.height * 3), true)
        }
        shot("play_compare_entry_row")
    }

    @Test
    fun sheet() {
        seedRun(modelVersion = currentModel)
        open("Data/AI", "Web Developer")
        tap(R.string.compare_change)
        shot("play_compare_sheet")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
