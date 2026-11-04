package ke.ac.strathmore.pathfinder.data

import android.content.Context
import com.google.gson.Gson
import ke.ac.strathmore.pathfinder.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

class Repository(context: Context) {

    val dao: PathFinderDao = AppDatabase.get(context).dao()
    val catalog: CareerCatalog = CareerCatalog.load(context)
    val skillCatalog: SkillCatalog = SkillCatalog.load(context)
    val calibration: Calibration = Calibration.load(context)

    private val client: RecommendClient by lazy { RecommendClient(BuildConfig.API_BASE_URL, skillCatalog) }
    private val gson = Gson()

    /** Asks the remote model. Throws on any failure (offline, timeout, server error) so Matching shows its error. */
    suspend fun recommend(profile: Profile): RecommendResult = withContext(Dispatchers.IO) {
        client.recommend(profile)
    }

    /** Wakes the model API and opens a connection to it before a match. Throws on failure; callers ignore it. */
    suspend fun warmUp() = withContext(Dispatchers.IO) {
        client.warmUp()
    }

    /**
     * Stores a finished run and returns it as saved, with the row id Room assigned. [participantCode] is the study code
     * in force now (null when the student is not taking part); only runs that carry one are ever synced.
     */
    suspend fun saveRun(profile: Profile, result: RecommendResult, participantCode: String?): RunEntity {
        val top = result.recommendations.first()
        val run = RunEntity(
            uuid = UUID.randomUUID().toString(),
            createdAt = System.currentTimeMillis(),
            skillCount = profile.skills.size,
            topLabel = top.label,
            topScore = top.score,
            resultsJson = gson.toJson(result.recommendations),
            profileJson = encodeProfile(profile),
            modelVersion = result.modelVersion.ifEmpty { null },
            participantCode = participantCode
        )
        return run.copy(id = dao.insertRun(run))
    }

    fun decodeResults(json: String): List<Recommendation> =
        gson.fromJson(json, Array<Recommendation>::class.java).toList()

    fun decodeProfile(json: String): Profile = decodeProfile(json, skillCatalog)
}

/**
 * Shape of the stored profile JSON. The study sync reads it too, and sends the skills as they were saved. Years is a
 * plain number: only runs are stored, and a run always has one (runs saved by earlier versions read back the same).
 */
internal data class ProfileSnapshot(val educationId: String?, val years: Int, val skills: List<String>)

/** The profile as stored with each run. */
fun encodeProfile(profile: Profile): String {
    val years = requireNotNull(profile.years) { "years not chosen" }
    return Gson().toJson(ProfileSnapshot(profile.educationId, years, profile.skills.toList()))
}

/**
 * Reads a stored profile back. Skills the current catalog doesn't offer (an older survey spelling, an option the
 * model dropped) are left out, so they can't be sent or shown as picked.
 */
fun decodeProfile(json: String, catalog: SkillCatalog): Profile {
    val p = Gson().fromJson(json, ProfileSnapshot::class.java)
    return Profile(p.educationId, p.years, p.skills.filterTo(linkedSetOf()) { catalog.option(it) != null })
}
