package ke.ac.strathmore.pathfinder.data

import android.content.Context
import com.google.gson.Gson
import ke.ac.strathmore.pathfinder.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class Repository(context: Context) {

    val dao: PathFinderDao = AppDatabase.get(context).dao()
    val catalog: CareerCatalog = CareerCatalog.load(context)
    val usingDemoModel: Boolean = BuildConfig.USE_DEMO_MODEL

    private val api: PathFinderApi by lazy { PathFinderApi.create() }
    private val gson = Gson()

    /** Calls the API (or the demo recommender). Throws on network failure so the UI can show the error state. */
    suspend fun recommend(profile: Profile): List<Recommendation> = withContext(Dispatchers.IO) {
        if (usingDemoModel) {
            delay(900)
            DemoRecommender.recommend(profile, catalog)
        } else {
            api.recommend(profile.toRequest()).recommendations
                .map { Recommendation(it.career, it.matchScore.roundToInt(), it.reasons.orEmpty()) }
                .sortedByDescending { it.score }
        }
    }

    suspend fun saveRun(profile: Profile, results: List<Recommendation>): Long {
        val top = results.first()
        return dao.insertRun(
            RunEntity(
                createdAt = System.currentTimeMillis(),
                skillCount = profile.skills.size,
                topLabel = top.label,
                topScore = top.score,
                resultsJson = gson.toJson(results),
                profileJson = gson.toJson(ProfileSnapshot(profile.educationId, profile.years, profile.skills.toList()))
            )
        )
    }

    fun decodeResults(json: String): List<Recommendation> =
        gson.fromJson(json, Array<Recommendation>::class.java).toList()

    fun decodeProfile(json: String): Profile {
        val p = gson.fromJson(json, ProfileSnapshot::class.java)
        return Profile(p.educationId, p.years, p.skills.toSet())
    }

    private data class ProfileSnapshot(val educationId: String?, val years: Int, val skills: List<String>)
}
