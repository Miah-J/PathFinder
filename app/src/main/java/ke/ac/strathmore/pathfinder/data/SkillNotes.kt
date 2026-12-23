package ke.ac.strathmore.pathfinder.data

/**
 * One-line notes for skills, for the Route planner's stops. For now they come from careers.json's gap_notes (written
 * for "Skills to build next"): the family's own note first, then any other family's note for the same skill. A skill
 * no family has a note for shows none until notes are written for the whole catalog.
 */
object SkillNotes {
    fun forFamily(catalog: CareerCatalog, family: String): Map<String, String> {
        val own = catalog.find(family)?.gapNotes.orEmpty()
        val others = catalog.families.filter { it.label != family }.flatMap { it.gapNotes.orEmpty().entries }
        val notes = LinkedHashMap<String, String>()
        others.forEach { (skill, note) -> notes.putIfAbsent(skill, note) }
        notes.putAll(own)
        return notes
    }
}
