package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YearsStepTest {

    @Test
    fun firstPlusGivesOne() {
        assertEquals(1, steppedYears(null, 1))
    }

    @Test
    fun minusDoesNothingWhileUnset() {
        assertNull(steppedYears(null, -1))
    }

    @Test
    fun zeroIsTheFloor() {
        assertEquals(0, steppedYears(1, -1))
        assertNull(steppedYears(0, -1))
    }

    @Test
    fun capsAtTheModelsLimit() {
        assertEquals(MAX_YEARS, steppedYears(MAX_YEARS - 1, 1))
        assertNull(steppedYears(MAX_YEARS, 1))
        assertEquals(50, MAX_YEARS)
    }
}

class CountStartTest {

    @Test
    fun countsFromTheNumberOnScreen() {
        // A second pick mid-count starts where the first count had got to, not from the saved value.
        assertEquals(7, countStart("7"))
    }

    @Test
    fun countsFromZeroWhileUnset() {
        assertEquals(0, countStart("–"))
    }
}
