package ke.ac.strathmore.pathfinder.data

/**
 * Options shown in the profile builder. Names match the Stack Overflow 2025 survey answers exactly,
 * so the API can one-hot encode them the same way as in training.
 */
object SkillCatalog {

    data class Category(val key: String, val column: String, val label: String, val items: List<String>)

    val categories = listOf(
        Category(
            "lang", "LanguageHaveWorkedWith", "Languages",
            listOf("Python", "JavaScript", "TypeScript", "Java", "Kotlin", "Dart", "C#", "C++", "C", "SQL",
                "PHP", "Go", "Rust", "HTML/CSS", "Bash/Shell (all shells)", "R")
        ),
        Category(
            "db", "DatabaseHaveWorkedWith", "Databases",
            listOf("PostgreSQL", "MySQL", "SQLite", "MongoDB", "Microsoft SQL Server", "Redis",
                "Firebase Realtime Database", "Supabase", "Oracle")
        ),
        Category(
            "plat", "PlatformHaveWorkedWith", "Platforms",
            listOf("Amazon Web Services (AWS)", "Microsoft Azure", "Google Cloud", "Firebase", "Vercel",
                "Cloudflare", "Heroku", "Netlify")
        ),
        Category(
            "fw", "WebframeHaveWorkedWith", "Frameworks",
            listOf("React", "Node.js", "Express", "Django", "Flask", "FastAPI", "Spring Boot", "Laravel",
                "Angular", "Vue.js", "Next.js", "ASP.NET Core")
        )
    )

    val education = listOf(
        Education("sec", "Secondary school", "Secondary school (e.g. American high school, German Realschule or Gymnasium, etc.)"),
        Education("some", "At university, no degree yet", "Some college/university study without earning a degree"),
        Education("assoc", "Diploma or associate degree", "Associate degree (A.A., A.S., etc.)"),
        Education("bach", "Bachelor's degree", "Bachelor’s degree (B.A., B.S., B.Eng., etc.)"),
        Education("mast", "Master's degree or higher", "Master’s degree (M.A., M.S., M.Eng., MBA, etc.)"),
        Education("other", "Something else", "Other (please specify):")
    )

    fun educationById(id: String?): Education? = education.firstOrNull { it.id == id }

    fun categoryOf(skill: String): Category? = categories.firstOrNull { skill in it.items }
}
