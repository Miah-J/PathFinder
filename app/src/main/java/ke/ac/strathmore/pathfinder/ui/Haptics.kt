package ke.ac.strathmore.pathfinder.ui

import android.os.Build
import android.view.View
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat

/**
 * What a touch should feel like. Call sites say what happened, not which vibration to play. There is no haptic on
 * navigation, the bottom bar, Continue or share.
 */
enum class Feel {
    /** Something was switched on: a chip picked, a family saved. */
    TOGGLE_ON,
    /** Something was switched off: a chip unpicked or removed from the tray, a family unsaved. */
    TOGGLE_OFF,
    /** A choice among options: a tab, an education level, years up or down, a row opening or closing. */
    SEGMENT,
    /** The same choice repeating while a button is held. */
    SEGMENT_REPEAT,
    /** The work succeeded: results ready, feedback recorded. */
    CONFIRM,
    /** The work failed. */
    REJECT,
    /** Another family takes the lead on the Skills live strip. */
    LEAD
}

/**
 * The AndroidX constant for this feel on a phone running [sdk], or null for no haptic. AndroidX swaps in the closest
 * older effect on older phones (down to API 24, no permission needed). REJECT is the exception: below API 30 its
 * stand-in is a long buzz, so it stays silent there.
 */
fun Feel.constant(sdk: Int = Build.VERSION.SDK_INT): Int? = when (this) {
    Feel.TOGGLE_ON -> HapticFeedbackConstantsCompat.TOGGLE_ON
    Feel.TOGGLE_OFF -> HapticFeedbackConstantsCompat.TOGGLE_OFF
    Feel.SEGMENT -> HapticFeedbackConstantsCompat.SEGMENT_TICK
    Feel.SEGMENT_REPEAT -> HapticFeedbackConstantsCompat.SEGMENT_FREQUENT_TICK
    Feel.CONFIRM -> HapticFeedbackConstantsCompat.CONFIRM
    Feel.REJECT -> if (sdk >= 30) HapticFeedbackConstantsCompat.REJECT else null
    Feel.LEAD -> HapticFeedbackConstantsCompat.SEGMENT_TICK
}

/** Plays [feel] on this view. The system's touch feedback setting still applies. */
fun View.feel(feel: Feel) {
    val constant = feel.constant() ?: return
    ViewCompat.performHapticFeedback(this, constant)
}
