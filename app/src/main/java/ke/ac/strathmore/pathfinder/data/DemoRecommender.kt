package ke.ac.strathmore.pathfinder.data

import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Stand-in used until the real model is served (BuildConfig.USE_DEMO_MODEL = true).
 * Scores each family by how many of its common skills the user has, then normalises to 100.
 * It is NOT the trained model. The app labels results as demo scores while this is on.
 */
object DemoRecommender {

    private val prior = mapOf(
        "Web Developer" to 1.2, "Data/AI" to 0.6, "DevOps/Cloud" to 0.5,
        "Systems/Embedded" to 0.3, "Mobile Developer" to 0.3, "Game/Graphics" to 0.1
    )

    fun recommend(profile: Profile, catalog: CareerCatalog): List<Recommendation> {
        val raw = catalog.families.map { family ->
            val overlap = family.commonSkills.filter { it in profile.skills }
            val share = if (family.commonSkills.isEmpty()) 0.0 else overlap.size.toDouble() / family.commonSkills.size
            val logit = (prior[family.label] ?: 0.2) + overlap.size * 0.9 + share * 2.0
            Triple(family, overlap, exp(logit))
        }
        val total = raw.sumOf { it.third }
        return raw.map { (family, overlap, weight) ->
            Recommendation(family.label, ((weight / total) * 100).roundToInt(), overlap.take(3))
        }.sortedByDescending { it.score }
    }
}
