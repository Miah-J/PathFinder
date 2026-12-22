package ke.ac.strathmore.pathfinder.data

/**
 * Where a planner stop's "free guide" leads: a roadmap.sh page, opened in the student's browser.
 *
 * Links only (reports R2): the roadmaps' licence allows sharing links to the site and nothing else, so the app
 * copies no roadmap content, never fetches it, and labels the link neutrally. A skill with its own roadmap links to
 * it; any other skill links to its family's role roadmap, the beginner variant for two years of coding or fewer where
 * one exists. Systems/Embedded has no role roadmap, so its other skills have no guide. Slugs are the ones R2 checked.
 */
object GuideLinks {
    const val SITE = "roadmap.sh"

    /** Survey option name to roadmap slug. */
    val skillSlugs: Map<String, String> = mapOf(
        "Python" to "python",
        "SQL" to "sql",
        "Pandas" to "python-data-analysis",
        "Docker" to "docker",
        "Kubernetes" to "kubernetes",
        "Amazon Web Services (AWS)" to "aws",
        "Terraform" to "terraform",
        "Rust" to "rust",
        "C++" to "cpp",
        "C" to "c",
        "Java" to "java",
        "Kotlin" to "kotlin",
        "Flutter" to "flutter",
        "React Native" to "react-native",
        "React" to "react",
        "Vue.js" to "vue",
        "Angular" to "angular",
        "Node.js" to "nodejs",
        "Django" to "django",
        "Laravel" to "laravel",
        "Spring Boot" to "spring-boot",
        "ASP.NET Core" to "aspnet-core"
    )

    /** Family label (careers.json) to its role roadmap. */
    val familySlugs: Map<String, String> = mapOf(
        "Web Developer" to "frontend",
        "Data/AI" to "ai-data-scientist",
        "DevOps/Cloud" to "devops",
        "Mobile Developer" to "android",
        "Game/Graphics" to "game-developer"
    )

    /** Role roadmaps with a beginner variant, opened with ?r=<slug>-beginner. */
    private val beginner = setOf("frontend", "backend", "devops")

    /** Up to this many years of coding gets the beginner variant. */
    const val EARLY_CAREER_YEARS = 2

    fun forStop(skill: String, family: String, years: Int?): String? {
        val early = years != null && years <= EARLY_CAREER_YEARS
        val ownRoadmap = skillSlugs[skill]
        val familyRoadmap = familySlugs[family]
        return when {
            ownRoadmap != null -> "https://$SITE/$ownRoadmap"
            familyRoadmap == null -> null
            early && familyRoadmap in beginner -> "https://$SITE/$familyRoadmap?r=$familyRoadmap-beginner"
            else -> "https://$SITE/$familyRoadmap"
        }
    }
}
