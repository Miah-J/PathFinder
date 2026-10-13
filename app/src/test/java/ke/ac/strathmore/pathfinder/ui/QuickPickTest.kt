package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The years quick picks on About: 0, 1, 2, 3, 5 and "10+". */
class QuickPickTest {

    @Test
    fun thePresetForTheYearsIsChecked() {
        assertTrue(presetChecked(preset = 3, years = 3))
        assertFalse(presetChecked(preset = 3, years = 4))
        assertTrue(presetChecked(preset = 0, years = 0))
    }

    @Test
    fun noPresetIsCheckedWhileYearsAreUnset() {
        assertFalse(presetChecked(preset = 0, years = null))
    }

    @Test
    fun tenPlusCoversTenAndMore() {
        assertTrue(presetChecked(preset = 10, years = 10))
        assertTrue(presetChecked(preset = 10, years = 23))
        assertFalse(presetChecked(preset = 10, years = 9))
    }

    @Test
    fun aPickChangesTheYearsOnlyWhenItIsNotAlreadyChecked() {
        assertTrue(pickChangesYears(picked = 3, years = 2))
        assertTrue(pickChangesYears(picked = 0, years = null))
        // A second tap on the checked pick, including "10+" at 14, keeps the years and the check.
        assertFalse(pickChangesYears(picked = 3, years = 3))
        assertFalse(pickChangesYears(picked = 10, years = 10))
        assertFalse(pickChangesYears(picked = 10, years = 14))
    }
}
