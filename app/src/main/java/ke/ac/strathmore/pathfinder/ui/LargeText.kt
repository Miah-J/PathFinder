package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.view.View
import androidx.core.view.isVisible
import com.google.android.material.appbar.AppBarLayout
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.FragmentSkillsBinding

/** Font scale from which pinned headers give their room back to the content. */
const val LARGE_TEXT = 1.3f
/** Font scale from which side-by-side labels stack vertically. */
const val VERY_LARGE_TEXT = 1.5f

val Context.fontScale: Float get() = resources.configuration.fontScale

/** Whether the Skills live strip draws its stops at [fontScale]; from [LARGE_TEXT] its leader line stands alone. */
fun liveStripShowsStops(fontScale: Float): Boolean = fontScale < LARGE_TEXT

/**
 * At very large text, Skills drops the body paragraph under the title and uses a shorter search hint, so the
 * first chip rows show on a fresh entry instead of only after a drag.
 */
fun compactSkillsForLargeText(b: FragmentSkillsBinding) {
    if (b.root.context.fontScale < VERY_LARGE_TEXT) return
    b.header.body.isVisible = false
    b.search.setHint(R.string.skills_search_hint_short)
}

/**
 * At large font sizes a pinned step header can leave room for only a few rows of content. Inside an AppBarLayout,
 * this lets the header scroll away with the content and snap back on any upward scroll. At normal sizes it stays put.
 */
fun View.scrollAwayWithLargeText() {
    val lp = layoutParams as? AppBarLayout.LayoutParams ?: return
    lp.scrollFlags = if (context.fontScale >= LARGE_TEXT) {
        AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or
            AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS or
            AppBarLayout.LayoutParams.SCROLL_FLAG_SNAP
    } else {
        AppBarLayout.LayoutParams.SCROLL_FLAG_NO_SCROLL
    }
    layoutParams = lp
}
