package ke.ac.strathmore.pathfinder.data

import androidx.annotation.VisibleForTesting

/**
 * Seams for the instrumented flow tests, and nothing else. Both stay null in every real run, so the app talks to
 * BuildConfig.API_BASE_URL and uses its flavour's matcher. Package-private for lint: only the Repository reads them.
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
}
