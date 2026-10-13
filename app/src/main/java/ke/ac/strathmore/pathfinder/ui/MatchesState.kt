package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState

/**
 * What the Matches screen shows. Matching is not a screen of its own any more: it is the first state of Matches, so
 * the results grow out of the loading view instead of replacing it.
 */
sealed interface MatchesUi {
    /** The model is working. The step card shows [step] (0 to 2) in progress over a skeleton of the route. */
    data class Loading(val step: Int) : MatchesUi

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
 * The screen state for a match state. [hasEarlier] says a run is saved on the phone; [revealed] says this run's route
 * has already been drawn, so returning to the tab shows it without drawing it again.
 */
fun reduce(state: MatchState, hasEarlier: Boolean, revealed: Boolean): MatchesUi = when (state) {
    is MatchState.Running -> MatchesUi.Loading(state.step)
    MatchState.Done -> if (revealed) MatchesUi.Shown else MatchesUi.Revealing
    is MatchState.Failed -> MatchesUi.Failed(hasEarlier)
    MatchState.Idle -> if (hasEarlier) MatchesUi.Shown else MatchesUi.Empty
}

/** Cancel while loading: back to the earlier results if there are any, otherwise back to Skills. */
fun onCancel(hasEarlier: Boolean): CancelAction =
    if (hasEarlier) CancelAction.SHOW_EARLIER else CancelAction.BACK_TO_SKILLS
