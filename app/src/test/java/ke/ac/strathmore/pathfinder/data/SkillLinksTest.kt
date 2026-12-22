package ke.ac.strathmore.pathfinder.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SkillLinksTest {

    @Test
    fun columnsBecomeOptionNames() {
        assertEquals("C++", SkillLinks.optionOf("LanguageHaveWorkedWith_C++"))
        assertEquals("Bash/Shell (all shells)", SkillLinks.optionOf("LanguageHaveWorkedWith_Bash/Shell (all shells)"))
        assertEquals("Visual_Basic", SkillLinks.optionOf("LanguageHaveWorkedWith_Visual_Basic"))
    }

    @Test
    fun anOptionUnderTwoQuestionsMergesItsLinksStrongestFirst() {
        val links = SkillLinks(
            """{"links":{
              "DatabaseHaveWorkedWith_Supabase":[{"column":"LanguageHaveWorkedWith_TypeScript","lift":2.0},
                                                 {"column":"PlatformHaveWorkedWith_Vercel","lift":3.0}],
              "PlatformHaveWorkedWith_Supabase":[{"column":"LanguageHaveWorkedWith_TypeScript","lift":2.5},
                                                 {"column":"DatabaseHaveWorkedWith_Supabase","lift":9.0}]}}"""
        )
        assertEquals(listOf("Vercel", "TypeScript"), links.linked("Supabase"))
    }

    @Test
    fun aDamagedFileHasNoLinks() {
        assertEquals(emptyList<String>(), SkillLinks("").linked("Python"))
        assertEquals(emptyList<String>(), SkillLinks("{").linked("Python"))
        assertEquals(emptyList<String>(), SkillLinks("""{"links":{"Q_A":[null,{"lift":2}]}}""").linked("A"))
    }
}
