package ke.ac.strathmore.pathfinder.flows

import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Matcher
import ke.ac.strathmore.pathfinder.data.ModelUnavailableException
import ke.ac.strathmore.pathfinder.data.TestOverrides
import kotlinx.coroutines.awaitCancellation
import org.junit.rules.ExternalResource
import org.junit.rules.TestRule

/**
 * The play flavour matches on the phone, with no network, so the flows use the real on-device model and replace it
 * only to make a match fail (a damaged model file, the one failure play has) or never finish.
 */
object Flavour {
    fun rule(): TestRule = object : ExternalResource() {
        override fun after() {
            TestOverrides.matcher = null
        }
    }

    /** The next match uses the real model. */
    fun matchSucceeds() {
        TestOverrides.matcher = null
    }

    fun nextMatchFails() {
        TestOverrides.matcher = Matcher { throw ModelUnavailableException("damaged in a test", null) }
    }

    fun nextMatchHangs() {
        TestOverrides.matcher = Matcher { awaitCancellation() }
    }

    /** The error title a failed match shows. */
    val errorTitle: Int = R.string.error_model_title
}
