package ke.ac.strathmore.pathfinder.ui

import android.content.res.Resources
import android.os.Looper
import android.os.MessageQueue
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.RecyclerView
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.MatchesHeader

/**
 * The list of Matches and the route drawn beside it: the header alone, the skeleton, or a run's results. It knows
 * which model it shows, so a new one redraws only what differs ([resultsChange]). Made with the screen's view, once
 * the list has the padding it rests with.
 */
internal class MatchesResults(
    val list: RecyclerView,
    private val adapter: MatchesAdapter,
    private val route: RouteDecoration
) {
    /** The model whose results are in the list, or null while it shows none (loading, empty). */
    private var drawn: MatchesModel? = null

    /** The list's top padding from the layout; while loading it also clears the header floating over it. */
    private val restingTop = list.paddingTop
    private val resources get() = list.resources

    /** True while only the header shows and the results wait; their rows are built meanwhile. */
    private var waiting = false

    /** While the results wait, builds their rows one at a time between frames ([MatchesAdapter.buildRowAhead]). */
    private val rowsAhead = MessageQueue.IdleHandler { waiting && adapter.buildRowAhead(list) }

    init {
        list.layoutManager = WholeListLayoutManager(list.context)
        list.adapter = adapter
        // Rows open with a layout transition (MatchesAdapter.toggle); an item animator would fight it.
        list.itemAnimator = null
        list.addItemDecoration(route)
    }

    /** Starts the list below the loading header, [height] tall, whatever height it has. */
    fun startBelow(height: Int) {
        val top = restingTop + height
        if (list.paddingTop == top) return
        list.updatePadding(top = top)
        // A list keeps its rows where they were when its padding changes, which would leave "You" and the
        // closest match under the header; start it again from the top.
        list.scrollToPosition(0)
    }

    /** Back to where the list rests without the loading header. */
    fun startAtTop() = list.updatePadding(top = restingTop)

    /** "Your matches" and "You are here" only, with [subtitle]: the route grows from them later. */
    fun showHeaderOnly(subtitle: String) {
        list.translationY = 0f
        startAtTop()
        list.isVisible = true
        drawn = null
        adapter.showHeaderOnly(subtitle)
        route.setExpanded(null, animate = false)
        route.skeleton = false
        route.progress = 0f
        list.scrollToPosition(0)
        waiting = true
        Looper.myQueue().addIdleHandler(rowsAhead)
    }

    /** The skeleton of the route, while the model works. */
    fun showSkeleton() {
        waiting = false
        list.isVisible = true
        drawn = null
        adapter.showSkeleton()
        route.setExpanded(null, animate = false)
        list.scrollToPosition(0)
        route.skeleton = true
        route.progress = 1f
    }

    /**
     * Puts [model]'s results in the list. A plain show opens the row [expanded]; with [reveal] every row starts
     * closed and hidden, and arrives as the line reaches it.
     */
    fun submit(model: MatchesModel, subtitle: String, expanded: String?, reveal: Boolean) {
        waiting = false
        adapter.restoreExpanded(if (reveal) null else expanded)
        adapter.submit(
            model.results, model.profile?.skills.orEmpty(), subtitle, resources.resultsFromText(model), reveal,
            answersChanged = model.answersChanged, updateReason = resources.updateReasonText(model)
        )
        route.setExpanded(if (reveal) null else adapter.expandedPosition(), animate = false)
        drawn = model
    }

    /** The whole route, drawn to its end and in its place. */
    fun showInFull() {
        route.skeleton = false
        route.progress = 1f
    }

    /**
     * Results already on screen: redraws only what [model] changes, and calls [redraw] when that is everything.
     * Drawing the whole list again would snap an open row shut and back, so going offline changes the "Results from"
     * line alone.
     */
    fun refresh(model: MatchesModel, redraw: () -> Unit) {
        when (resultsChange(drawn, model)) {
            ResultsChange.NONE -> Unit
            ResultsChange.HEADER_ONLY -> {
                adapter.updateHeader(
                    resources.resultsFromText(model), model.answersChanged, resources.updateReasonText(model)
                )
                drawn = model
            }
            ResultsChange.ALL -> redraw()
        }
    }

    fun hide() {
        waiting = false
        drawn = null
        list.isVisible = false
    }

    /**
     * Puts TalkBack on "Your matches" once the route is drawn, so a screen-reader user starts at the top of the results
     * rather than wherever the loading view left them. Without a screen reader this does nothing.
     */
    fun focusHeading() {
        list.findViewHolderForAdapterPosition(0)?.itemView?.findViewById<View>(R.id.title)
            ?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
    }

    fun release() {
        Looper.myQueue().removeIdleHandler(rowsAhead)
        route.cancel()
    }
}

/** "Based on 5 skills, a bachelor's degree and 2 years of coding." */
internal fun Resources.matchesSubtitle(header: MatchesHeader): String = getString(
    R.string.matches_subtitle,
    getQuantityString(R.plurals.skills_count, header.skillCount, header.skillCount),
    getString(header.educationPhrase),
    getQuantityString(R.plurals.years_count, header.years, header.years)
)

private fun Resources.resultsFromText(model: MatchesModel): String? =
    model.resultsFrom?.let { getString(R.string.matches_results_from, runDate(it)) }

private fun Resources.updateReasonText(model: MatchesModel): String? =
    model.updateBlock?.let { updateBlockerText(it) }
