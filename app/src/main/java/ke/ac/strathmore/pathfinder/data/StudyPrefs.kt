package ke.ac.strathmore.pathfinder.data

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.content.edit
import java.util.Locale

/**
 * The Phase 2 study code (P00–P99) this phone's student entered, or null when they are not taking part. Runs and
 * answers created while a code is set are stamped with it and synced; nothing else is.
 */
class StudyPrefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(dataFileName(FILE), Context.MODE_PRIVATE)

    var participantCode: String?
        get() = prefs.getString(KEY_CODE, null)
        set(value) {
            require(value == null || CODE_PATTERN.matches(value)) { "Not a study code" }
            prefs.edit { if (value == null) remove(KEY_CODE) else putString(KEY_CODE, value) }
        }

    /** Empties the file and waits until that is on disk ("Delete everything"). Off the main thread. */
    @SuppressLint("ApplySharedPref", "UseKtx") // the caller says it is deleted, so the write must have happened
    fun clear() {
        prefs.edit().clear().commit()
    }

    companion object {
        /** Same rule as the server. `[0-9]`, not `\d`: Android's ICU regex engine lets `\d` match other scripts' digits. */
        val CODE_PATTERN = Regex("^P[0-9]{2}$")

        private const val FILE = "study"
        private const val KEY_CODE = "participant_code"

        /** What the student typed as a study code ("p07" is read as P07), or null if it is not one. */
        fun parseCode(input: String): String? =
            input.trim().uppercase(Locale.ROOT).takeIf { CODE_PATTERN.matches(it) }
    }
}
