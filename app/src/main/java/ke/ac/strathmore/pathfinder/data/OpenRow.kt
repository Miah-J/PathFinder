package ke.ac.strathmore.pathfinder.data

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.StateFlow

/**
 * The family row open on Matches. It lives in the [SavedStateHandle], so it survives Career family and back, and a
 * phone that kills the app in the background.
 */
class OpenRow(private val handle: SavedStateHandle) {

    /** The open family's label, or null when every row is closed. */
    val family: StateFlow<String?> = handle.getStateFlow(KEY, null)

    fun set(label: String?) {
        handle[KEY] = label
    }

    /** A new run starts with every row closed: the family that was open may now rank elsewhere or be the closest match. */
    fun closeForNewRun() = set(null)

    private companion object {
        const val KEY = "expandedFamily"
    }
}
