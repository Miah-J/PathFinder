package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.AppViewModel

/**
 * Puts Matches in its error state as a failed run leaves it: the connection at the moment it failed and whether the
 * on-device model was damaged, then the Failed state. Those two flags have private setters (a run sets them), so the
 * test writes them directly instead of making a real call.
 */
internal fun AppViewModel.failAs(online: Boolean, modelDamaged: Boolean = false) {
    AppViewModel::class.java.getDeclaredField("failedOnline").apply { isAccessible = true }.setBoolean(this, online)
    AppViewModel::class.java.getDeclaredField("failedModelDamaged").apply { isAccessible = true }
        .setBoolean(this, modelDamaged)
    matchState.value = AppViewModel.MatchState.Failed("screenshot", modelDamaged)
}
