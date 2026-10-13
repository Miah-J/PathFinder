package ke.ac.strathmore.pathfinder.data

import com.google.gson.Gson
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Reads the catalog the app ships (working directory is app/). */
class SkillCatalogTest {

    private val json = File("src/main/assets/skill_catalog.json").readText()
    private val catalog = SkillCatalog(json)

    @Test
    fun categoriesComeFromCatalogFile() {
        assertEquals(listOf("lang", "db", "plat", "fw"), catalog.categories.map { it.key })
        assertEquals(listOf("Languages", "Databases", "Tools", "Frameworks"), catalog.categories.map { it.label })

        // Same options, in the same (most popular first) order, as the generated file.
        val file = Gson().fromJson(json, JsonObject::class.java)
        val fileNames = file.getAsJsonArray("categories").map { cat ->
            cat.asJsonObject.getAsJsonArray("options").map { it.asJsonObject["name"].asString }
        }
        assertEquals(fileNames, catalog.categories.map { cat -> cat.options.map { it.name } })
        assertEquals(file["train_rows"].asInt, catalog.trainRows)
        assertEquals(file["model_version"].asString, catalog.modelVersion)
        assertTrue(catalog.trainRows > 0)
    }

    @Test
    fun searchMatchesAliases() {
        assertEquals("JavaScript", catalog.search("js").first().name)
        assertTrue(catalog.search("postgres").any { it.name == "PostgreSQL" })
        assertTrue(catalog.search("AWS").any { it.name == "Amazon Web Services (AWS)" })
        assertTrue(catalog.search("K8S").any { it.name == "Kubernetes" })
        assertTrue(catalog.search("no such skill").isEmpty())
    }

    @Test
    fun searchIsPopularFirstWithinTheCatalogOrder() {
        val all = catalog.categories.flatMap { it.options }
        val hits = catalog.search("sql")
        assertEquals(all.filter { it in hits }, hits)
        assertEquals("SQL", hits.first().name)
    }

    @Test
    fun visibleOptionsKeepPickedPastCut() {
        val options = catalog.categories.first { it.key == "plat" }.options
        assertTrue(options.size > 45)
        val rank45 = options[44]

        val collapsed = SkillCatalog.visibleOptions(options, picked = setOf(rank45.name), expanded = false)
        assertEquals(options.take(20) + rank45, collapsed)

        val nothingPicked = SkillCatalog.visibleOptions(options, picked = emptySet(), expanded = false)
        assertEquals(options.take(20), nothingPicked)

        val expanded = SkillCatalog.visibleOptions(options, picked = setOf(rank45.name), expanded = true)
        assertEquals(options, expanded)
    }

    @Test
    fun showAllOnlyAddsTheRevealedOptions() {
        val options = catalog.categories.first { it.key == "plat" }.options
        val picked = setOf(options[44].name)
        val shown = SkillCatalog.visibleOptions(options, picked, expanded = false).map { it.name }

        val changes = SkillCatalog.listChanges(shown, SkillCatalog.visibleOptions(options, picked, expanded = true))

        // Nothing already on screen is removed or re-added; the rest slot in at their popularity position.
        assertTrue(changes.removed.isEmpty())
        assertTrue(changes.inserted.none { it.value.name in shown })
        assertEquals(options.size - shown.size, changes.inserted.size)
        assertEquals(options.map { it.name }, applyTo(shown, changes))
    }

    @Test
    fun showFewerOnlyRemovesOptionsPastTheCut() {
        val options = catalog.categories.first { it.key == "fw" }.options
        val picked = setOf(options[3].name, options[50].name)
        val shown = options.map { it.name }

        val target = SkillCatalog.visibleOptions(options, picked, expanded = false)
        val changes = SkillCatalog.listChanges(shown, target)

        assertTrue(changes.inserted.isEmpty())
        assertEquals((options.drop(20).map { it.name } - options[50].name).toSet(), changes.removed)
        assertEquals(target.map { it.name }, applyTo(shown, changes))
    }

    /** What the Skills screen does with [changes]: remove, then insert in ascending index order. */
    private fun applyTo(shown: List<String>, changes: SkillCatalog.ListChanges): List<String> {
        val list = shown.filterNot { it in changes.removed }.toMutableList()
        changes.inserted.forEach { (index, option) -> list.add(index, option.name) }
        return list
    }

    @Test
    fun chipLabelIsShortButValueIsSurveyString() {
        val bash = catalog.option("Bash/Shell (all shells)")
        assertNotNull(bash)
        assertEquals("Bash/Shell", bash!!.label)
        assertEquals("Bash/Shell", catalog.label("Bash/Shell (all shells)"))
        // An option without a short label shows its survey name; an unknown name is shown as is.
        assertEquals("Python", catalog.label("Python"))
        assertEquals("Not in the catalog", catalog.label("Not in the catalog"))

        val request = Profile("bach", 2, setOf("Bash/Shell (all shells)")).toRequest(catalog)
        assertEquals(listOf("Bash/Shell (all shells)"), request.answers["LanguageHaveWorkedWith"])
    }

    @Test
    fun restoredProfileDropsUnknownSkills() {
        // "Bash/Shell" was the 2024 spelling an earlier app version saved; the catalog only has the 2025 name.
        val saved = Profile("some", 1, setOf("Python", "Bash/Shell", "Bash/Shell (all shells)", "Unity 3D"))
        val json = encodeProfile(saved)

        val restored = decodeProfile(json, catalog)

        assertEquals(setOf("Python", "Bash/Shell (all shells)", "Unity 3D"), restored.skills)
        assertEquals("some", restored.educationId)
        assertEquals(1, restored.years)
    }

    @Test
    fun sharedOptionSentUnderEveryColumn() {
        val supabase = catalog.option("Supabase")!!
        assertEquals(listOf("DatabaseHaveWorkedWith", "PlatformHaveWorkedWith"), supabase.columns)

        val request = Profile("bach", 3, setOf("Supabase", "Docker")).toRequest(catalog)

        assertEquals(listOf("Supabase"), request.answers["DatabaseHaveWorkedWith"])
        assertEquals(setOf("Docker", "Supabase"), request.answers["PlatformHaveWorkedWith"]!!.toSet())
        assertEquals(2, request.answers["PlatformHaveWorkedWith"]!!.size)
    }

    @Test
    fun requestHasAllFiveQuestionKeysAndEdLevel() {
        val profile = Profile("other", 4, setOf("Python", "PostgreSQL", "Docker", "Django", "Pandas", "Retired skill"))

        val request = profile.toRequest(catalog)

        assertEquals(
            setOf(
                "LanguageHaveWorkedWith", "DatabaseHaveWorkedWith", "PlatformHaveWorkedWith",
                "WebframeHaveWorkedWith", "MiscTechHaveWorkedWith", "EdLevel"
            ),
            request.answers.keys
        )
        assertEquals(listOf("Python"), request.answers["LanguageHaveWorkedWith"])
        assertEquals(listOf("PostgreSQL"), request.answers["DatabaseHaveWorkedWith"])
        assertEquals(listOf("Docker"), request.answers["PlatformHaveWorkedWith"])
        assertEquals(listOf("Django"), request.answers["WebframeHaveWorkedWith"])
        assertEquals(listOf("Pandas"), request.answers["MiscTechHaveWorkedWith"])
        assertEquals(listOf("Other (please specify):"), request.answers["EdLevel"])
        assertFalse(request.answers.values.flatten().contains("Retired skill"))

        val body = Gson().fromJson(Gson().toJson(request), JsonObject::class.java)
        assertEquals(4, body["years_code"].asInt)
        assertTrue(body["answers"].isJsonObject)
    }

    @Test
    fun requestWithoutEducationSendsNoEdLevel() {
        val request = Profile(null, 0, setOf("Python")).toRequest(catalog)
        assertEquals(emptyList<String>(), request.answers["EdLevel"])
    }
}
