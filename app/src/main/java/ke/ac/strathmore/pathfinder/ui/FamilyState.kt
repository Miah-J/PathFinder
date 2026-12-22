package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.Recommendation

/*
 * What the Career family screen shows, decided without views. The fragments only bind these.
 */

/**
 * How far the status bar's scrim has turned from the hero's colour (0) to the screen colour (1) at [scrollY]: it
 * turns over the last [fade] px before the hero's end reaches the bottom of the [scrimHeight] bar. 0 before the hero
 * is laid out. All values in pixels.
 */
internal fun scrimToScreen(scrollY: Int, heroHeight: Int, scrimHeight: Int, fade: Float): Float {
    if (heroHeight == 0) return 0f
    val fadeStart = heroHeight - scrimHeight - fade
    return ((scrollY - fadeStart) / fade).coerceIn(0f, 1f)
}

/** True when [label] is the top family of the results on screen ("Your closest match"). */
internal fun isClosestFamily(results: List<Recommendation>, label: String): Boolean =
    results.firstOrNull()?.label == label

/**
 * "Why it fits you": the family's common skills that the run had, in the family's order. When none of them is among
 * the run's skills, the model's [reasons] for the family stand in.
 */
internal fun fitSkills(commonSkills: List<String>, ranWith: Set<String>, reasons: List<String>): List<String> =
    commonSkills.filter { it in ranWith }.ifEmpty { reasons }

/** "Skills to build next": the first [max] common skills of the family that the run did not have. */
internal fun gapSkills(commonSkills: List<String>, ranWith: Set<String>, max: Int = 3): List<String> =
    commonSkills.filterNot { it in ranWith }.take(max)

/**
 * The reasons offered under "What feels off?". The wording is stored with each answer in Room and synced to the study
 * database, so it must not change; it is not translated for the same reason.
 */
internal val FEEDBACK_REASONS = listOf(
    "I would not enjoy this work",
    "I am missing too many of the skills",
    "These jobs seem hard to find in Kenya",
    "Something else"
)
