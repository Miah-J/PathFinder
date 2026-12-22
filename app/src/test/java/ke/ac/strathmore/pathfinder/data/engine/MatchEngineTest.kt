package ke.ac.strathmore.pathfinder.data.engine

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import ke.ac.strathmore.pathfinder.data.Calibration
import ke.ac.strathmore.pathfinder.data.FamilyFacts
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules MatchEngine follows, each pinned on a hand-built model whose numbers can be worked out by hand, plus
 * checks against the play flavour's no-wants model (src/play/assets/model.pfm).
 *
 * The hand-built model has two families. Fam1's raw score is A + 0.004 * D, Fam2's is B (each column 0 or 1), so
 * Fam1's probability is 1 / (1 + exp(B - A - 0.004 D)).
 */
class MatchEngineTest {

    // --- a tiny PFM1 file, written exactly as ml/export_model.py's docstring defines it ---

    private class Node(val feature: Int, val threshold: Double = 0.0, val left: Int = 0, val right: Int = 0,
                       val value: Double = 0.0)

    private fun pfm(classes: List<String>, columns: List<String>, roots: List<Int>, nodes: List<Node>): ByteArray {
        val out = ByteArrayOutputStream()
        fun put(size: Int, fill: ByteBuffer.() -> Unit) =
            out.write(ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply(fill).array())
        fun string(s: String) {
            val raw = s.toByteArray(Charsets.UTF_8)
            put(2) { putShort(raw.size.toShort()) }
            out.write(raw)
        }
        out.write("PFM1".toByteArray(Charsets.US_ASCII))
        put(12) { putShort(classes.size.toShort()); putShort(columns.size.toShort()); putInt(roots.size); putInt(nodes.size) }
        put(16) { putDouble(1.0); putDouble(0.0) }
        put(16 * classes.size) { repeat(classes.size) { putDouble(0.0) }; repeat(classes.size) { putDouble(0.0) } }
        put(4 * roots.size) { roots.forEach { putInt(it) } }
        put(2 * nodes.size) { nodes.forEach { putShort(it.feature.toShort()) } }
        put(8 * nodes.size) { nodes.forEach { putDouble(it.threshold) } }
        put(nodes.size) { nodes.forEach { put(0) } }
        put(4 * nodes.size) { nodes.forEach { putInt(it.left) } }
        put(4 * nodes.size) { nodes.forEach { putInt(it.right) } }
        put(8 * nodes.size) { nodes.forEach { putDouble(it.value) } }
        string("hand-v1")
        classes.forEach(::string)
        columns.forEach(::string)
        return out.toByteArray()
    }

    private val handColumns = listOf("A", "B", "D", "E", "F").map { "LanguageHaveWorkedWith_$it" } +
        listOf("EdLevel_Unknown", "YearsCode")

    private val handModel = TreeModel.read(
        pfm(
            classes = listOf("Fam1", "Fam2"), columns = handColumns, roots = listOf(0, 3, 6),
            nodes = listOf(
                Node(0, 0.5, 1, 2), Node(-1, value = 0.0), Node(-1, value = 1.0),        // tree 0, Fam1: A
                Node(1, 0.5, 4, 5), Node(-1, value = 0.0), Node(-1, value = 1.0),        // tree 1, Fam2: B
                Node(2, 0.5, 7, 8), Node(-1, value = 0.0), Node(-1, value = 0.004)       // tree 2, Fam1: D
            )
        )
    )

    // C is in the catalog but not in the model; E has a negative lift for Fam1; F is ticked by too few of Fam1.
    private val handCatalog = SkillCatalog(
        """{"model_version":"hand-v1","train_rows":10,"categories":[{"key":"lang","options":[""" +
            listOf("A", "B", "C", "D", "E", "F").joinToString(",") { """{"name":"$it","columns":["LanguageHaveWorkedWith"]}""" } +
            "]}]}"
    )

    private val handFacts = FamilyFacts(
        """{"model_version":"hand-v1","survey_years":[2025],"families":{
             "Fam1":{"train_n":6,"options":{
               "LanguageHaveWorkedWith_A":{"share":0.5,"lift":0.2},
               "LanguageHaveWorkedWith_B":{"share":0.6,"lift":0.1},
               "LanguageHaveWorkedWith_C":{"share":0.9,"lift":0.5},
               "LanguageHaveWorkedWith_D":{"share":0.3,"lift":0.05},
               "LanguageHaveWorkedWith_E":{"share":0.5,"lift":-0.1},
               "LanguageHaveWorkedWith_F":{"share":0.01,"lift":0.3}}},
             "Fam2":{"train_n":4,"options":{"LanguageHaveWorkedWith_B":{"share":0.7,"lift":0.3}}}}}"""
    )

    private fun engine(calibrationJson: String = "{}") =
        MatchEngine(handModel, ProfileEncoder(handColumns, handCatalog), handFacts, Calibration(calibrationJson))

    private fun profile(vararg skills: String) = Profile(null, 3, linkedSetOf(*skills))

    /** Fam1's score in points for raw scores (fam1, fam2), computed the way the model computes it. */
    private fun fam1(raw1: Double, raw2: Double): Double {
        val top = maxOf(raw1, raw2)
        val e1 = Math.exp(raw1 - top)
        val e2 = Math.exp(raw2 - top)
        return e1 / (e1 + e2) * 100
    }

    // --- scores and match ---

    @Test
    fun scoresAreTheModelsProbabilitiesInPoints() {
        val e = engine()
        assertEquals(mapOf("Fam1" to 50.0, "Fam2" to 50.0), e.scores(profile()))
        val withA = e.scores(profile("A"))
        assertEquals(fam1(1.0, 0.0), withA.getValue("Fam1"), 1e-12)
        assertEquals(100.0, withA.values.sum(), 1e-12)
        assertEquals("hand-v1", e.modelVersion)
    }

    @Test
    fun matchRoundsScoresListsFamiliesBestFirstAndGivesPositiveEffectsAsReasons() {
        val result = engine().match(profile("A"))
        assertEquals("hand-v1", result.modelVersion)
        assertEquals(listOf("Fam1", "Fam2"), result.recommendations.map { it.label })
        assertEquals(listOf(73, 27), result.recommendations.map { it.score })
        assertEquals(listOf("A"), result.recommendations[0].reasons)
        assertEquals(emptyList<String>(), result.recommendations[1].reasons)   // A only lowers Fam2

        val both = engine().match(profile("B", "A"))
        assertEquals(listOf(50, 50), both.recommendations.map { it.score })
        assertEquals(listOf("A"), both.recommendations.first { it.label == "Fam1" }.reasons)
        assertEquals(listOf("B"), both.recommendations.first { it.label == "Fam2" }.reasons)
    }

    // --- effects ---

    @Test
    fun anEffectIsTheScoreWithTheSkillMinusTheScoreWithoutIt() {
        val effects = engine().effects(profile("B", "A"), "Fam1")
        assertEquals(listOf("A", "B"), effects.map { it.skill })                 // largest first
        assertEquals(fam1(1.0, 1.0) - fam1(0.0, 1.0), effects[0].points, 1e-12)
        assertEquals(fam1(1.0, 1.0) - fam1(1.0, 0.0), effects[1].points, 1e-12)
        assertTrue(effects[1].points < 0)
    }

    @Test
    fun unknownSkillsAreIgnoredEverywhere() {
        val e = engine()
        assertEquals(e.scores(profile("A")), e.scores(profile("A", "Nope", "C")))
        assertEquals(listOf("A"), e.effects(profile("A", "Nope", "C"), "Fam1").map { it.skill })
    }

    // --- gains and plan ---

    @Test
    fun gainsRankUnpickedCandidatesTheFamilyUsesAndSkipTheRest() {
        val gains = engine().gains(profile(), "Fam1")
        // C has no model column, E has a negative lift, F is under 5% share: none is a candidate.
        assertEquals(listOf("A", "D", "B"), gains.map { it.skill })
        assertEquals(fam1(1.0, 0.0) - 50.0, gains[0].points, 1e-12)
        assertEquals(fam1(0.004, 0.0) - 50.0, gains[1].points, 1e-12)
        assertEquals(fam1(0.0, 1.0) - 50.0, gains[2].points, 1e-12)
        assertEquals(listOf("A", "D"), engine().gains(profile(), "Fam1", limit = 2).map { it.skill })
        assertTrue(engine().gains(profile("A"), "Fam1").none { it.skill == "A" })   // picked skills are not candidates
    }

    @Test
    fun theFirstGainEqualsTheReRunDifference() {
        val e = engine()
        val first = e.gains(profile("D"), "Fam1").first()
        val rerun = e.scores(profile("D", first.skill)).getValue("Fam1") - e.scores(profile("D")).getValue("Fam1")
        assertEquals(rerun, first.points, 0.0)
    }

    @Test
    fun aPlanIsGreedyAndStopsWhenTheBestGainIsUnderHalfAPoint() {
        val plan = engine().plan(profile(), "Fam1")
        // A first (23.1 points); then D would add about 0.1 point and B lowers the score, so the plan stops.
        assertEquals(1, plan.size)
        assertEquals("A", plan[0].skill)
        assertEquals(fam1(1.0, 0.0) - 50.0, plan[0].gain, 1e-12)
        assertEquals(fam1(1.0, 0.0), plan[0].scoreAfter, 1e-12)
        assertEquals(emptyList<PlanStep>(), engine().plan(profile(), "Fam1", steps = 0))
    }

    @Test
    fun aPlanForTheOtherFamilyTakesItsOwnCandidates() {
        val plan = engine().plan(profile(), "Fam2")
        assertEquals(listOf("B"), plan.map { it.skill })
        assertEquals(100.0 - fam1(0.0, 1.0), plan[0].scoreAfter, 1e-12)
    }

    // --- the encoded row is shared and always restored ---

    @Test
    fun scoresAfterEffectsGainsAndPlansEqualScoresBefore() {
        val e = engine()
        val p = profile("A", "D")
        val before = e.scores(p)
        e.effects(p, "Fam1")
        e.gains(p, "Fam1")
        e.plan(p, "Fam2")
        e.match(p)
        assertEquals(before, e.scores(p))
    }

    @Test
    fun addingThenRemovingASkillRestoresTheScores() {
        val e = engine()
        val before = e.scores(profile("A"))
        e.scores(profile("A", "B"))
        assertEquals(before, e.scores(profile("A")))
    }

    @Test
    fun resultsAreDeterministic() {
        val e = engine()
        val p = profile("A", "B", "D")
        assertEquals(e.match(p), e.match(p))
        assertEquals(e.gains(p, "Fam1"), engine().gains(p, "Fam1"))
        assertEquals(e.plan(profile(), "Fam1"), engine().plan(profile(), "Fam1"))
    }

    // --- the close set ---

    @Test
    fun withoutASetThresholdTheCloseSetIsTheTopFamilyAndTheNextWhenWithinTenPoints() {
        val e = engine()
        assertEquals(listOf("b", "a"), e.closeSet(mapOf("a" to 46.0, "b" to 54.0)))
        assertEquals(listOf("a"), e.closeSet(mapOf("a" to 60.0, "b" to 30.0, "c" to 10.0)))
        assertEquals(listOf("a"), e.closeSet(mapOf("a" to 55.0, "b" to 45.0)))   // 10 points is a clear lead
        assertEquals(listOf("a"), e.closeSet(mapOf("a" to 100.0)))
        assertEquals(emptyList<String>(), e.closeSet(emptyMap()))
    }

    @Test
    fun withASetThresholdTheCloseSetCoversThatShareOfTheScores() {
        val e = engine("""{"set_threshold":0.9}""")
        assertEquals(listOf("a", "b", "c"), e.closeSet(mapOf("d" to 5.0, "c" to 10.0, "a" to 60.0, "b" to 25.0)))
        assertEquals(listOf("a"), e.closeSet(mapOf("a" to 95.0, "b" to 5.0)))
    }

    @Test
    fun calibrationReadsTheSetThresholdOnlyWhenItIsAShare() {
        assertNull(Calibration("{}").setThreshold)
        assertEquals(0.9, Calibration("""{"set_threshold":0.9}""").setThreshold!!, 0.0)
        assertNull(Calibration("""{"set_threshold":1.5}""").setThreshold)
        assertNull(Calibration("""{"set_threshold":0}""").setThreshold)
        assertNull(Calibration(File("src/main/assets/calibration.json").readText()).setThreshold)
    }

    // --- the play flavour's no-wants model ---

    private val realModel by lazy { TreeModel.read(File("src/play/assets/model.pfm").readBytes()) }
    private val realCatalog by lazy { SkillCatalog(File("src/main/assets/skill_catalog.json").readText()) }
    private val realEngine by lazy {
        MatchEngine(realModel, ProfileEncoder(realModel.columns, realCatalog),
            FamilyFacts(File("src/play/assets/family_facts.json").readText()),
            Calibration(File("src/play/assets/calibration.json").readText()))
    }
    private val student = Profile("some", 2, linkedSetOf("Python", "SQL", "JavaScript", "HTML/CSS", "MySQL", "Git"))

    @Test
    fun onThePlayModelTheFirstGainEqualsTheReRunDifference() {
        for (family in realModel.classes) {
            val first = realEngine.gains(student, family).first()
            val rerun = realEngine.scores(Profile(student.educationId, student.years, student.skills + first.skill))
                .getValue(family) - realEngine.scores(student).getValue(family)
            assertEquals(family, rerun, first.points, 0.0)
        }
    }

    @Test
    fun onTheShippedModelDoneOnAPlannerStopMovesTheMatchByTheGainItShowed() {
        // The Planner's promise: mark its first stop Done, update matches, and the family's whole-point score moves
        // by the whole-point gain the stop showed, give or take one point of rounding.
        for (family in realModel.classes) {
            val stop = realEngine.plan(student, family).firstOrNull() ?: continue
            val before = realEngine.match(student).recommendations.first { it.label == family }.score
            val withStop = Profile(student.educationId, student.years, LinkedHashSet(student.skills + stop.skill))
            val after = realEngine.match(withStop).recommendations.first { it.label == family }.score
            assertEquals(family, Math.round(stop.gain).toDouble(), (after - before).toDouble(), 1.0)
        }
    }

    @Test
    fun onThePlayModelMatchListsSixFamiliesWithAtMostThreePositiveReasons() {
        val result = realEngine.match(student)
        assertEquals(6, result.recommendations.size)
        assertEquals(result.recommendations.sortedByDescending { it.score }.map { it.score },
            result.recommendations.map { it.score })
        for (r in result.recommendations) {
            assertTrue(r.reasons.size <= 3)
            assertTrue(r.reasons.all { it in student.skills })
            val effects = realEngine.effects(student, r.label).associate { it.skill to it.points }
            assertTrue(r.reasons.all { effects.getValue(it) > 0 })
        }
        assertEquals("2026-12-22-hgb-plain-tau-2023-26-allq-thin1", result.modelVersion)
    }

    @Test
    fun timesForGainsAndAPlanArePrinted() {
        repeat(3) { realEngine.gains(student, "Data/AI", limit = Int.MAX_VALUE) }   // warm-up
        val g0 = System.nanoTime()
        val all = realEngine.gains(student, "Data/AI", limit = Int.MAX_VALUE)
        val gainsMs = (System.nanoTime() - g0) / 1e6
        val p0 = System.nanoTime()
        val plan = realEngine.plan(student, "Data/AI", steps = 5)
        val planMs = (System.nanoTime() - p0) / 1e6
        println("MatchEngine: gains over all ${all.size} Data/AI candidates %.2f ms; %d-step plan %.2f ms (JVM)"
            .format(gainsMs, plan.size, planMs))
    }
}
