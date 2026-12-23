package ke.ac.strathmore.pathfinder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TestOverridesTest {

    @Test
    fun aNormalBuildUsesItsOwnServerMatcherAndFiles() {
        // Only the instrumented flow tests set these; anything else means the app would talk to a fake.
        assertNull(TestOverrides.apiBaseUrl)
        assertNull(TestOverrides.matcher)
        assertNull(TestOverrides.filePrefix)
        assertEquals("pathfinder.db", dataFileName(DB_NAME))
    }
}
