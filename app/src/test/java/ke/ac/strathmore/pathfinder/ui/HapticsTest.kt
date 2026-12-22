package ke.ac.strathmore.pathfinder.ui

import androidx.core.view.HapticFeedbackConstantsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HapticsTest {

    @Test
    fun feelsMapToCompatConstants() {
        assertEquals(HapticFeedbackConstantsCompat.TOGGLE_ON, Feel.TOGGLE_ON.constant(35))
        assertEquals(HapticFeedbackConstantsCompat.TOGGLE_OFF, Feel.TOGGLE_OFF.constant(35))
        assertEquals(HapticFeedbackConstantsCompat.SEGMENT_TICK, Feel.SEGMENT.constant(35))
        assertEquals(HapticFeedbackConstantsCompat.SEGMENT_FREQUENT_TICK, Feel.SEGMENT_REPEAT.constant(35))
        assertEquals(HapticFeedbackConstantsCompat.CONFIRM, Feel.CONFIRM.constant(35))
        assertEquals(HapticFeedbackConstantsCompat.REJECT, Feel.REJECT.constant(35))
        assertEquals(HapticFeedbackConstantsCompat.SEGMENT_TICK, Feel.LEAD.constant(35))
    }

    @Test
    fun rejectIsSilentBelow30() {
        assertNull(Feel.REJECT.constant(29))
        assertEquals(HapticFeedbackConstantsCompat.REJECT, Feel.REJECT.constant(30))
    }

    @Test
    fun everyOtherFeelHasAConstantOnApi24() {
        Feel.values().filter { it != Feel.REJECT }.forEach { feel ->
            assertNotNull("$feel on API 24", feel.constant(24))
        }
    }
}
