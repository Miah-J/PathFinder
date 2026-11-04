package ke.ac.strathmore.pathfinder.data

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** careers.json as the app reads it (Gson into CareerFamily), including the optional in_demand lists from O*NET. */
class CareerFamilyJsonTest {

    private data class Shape(val families: List<CareerFamily>)

    private fun parse(json: String) = Gson().fromJson(json, Shape::class.java).families

    @Test
    fun everyShippedFamilyHasAnInDemandList() {
        val families = parse(File("src/main/assets/careers.json").readText())
        assertEquals(6, families.size)
        families.forEach { assertTrue("${it.label} has no in_demand list", it.inDemand != null) }
        assertTrue("JavaScript" in families.first { it.label == "Web Developer" }.inDemand.orEmpty())
    }

    @Test
    fun aFamilyWithoutInDemandStillParses() {
        val json = """{"families": [{"label": "Data/AI", "name": "Data & AI", "description": "d", "roles": [],
            "common_skills": ["Python"], "gap_notes": null}]}"""
        val family = parse(json).single()
        assertEquals(listOf("Python"), family.commonSkills)
        assertNull(family.inDemand)
    }
}
