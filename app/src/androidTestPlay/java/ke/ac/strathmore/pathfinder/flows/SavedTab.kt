package ke.ac.strathmore.pathfinder.flows

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import ke.ac.strathmore.pathfinder.R
import org.junit.rules.TestRule

/** Journey, play's Saved tab, for the flows: it is drawn in Compose, so Espresso can't see into it. */
class SavedTab private constructor(private val compose: ComposeTestRule) : TestRule by compose {

    constructor() : this(createEmptyComposeRule())

    private val app = InstrumentationRegistry.getInstrumentation().targetContext

    private fun reveal(what: SemanticsMatcher) {
        compose.waitUntil(WAIT_MS) {
            compose.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(what)
    }

    /** The saved family [name] is listed. */
    fun lists(name: String) {
        // The row's text also says where its score is from; the legend and the runs don't.
        val row = hasText(name) and hasText("saved", substring = true) and hasClickAction()
        reveal(row)
        compose.onNode(row).assertIsDisplayed()
    }

    fun openMenu(name: String) {
        val more = app.getString(R.string.saved_more, name)
        reveal(hasContentDescription(more))
        compose.onNodeWithContentDescription(more).performClick()
    }

    fun tap(text: Int) = compose.onNodeWithText(app.getString(text)).performClick()

    fun updateSkills() {
        reveal(hasText(app.getString(R.string.update_skills)))
        compose.onNodeWithText(app.getString(R.string.update_skills)).assertIsEnabled().performClick()
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
