package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectivityTest {

    @Test
    fun aNetworkThatReachedTheInternetIsOnline() {
        assertTrue(hasWorkingInternet(internet = true, validated = true))
    }

    @Test
    fun aWifiSignInPageCountsAsOffline() {
        // A captive portal offers internet but has not let the phone through, so Android never validates it: a match
        // or warm-up would fail, and the error should blame the connection, not the server.
        assertFalse(hasWorkingInternet(internet = true, validated = false))
    }

    @Test
    fun aNetworkWithoutInternetIsOffline() {
        assertFalse(hasWorkingInternet(internet = false, validated = false))
    }
}
