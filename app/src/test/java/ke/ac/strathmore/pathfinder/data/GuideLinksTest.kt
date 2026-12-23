package ke.ac.strathmore.pathfinder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideLinksTest {

    @Test
    fun aSkillWithItsOwnRoadmapLinksToIt() {
        assertEquals("https://roadmap.sh/python", GuideLinks.forStop("Python", "Data/AI", years = 5))
        assertEquals("https://roadmap.sh/cpp", GuideLinks.forStop("C++", "Systems/Embedded", years = 5))
    }

    @Test
    fun otherSkillsFallBackToTheFamilysRoadmap() {
        assertEquals("https://roadmap.sh/ai-data-scientist", GuideLinks.forStop("Scikit-Learn", "Data/AI", years = 5))
        assertEquals("https://roadmap.sh/devops", GuideLinks.forStop("Ansible", "DevOps/Cloud", years = 5))
    }

    @Test
    fun earlyCareerGetsTheBeginnerVariantWhereOneExists() {
        assertEquals(
            "https://roadmap.sh/devops?r=devops-beginner", GuideLinks.forStop("Ansible", "DevOps/Cloud", years = 2)
        )
        assertEquals(
            "https://roadmap.sh/frontend?r=frontend-beginner", GuideLinks.forStop("Svelte", "Web Developer", years = 0)
        )
        assertEquals("https://roadmap.sh/ai-data-scientist", GuideLinks.forStop("Scikit-Learn", "Data/AI", years = 1))
    }

    @Test
    fun systemsAndEmbeddedHasNoFamilyRoadmap() {
        assertNull(GuideLinks.forStop("Assembly", "Systems/Embedded", years = 5))
    }

    @Test
    fun everyLinkIsARoadmapPageAndNothingElse() {
        val all = GuideLinks.skillSlugs.values + GuideLinks.familySlugs.values
        assertTrue(all.all { Regex("[a-z0-9-]+").matches(it) })
    }
}
