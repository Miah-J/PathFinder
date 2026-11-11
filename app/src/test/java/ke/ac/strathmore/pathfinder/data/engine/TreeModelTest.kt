package ke.ac.strathmore.pathfinder.data.engine

import com.google.gson.Gson
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The phone's tree evaluator against scikit-learn: every row of engine_golden.json (written by ml/export_model.py
 * from the same model as assets/model.pfm) must score within 1e-12 of the stored probabilities.
 */
class TreeModelTest {

    private class Golden(val classes: List<String>, val columns: List<String>, val rows: List<Row>)
    private class Row(val kind: String, val x: List<Double?>, val p: List<Double>)

    private val bytes = File("src/main/assets/model.pfm").readBytes()
    private val model = TreeModel.read(bytes)
    private val golden = Gson().fromJson(File("src/test/resources/engine_golden.json").readText(), Golden::class.java)

    private fun Row.input() = DoubleArray(x.size) { x[it] ?: Double.NaN }

    @Test
    fun everyGoldenRowScoresLikeScikitLearn() {
        assertEquals(golden.classes, model.classes)
        assertEquals(golden.columns, model.columns)
        assertEquals(250, golden.rows.count { it.kind == "test" })
        assertEquals(250, golden.rows.count { it.kind == "app" })
        assertTrue("the real rows must include missing cells", golden.rows.any { r -> r.x.any { it == null } })
        var largest = 0.0
        val out = DoubleArray(model.classes.size)
        for (row in golden.rows) {
            model.probabilities(row.input(), out)
            for (c in out.indices) largest = maxOf(largest, Math.abs(out[c] - row.p[c]))
        }
        println("TreeModel: largest difference from scikit-learn over ${golden.rows.size} rows = $largest")
        assertTrue("largest difference $largest", largest < 1e-12)
    }

    @Test
    fun theFileCarriesTheShippedModel() {
        assertEquals("2026-10-13-hgb-sqrt-2023-25-allq", model.version)
        assertEquals(6, model.classes.size)
        assertEquals(266, model.columns.size)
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
