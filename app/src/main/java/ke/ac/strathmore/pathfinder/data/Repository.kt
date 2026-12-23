package ke.ac.strathmore.pathfinder.data

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import ke.ac.strathmore.pathfinder.BuildConfig
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.engine.MatchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

class Repository(context: Context) {

    private val appContext = context.applicationContext
    val dao: PathFinderDao = AppDatabase.get(context).dao()
    val catalog: CareerCatalog = CareerCatalog.load(context)
    val skillCatalog: SkillCatalog = SkillCatalog.load(context)
    /** Developer profiles behind the scores: the on-device models' in play, the model API's in study. */
    val trainRows: Int = context.resources.getInteger(R.integer.pf_model_train_rows).takeIf { it > 0 }
        ?: skillCatalog.trainRows
    /** assets/calibration.json: the figures for model.pfm in play, for the model API's model in study. */
    val calibration: Calibration = Calibration.load(context)
    /** assets/calibration_wants.json, for model_wants.pfm (play only; study has no such file, so it is empty). */
    val wantsCalibration: Calibration = Calibration.load(context, WANTS_CALIBRATION_ASSET)

    private val client: RecommendClient by lazy {
        RecommendClient(TestOverrides.apiBaseUrl ?: BuildConfig.API_BASE_URL, skillCatalog)
    }
    private val gson = Gson()

    /**
     * The on-device models (play flavour): model.pfm, and model_wants.pfm when the build has it, each loaded from the
     * assets on first use (LocalMatcher). A failed load is not kept, so it throws [ModelUnavailableException] again on
     * the next try. Touch it off the main thread.
     */
    private val localMatcher: LocalMatcher by lazy {
        LocalMatcher(
            loadBase = { localEngine(MODEL_ASSET, calibration) },
            loadWants = if (appContext.hasAsset(MODEL_WANTS_ASSET)) {
                { localEngine(MODEL_WANTS_ASSET, wantsCalibration) }
            } else {
                null
            }
        )
    }

    private fun localEngine(asset: String, calibration: Calibration): MatchEngine = loadEngine(
        modelBytes = { appContext.assets.open(asset).use { it.readBytes() } },
        factsJson = { appContext.assets.open(FACTS_ASSET).bufferedReader().use { it.readText() } },
        catalog = skillCatalog,
        calibration = calibration
    )

    /** Which calibration file and which model versions belong to a run or a profile (both play models in play). */
    val calibrations = Calibrations(calibration, wantsCalibration, skillCatalog.modelVersion)

    /** The flavour's matcher (data/Matcher.kt): RemoteMatcher in study, LocalMatcher in play. */
    private val flavourMatcher: Matcher by lazy {
        if (matchingIsLocal) Matcher { profile -> localMatcher.recommend(profile) } else RemoteMatcher(client)
    }
    private val matcher: Matcher get() = TestOverrides.matcher ?: flavourMatcher

    /**
     * The on-device engine in the play flavour, loaded on first access (off the main thread), or null in the study
     * flavour and when the model file could not be loaded.
     */
    val engine: MatchEngine?
        get() = if (matchingIsLocal) runCatching { localMatcher.engine }.getOrNull() else null

    /** Options often used together (play: assets/skill_links.json; study has no file, so no links). */
    val skillLinks: SkillLinks by lazy { SkillLinks.load(appContext) }

    /**
     * Each family's live score for [profile] on the phone (the Skills live strip), or null in the study flavour and
     * when the model file cannot be loaded. Never throws.
     */
    suspend fun liveScores(profile: Profile): Map<String, Double>? {
        if (!matchingIsLocal) return null
        return try {
            withContext(Dispatchers.Default) { localMatcher }.scores(profile)
        } catch (e: ModelUnavailableException) {
            // The strip waits instead; the same failure reaches the student as the match error when they match.
            Log.w(TAG, "Live scores unavailable", e)
            null
        }
    }

    /**
     * Runs [block] on the on-device engine that scores [profile] (the wants model when the profile has wants and the
     * build has that model), off the main thread and after any match in progress. Null in the study flavour and when
     * the model file could not be loaded.
     */
    suspend fun <T> withEngine(profile: Profile, block: (MatchEngine) -> T): T? {
        val local = if (matchingIsLocal) {
            withContext(Dispatchers.IO) { runCatching { localMatcher }.getOrNull() }
        } else {
            null
        }
        return local?.withEngine(profile, block)
    }

    /**
     * One match from the flavour's matcher. Throws on any failure so Matching shows its error: offline, a timeout or a
     * server error for the remote model, [ModelUnavailableException] for a damaged model file on the phone.
     */
    suspend fun recommend(profile: Profile): RecommendResult = withContext(Dispatchers.IO) {
        matcher.recommend(profile)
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

    private companion object {
        const val TAG = "Repository"
    }
}

/**
 * Shape of the stored profile JSON. The study sync reads it too, and sends the skills as they were saved. Years is a
 * plain number: only runs are stored, and a run always has one (runs saved by earlier versions read back the same).
 */
private fun Context.hasAsset(name: String): Boolean =
    runCatching { assets.list("")?.contains(name) == true }.getOrDefault(false)

private const val MODEL_ASSET = "model.pfm"
private const val MODEL_WANTS_ASSET = "model_wants.pfm"
private const val WANTS_CALIBRATION_ASSET = "calibration_wants.json"
private const val FACTS_ASSET = "family_facts.json"

/** [wants] is null when there are none, so it is left out of the JSON: a run without wants is stored as before. */
internal data class ProfileSnapshot(
    val educationId: String?,
    val years: Int,
    val skills: List<String>,
    val wants: List<String>? = null
)

/** The profile as stored with each run. */
fun encodeProfile(profile: Profile): String {
    val years = requireNotNull(profile.years) { "years not chosen" }
    val wants = profile.wants.toList().ifEmpty { null }
    return Gson().toJson(ProfileSnapshot(profile.educationId, years, profile.skills.toList(), wants))
}

/**
 * Reads a stored profile back. Skills and wants the current catalog doesn't offer (an older survey spelling, an option
 * the model dropped) are left out, so they can't be sent or shown as picked.
 */
fun decodeProfile(json: String, catalog: SkillCatalog): Profile {
    val p = Gson().fromJson(json, ProfileSnapshot::class.java)
    val known = { name: String -> catalog.option(name) != null }
    // A run saved before wants existed has no "wants" key, so it reads back with none (Gson leaves the field null).
    return Profile(p.educationId, p.years, p.skills.filterTo(linkedSetOf(), known),
        p.wants.orEmpty().filterTo(linkedSetOf(), known))
}
