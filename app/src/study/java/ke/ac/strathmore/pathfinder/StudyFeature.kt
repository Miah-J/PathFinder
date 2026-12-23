package ke.ac.strathmore.pathfinder

/** Whether this build can take part in the Phase 2 study: only participant builds made with a study key can. */
object StudyFeature {
    val available: Boolean = BuildConfig.STUDY_API_KEY.isNotEmpty()
}
