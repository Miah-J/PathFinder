package ke.ac.strathmore.pathfinder.data

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import ke.ac.strathmore.pathfinder.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The answers being edited ([draft]) and the answers behind the results on screen ([runProfile]) are kept apart, so
 * results always describe the run that made them, even after the user goes back and changes something.
 * The draft lives in the [SavedStateHandle], so a phone that kills the app in the background doesn't lose picks;
 * skills and wants keep the order they were picked in.
 */
@Suppress("TooManyFunctions") // one small setter per answer
class ProfileState(private val handle: SavedStateHandle) {

    /** Wants ticked because their skill was picked after the Interests step, not by the student. */
    private var autoWants: Set<String>
        get() = handle.get<ArrayList<String>>(KEY_AUTO_WANTS).orEmpty().toSet()
        set(value) { handle[KEY_AUTO_WANTS] = ArrayList(value) }

    private val _draft = MutableStateFlow(
        Profile(
            educationId = handle.get<String>(KEY_EDUCATION),
            years = handle.get<Int>(KEY_YEARS),
            skills = handle.get<ArrayList<String>>(KEY_SKILLS).orEmpty().toCollection(LinkedHashSet()),
            wants = handle.get<ArrayList<String>>(KEY_WANTS).orEmpty().toCollection(LinkedHashSet())
        )
    )
    val draft: StateFlow<Profile> = _draft.asStateFlow()

    private val _runProfile = MutableStateFlow<Profile?>(null)
    /** The answers the results on screen were made from; null before the first run. */
    val runProfile: StateFlow<Profile?> = _runProfile.asStateFlow()

    private val _draftChanged = MutableStateFlow(false)
    /** True when the answers differ from the ones behind the results on screen (skill order doesn't count). */
    val draftChanged: StateFlow<Boolean> = _draftChanged.asStateFlow()

    /** About can move on once both questions have an answer. Zero years is an answer. */
    val canContinue: Boolean get() = draft.value.educationId != null && draft.value.years != null

    fun setEducation(id: String?) = edit { it.copy(educationId = id) }

    fun setYears(years: Int?) = edit { it.copy(years = years) }

    /**
     * Picks a skill or takes it back. The tick a new pick brings ([Profile.withSkill]) goes with it when it is taken
     * back; a want the student chose stays.
     */
    fun setSkill(name: String, picked: Boolean) = edit {
        if (picked) {
            val added = it.withSkill(name)
            if (added.wants != it.wants) autoWants += name
            added
        } else {
            val wants = if (name in autoWants) LinkedHashSet(it.wants - name) else it.wants
            autoWants -= name
            it.copy(skills = LinkedHashSet(it.skills - name), wants = wants)
        }
    }

    /**
     * The options the student wants to work with (the Interests step), in the order chosen; empty when skipped. The
     * step shows every tick, so from here on they are all the student's own.
     */
    fun setWants(wants: Set<String>) {
        autoWants = emptySet()
        edit { it.copy(wants = LinkedHashSet(wants)) }
    }

    /**
     * App start: the latest saved run is what Matches shows. Its answers also become the draft, unless the handle
     * already holds answers the user was editing before the app was killed.
     */
    fun restoreRun(profile: Profile) {
        _runProfile.value = profile
        if (handle.get<Boolean>(KEY_EDITED) == true) refreshChanged() else setDraft(profile)
    }

    /** A run just finished with [profile], which was the draft when it started. */
    fun recordRun(profile: Profile) {
        _runProfile.value = profile
        setDraft(profile)
    }

    /** Forgets every answer and the run on screen, also in the handle, as on a first start ("Delete everything"). */
    fun clear() {
        KEYS.forEach { handle.remove<Any>(it) }
        _runProfile.value = null
        _draft.value = Profile(educationId = null, years = null, skills = linkedSetOf())
        _draftChanged.value = false
    }

    /** What the Matches subtitle says about the run on screen, or null before the first run. */
    fun header(): MatchesHeader? = runProfile.value?.let { MatchesHeader.of(it) }

    private fun edit(change: (Profile) -> Profile) {
        handle[KEY_EDITED] = true
        setDraft(change(_draft.value))
    }

    private fun setDraft(profile: Profile) {
        _draft.value = profile
        handle[KEY_EDUCATION] = profile.educationId
        handle[KEY_YEARS] = profile.years
        handle[KEY_SKILLS] = ArrayList(profile.skills)
        handle[KEY_WANTS] = ArrayList(profile.wants)
        refreshChanged()
    }

    private fun refreshChanged() {
        val run = _runProfile.value
        _draftChanged.value = run != null && run != _draft.value
    }

    private companion object {
        const val KEY_EDUCATION = "draft_education"
        const val KEY_YEARS = "draft_years"
        const val KEY_SKILLS = "draft_skills"
        const val KEY_WANTS = "draft_wants"
        const val KEY_AUTO_WANTS = "draft_auto_wants"
        const val KEY_EDITED = "draft_edited"
        val KEYS = listOf(KEY_EDUCATION, KEY_YEARS, KEY_SKILLS, KEY_WANTS, KEY_AUTO_WANTS, KEY_EDITED)
    }
}

/** The facts the Matches subtitle states, taken from the run on screen. */
data class MatchesHeader(val skillCount: Int, @StringRes val educationPhrase: Int, val years: Int) {
    companion object {
        fun of(profile: Profile) = MatchesHeader(profile.skills.size, educationPhrase(profile.educationId), profile.years ?: 0)

        /** A phrase that reads well inside "Based on 5 skills, ___ and 2 years of coding." */
        @StringRes
        fun educationPhrase(id: String?): Int = when (id) {
            "sec" -> R.string.edu_phrase_sec
            "some" -> R.string.edu_phrase_some
            "assoc" -> R.string.edu_phrase_assoc
            "bach" -> R.string.edu_phrase_bach
            "mast" -> R.string.edu_phrase_mast
            else -> R.string.edu_phrase_other
        }
    }
}
