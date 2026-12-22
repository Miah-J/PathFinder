package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.R

/**
 * The study flavour matches through the model API and has no model file, so it never shows this; the server copy
 * stands in so the shared code compiles without a play-only string.
 */
object ModelFailureCopy {
    val title: Int = R.string.error_server_title
    val body: Int = R.string.error_server_body
}
