package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * A vertical list that keeps rows laid out well beyond the screen, so the whole Matches list (nine items at most) stays
 * attached. When a row opens, the rows it pushes off the bottom then slide away with the layout transition instead of
 * being removed and faded out on top of the opening row, and rows that come back up when it closes slide in from
 * below instead of appearing over it.
 */
class WholeListLayoutManager(context: Context) : LinearLayoutManager(context) {

    override fun calculateExtraLayoutSpace(state: RecyclerView.State, extraLayoutSpace: IntArray) {
        extraLayoutSpace[0] = height * EXTRA_SCREENS
        extraLayoutSpace[1] = height * EXTRA_SCREENS
    }

    private companion object {
        /** Enough for every row at 200% text with one row open. */
        const val EXTRA_SCREENS = 4
    }
}
