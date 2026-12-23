package ke.ac.strathmore.pathfinder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkillNotesTest {

    private fun family(label: String, notes: Map<String, String>) =
        CareerFamily(label, label, "", emptyList(), emptyList(), notes)

    private val catalog = CareerCatalog(
        listOf(
            family("Data/AI", mapOf("Python" to "Data note")),
            family("Web Developer", mapOf("Python" to "Web note", "React" to "Front-end library"))
        )
    )

    @Test
    fun theFamilysOwnNoteWinsAndOtherFamiliesFillTheGaps() {
        val notes = SkillNotes.forFamily(catalog, "Data/AI")
        assertEquals("Data note", notes["Python"])
        assertEquals("Front-end library", notes["React"])
        assertNull(notes["Rust"])
    }
}
