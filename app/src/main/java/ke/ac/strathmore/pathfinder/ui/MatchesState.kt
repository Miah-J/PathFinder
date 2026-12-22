package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity

/**
 * What the Matches screen shows. Matching is not a screen of its own any more: it is the first state of Matches, so
 * the results grow out of the loading view instead of replacing it.
 */
sealed interface MatchesUi {
    /** The model is working. The step card shows [step] (0 to 2) in progress over a skeleton of the route. */
    data class Loading(val step: Int) : MatchesUi

    /**
     * Matching on the phone, so nothing shows yet: the run has had less than [LOADING_GRACE_MS], or its results wait
     * for the screen's entering transition to end so the route draws itself in full view.
     */
    data object Pending : MatchesUi

    /** Results just arrived and the route draws itself. Happens once per run. */
    data object Revealing : MatchesUi

    /** Results on screen in full: after the reveal, or on any later visit. */
    data object Shown : MatchesUi

    /** Matching failed. "Open earlier results" is offered only when an earlier run exists ([hasEarlier]). */
    data class Failed(val hasEarlier: Boolean) : MatchesUi

    /** No run yet. */
    data object Empty : MatchesUi
}

/** Where Cancel, or system back, goes while matches are loading. */
enum class CancelAction {
    /** Show the earlier results that were on screen before this run. */
    SHOW_EARLIER,

    /** First run: there is nothing to show, so go back to Skills with the picks intact. */
    BACK_TO_SKILLS
}

/**
 * How long after the reveal starts the trunk begins to grow. From the loading state it waits for the old header to
 * leave and the route to settle; from [MatchesUi.Pending] the header and "You" are already in place, so it starts at
 * once.
 */
fun trunkDelayAfter(previous: MatchesUi?): Long = if (previous == MatchesUi.Pending) 0L else Motion.TRUNK_DELAY

/** A run on the phone shows its loading state only if it is still going this long after it started. */
const val LOADING_GRACE_MS = 150L

/**
 * The screen state for a match state. [hasEarlier] says a run is saved on the phone; [revealed] says this run's route
 * has already been drawn, so returning to the tab shows it without drawing it again.
 * When matching runs on the phone ([local]), a run shows nothing until [graceOver] ([LOADING_GRACE_MS] after it
 * started), and its reveal waits until the screen has [entered]. A remote run ignores both.
 */
fun reduce(
    state: MatchState,
    hasEarlier: Boolean,
    revealed: Boolean,
    local: Boolean = false,
    graceOver: Boolean = true,
    entered: Boolean = true
): MatchesUi = when (state) {
    is MatchState.Running -> if (local && !graceOver) MatchesUi.Pending else MatchesUi.Loading(state.step)
    MatchState.Done -> when {
        revealed -> MatchesUi.Shown
        local && !entered -> MatchesUi.Pending
        else -> MatchesUi.Revealing
    }
    is MatchState.Failed -> MatchesUi.Failed(hasEarlier)
    MatchState.Idle -> if (hasEarlier) MatchesUi.Shown else MatchesUi.Empty
}

/** Cancel while loading: back to the earlier results if there are any, otherwise back to Skills. */
fun onCancel(hasEarlier: Boolean): CancelAction =
    if (hasEarlier) CancelAction.SHOW_EARLIER else CancelAction.BACK_TO_SKILLS

/**
 * Whether the bottom navigation shows in [ui]. It stays away while matching runs and on the error, where there is
 * nowhere useful to go; during the reveal the route brings it in after its third family ([NAV_BAR_AFTER_STOPS]).
 */
fun navBarShownFor(ui: MatchesUi): Boolean = ui is MatchesUi.Shown || ui is MatchesUi.Empty

/**
 * Whether the screen handles system back itself in [ui]: while loading it cancels, and on the error it leaves the
 * error (to earlier results, or to Skills on a first run) instead of closing the app from an empty Matches.
 */
fun handlesBack(ui: MatchesUi): Boolean =
    ui is MatchesUi.Loading || ui is MatchesUi.Pending || ui is MatchesUi.Failed

/**
 * Whether Matches may show or hide the bottom navigation now: only while it is the current screen
 * ([currentDestinationId]). Its view can be alive and started while another screen is current, during the exit
 * transition to Career family or the preview of a back swipe from it that is then let go.
 */
fun matchesOwnsNavBar(currentDestinationId: Int?): Boolean = currentDestinationId == R.id.matchesFragment

/** Family stops the route reaches before the bottom navigation arrives, so it comes after the route, not before. */
const val NAV_BAR_AFTER_STOPS = 3

/**
 * Everything Matches draws from. Its sources re-emit for changes the screen does not show (the study sync stamps
 * each stored run), so the screen compares models and redraws only what differs ([resultsChange]).
 * [resultsFrom] is when the results on screen were made, set only while offline ([resultsFromFor]); [hasEarlierRun]
 * is null until the phone's runs have been read.
 */
data class MatchesModel(
    val ui: MatchesUi,
    val results: List<Recommendation>,
    val profile: Profile?,
    val resultsFrom: Long?,
    val hasEarlierRun: Boolean?,
    /** The answers changed since the run on screen: the header offers "Update my matches". */
    val answersChanged: Boolean = false,
    /** Why the banner's button can't run yet ([bannerBlocker]), or null when it can. Null without the banner. */
    val updateBlock: UpdateBlocker? = null,
    /** What the error state says went wrong ([failureCopy]); null unless matching failed. */
    val failure: FailureCopy? = null
)

/**
 * Why the banner's "Update my matches" can't run yet, or null when it can. The banner shows only for a run that is
 * already saved and answers that changed since, so it follows the rules of Profile's button: Skills lets Done through
 * at any count while editing, so the draft can hold fewer skills than a run needs.
 */
fun bannerBlocker(draft: Profile, online: Boolean): UpdateBlocker? =
    updateBlocker(draft, hasRun = true, changed = true, online = online)

/**
 * This model with the banner's fields set from the [draft], whether it [draftChanged] since the run, and [online].
 * Only shown results carry the banner: saving a run marks the draft unchanged while the screen still says "Ranking",
 * and that flip should not make a new model to draw.
 */
fun MatchesModel.withBanner(draft: Profile, draftChanged: Boolean, online: Boolean): MatchesModel {
    val banner = draftChanged && ui == MatchesUi.Shown
    return copy(answersChanged = banner, updateBlock = if (banner) bannerBlocker(draft, online) else null)
}

/** The newest run's time for the "Results from" line, which shows only while offline. Null when it is hidden. */
fun resultsFromFor(runs: List<RunEntity>, online: Boolean): Long? = if (online) null else runs.firstOrNull()?.createdAt

/** How much of the results on screen a new model changes. */
enum class ResultsChange {
    NONE,

    /** Only the header's "Results from" line or answers-changed banner and its button: open rows keep their state. */
    HEADER_ONLY,

    /** The results or the answers behind them: the whole route is drawn again. */
    ALL
}

/** What going from [drawn], the model whose results are on screen (null when none are), to [next] changes. */
fun resultsChange(drawn: MatchesModel?, next: MatchesModel): ResultsChange = when {
    drawn == null || drawn.results != next.results || drawn.profile != next.profile -> ResultsChange.ALL
    drawn.resultsFrom != next.resultsFrom || drawn.answersChanged != next.answersChanged ||
        drawn.updateBlock != next.updateBlock -> ResultsChange.HEADER_ONLY
    else -> ResultsChange.NONE
}

/**
 * Whether Matches came back after the app was closed in the background ([restoredRun]: restored, and opened to run)
 * with a first run that died with it: nothing was saved, so rather than "No matches yet" it goes back to Skills with
 * the picks intact, as a cancel does.
 */
fun lostFirstRun(restoredRun: Boolean, ui: MatchesUi, hasEarlierRun: Boolean): Boolean =
    restoredRun && ui == MatchesUi.Empty && !hasEarlierRun

/** What the error state says went wrong. */
enum class FailureCopy {
    /** The phone had no connection: "PathFinder couldn't connect", and that earlier results still open. */
    OFFLINE,

    /** The phone was online but PathFinder's server could not be reached: nothing about the student's internet. */
    SERVER,

    /** The on-device model file could not be loaded (play flavour): reinstalling fixes it. */
    MODEL
}

/**
 * The error copy for [ui]: a failed run blames the connection only when the phone had none as it failed ([online]
 * false). A phone that had a connection failed to reach the server (a lookup that failed after a network change, a timeout, a server
 * error), and telling the student to check their internet would send them looking for a fault they don't have.
 * Null unless the run failed.
 */
fun failureCopy(ui: MatchesUi, online: Boolean, modelDamaged: Boolean = false): FailureCopy? = when {
    ui !is MatchesUi.Failed -> null
    modelDamaged -> FailureCopy.MODEL
    online -> FailureCopy.SERVER
    else -> FailureCopy.OFFLINE
}
