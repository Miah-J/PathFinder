package ke.ac.strathmore.pathfinder.data

import org.junit.Assert.assertNull
import org.junit.Test

class TestOverridesTest {

    @Test
    fun aNormalBuildUsesItsOwnServerAndMatcher() {
        // Only the instrumented flow tests set these; anything else means the app would talk to a fake.
        assertNull(TestOverrides.apiBaseUrl)
        assertNull(TestOverrides.matcher)
    }
}
