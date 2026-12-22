package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.engine.PlanStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerStateTest {

    private val steps = listOf(
        PlanStep("Scikit-Learn", gain = 9.3, scoreAfter = 53.3),
        PlanStep("Torch/PyTorch", gain = 6.6, scoreAfter = 59.9),
        PlanStep("Apache Spark", gain = 4.8, scoreAfter = 64.7)
    )

    private fun facts(skill: String) = when (skill) {
        "Scikit-Learn" -> PlanFact(0.58, partialYears = false)
        "Torch/PyTorch" -> PlanFact(0.41, partialYears = false)
        else -> null
    }

    private fun model(
        steps: List<PlanStep> = this.steps,
        marks: Map<String, PlanMark> = emptyMap(),
        nowWithDone: Double = 44.0
    ) = plannerModel(
        steps = steps, base = 44.0, nowWithDone = nowWithDone, marks = marks, fact = ::facts,
        inDemand = setOf("Scikit-Learn"), notes = mapOf("Scikit-Learn" to "Trains and checks machine learning models")
    )

    @Test
    fun eachStopCarriesItsRoundedGainShareNoteAndDemand() {
        val m = model()
        assertEquals(listOf("Scikit-Learn", "Torch/PyTorch", "Apache Spark"), m.stops.map { it.skill })
        val first = m.stops[0]
        assertEquals(9, first.gain)
        assertEquals(58, first.sharePercent)
        assertTrue(first.inDemand)
        assertEquals("Trains and checks machine learning models", first.note)
        assertNull(first.mark)
        val third = m.stops[2]
        assertNull(third.sharePercent)
        assertFalse(third.inDemand)
        assertNull(third.note)
    }

    @Test
    fun theHeaderShowsTheScoreNowAndWithEveryStop() {
        val m = model()
        assertEquals(44, m.now)
        assertEquals(65, m.withEveryStop)
        assertFalse(m.empty)
    }

    @Test
    fun doneStopsRollTheScoreNow() {
        val m = model(marks = mapOf("Scikit-Learn" to PlanMark.DONE), nowWithDone = 53.4)
        assertEquals(53, m.now)
        assertEquals(PlanMark.DONE, m.stops[0].mark)
        // Learning is a reminder, not an answer: it never moves the score.
        val learning = model(marks = mapOf("Torch/PyTorch" to PlanMark.LEARNING))
        assertEquals(44, learning.now)
        assertEquals(PlanMark.LEARNING, learning.stops[1].mark)
    }

    @Test
    fun theRouteStopsAtTheFirstSkillWorthAPointOrLess() {
        val m = model(
            steps = listOf(
                PlanStep("A", 3.0, 47.0), PlanStep("B", 0.9, 47.9), PlanStep("C", 1.5, 49.4)
            )
        )
        assertEquals(listOf("A"), m.stops.map { it.skill })
        assertEquals(47, m.withEveryStop)
    }

    @Test
    fun atMostFiveStops() {
        val many = (1..7).map { PlanStep("S$it", 2.0, 44.0 + 2 * it) }
        assertEquals(5, model(steps = many).stops.size)
        assertEquals(54, model(steps = many).withEveryStop)
    }

    @Test
    fun anEmptyPlanSaysTheStudentAlreadyHasWhatMatters() {
        val m = model(steps = listOf(PlanStep("A", 0.8, 44.8)))
        assertTrue(m.empty)
        assertTrue(m.stops.isEmpty())
        assertEquals(44, m.withEveryStop)
    }

    @Test
    fun noShareComesFromAQuestionSomeYearsDidNotAsk() {
        val m = plannerModel(
            steps = steps, base = 44.0, nowWithDone = 44.0, marks = emptyMap(),
            fact = { PlanFact(0.6, partialYears = true) }, inDemand = emptySet(), notes = emptyMap()
        )
        assertTrue(m.stops.all { it.sharePercent == null })
    }

    @Test
    fun aShareUnderOnePercentIsLeftOut() {
        val m = plannerModel(
            steps = steps, base = 44.0, nowWithDone = 44.0, marks = emptyMap(),
            fact = { PlanFact(0.004, partialYears = false) }, inDemand = emptySet(), notes = emptyMap()
        )
        assertTrue(m.stops.all { it.sharePercent == null })
    }

    @Test
    fun tappingTheMarkAStopHasClearsItOtherwiseSetsIt() {
        assertNull(nextMark(PlanMark.DONE, PlanMark.DONE))
        assertEquals(PlanMark.DONE, nextMark(PlanMark.LEARNING, PlanMark.DONE))
        assertEquals(PlanMark.LEARNING, nextMark(null, PlanMark.LEARNING))
    }

    @Test
    fun doneAddsTheSkillToTheAnswersAndUndoingDoneTakesOnlyWhatDoneAdded() {
        val run = setOf("Python", "SQL")
        assertEquals(DraftChange.ADD, draftChange(old = null, new = PlanMark.DONE, skill = "Pandas", runSkills = run))
        assertEquals(DraftChange.REMOVE, draftChange(PlanMark.DONE, null, "Pandas", run))
        assertEquals(DraftChange.REMOVE, draftChange(PlanMark.DONE, PlanMark.LEARNING, "Pandas", run))
        // A skill the run already had stays in the answers.
        assertEquals(DraftChange.NONE, draftChange(PlanMark.DONE, null, "Python", run))
        assertEquals(DraftChange.NONE, draftChange(null, PlanMark.LEARNING, "Pandas", run))
    }

    @Test
    fun marksAreStoredByName() {
        assertEquals(PlanMark.DONE, PlanMark.parse("done"))
        assertEquals(PlanMark.LEARNING, PlanMark.parse("learning"))
        assertNull(PlanMark.parse("something else"))
        assertEquals("done", PlanMark.DONE.stored)
    }
}
