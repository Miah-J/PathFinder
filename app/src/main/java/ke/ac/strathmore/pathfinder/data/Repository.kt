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

    private val client: RecommendClient by lazy { RecommendClient(BuildConfig.API_BASE_URL, skillCatalog) }
    private val gson = Gson()

    /** Asks the remote model. Throws on any failure (offline, timeout, server error) so Matching shows its error. */
    suspend fun recommend(profile: Profile): RecommendResult = withContext(Dispatchers.IO) {
        client.recommend(profile)
    }

    /** Stores a finished run and returns it as saved, with the row id Room assigned. */
    suspend fun saveRun(profile: Profile, result: RecommendResult): RunEntity {
        val top = result.recommendations.first()
        val run = RunEntity(
            uuid = UUID.randomUUID().toString(),
            createdAt = System.currentTimeMillis(),
            skillCount = profile.skills.size,
            topLabel = top.label,
            topScore = top.score,
            resultsJson = gson.toJson(result.recommendations),
            profileJson = encodeProfile(profile),
            modelVersion = result.modelVersion.ifEmpty { null }
        )
        return run.copy(id = dao.insertRun(run))
    }

    fun decodeResults(json: String): List<Recommendation> =
        gson.fromJson(json, Array<Recommendation>::class.java).toList()

    fun decodeProfile(json: String): Profile = decodeProfile(json, skillCatalog)
}

private data class ProfileSnapshot(val educationId: String?, val years: Int, val skills: List<String>)

/** The profile as stored with each run. */
fun encodeProfile(profile: Profile): String =
    Gson().toJson(ProfileSnapshot(profile.educationId, profile.years, profile.skills.toList()))

/**
 * Reads a stored profile back. Skills the current catalog doesn't offer (an older survey spelling, an option the
 * model dropped) are left out, so they can't be sent or shown as picked.
 */
fun decodeProfile(json: String, catalog: SkillCatalog): Profile {
    val p = Gson().fromJson(json, ProfileSnapshot::class.java)
    return Profile(p.educationId, p.years, p.skills.filterTo(linkedSetOf()) { catalog.option(it) != null })
}
