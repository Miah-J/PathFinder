package ke.ac.strathmore.pathfinder.data.engine

import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.SkillCatalog

/**
 * Turns a profile into one model input row, exactly as the server does (ml/features.py, encode_profile, which
 * serve.py calls, which also writes the golden files the tests check this against).
 *
 * Rules: every skill column is 0 or 1, never NaN (the app asks about every option). An option sets one column per
 * question it belongs to ("<Question>_<Option>"; two for Supabase). A model with want columns (the play flavour's wants
 * model) gets each wanted option the same way under the matching want question ("LanguageWantToWorkWith_<Option>" for
 * an option of LanguageHaveWorkedWith); every other want column is 0, never NaN. A name the model has no column for
 * is ignored, never an error. Education is EdLevel_<survey value>, or EdLevel_Unknown when there is none or the model
 * lacks it. Years are clipped to 0-50. A model column this encoder does not recognise fails at construction, never
 * silently as 0.
 */
class ProfileEncoder(private val columns: List<String>, internal val catalog: SkillCatalog) {

    private val skillIndex = HashMap<String, Int>()      // "<Question>_<Option>" -> position
    private val educationIndex = HashMap<String, Int>()  // EdLevel value -> position
    private val yearsIndex: Int
    private val unknownEducation: Int

    init {
        var years = -1
        columns.forEachIndexed { i, name ->
            val question = name.substringBefore('_', missingDelimiterValue = "")
            when {
                name == YEARS -> years = i
                question == EDU -> educationIndex[name.substring(EDU.length + 1)] = i
                question in QUESTIONS || question in WANT_QUESTIONS -> skillIndex[name] = i
                else -> throw IllegalArgumentException("model column \"$name\" is not one this encoder knows how to fill")
            }
        }
        require(years >= 0) { "the model has no $YEARS column" }
        yearsIndex = years
        unknownEducation = requireNotNull(educationIndex[UNKNOWN]) { "the model has no ${EDU}_$UNKNOWN column" }
    }

    /** The columns one option sets (two for Supabase); empty for a name the catalog or the model does not know. */
    fun featureIndices(skill: String): IntArray {
        val option = catalog.option(skill) ?: return IntArray(0)
        return option.columns.mapNotNull { skillIndex["${it}_${option.name}"] }.toIntArray()
    }

    /** True when the model reads want-to-work-with answers (the play flavour's wants model). */
    val readsWants: Boolean = columns.any { it.substringBefore('_', missingDelimiterValue = "") in WANT_QUESTIONS }

    /** The want columns one option sets (two for Supabase); empty for a model without them or an unknown name. */
    fun wantIndices(skill: String): IntArray {
        val option = catalog.option(skill) ?: return IntArray(0)
        return option.columns.mapNotNull { skillIndex["${wantQuestion(it)}_${option.name}"] }.toIntArray()
    }

    /**
     * Fills [out] with the row for [profile], as the request Profile.toRequest builds would encode on the server. The
     * profile's wants set the want columns of a model that has them and are ignored by one that does not.
     */
    fun encode(profile: Profile, out: DoubleArray) {
        require(out.size == columns.size) { "out needs ${columns.size} slots, not ${out.size}" }
        val years = requireNotNull(profile.years) { "years not chosen" }
        out.fill(0.0)
        for (skill in profile.skills) for (i in featureIndices(skill)) out[i] = 1.0
        for (want in profile.wants) for (i in wantIndices(want)) out[i] = 1.0
        val value = SkillCatalog.educationById(profile.educationId)?.surveyValue
        out[value?.let { educationIndex[it] } ?: unknownEducation] = 1.0
        out[yearsIndex] = years(years.toDouble())
    }

    /**
     * Fills [out] with the row for a request in the API's shape ({question: option names}, with "EdLevel" for
     * education) and returns the names the model does not know, in request order without repeats. Mirrors
     * features.encode_profile: names match exactly; blank names are skipped; the first EdLevel entry the model knows
     * wins and the others are ignored. [wants] ({want question: option names}) fills the want columns: given (even
     * empty), every want column is 0 unless sent; null leaves them missing (NaN), as Python does when the app did not
     * ask. A want question inside [answers], or any other question inside [wants], is ignored like an unknown name.
     */
    internal fun encodeAnswers(
        answers: Map<String, List<String>>,
        yearsCode: Double,
        out: DoubleArray,
        wants: Map<String, List<String>>? = null
    ): List<String> {
        require(out.size == columns.size) { "out needs ${columns.size} slots, not ${out.size}" }
        out.fill(0.0)
        val ignored = LinkedHashSet<String>()
        var education = unknownEducation
        val have = answers.filterKeys { it !in WANT_QUESTIONS }
        answers.filterKeys { it in WANT_QUESTIONS }.values.flatten().filterTo(ignored) { it.isNotBlank() }
        if (wants == null) {
            skillIndex.forEach { (name, i) -> if (name.substringBefore('_') in WANT_QUESTIONS) out[i] = Double.NaN }
        } else {
            wants.filterKeys { it !in WANT_QUESTIONS }.values.flatten().filterTo(ignored) { it.isNotBlank() }
        }
        val wanted = wants.orEmpty().filterKeys { it in WANT_QUESTIONS }
        for ((question, options) in have.entries + wanted.entries) {
            val entries = options.filter { it.isNotBlank() }
            if (question == EDU) {
                val known = entries.firstOrNull { it in educationIndex }
                education = known?.let { educationIndex.getValue(it) } ?: unknownEducation
                entries.filterTo(ignored) { it != known }
                continue
            }
            for (option in entries) {
                val i = skillIndex["${question}_$option"]
                if (i == null) ignored += option else out[i] = 1.0
            }
        }
        out[education] = 1.0
        out[yearsIndex] = years(yearsCode)
        return ignored.toList()
    }

    /** Clipped to 0-50 and passed through float32, as the server's row holds it. */
    private fun years(value: Double): Double = value.coerceIn(0.0, MAX_YEARS).toFloat().toDouble()

    private companion object {
        const val YEARS = "YearsCode"
        const val EDU = "EdLevel"
        const val UNKNOWN = "Unknown"
        const val MAX_YEARS = 50.0
        /** The technology questions the model learns from (ml/features.py, QUESTION_COLS). */
        val QUESTIONS = setOf("LanguageHaveWorkedWith", "DatabaseHaveWorkedWith", "PlatformHaveWorkedWith",
            "WebframeHaveWorkedWith", "MiscTechHaveWorkedWith")
        /** The same questions as "want to work with" (ml/features.py, WANT_COLS), read by the wants model only. */
        val WANT_QUESTIONS = QUESTIONS.map(::wantQuestion).toSet()

        fun wantQuestion(question: String): String = question.replace("HaveWorkedWith", "WantToWorkWith")
    }
}
