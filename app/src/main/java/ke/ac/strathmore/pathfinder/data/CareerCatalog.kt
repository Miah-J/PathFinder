package ke.ac.strathmore.pathfinder.data

import android.content.Context
import com.google.gson.Gson

/** Reads assets/careers.json once. Works offline because it ships inside the app. */
class CareerCatalog(val families: List<CareerFamily>) {

    fun find(label: String): CareerFamily? =
        families.firstOrNull { it.label.equals(label, ignoreCase = true) }

    fun displayName(label: String): String = find(label)?.name ?: label

    private data class FileShape(val families: List<CareerFamily>)

    companion object {
        fun load(context: Context): CareerCatalog {
            val json = context.assets.open("careers.json").bufferedReader().use { it.readText() }
            val parsed = Gson().fromJson(json, FileShape::class.java)
            return CareerCatalog(parsed.families)
        }
    }
}
