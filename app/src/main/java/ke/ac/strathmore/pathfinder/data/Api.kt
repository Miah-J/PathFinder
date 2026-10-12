package ke.ac.strathmore.pathfinder.data

import com.google.gson.annotations.SerializedName
import ke.ac.strathmore.pathfinder.BuildConfig
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST

/** Request body for the FastAPI /recommend endpoint (see README). */
data class RecommendRequest(
    val answers: Map<String, List<String>>,
    @SerializedName("years_code") val yearsCode: Float
)

data class ApiRecommendation(
    val career: String,
    @SerializedName("match_score") val matchScore: Double,
    val reasons: List<String>?
)

data class RecommendResponse(val recommendations: List<ApiRecommendation>)

interface PathFinderApi {
    @POST("recommend")
    suspend fun recommend(@Body body: RecommendRequest): RecommendResponse

    companion object {
        fun create(): PathFinderApi = Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(PathFinderApi::class.java)
    }
}

fun Profile.toRequest(): RecommendRequest {
    val answers = SkillCatalog.categories.associate { cat ->
        cat.column to cat.items.filter { it in skills }
    }.toMutableMap()
    SkillCatalog.educationById(educationId)?.let { answers["EdLevel"] = listOf(it.surveyValue) }
    return RecommendRequest(answers = answers, yearsCode = years.toFloat())
}
