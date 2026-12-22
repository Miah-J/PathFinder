package ke.ac.strathmore.pathfinder.data

import android.content.Context
import android.util.Log
import com.google.gson.JsonElement
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import java.io.IOException

/**
 * Which options developers often ticked together, from assets/skill_links.json (ml/export_model.py, `skill_links`):
 * for each option, others ticked with it at least 1.5 times as often as chance, strongest first. Keys in the file are
 * model columns, "<Question>_<Option>"; here they are option names, and an option under two questions (Supabase)
 * merges its lists, strongest first. Co-occurrence, not the model: it suggests what to check, never a score.
 */
class SkillLinks(json: String) {

    /** Why the file gave no links, when it could not be read as JSON; null when it parsed (even with no links). */
    val problem: JsonParseException?

    private val byOption: Map<String, List<String>>

    init {
        var failure: JsonParseException? = null
        byOption = try {
            parse(json)
        } catch (e: JsonParseException) {
            // A damaged file means no suggestions, never a crash; the cause is kept for whoever loaded it.
            failure = e
            emptyMap()
        }
        problem = failure
    }

    /** Options often used with [option], strongest first; empty when the file has none. */
    fun linked(option: String): List<String> = byOption[option].orEmpty()

    companion object {
        private const val TAG = "SkillLinks"

        /** "LanguageHaveWorkedWith_C++" -> "C++". Question names hold no underscore; option names may. */
        fun optionOf(column: String): String = column.substringAfter('_', column)

        /**
         * Reads the file as a JSON tree and keeps only what has the right shape: a `links` object of arrays of
         * objects with a string `column` and a numeric `lift`. Anything else is skipped, so only a file that is not
         * JSON at all throws.
         */
        private fun parse(json: String): Map<String, List<String>> {
            val root = JsonParser.parseString(json)
            val links = if (root.isJsonObject) root.asJsonObject.get("links") else null
            if (links == null || !links.isJsonObject) return emptyMap()
            val merged = LinkedHashMap<String, MutableMap<String, Double>>()
            links.asJsonObject.entrySet().forEach { (key, list) ->
                val from = optionOf(key)
                val into = merged.getOrPut(from) { LinkedHashMap() }
                if (list.isJsonArray) list.asJsonArray.forEach { add(from, it, into) }
            }
            return merged.mapValues { (_, lifts) -> lifts.entries.sortedByDescending { it.value }.map { it.key } }
        }

        /** Adds one link from [from], keeping the higher lift when the option already has one. */
        private fun add(from: String, element: JsonElement, into: MutableMap<String, Double>) {
            if (!element.isJsonObject) return
            val link = element.asJsonObject
            val column = link.get("column")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            val lift = link.get("lift")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            val to = column?.asString?.let(::optionOf)
            if (to == null || lift == null || to == from) return
            val value = lift.asDouble
            if (value > (into[to] ?: Double.NEGATIVE_INFINITY)) into[to] = value
        }

        /** Reads the play flavour's assets/skill_links.json; absent (study) or unreadable gives no links. */
        fun load(context: Context): SkillLinks {
            val text = try {
                context.assets.open("skill_links.json").bufferedReader().use { it.readText() }
            } catch (e: IOException) {
                Log.w(TAG, "No skill links: assets/skill_links.json could not be read", e)
                ""
            }
            return SkillLinks(text).also { links ->
                links.problem?.let { Log.w(TAG, "No skill links: assets/skill_links.json is not valid JSON", it) }
            }
        }
    }
}
