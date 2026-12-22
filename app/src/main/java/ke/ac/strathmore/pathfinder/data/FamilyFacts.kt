package ke.ac.strathmore.pathfinder.data

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

/**
 * What the model's training rows say about each career family, read from assets/family_facts.json (written by
 * ml/export_model.py from the same training rows as model.pfm). Options are keyed there by model column,
 * "<Question>_<Option>"; [fact] combines an option's columns. Pure Kotlin: the caller reads the asset.
 */
class FamilyFacts(json: String) {

    /**
     * For one family and one option: [share] of the family's developers who ticked it (among rows whose survey year
     * asked), and [lift], that share minus everyone's share. Both are 0 when the file has nothing for the option.
     */
    data class Fact(val share: Double, val lift: Double)

    val modelVersion: String
    val surveyYears: List<Int>

    private val trainRows: Map<String, Int>
    private val options: Map<String, Map<String, OptionShape>>

    init {
        val file = Gson().fromJson(json, FileShape::class.java)
        modelVersion = file.modelVersion
        surveyYears = file.surveyYears
        trainRows = file.families.mapValues { it.value.trainN }
        options = file.families.mapValues { it.value.options }
    }

    /** Training rows of [family], or null for a family the file does not have. */
    fun trainRows(family: String): Int? = trainRows[family]

    /** The largest share and the largest lift over [option]'s columns (Supabase has two). */
    fun fact(family: String, option: SkillOption): Fact {
        val byColumn = options[family] ?: return NONE
        var share = 0.0
        var lift = 0.0
        var found = false
        for (question in option.columns) {
            val entry = byColumn["${question}_${option.name}"] ?: continue
            val s = entry.share ?: 0.0
            if (!found) {
                share = s
                lift = entry.lift
                found = true
            } else {
                share = maxOf(share, s)
                lift = maxOf(lift, entry.lift)
            }
        }
        return if (found) Fact(share, lift) else NONE
    }

    private class FileShape(
        @SerializedName("model_version") val modelVersion: String,
        @SerializedName("survey_years") val surveyYears: List<Int>,
        val families: Map<String, FamilyShape>
    )

    private class FamilyShape(@SerializedName("train_n") val trainN: Int, val options: Map<String, OptionShape>)

    private class OptionShape(val share: Double?, val lift: Double)

    private companion object {
        val NONE = Fact(0.0, 0.0)
    }
}
