package ke.ac.strathmore.pathfinder.data

import android.content.Context
import com.google.gson.Gson

/**
 * Which options developers often ticked together, from assets/skill_links.json (ml/export_model.py, `skill_links`):
 * for each option, others ticked with it at least 1.5 times as often as chance, strongest first. Keys in the file are
 * model columns, "<Question>_<Option>"; here they are option names, and an option under two questions (Supabase)
 * merges its lists, strongest first. Co-occurrence, not the model: it suggests what to check, never a score.
 */
class SkillLinks(json: String) {

    private val byOption: Map<String, List<String>>

    init {
        byOption = try {
            parse(json)
        } catch (e: RuntimeException) {
            emptyMap() // a missing or damaged file means no suggestions, never a crash
        }
    }

    /** Options often used with [option], strongest first; empty when the file has none. */
    fun linked(option: String): List<String> = byOption[option].orEmpty()

    private class FileShape(val links: Map<String, List<LinkShape?>?>?)

    private class LinkShape(val column: String?, val lift: Double?)

    companion object {
        /** "LanguageHaveWorkedWith_C++" -> "C++". Question names hold no underscore; option names may. */
        fun optionOf(column: String): String = column.substringAfter('_', column)

        private fun parse(json: String): Map<String, List<String>> {
            val file = Gson().fromJson(json, FileShape::class.java) ?: return emptyMap()
            val merged = LinkedHashMap<String, MutableMap<String, Double>>()
            file.links.orEmpty().forEach { (key, links) ->
                val from = optionOf(key)
                val into = merged.getOrPut(from) { LinkedHashMap() }
                links.orEmpty().filterNotNull().forEach { link ->
                    val to = link.column?.let(::optionOf) ?: return@forEach
                    val lift = link.lift ?: return@forEach
                    if (to == from) return@forEach
                    if (lift > (into[to] ?: Double.NEGATIVE_INFINITY)) into[to] = lift
                }
            }
            return merged.mapValues { (_, lifts) -> lifts.entries.sortedByDescending { it.value }.map { it.key } }
        }

        /** Reads the play flavour's assets/skill_links.json; absent (study) or unreadable gives no links. */
        fun load(context: Context): SkillLinks = SkillLinks(
            try {
                context.assets.open("skill_links.json").bufferedReader().use { it.readText() }
            } catch (e: java.io.IOException) {
                ""
            }
        )
    }
}
