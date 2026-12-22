package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import ke.ac.strathmore.pathfinder.data.matchingIsLocal
import kotlinx.coroutines.launch

/**
 * Whether a network really reaches the internet: it offers internet ([internet]) and Android has checked that it gets
 * through ([validated]). A Wi-Fi sign-in page (captive portal) offers internet but is never validated, so it counts as
 * offline: a match there fails, and the error should say so rather than blame PathFinder's server.
 */
internal fun hasWorkingInternet(internet: Boolean, validated: Boolean): Boolean = internet && validated

private fun NetworkCapabilities?.reachesInternet(): Boolean = this != null && hasWorkingInternet(
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
    hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
)

/**
 * Whether the phone has a working internet connection now ([hasWorkingInternet]). In a build that matches on the phone
 * ([matchingIsLocal]) nothing needs a connection, so this is always true there and no screen waits for one.
 */
fun Context.isOnline(): Boolean {
    // Stopgap for the play flavour: task X2 removes the connection gates from play's screens, and this line with them.
    if (matchingIsLocal) return true
    val cm = getSystemService(ConnectivityManager::class.java)
    return cm.getNetworkCapabilities(cm.activeNetwork).reachesInternet()
}

/**
 * Calls [onChange] now with whether the phone has a working internet connection ([isOnline]), then again on the main
 * thread each time that changes, until this screen's view is destroyed. Call it from onViewCreated.
 */
fun Fragment.watchConnection(onChange: (online: Boolean) -> Unit) {
    // Stopgap for the play flavour: task X2 removes the connection gates from play's screens, and this branch with them.
    if (matchingIsLocal) {
        onChange(true) // nothing in this build needs a connection (see isOnline)
        return
    }
    val cm = requireContext().getSystemService(ConnectivityManager::class.java)
    var shown = requireContext().isOnline()
    onChange(shown)
    // Network callbacks arrive on a background thread; the view's scope brings them to the main thread and drops any
    // that land after the view has gone. A network is validated a moment after it becomes available, and its
    // capabilities change often for other reasons (signal strength), so only a change in the answer is passed on.
    val owner = viewLifecycleOwner
    fun report(online: Boolean) {
        owner.lifecycleScope.launch {
            if (online == shown) return@launch
            shown = online
            onChange(online)
        }
    }
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = report(cm.getNetworkCapabilities(network).reachesInternet())
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
            report(capabilities.reachesInternet())
        override fun onLost(network: Network) = report(false)
    }
    cm.registerDefaultNetworkCallback(callback)
    owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = cm.unregisterNetworkCallback(callback)
    })
}
