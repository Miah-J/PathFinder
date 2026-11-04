package ke.ac.strathmore.pathfinder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** calibration.json as the app reads it, and the case where the file is missing or damaged. */
class CalibrationTest {

    private val sample = """{
        "model_version": "v1", "test_year": 2025,
        "bands": [
          {"min": 0, "max": 40, "top1_correct": 0.57, "n": 900},
          {"min": 40, "max": 60, "top1_correct": 0.60, "n": 2100},
          {"min": 60, "max": 80, "top1_correct": 0.79, "n": 1400},
          {"min": 80, "max": 90, "top1_correct": 0.92, "n": 900},
          {"min": 90, "max": 100, "top1_correct": 0.95, "n": 600}
        ],
        "early_career": {"max_years": 2, "top1_correct": 0.59, "n": 117}
    }"""

    @Test
    fun bandLookupCoversEdges() {
        val calibration = Calibration(sample)
        assertEquals(0, calibration.band(0)?.min)
        assertEquals(40, calibration.band(40)?.min)
        assertEquals(0, calibration.band(39)?.min)
        assertEquals(40, calibration.band(59)?.min)
        assertEquals(60, calibration.band(60)?.min)
        assertEquals(90, calibration.band(100)?.min)
    }

    @Test
    fun everyScoreFromZeroToOneHundredFindsOneBand() {
        val calibration = Calibration(sample)
        (0..100).forEach { score ->
            val matches = calibration.bands.filter { it.contains(score) }
            assertEquals("score $score", 1, matches.size)
            assertEquals(matches.single(), calibration.band(score))
        }
    }

    @Test
    fun aScoreOutsideZeroToOneHundredHasNoBand() {
        val calibration = Calibration(sample)
        assertNull(calibration.band(-1))
        assertNull(calibration.band(101))
    }

    @Test
    fun readsTheBandFiguresAndTheEarlyCareerFigure() {
        val calibration = Calibration(sample)
        val band = calibration.band(45)!!
        assertEquals(0.60, band.top1Correct, 1e-9)
        assertEquals(2100, band.n)
        val early = calibration.earlyCareer!!
        assertEquals(2, early.max)
        assertEquals(117, early.n)
        assertEquals("v1", calibration.modelVersion)
    }

    @Test
    fun missingCalibrationFileHidesLine() {
        listOf("", "   ", "{}", "not json", "[]", """{"bands": null}""").forEach { json ->
            val calibration = Calibration(json)
            assertNull("json: $json", calibration.band(50))
            assertNull("json: $json", calibration.earlyCareer)
        }
    }

    @Test
    fun aBandWithoutFiguresIsIgnoredInsteadOfShowingANumber() {
        val json = """{"bands": [
            {"min": 0, "max": 50, "top1_correct": null, "n": 0},
            {"min": 50, "max": 100, "top1_correct": 0.8, "n": 10}]}"""
        val calibration = Calibration(json)
        assertNull(calibration.band(10))
        assertNotNull(calibration.band(50))
    }

    @Test
    fun aNullEntryInsideBandsIsSkippedInsteadOfCrashing() {
        val json = """{"bands": [null, {"min": 0, "max": 100, "top1_correct": 0.7, "n": 50}, null]}"""
        val calibration = Calibration(json)
        assertEquals(1, calibration.bands.size)
        assertEquals(0.7, calibration.band(50)!!.top1Correct, 1e-9)
    }

    @Test
    fun anyOtherShapeProblemHidesTheFigureInsteadOfCrashing() {
        listOf(
            """{"bands": [null]}""",
            """{"bands": [{"min": "x", "max": 100, "top1_correct": 0.7, "n": 5}]}""",
            """{"bands": "none", "early_career": 3}""",
            """{"bands": [[1, 2]]}""",
            """{"early_career": null}"""
        ).forEach { json ->
            val calibration = Calibration(json)
            assertNull("json: $json", calibration.band(50))
        }
    }

    @Test
    fun bandShowsWhenTheRunModelIsTheOneThatWasMeasured() {
        val calibration = Calibration(sample)
        assertEquals(40, calibration.bandForRun(45, "v1")?.min)
    }

    @Test
    fun bandHidesWhenADifferentModelScoredTheRun() {
        val calibration = Calibration(sample)
        assertNull(calibration.bandForRun(45, "v2"))
        assertNull(calibration.bandForRun(45, ""))
    }

    @Test
    fun bandHidesWhenTheRunHasNoModelVersion() {
        assertNull(Calibration(sample).bandForRun(45, null))
    }

    @Test
    fun bandHidesWhenTheFileSaysNoModelVersion() {
        val json = """{"bands": [{"min": 0, "max": 100, "top1_correct": 0.7, "n": 50}]}"""
        assertNull(Calibration(json).bandForRun(45, "v1"))
        assertNull(Calibration(json).bandForRun(45, null))
    }

    @Test
    fun earlyCareerWithoutFiguresIsAbsent() {
        val json = """{"bands": [], "early_career": {"max_years": 2, "top1_correct": null, "n": 0}}"""
        assertNull(Calibration(json).earlyCareer)
    }

    @Test
    fun theShippedFileCoversEveryScoreWithRealFigures() {
        val calibration = Calibration(File("src/main/assets/calibration.json").readText())
        (0..100).forEach { score ->
            val band = calibration.band(score)
            assertNotNull("no band for $score", band)
            assertTrue(band!!.top1Correct in 0.0..1.0)
            assertTrue(band.n > 0)
        }
        assertTrue(calibration.bands.zipWithNext().all { (a, b) -> a.max == b.min })
        assertNotNull(calibration.earlyCareer)
    }
}
