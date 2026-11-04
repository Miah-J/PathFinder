package ke.ac.strathmore.pathfinder.data

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** Request body for the API's POST /recommend (see docs/ML_PIPELINE.md §7). */
data class RecommendRequest(
    val answers: Map<String, List<String>>,
    @SerializedName("years_code") val yearsCode: Int
)

data class ApiRecommendation(
    val career: String,
    @SerializedName("match_score") val matchScore: Double,
    val reasons: List<String>?
)

data class RecommendResponse(
    @SerializedName("model_version") val modelVersion: String?,
    val recommendations: List<ApiRecommendation>?
)

/** The six families, best first, and the model that ranked them (stamped on the stored run). */
data class RecommendResult(val modelVersion: String, val recommendations: List<Recommendation>)

interface PathFinderApi {
    @POST("recommend")
    suspend fun recommend(@Body body: RecommendRequest): RecommendResponse

    /** Answers once the model is loaded. Carries nothing about the student. */
    @GET("health")
    suspend fun health(): ResponseBody
}

/**
 * Calls the remote model. Any failure (no connection, a timeout, an HTTP error, an empty answer) is thrown, so the
 * Matching screen can show its error state.
 */
class RecommendClient(
    baseUrl: String,
    private val catalog: SkillCatalog,
    connectTimeoutMs: Long = CONNECT_TIMEOUT_MS,
    readTimeoutMs: Long = READ_TIMEOUT_MS
) {
    private val api: PathFinderApi = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(
            OkHttpClient.Builder()
                .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
                .build()
        )
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(PathFinderApi::class.java)

    suspend fun recommend(profile: Profile): RecommendResult {
        val response = api.recommend(profile.toRequest(catalog))
        val recommendations = response.recommendations.orEmpty()
            .sortedByDescending { it.matchScore }
            .map { Recommendation(it.career, it.matchScore.roundToInt(), it.reasons.orEmpty()) }
        if (recommendations.isEmpty()) throw IOException("The API returned no recommendations")
        return RecommendResult(response.modelVersion.orEmpty(), recommendations)
    }

    /**
     * Opens a connection to the API ahead of a match and checks it answers, so the match reuses the connection
     * instead of looking the server up and setting up TLS first. Sends nothing about the student. Throws on failure.
     */
    suspend fun warmUp() {
        api.health().close()
    }

    companion object {
        const val CONNECT_TIMEOUT_MS = 15_000L
        const val READ_TIMEOUT_MS = 30_000L
    }
}

private const val ED_LEVEL = "EdLevel"

/**
 * The profile in the API's shape: every question the catalog has (empty when nothing was picked), each picked option
 * under every question it belongs to, and the education level as its survey value. Names the catalog doesn't know
 * are left out.
 */
fun Profile.toRequest(catalog: SkillCatalog): RecommendRequest {
    val answers = catalog.columns.associateWith { mutableListOf<String>() }
    skills.mapNotNull { catalog.option(it) }.forEach { option ->
        option.columns.forEach { column -> answers.getValue(column) += option.name }
    }
    val edLevel = listOfNotNull(SkillCatalog.educationById(educationId)?.surveyValue)
    val yearsCode = requireNotNull(years) { "years not chosen" }
    return RecommendRequest(answers = answers + (ED_LEVEL to edLevel), yearsCode = yearsCode)
}
