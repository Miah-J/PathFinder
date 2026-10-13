package ke.ac.strathmore.pathfinder.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName

/**
 * How often the top family was the developer's real family, measured on the model's held-out test rows.
 * For a score band, [min] and [max] are percents and a score belongs when min <= score < max (100 belongs to the
 * band whose max is 100). For the early-career figure they are years of coding, 0 to [max], both included.
 * [top1Correct] is 0 to 1 and [n] is how many test rows it comes from.
 */
data class Band(val min: Int, val max: Int, val top1Correct: Double, val n: Int) {
    fun contains(score: Int): Boolean =
        score >= min && (score < max || (max >= TOP_SCORE && score <= TOP_SCORE))

    private companion object {
        const val TOP_SCORE = 100
    }
}

/**
 * The figures in assets/calibration.json, written by `ml/check_model.py --export-calibration`. A missing, empty or
 * damaged file gives a calibration with no bands, so the screens leave the figure out instead of inventing one.
 */
class Calibration(json: String) {

    val modelVersion: String?
    val bands: List<Band>
    /** Test rows with two years of coding or fewer ([Band.max] is the years). Null when the file has no such figure. */
    val earlyCareer: Band?

    init {
        val file = try {
            Gson().fromJson(json, FileShape::class.java)
        } catch (e: JsonParseException) {
            null
        }
        modelVersion = file?.modelVersion
        // A band with no rows has no figure; leaving it out means no sentence is shown for those scores.
        bands = file?.bands.orEmpty().mapNotNull { b ->
            val min = b.min ?: return@mapNotNull null
            val max = b.max ?: return@mapNotNull null
            val share = b.top1Correct ?: return@mapNotNull null
            val n = b.n ?: return@mapNotNull null
            if (n <= 0 || share !in 0.0..1.0) null else Band(min, max, share, n)
        }
        earlyCareer = file?.earlyCareer?.let { e ->
            val years = e.maxYears
            val share = e.top1Correct
            val n = e.n
            if (years == null || share == null || n == null || n <= 0 || share !in 0.0..1.0) null
            else Band(0, years, share, n)
        }
    }

    /** The band the top family's score falls in, or null when the file has no figure for it. */
    fun band(topScore: Int): Band? = bands.firstOrNull { it.contains(topScore) }

    private class FileShape(
        @SerializedName("model_version") val modelVersion: String?,
        val bands: List<BandShape>?,
        @SerializedName("early_career") val earlyCareer: EarlyShape?
    )

    private class BandShape(
        val min: Int?,
        val max: Int?,
        @SerializedName("top1_correct") val top1Correct: Double?,
        val n: Int?
    )

    private class EarlyShape(
        @SerializedName("max_years") val maxYears: Int?,
        @SerializedName("top1_correct") val top1Correct: Double?,
        val n: Int?
    )

    companion object {
        /** Reads assets/calibration.json; an absent or unreadable file gives an empty calibration. */
        fun load(context: Context): Calibration = Calibration(
            try {
                context.assets.open("calibration.json").bufferedReader().use { it.readText() }
            } catch (e: java.io.IOException) {
                ""
            }
        )
    }
}
