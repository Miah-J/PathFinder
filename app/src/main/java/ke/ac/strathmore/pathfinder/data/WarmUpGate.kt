package ke.ac.strathmore.pathfinder.data

/**
 * Decides when to wake the model API before the student asks for matches. The first call on a new connection spends
 * about 1.5 s of its 2 s looking the server up and setting up TLS (measured 13 Oct 2026), so a warm-up while the
 * profile is being filled in leaves "Find my matches" a connection that is already open. At most once per
 * [intervalMs], kept under the 4 minutes after which Azure's load balancer drops an idle connection; never offline.
 */
class WarmUpGate(private val intervalMs: Long = WARM_UP_INTERVAL_MS, private val now: () -> Long) {

    private var lastAt: Long? = null

    /** True when a warm-up should start now; it then counts as started. An offline ask does not count. */
    fun tryStart(online: Boolean): Boolean {
        if (!online) return false
        val time = now()
        lastAt?.let { if (time - it < intervalMs) return false }
        lastAt = time
        return true
    }

    /** The warm-up did not reach the server, so the next screen may try again. */
    fun failed() {
        lastAt = null
    }
}

const val WARM_UP_INTERVAL_MS = 3 * 60_000L
