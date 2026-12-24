package ke.ac.strathmore.pathfinder.data

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ke.ac.strathmore.pathfinder.BuildConfig
import java.util.concurrent.TimeUnit

/**
 * Sends the study participant's waiting runs and answers in the background, once the phone is online. Builds made
 * without a study key (`pathfinder.studyKey` in local.properties) never schedule it.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val code = StudyPrefs(applicationContext).participantCode
        if (BuildConfig.STUDY_API_KEY.isEmpty() || code == null) return Result.success()
        val sync = StudySync(
            AppDatabase.get(applicationContext).dao(),
            StudyApi.create(BuildConfig.API_BASE_URL),
            BuildConfig.STUDY_API_KEY
        )
        return try {
            if (sync.syncPending(code)) Result.success() else Result.retry()
        } catch (e: StudySync.Rejected) {
            // Only the status: the request holds the student's answers and the response could echo them.
            Log.w(TAG, "Study sync rejected with HTTP ${e.status}; not retrying")
            Result.failure()
        }
    }

    companion object {
        private const val TAG = "StudySync"
        private const val WORK_NAME = "study-sync"

        /**
         * Queues a sync if this phone's student has joined the study. Work queued while another sync is waiting or
         * running runs after it, so rows saved during a sync are sent too.
         */
        fun enqueue(context: Context) {
            if (BuildConfig.STUDY_API_KEY.isEmpty() || StudyPrefs(context).participantCode == null) return
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        /** Drops any queued sync (the student stopped sharing). A build without a study key has no WorkManager. */
        fun cancel(context: Context) {
            if (BuildConfig.STUDY_API_KEY.isEmpty()) return
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        private const val BACKOFF_SECONDS = 30L
    }
}
