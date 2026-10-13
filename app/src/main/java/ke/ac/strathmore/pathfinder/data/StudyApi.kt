package ke.ac.strathmore.pathfinder.data

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

/**
 * Body of POST /study/sync (docs/ML_PIPELINE.md §7, "Study sync"). Every row belongs to [participantCode].
 * Numbers are Kotlin Int/Long so they go out as whole JSON numbers, which the server's strict types require.
 */
data class SyncRequest(
    @SerializedName("participant_code") val participantCode: String,
    val runs: List<SyncRun>,
    val feedback: List<SyncFeedback>
)

data class SyncRun(
    val uuid: String,
    @SerializedName("created_at") val createdAt: Long,
    @SerializedName("model_version") val modelVersion: String,
    /** The education level's survey value, as the model API receives it. */
    val education: String,
    val years: Int,
    /** Survey option names. */
    val skills: List<String>,
    val results: List<SyncResult>
)

data class SyncResult(val career: String, val score: Int)

data class SyncFeedback(
    val uuid: String,
    @SerializedName("run_uuid") val runUuid: String?,
    val career: String,
    val fits: Boolean,
    val reason: String?,
    @SerializedName("created_at") val createdAt: Long,
    /** True once the student withdrew this answer. Never false for a withdrawn answer. */
    val deleted: Boolean
)

/** The uuid of every row the server stored, spelled as it was sent. */
data class SyncResponse(
    @SerializedName("accepted_runs") val acceptedRuns: List<String>?,
    @SerializedName("accepted_feedback") val acceptedFeedback: List<String>?
)

/** The study endpoint, on the same server as the model API. */
interface StudyApi {
    /** Returns the raw response so the caller can tell a bad request (422) from a server that is down. */
    @POST("study/sync")
    suspend fun sync(@Header(KEY_HEADER) key: String, @Body body: SyncRequest): Response<SyncResponse>

    companion object {
        const val KEY_HEADER = "X-PathFinder-Key"

        /** No logging interceptor: neither the key nor a body is ever written to the log. */
        fun create(baseUrl: String): StudyApi = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(
                OkHttpClient.Builder()
                    .connectTimeout(RecommendClient.CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    .readTimeout(RecommendClient.READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    .build()
            )
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(StudyApi::class.java)
    }
}
