package ke.ac.strathmore.pathfinder.ui

import androidx.annotation.StringRes
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.SkillLinks

/** The onboarding steps, in order. Interests exists only where R.bool.pf_interests is on (play). */
enum class Step(@StringRes val label: Int) {
    ABOUT(R.string.step_name_about),
    SKILLS(R.string.step_name_skills),
    INTERESTS(R.string.step_name_interests),
    MATCHING(R.string.step_name_matching)
}

/** The steps the header shows: four with the Interests step, the original three without it. */
internal fun steps(interests: Boolean): List<Step> =
    if (interests) Step.entries else Step.entries.filter { it != Step.INTERESTS }

/** Where [step] sits in the header, counted from 0. */
internal fun stepIndex(step: Step, interests: Boolean): Int = steps(interests).indexOf(step)

/** What Skills' main button does. */
enum class SkillsNext { FIND_MATCHES, INTERESTS, DONE }

/**
 * Opened from Profile to change the picks, Skills just goes back ([SkillsNext.DONE]). Otherwise it continues to the
 * Interests step where there is one, and finds matches where there is not (study).
 */
internal fun skillsNext(interests: Boolean, editing: Boolean): SkillsNext = when {
    editing -> SkillsNext.DONE
    interests -> SkillsNext.INTERESTS
    else -> SkillsNext.FIND_MATCHES
}

/**
 * What the step shows ticked when it opens: the stored [wants] as they were, or, when there are none (a first visit,
 * or a step skipped before), every pick, so "Keep working with" starts as "all of it".
 */
internal fun startingSelection(picks: List<String>, wants: Set<String>): Set<String> =
    LinkedHashSet(wants.ifEmpty { picks })

/** One chip under "Keep working with". */
data class KeepItem(val name: String, val ticked: Boolean)

/** The picks in pick order, each ticked while it is still wanted. */
internal fun keepGroup(picks: List<String>, selection: Set<String>): List<KeepItem> =
    picks.map { KeepItem(it, it in selection) }

/** "7 of 8 kept". */
data class KeptCount(val kept: Int, val of: Int)

internal fun keptCount(picks: List<String>, selection: Set<String>): KeptCount =
    KeptCount(picks.count { it in selection }, picks.size)

/** Suggestions shown at most under "Want to try", not counting wants already chosen there. */
const val MAX_TRY_SUGGESTIONS = 8

/**
 * The "Want to try" chips. First the wants already chosen that are not picks, in the order chosen, so a choice never
 * disappears. Then options often used with the picks ([links]): each pick's strongest link, newest pick first, then
 * each pick's second, and so on. Then [familyOptions], the options most used in the family the picks lead in, most
 * used first. Picks and repeats are left out; at most [limit] in all, though chosen wants always show.
 */
internal fun trySuggestions(
    picks: List<String>,
    selection: Set<String>,
    links: SkillLinks,
    familyOptions: List<String>,
    limit: Int = MAX_TRY_SUGGESTIONS
): List<String> {
    val picked = picks.toSet()
    val chosen = selection.filter { it !in picked }
    val newestFirst = picks.asReversed().map { links.linked(it) }
    val depth = newestFirst.maxOfOrNull { it.size } ?: 0
    val linked = (0 until depth).flatMap { rank -> newestFirst.mapNotNull { it.getOrNull(rank) } }
    val suggested = (linked + familyOptions).asSequence()
        .filter { it !in picked && it !in chosen }
        .distinct()
        .take((limit - chosen.size).coerceAtLeast(0))
        .toList()
    return chosen + suggested
}

/** The wants a finished step stores: none when skipped, which makes the match use the model without wants. */
internal fun wantsToStore(selection: Set<String>, skipped: Boolean): Set<String> =
    if (skipped) emptySet() else LinkedHashSet(selection)

/** [selection] with [name] added at the end ([on]) or taken out; the others keep their order. */
internal fun toggled(selection: Set<String>, name: String, on: Boolean): Set<String> =
    LinkedHashSet(selection).apply { if (on) add(name) else remove(name) }
