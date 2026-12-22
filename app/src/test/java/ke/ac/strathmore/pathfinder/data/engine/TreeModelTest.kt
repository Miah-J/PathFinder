package ke.ac.strathmore.pathfinder.data.engine

import com.google.gson.Gson
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** One golden file written by ml/export_model.py from the same bundle as a .pfm: rows and their probabilities. */
internal class EngineGolden(
    @com.google.gson.annotations.SerializedName("model_version") val modelVersion: String,
    val classes: List<String>,
    val columns: List<String>,
    val rows: List<Row>
) {
    class Row(val kind: String, val x: List<Double?>, val p: List<Double>) {
        fun input() = DoubleArray(x.size) { x[it] ?: Double.NaN }
    }

    companion object {
        fun read(path: String): EngineGolden = Gson().fromJson(File(path).readText(), EngineGolden::class.java)
    }
}

/**
 * Every golden row scored by [model] must come within 1e-12 of scikit-learn's calibrated probabilities (temperature
 * and prior adjustment applied, as in the bundle). Returns the largest difference.
 */
internal fun assertScoresLikeScikitLearn(model: TreeModel, golden: EngineGolden): Double {
    assertEquals(golden.modelVersion, model.version)
    assertEquals(golden.classes, model.classes)
    assertEquals(golden.columns, model.columns)
    assertEquals(250, golden.rows.count { it.kind == "test" })
    assertEquals(250, golden.rows.count { it.kind == "app" })
    var largest = 0.0
    val out = DoubleArray(model.classes.size)
    for (row in golden.rows) {
        model.probabilities(row.input(), out)
        for (c in out.indices) largest = maxOf(largest, Math.abs(out[c] - row.p[c]))
    }
    println("TreeModel ${model.version}: largest difference from scikit-learn over ${golden.rows.size} rows = $largest")
    assertTrue("largest difference $largest", largest < 1e-12)
    return largest
}

/**
 * The phone's tree evaluator against scikit-learn, on the play flavour's no-wants model: every row of
 * engine_golden_play.json (written by ml/export_model.py from the same bundle as src/play/assets/model.pfm) must score
 * within 1e-12 of the stored probabilities. The wants model has its own test (WantsTreeModelTest). The shipped
 * model's engine_golden.json was retired on 22 Dec 2026: its model file is no longer in the app (the study flavour
 * asks the API), so there was nothing left for it to check.
 */
class TreeModelTest {

    private val bytes = File("src/play/assets/model.pfm").readBytes()
    private val model = TreeModel.read(bytes)
    private val golden = EngineGolden.read("src/test/resources/engine_golden_play.json")

    @Test
    fun everyGoldenRowScoresLikeScikitLearn() {
        assertTrue("the real rows must include missing cells", golden.rows.any { r -> r.x.any { it == null } })
        assertScoresLikeScikitLearn(model, golden)
    }

    @Test
    fun theFileCarriesTheNoWantsModel() {
        assertEquals("2026-12-22-hgb-plain-tau-2023-26-allq-thin1", model.version)
        assertEquals(6, model.classes.size)
        assertEquals(266, model.columns.size)
        assertTrue(model.columns.none { "WantToWorkWith" in it })
    }

    @Test
    fun probabilitiesSumToOneAndReuseTheOutputArray() {
        val out = DoubleArray(model.classes.size)
        val returned = model.probabilities(golden.rows.first().input(), out)
        assertTrue(returned === out)
        assertEquals(1.0, out.sum(), 1e-12)
    }

    @Test
    fun aRowOfTheWrongWidthIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { model.probabilities(DoubleArray(3)) }
    }

    @Test
    fun aWrongMagicIsRefusedByName() {
        val bad = bytes.copyOf().also { it[3] = '2'.code.toByte() }
        val e = assertThrows(IllegalArgumentException::class.java) { TreeModel.read(bad) }
        assertTrue(e.message!!, e.message!!.contains("magic"))
    }

    @Test
    fun aTruncatedFileIsRefusedByName() {
        for (size in listOf(0, 3, 20, bytes.size / 2, bytes.size - 1)) {
            val e = assertThrows(IllegalArgumentException::class.java) { TreeModel.read(bytes.copyOf(size)) }
            assertTrue("$size: ${e.message}", e.message!!.contains("truncated"))
        }
    }

    @Test
    fun trailingBytesAreRefused() {
        val e = assertThrows(IllegalArgumentException::class.java) { TreeModel.read(bytes + byteArrayOf(0)) }
        assertTrue(e.message!!, e.message!!.contains("trailing"))
    }

    @Test
    fun aNodeIndexOutOfRangeIsRefusedByName() {
        val e = assertThrows(IllegalArgumentException::class.java) { TreeModel.read(withLeftChildOfRoot(Int.MAX_VALUE)) }
        assertTrue(e.message!!, e.message!!.contains("out of range"))
    }

    @Test
    fun aChildThatPointsBackwardsIsRefused() {
        // A child must come after its parent, which also rules out a loop in a damaged file.
        val e = assertThrows(IllegalArgumentException::class.java) { TreeModel.read(withLeftChildOfRoot(0)) }
        assertTrue(e.message!!, e.message!!.contains("out of range"))
    }

    @Test
    fun aFeatureIndexOutOfRangeIsRefusedByName() {
        val copy = bytes.copyOf()
        val b = ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN)
        b.putShort(featureOffset(b), 9999.toShort())
        val e = assertThrows(IllegalArgumentException::class.java) { TreeModel.read(copy) }
        assertTrue(e.message!!, e.message!!.contains("feature"))
    }

    @Test
    fun meanTimePerPredictionIsPrinted() {
        val rows = golden.rows.filter { it.kind == "app" }.map { it.input() }
        val out = DoubleArray(model.classes.size)
        repeat(2_000) { model.probabilities(rows[it % rows.size], out) }        // warm-up
        val n = 10_000
        val start = System.nanoTime()
        for (i in 0 until n) model.probabilities(rows[i % rows.size], out)
        val micros = (System.nanoTime() - start) / 1_000.0 / n
        println("TreeModel: mean %.1f microseconds per prediction over %,d predictions (JVM)".format(micros, n))
    }

    // --- byte offsets in the PFM1 layout, for the damaged-file tests ---

    private fun header(b: ByteBuffer): IntArray {
        val classes = b.getShort(4).toInt() and 0xFFFF
        val trees = b.getInt(8)
        val nodes = b.getInt(12)
        return intArrayOf(classes, trees, nodes)
    }

    private fun featureOffset(b: ByteBuffer): Int {
        val (classes, trees, _) = header(b).toList()
        return 16 + 16 + 16 * classes + 4 * trees
    }

    /** A copy of the file whose first tree's root has its left child set to [index]. */
    private fun withLeftChildOfRoot(index: Int): ByteArray {
        val copy = bytes.copyOf()
        val b = ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN)
        val (_, _, nodes) = header(b).toList()
        val featureAt = featureOffset(b)
        val leftAt = featureAt + 2 * nodes + 8 * nodes + nodes
        val root = b.getInt(featureAt - 4 * header(b)[1])
        b.putInt(leftAt + 4 * root, index)
        return copy
    }
}
