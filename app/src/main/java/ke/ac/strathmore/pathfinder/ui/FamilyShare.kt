package ke.ac.strathmore.pathfinder.ui

import android.content.Intent
import androidx.fragment.app.Fragment
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.CareerFamily

/** Opens the system share sheet with a plain-text summary a student can send to the Careers Office from any app. */
fun Fragment.shareFamilySummary(vm: AppViewModel, family: CareerFamily, score: Int?) {
    val results = vm.results.value
    val catalog = vm.repo.catalog
    val skills = vm.repo.skillCatalog
    // The summary describes the run these results came from, even if the answers were edited since.
    val ranWith = vm.runProfile.value?.skills ?: vm.skills.value
    val text = buildString {
        appendLine(getString(R.string.share_title))
        appendLine()
        appendLine(
            if (score == null) getString(R.string.share_family, family.name)
            else getString(R.string.share_family_score, family.name, score)
        )
        if (results.isNotEmpty()) {
            val all = results.joinToString(", ") {
                getString(R.string.share_match, catalog.displayName(it.label), it.score)
            }
            appendLine(getString(R.string.share_all, all))
        }
        val mySkills = ranWith.map { skills.label(it) }.sortedWith(String.CASE_INSENSITIVE_ORDER)
        appendLine(getString(R.string.share_my_skills, mySkills.joinToString(", ")))
        val gaps = gapSkills(family.commonSkills, ranWith)
        if (gaps.isNotEmpty()) appendLine(getString(R.string.share_gaps, gaps.joinToString(", ") { skills.label(it) }))
        appendLine()
        append(getString(R.string.share_footer))
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, getString(R.string.share_subject))
        putExtra(Intent.EXTRA_TEXT, text)
    }
    startActivity(Intent.createChooser(send, getString(R.string.share_summary)))
}

/** The way to a career family: the pager where R.bool.pf_family_pager is on (play), FamilyFragment otherwise. */
fun Fragment.familyAction(draft3: Int, pager: Int): Int =
    if (resources.getBoolean(R.bool.pf_family_pager)) pager else draft3
