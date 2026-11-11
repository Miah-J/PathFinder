package ke.ac.strathmore.pathfinder.data.engine

import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The trained career-family model, evaluated on the phone. It reads assets/model.pfm, format "PFM1", defined once in
 * the docstring of ml/export_model.py, and gives the same six probabilities as scikit-learn's predict_proba.
 *
 * Scoring: raw[c] = baseline[c] + the leaves of class c's trees (tree t scores class t % classes); each tree goes left
 * when x <= threshold and a missing value (NaN, "not asked") follows the node's flag; then z = raw / temperature -
 * tau * logPrior and probabilities = softmax(z). Pure Kotlin, so it runs in JVM tests.
 */
class TreeModel private constructor(
    val version: String,
    /** The six family labels, in model order. */
    val classes: List<String>,
    /** Input columns, in model order. */
    val columns: List<String>,
    private val temperature: Double,
    private val tau: Double,
    private val baseline: DoubleArray,
    private val logPrior: DoubleArray,
    private val roots: IntArray,
    private val feature: ShortArray,
    private val threshold: DoubleArray,
    private val missingLeft: BooleanArray,
    private val left: IntArray,
    private val right: IntArray,
    private val value: DoubleArray
) {

    /** Fills [out] with the six probabilities for one input row; NaN in [x] means "not asked". */
    fun probabilities(x: DoubleArray, out: DoubleArray = DoubleArray(classes.size)): DoubleArray {
        require(x.size == columns.size) { "a row needs ${columns.size} values, not ${x.size}" }
        require(out.size == classes.size) { "out needs ${classes.size} slots, not ${out.size}" }
        val k = classes.size
        baseline.copyInto(out)                      // out holds the raw scores until the softmax
        for (t in roots.indices) {
            var node = roots[t]
            while (feature[node] >= 0) {
                val v = x[feature[node].toInt()]
                val goLeft = if (v.isNaN()) missingLeft[node] else v <= threshold[node]
                node = if (goLeft) left[node] else right[node]
            }
            out[t % k] += value[node]
        }
        var top = Double.NEGATIVE_INFINITY
        for (c in 0 until k) {
            out[c] = out[c] / temperature - tau * logPrior[c]
            if (out[c] > top) top = out[c]
        }
        var total = 0.0
        for (c in 0 until k) {
            out[c] = Math.exp(out[c] - top)
            total += out[c]
        }
        for (c in 0 until k) out[c] /= total
        return out
    }

    companion object {
        private val MAGIC = "PFM1".toByteArray(Charsets.US_ASCII)

        /** Parses a PFM1 file. Throws IllegalArgumentException naming the problem when the file is damaged. */
        fun read(bytes: ByteArray): TreeModel {
            require(bytes.size >= MAGIC.size) { "truncated model file (${bytes.size} bytes)" }
            require(bytes.copyOf(MAGIC.size).contentEquals(MAGIC)) { "not a PFM1 model file (wrong magic)" }
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            b.position(MAGIC.size)
            return try {
                parse(b).also { require(!b.hasRemaining()) { "model file has ${b.remaining()} trailing bytes" } }
            } catch (e: BufferUnderflowException) {
                throw IllegalArgumentException("truncated model file (${bytes.size} bytes)", e)
            }
        }

        private fun parse(b: ByteBuffer): TreeModel {
            val nClasses = b.short.toInt() and 0xFFFF
            val nFeatures = b.short.toInt() and 0xFFFF
            val nTrees = b.int
            val nNodes = b.int
            require(nClasses >= 2) { "model file names $nClasses classes" }
            require(nTrees >= 0 && nNodes > 0) { "model file has $nTrees trees and $nNodes nodes" }
            // 27 bytes a node (i16 feature, f64 threshold, u8 missing flag, u32 left and right, f64 value)
            require(nNodes.toLong() * 27 <= b.remaining()) { "truncated model file (too short for $nNodes nodes)" }
            val temperature = b.double
            val tau = b.double
            val baseline = DoubleArray(nClasses) { b.double }
            val logPrior = DoubleArray(nClasses) { b.double }
            val roots = IntArray(nTrees) { b.int }
            val feature = ShortArray(nNodes) { b.short }
            val threshold = DoubleArray(nNodes) { b.double }
            val missingLeft = BooleanArray(nNodes) { b.get().toInt() == 1 }
            val left = IntArray(nNodes) { b.int }
            val right = IntArray(nNodes) { b.int }
            val value = DoubleArray(nNodes) { b.double }
            val version = string(b)
            val classes = List(nClasses) { string(b) }
            val columns = List(nFeatures) { string(b) }

            for (t in 0 until nTrees) {
                require(roots[t] in 0 until nNodes) { "tree $t root ${roots[t]} is out of range" }
            }
            for (i in 0 until nNodes) {
                val f = feature[i].toInt()
                require(f < nFeatures) { "node $i uses feature $f, but the model has $nFeatures" }
                if (f >= 0) {
                    // Children come after their parent, so a walk always ends and never leaves the arrays.
                    require(left[i] in (i + 1) until nNodes && right[i] in (i + 1) until nNodes) {
                        "node $i child index out of range (left ${left[i]}, right ${right[i]}, nodes $nNodes)"
                    }
                }
            }
            require(temperature > 0.0 && !temperature.isNaN()) { "model temperature $temperature" }
            return TreeModel(version, classes, columns, temperature, tau, baseline, logPrior, roots, feature,
                threshold, missingLeft, left, right, value)
        }

        private fun string(b: ByteBuffer): String {
            val length = b.short.toInt() and 0xFFFF
            if (length > b.remaining()) throw BufferUnderflowException()
            val raw = ByteArray(length).also { b.get(it) }
            return String(raw, Charsets.UTF_8)
        }
    }
}
