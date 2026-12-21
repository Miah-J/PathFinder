package ke.ac.strathmore.pathfinder

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The R8 keep rules name the classes Gson reads by field name (proguard-rules.pro). A renamed or moved class would leave
 * its rule pointing at nothing and break only in a minified build, so every named class must still exist.
 */
class ProguardRulesTest {

    private val kept = File("proguard-rules.pro").readLines()
        .map { it.trim() }
        .filter { it.startsWith("-keep class ") }
        .map { it.removePrefix("-keep class ").substringBefore(' ') }

    @Test
    fun everyKeptClassExists() {
        assertTrue("the rules name the Gson classes", kept.size >= 20)
        for (name in kept) {
            assertTrue("$name is in a keep rule but no such class exists", runCatching { Class.forName(name) }.isSuccess)
        }
    }

    @Test
    fun theBlanketDataRuleIsGone() {
        assertTrue(kept.none { it.endsWith(".**") || it.endsWith(".*") })
    }
}
