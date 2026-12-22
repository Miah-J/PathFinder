package ke.ac.strathmore.pathfinder.data

import ke.ac.strathmore.pathfinder.BuildConfig
import ke.ac.strathmore.pathfinder.data.engine.MatchEngine
import ke.ac.strathmore.pathfinder.data.engine.ProfileEncoder
import ke.ac.strathmore.pathfinder.data.engine.TreeModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Where a match comes from. The study flavour asks the model API; the play flavour works it out on the phone. */
fun interface Matcher {
    suspend fun recommend(profile: Profile): RecommendResult
}

/** The study flavour's matcher: exactly what RecommendClient answers, nothing added. */
class RemoteMatcher(private val client: RecommendClient) : Matcher {
    override suspend fun recommend(profile: Profile): RecommendResult = client.recommend(profile)
}

/**
 * The play flavour's matcher: the exported models, evaluated on [dispatcher] (Dispatchers.Default). One run at a time,
 * because an engine reuses one encoded row.
 *
 * Two models, each loaded on first use: [engine] (assets/model.pfm, no want columns) and, when the build has one,
 * [wantsEngine] (assets/model_wants.pfm). The skip rule: a profile with at least one want is scored by the wants
 * model; a profile with none (the Interests step skipped, or a run saved before wants existed) by the other one,
 * because the wants model scores worse when its wants are all 0 than the no-wants model does. A load that fails is
 * not kept, so the next use tries again and throws [ModelUnavailableException] again.
 */
class LocalMatcher(
    private val loadBase: () -> MatchEngine,
    private val loadWants: (() -> MatchEngine)? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : Matcher {
    /** A matcher over one model that is already loaded (no wants model). */
    constructor(engine: MatchEngine, dispatcher: CoroutineDispatcher = Dispatchers.Default) :
        this({ engine }, null, dispatcher)

    private val lock = Mutex()
    private val base by lazy { loadBase() }
    private val wants by lazy { loadWants?.invoke() }

    /** The no-wants model's engine, loaded on first access. */
    val engine: MatchEngine get() = base

    /** The engine that scores [profile] under the skip rule, loading it on first use. */
    fun engineFor(profile: Profile): MatchEngine =
        if (usesWantsModel(profile, loadWants != null)) wants ?: base else base

    override suspend fun recommend(profile: Profile): RecommendResult =
        withContext(dispatcher) { lock.withLock { engineFor(profile).match(profile) } }

    /**
     * Runs [block] on the engine that scores [profile] (the same skip rule as [recommend], so a screen agrees with
     * Matches), on [dispatcher], one at a time with matches (the engine reuses one encoded row).
     */
    suspend fun <T> withEngine(profile: Profile, block: (MatchEngine) -> T): T =
        withContext(dispatcher) { lock.withLock { block(engineFor(profile)) } }

    /** Each family's score (0 to 100) for [profile], under the same lock: the Skills live strip. */
    suspend fun scores(profile: Profile): Map<String, Double> =
        withContext(dispatcher) { lock.withLock { engineFor(profile).scores(profile) } }
}

/**
 * The skip rule: the wants model scores a profile only when the build has one and the student picked at least one
 * want. Pure, so the rule is tested without a model.
 */
fun usesWantsModel(profile: Profile, hasWantsModel: Boolean): Boolean = hasWantsModel && profile.wants.isNotEmpty()

/** The model file could not be read or is damaged. Matches then show their own error, never a crash. */
class ModelUnavailableException(message: String, cause: Throwable?) : RuntimeException(message, cause)

/**
 * Builds the on-device engine from the model file ([modelBytes]), the family facts ([factsJson]), the skill catalog and
 * the calibration. Any failure, reading or parsing, becomes a [ModelUnavailableException].
 */
fun loadEngine(
    modelBytes: () -> ByteArray,
    factsJson: () -> String,
    catalog: SkillCatalog,
    calibration: Calibration
): MatchEngine = try {
    val model = TreeModel.read(modelBytes())
    MatchEngine(model, ProfileEncoder(model.columns, catalog), FamilyFacts(factsJson()), calibration)
} catch (e: Exception) {
    throw ModelUnavailableException("PathFinder's model could not be loaded: ${e.message}", e)
}

const val MATCHER_REMOTE = "remote"
const val MATCHER_LOCAL = "local"

/** True in builds that match on the phone (the play flavour): nothing then waits for, or depends on, a connection. */
val matchingIsLocal: Boolean get() = BuildConfig.MATCHER == MATCHER_LOCAL

/**
 * How long each step of Matching stays on screen at least. The remote model's steps are held 400 ms so they can be
 * read; on the phone a match takes milliseconds, and nothing is padded.
 */
fun minStepMsFor(local: Boolean): Long = if (local) 0L else 400L
