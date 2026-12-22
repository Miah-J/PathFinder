package ke.ac.strathmore.pathfinder.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

/**
 * One answer option. [name] is the exact survey string the API expects; it is what the profile, Room and the request
 * hold. [label] is the short text shown on screen (the name when the catalog gives no shorter one). [aliases] are
 * extra search terms such as "js". [columns] are the survey questions the option belongs to (one name can sit
 * under two questions, e.g. Supabase).
 */
data class SkillOption(
    val name: String,
    val label: String = name,
    val aliases: List<String> = emptyList(),
    val columns: List<String>
)

/**
 * The options shown in the profile builder, read from assets/skill_catalog.json. The file is generated from the
 * trained model (ml/export_catalog.py), so the app offers exactly the options the model knows, most popular first.
 */
class SkillCatalog(json: String) {

    data class Category(val key: String, val label: String, val options: List<SkillOption>)

    /** Options to take off a list and options to add, each with the index it takes in the new list. */
    data class ListChanges(val removed: Set<String>, val inserted: List<IndexedValue<SkillOption>>)

    val categories: List<Category>
    /** Developer profiles the study model was trained on. Screens show [Repository.trainRows]. */
    val trainRows: Int
    val modelVersion: String
    /** Every survey question an option belongs to, in catalog order. A request always carries all of them. */
    val columns: List<String>

    private val byName: Map<String, SkillOption>

    init {
        val file = Gson().fromJson(json, FileShape::class.java)
        categories = file.categories.map { cat ->
            Category(
                key = cat.key,
                label = CATEGORY_LABELS[cat.key] ?: cat.key,
                options = cat.options.map { o ->
                    SkillOption(o.name, o.label ?: o.name, o.aliases.orEmpty(), o.columns)
                }
            )
        }
        trainRows = file.trainRows
        modelVersion = file.modelVersion
        val all = categories.flatMap { it.options }
        columns = all.flatMap { it.columns }.distinct()
        byName = all.associateBy { it.name }
    }

    fun option(name: String): SkillOption? = byName[name]

    /** What to show for a survey name: its short label, or the name itself when the catalog doesn't know it. */
    fun label(name: String): String = byName[name]?.label ?: name

    /** Case-insensitive match on name, label or alias across all categories, in catalog (most popular first) order. */
    fun search(query: String): List<SkillOption> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return categories.flatMap { it.options }.filter { o ->
            o.name.contains(q, ignoreCase = true) ||
                o.label.contains(q, ignoreCase = true) ||
                o.aliases.any { it.contains(q, ignoreCase = true) }
        }
    }

    private class FileShape(
        @SerializedName("model_version") val modelVersion: String,
        @SerializedName("train_rows") val trainRows: Int,
        val categories: List<CategoryShape>
    )

    private class CategoryShape(val key: String, val options: List<OptionShape>)

    private class OptionShape(
        val name: String,
        val label: String?,
        val aliases: List<String>?,
        val columns: List<String>
    )

    companion object {
        /** Tab labels by catalog key. "plat" holds platforms, build tools and game engines, so it reads "Tools". */
        private val CATEGORY_LABELS = mapOf(
            "lang" to "Languages", "db" to "Databases", "plat" to "Tools", "fw" to "Frameworks"
        )

        val education = listOf(
            Education("sec", "Secondary school", "Secondary school (e.g. American high school, German Realschule or Gymnasium, etc.)"),
            Education("some", "At university, no degree yet", "Some college/university study without earning a degree"),
            Education("assoc", "Diploma or associate degree", "Associate degree (A.A., A.S., etc.)"),
            Education("bach", "Bachelor's degree", "Bachelor’s degree (B.A., B.S., B.Eng., etc.)"),
            Education("mast", "Master's degree or higher", "Master’s degree (M.A., M.S., M.Eng., MBA, etc.)"),
            Education("other", "Something else", "Other (please specify):")
        )

        fun educationById(id: String?): Education? = education.firstOrNull { it.id == id }

        /**
         * The options a list shows. Collapsed: the first [limit] plus any picked option past the cut, so a pick never
         * disappears; expanded: all of them. Order stays most popular first.
         */
        fun visibleOptions(
            options: List<SkillOption>,
            picked: Set<String>,
            expanded: Boolean,
            limit: Int = 20
        ): List<SkillOption> =
            if (expanded) options
            else options.filterIndexed { i, o -> i < limit || o.name in picked }

        /**
         * How to turn the option names on screen ([shown]) into [target] without touching the ones in both, so their
         * chips (and a screen reader's place) stay put. Both lists are in catalog order, as [visibleOptions] returns
         * them: remove [ListChanges.removed], then insert [ListChanges.inserted] in ascending index order.
         */
        fun listChanges(shown: List<String>, target: List<SkillOption>): ListChanges {
            val targetNames = target.mapTo(HashSet()) { it.name }
            val shownNames = shown.toHashSet()
            return ListChanges(
                removed = shown.filterNotTo(HashSet()) { it in targetNames },
                inserted = target.withIndex().filterNot { it.value.name in shownNames }
            )
        }

        fun load(context: Context): SkillCatalog =
            SkillCatalog(context.assets.open("skill_catalog.json").bufferedReader().use { it.readText() })
    }
}
