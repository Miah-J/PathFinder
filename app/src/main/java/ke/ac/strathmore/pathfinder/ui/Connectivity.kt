package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/** Whether the phone has an internet connection now. */
fun Context.isOnline(): Boolean {
    val cm = getSystemService(ConnectivityManager::class.java)
    return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

/**
 * Calls [onChange] now with whether the phone has an internet connection, then again on the main thread each time
 * that changes, until this screen's view is destroyed. Call it from onViewCreated.
 */
fun Fragment.watchConnection(onChange: (online: Boolean) -> Unit) {
    val cm = requireContext().getSystemService(ConnectivityManager::class.java)
    onChange(requireContext().isOnline())
    // Network callbacks arrive on a background thread; the view's scope brings them to the main thread and drops any
    // that land after the view has gone.
    val owner = viewLifecycleOwner
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { owner.lifecycleScope.launch { onChange(true) } }
        override fun onLost(network: Network) { owner.lifecycleScope.launch { onChange(false) } }
    }
    cm.registerDefaultNetworkCallback(callback)
    owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = cm.unregisterNetworkCallback(callback)
    })
}
