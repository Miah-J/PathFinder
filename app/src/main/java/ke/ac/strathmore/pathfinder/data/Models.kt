package ke.ac.strathmore.pathfinder.data

import com.google.gson.annotations.SerializedName

/** One ranked career family returned by the model. [label] is the model's class label, e.g. "Data/AI". */
data class Recommendation(
    val label: String,
    val score: Int,
    val reasons: List<String> = emptyList()
)

data class Role(val name: String, val desc: String)

/** Static content for one career family, loaded from assets/careers.json. */
data class CareerFamily(
    val label: String,
    val name: String,
    val description: String,
    val roles: List<Role>,
    @SerializedName("common_skills") val commonSkills: List<String>,
    @SerializedName("gap_notes") val gapNotes: Map<String, String>?,
    @SerializedName("in_demand") val inDemand: List<String>? = null
)

data class Education(val id: String, val label: String, val surveyValue: String)

/**
 * Everything the user entered. Kept in the ViewModel and saved with each run. [years] is null until the user picks a
 * number on About; a run can't start before then, so every saved run has it. [wants] are the options the student
 * wants to work with (catalog names, the same names as skills); empty when the step was skipped, and for every run
 * saved before wants existed. Only the play flavour's wants model reads them; the model API never receives them.
 */
data class Profile(
    val educationId: String?,
    val years: Int?,
    val skills: Set<String>,
    val wants: Set<String> = emptySet()
) {
    /**
     * This profile with [name] picked. Once the student has said what they want to work with, a new pick is wanted too
     * (Interests shows it ticked); a step that was skipped stays skipped. A pick already there keeps its answer.
     */
    fun withSkill(name: String): Profile = if (name in skills) this else copy(
        skills = LinkedHashSet(skills + name),
        wants = if (wants.isEmpty()) wants else LinkedHashSet(wants + name)
    )
}

/** A match needs at least this many skills. Skills gates its button on it and Profile explains it. */
const val MIN_SKILLS = 3
