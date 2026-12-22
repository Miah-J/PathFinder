package ke.ac.strathmore.pathfinder.ui

import com.google.gson.JsonParser
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyLineTest {

    private fun careersLabels(): List<String> =
        JsonParser.parseString(File("src/main/assets/careers.json").readText()).asJsonObject
            .getAsJsonArray("families").map { it.asJsonObject["label"].asString }

    @Test
    fun everyFamilyInCareersJsonHasALine() {
        val labels = careersLabels()
        assertEquals(6, labels.size)
        labels.forEach { assertEquals(it, FamilyLine.of(it)?.label) }
        assertEquals(labels.toSet(), FamilyLine.entries.map { it.label }.toSet())
    }

    @Test
    fun anUnknownLabelHasNoLine() {
        assertNull(FamilyLine.of("Developer, AI apps"))
        assertNull(FamilyLine.of(""))
    }

    @Test
    fun linesAreNeverToldApartByColourAlone() {
        val lines = FamilyLine.entries
        assertEquals(lines.size, lines.map { it.shape }.toSet().size)
        assertEquals(lines.size, lines.map { it.icon }.toSet().size)
        assertEquals(lines.size, lines.map { it.color }.toSet().size)
    }

    @Test
    fun declaredInWelcomeOrder() {
        // Welcome's label column lists the families alphabetically by display name; RouteMapView maps by index.
        assertEquals(
            listOf("Data/AI", "DevOps/Cloud", "Game/Graphics", "Mobile Developer", "Systems/Embedded", "Web Developer"),
            FamilyLine.entries.map { it.label }
        )
    }

    @Test
    fun theTasteCallsAsDecided() {
        assertEquals(StopShape.ROUNDED_SQUARE, FamilyLine.MOBILE.shape)
        assertEquals(StopShape.SQUARE, FamilyLine.DEVOPS.shape)
        assertEquals(StopShape.CIRCLE, FamilyLine.WEB.shape)
        assertTrue(FamilyLine.entries.none { it.shape == StopShape.CAPSULE })
    }
}
