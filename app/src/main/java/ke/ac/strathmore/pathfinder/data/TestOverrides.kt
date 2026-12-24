package ke.ac.strathmore.pathfinder.data

import androidx.annotation.VisibleForTesting

/**
 * Seams for the instrumented flow tests, and nothing else. All stay null in every real run, so the app talks to
 * BuildConfig.API_BASE_URL, uses its flavour's matcher and keeps its data in its own files. Package-private for lint:
 * only this package reads them.
 */
internal object TestOverrides {
    /** Where RemoteMatcher sends its calls (a MockWebServer). Read once, when the Repository first calls the API. */
    @VisibleForTesting(otherwise = VisibleForTesting.PACKAGE_PRIVATE)
    @Volatile
    var apiBaseUrl: String? = null

    /** Replaces the flavour's matcher on every match while set: a failure or a match that never answers. */
    @VisibleForTesting(otherwise = VisibleForTesting.PACKAGE_PRIVATE)
    @Volatile
    var matcher: Matcher? = null

    /**
     * Prefix for the names of the database and preferences files. The flow tests set it, so they never open, move or
     * delete the files of the person whose phone they run on. A run that is killed forgets it with the process, and
     * the app then opens its own files, which nothing has touched.
     */
    @VisibleForTesting(otherwise = VisibleForTesting.PACKAGE_PRIVATE)
    @Volatile
    var filePrefix: String? = null
}

/** The file to open for [name]: itself, except in a flow test. */
internal fun dataFileName(name: String): String = TestOverrides.filePrefix.orEmpty() + name
