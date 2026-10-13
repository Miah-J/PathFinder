package ke.ac.strathmore.pathfinder.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WarmUpGateTest {

    private var clock = 0L
    private val gate = WarmUpGate(intervalMs = 180_000, now = { clock })

    @Test
    fun firstAskStartsAWarmUp() {
        assertTrue(gate.tryStart(online = true))
    }

    @Test
    fun screensShownSoonAfterDoNotCallAgain() {
        gate.tryStart(online = true)
        clock = 60_000
        assertFalse(gate.tryStart(online = true))
    }

    @Test
    fun afterTheIntervalItWarmsAgain() {
        gate.tryStart(online = true)
        clock = 180_000
        assertTrue(gate.tryStart(online = true))
    }

    @Test
    fun offlineNeverCallsAndDoesNotUseUpTheInterval() {
        assertFalse(gate.tryStart(online = false))
        clock = 1_000
        assertTrue(gate.tryStart(online = true))
    }

    @Test
    fun aFailedWarmUpCanTryAgainOnTheNextScreen() {
        gate.tryStart(online = true)
        gate.failed()
        clock = 5_000
        assertTrue(gate.tryStart(online = true))
    }
}
