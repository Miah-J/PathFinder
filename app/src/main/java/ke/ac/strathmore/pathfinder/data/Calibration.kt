package ke.ac.strathmore.pathfinder.data

import android.content.Context
import com.google.gson.Gson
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
 * How often the top family was right for test rows that ticked [min] to [max] skills, both included ([max] is
 * Int.MAX_VALUE for an open last bucket, "13 or more"). From calibration.json's "by_skill_count" (version 2).
 */
data class SkillCountBand(val min: Int, val max: Int, val top1Correct: Double, val n: Int) {
    fun contains(count: Int): Boolean = count in min..max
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
    /**
     * The share of probability the close set of families must cover (0.9 for a 90% set), from "set_threshold". Null
     * when the file has none or the value is not a share above 0 and at most 1; the engine then falls back to the
     * top family plus the next one when it is a close call.
     */
    val setThreshold: Double?
    /** Accuracy by number of skills ticked (empty when the file has no such table). */
    val bySkillCount: List<SkillCountBand>

    init {
        // This runs when the app starts, so whatever is wrong with the file, the app must still open: any failure
        // leaves the calibration empty.
        val parsed = try {
            parse(json)
        } catch (e: RuntimeException) {
            Parsed(null, emptyList(), null)
        }
        modelVersion = parsed.modelVersion
        bands = parsed.bands
        earlyCareer = parsed.earlyCareer
        setThreshold = parsed.setThreshold
        bySkillCount = parsed.bySkillCount
    }

    /** The by-skill-count figure for a profile of [count] skills, or null when the file has none for it. */
    fun skillCountBand(count: Int): SkillCountBand? = bySkillCount.firstOrNull { it.contains(count) }

    /** The band the top family's score falls in, or null when the file has no figure for it. */
    fun band(topScore: Int): Band? = bands.firstOrNull { it.contains(topScore) }

    /**
     * Like [band], but only when [runModelVersion] is the model this file measured. A hit rate from one model says
     * nothing true about another, so a run from a different or unknown model gets no figure.
     */
    fun bandForRun(topScore: Int, runModelVersion: String?): Band? =
        if (runModelVersion != null && runModelVersion == modelVersion) band(topScore) else null

    private class Parsed(
        val modelVersion: String?,
        val bands: List<Band>,
        val earlyCareer: Band?,
        val setThreshold: Double? = null,
        val bySkillCount: List<SkillCountBand> = emptyList()
    )

    private class FileShape(
        @SerializedName("model_version") val modelVersion: String?,
        val bands: List<BandShape?>?,
        @SerializedName("early_career") val earlyCareer: EarlyShape?,
        @SerializedName("set_threshold") val setThreshold: Double?,
        @SerializedName("by_skill_count") val bySkillCount: List<SkillCountShape?>?
    )

    private class SkillCountShape(
        val min: Int?,
        val max: Int?,
        @SerializedName("top1_correct") val top1Correct: Double?,
        val n: Int?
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
        private fun parse(json: String): Parsed {
            val file = Gson().fromJson(json, FileShape::class.java) ?: return Parsed(null, emptyList(), null)
            // A missing entry or a band with no rows has no figure; leaving it out means no sentence is shown for it.
            val bands = file.bands.orEmpty().filterNotNull().mapNotNull { b ->
                val min = b.min ?: return@mapNotNull null
                val max = b.max ?: return@mapNotNull null
                val share = b.top1Correct ?: return@mapNotNull null
                val n = b.n ?: return@mapNotNull null
                if (n <= 0 || share !in 0.0..1.0) null else Band(min, max, share, n)
            }
            val earlyCareer = file.earlyCareer?.let { e ->
                val years = e.maxYears
                val share = e.top1Correct
                val n = e.n
                if (years == null || share == null || n == null || n <= 0 || share !in 0.0..1.0) null
                else Band(0, years, share, n)
            }
            val setThreshold = file.setThreshold?.takeIf { it > 0.0 && it <= 1.0 }
            val bySkillCount = file.bySkillCount.orEmpty().filterNotNull().mapNotNull { b ->
                val min = b.min ?: return@mapNotNull null
                val share = b.top1Correct ?: return@mapNotNull null
                val n = b.n ?: return@mapNotNull null
                val max = b.max ?: Int.MAX_VALUE
                if (n <= 0 || share !in 0.0..1.0 || max < min) null else SkillCountBand(min, max, share, n)
            }
            return Parsed(file.modelVersion, bands, earlyCareer, setThreshold, bySkillCount)
        }

        /**
         * Reads assets/[name] (calibration.json; the play flavour's wants model has calibration_wants.json). An absent
         * or unreadable file gives an empty calibration.
         */
        fun load(context: Context, name: String = "calibration.json"): Calibration = Calibration(
            try {
                context.assets.open(name).bufferedReader().use { it.readText() }
            } catch (e: java.io.IOException) {
                ""
            }
        )
    }
}

/**
 * The calibration files of the models a build matches with. In play: [base] (calibration.json, model.pfm) and [wants]
 * (calibration_wants.json, model_wants.pfm). In study there is no wants file, so [wants] is empty and everything is
 * [base], the model API's figures; [catalogVersion] is then the current model.
 */
class Calibrations(val base: Calibration, val wants: Calibration, private val catalogVersion: String) {

    /**
     * The file measured on the model that scored a run: the wants file when [modelVersion] is the model it names,
     * otherwise [base] (whose figures still apply only if it names that model, as [Calibration.bandForRun] checks).
     */
    fun forVersion(modelVersion: String?): Calibration =
        if (modelVersion != null && modelVersion == wants.modelVersion) wants else base

    /** The file for the model that will score [profile] under the skip rule (LocalMatcher). */
    fun forProfile(profile: Profile): Calibration =
        if (matchingIsLocal && usesWantsModel(profile, wants.modelVersion != null)) wants else base

    /** True when [modelVersion] is a model this build matches with: either play model, or study's catalog model. */
    fun isCurrent(modelVersion: String): Boolean =
        if (matchingIsLocal) modelVersion == base.modelVersion || modelVersion == wants.modelVersion
        else modelVersion == catalogVersion
}
