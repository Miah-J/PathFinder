package ke.ac.strathmore.pathfinder.data.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The play flavour's wants model (src/play/assets/model_wants.pfm) against scikit-learn: every row of
 * engine_golden_play_wants.json must score within 1e-12. Its real rows are test rows that ticked at least one want,
 * and its app rows carry 1 to 12 wants, because the app only ever sends this model a profile with wants.
 */
class WantsTreeModelTest {

    private val model = TreeModel.read(File("src/play/assets/model_wants.pfm").readBytes())
    private val golden = EngineGolden.read("src/test/resources/engine_golden_play_wants.json")

    @Test
    fun everyGoldenRowScoresLikeScikitLearn() {
        assertScoresLikeScikitLearn(model, golden)
    }

    @Test
    fun theFileCarriesTheWantsModel() {
        assertEquals("2026-12-22-hgb-plain-tau-2023-26-allq-thin1-wants", model.version)
        assertEquals(522, model.columns.size)
        assertEquals(256, model.columns.count { "WantToWorkWith_" in it })
    }

    @Test
    fun everyGoldenRowAsksAtLeastOneWant() {
        val wants = model.columns.withIndex().filter { "WantToWorkWith_" in it.value }.map { it.index }
        assertTrue(golden.rows.all { row -> wants.any { row.x[it] == 1.0 } })
    }
}
