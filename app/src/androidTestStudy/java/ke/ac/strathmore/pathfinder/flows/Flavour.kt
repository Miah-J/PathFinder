package ke.ac.strathmore.pathfinder.flows

import ke.ac.strathmore.pathfinder.FakeApi
import ke.ac.strathmore.pathfinder.R
import org.junit.rules.TestRule

/** The study flavour asks the model API, so the flows answer for it through [FakeApi]. */
object Flavour {
    /** The current test's model API. */
    lateinit var api: FakeApi
        private set

    fun rule(): TestRule = FakeApi().also { api = it }

    fun matchSucceeds() = api.enqueueMatch()

    /** A server error, twice, because the app tries a 5xx once more before it gives up. */
    fun nextMatchFails() {
        repeat(2) { api.enqueueFailure(SERVER_ERROR) }
    }

    fun nextMatchHangs() = api.enqueueSlowMatch()

    /** The error title a failed match shows while the phone is online. */
    val errorTitle: Int = R.string.error_server_title

    private const val SERVER_ERROR = 500
}
