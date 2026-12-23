package ke.ac.strathmore.pathfinder.ui

import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.CareerFamily
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.databinding.ItemGapBinding
import ke.ac.strathmore.pathfinder.databinding.ItemRoleBinding

/*
 * Sections of the Career family screen that both its versions show (FamilyFragment, and FamilyPageFragment in play).
 */

/** Role stop centre from the row top: 18dp margin + half the 14dp stop. */
private const val ROLE_STOP_CENTER = 25

/**
 * "Common roles in this family": roles are stops on one light line that starts at the first stop and ends at the last.
 */
fun bindRoles(roles: LinearLayout, family: CareerFamily) {
    roles.removeAllViews()
    val inflater = LayoutInflater.from(roles.context)
    family.roles.forEachIndexed { i, role ->
        val row = ItemRoleBinding.inflate(inflater, roles, false)
        row.name.text = role.name
        row.desc.text = role.desc
        val lp = row.line.layoutParams as FrameLayout.LayoutParams
        if (i == 0) lp.topMargin = ROLE_STOP_CENTER.dp
        if (i == family.roles.lastIndex) lp.height = ROLE_STOP_CENTER.dp - lp.topMargin
        row.line.visibility = if (family.roles.size > 1) View.VISIBLE else View.INVISIBLE
        row.line.layoutParams = lp
        roles.addView(row.root)
    }
}

/**
 * "Skills to build next": common skills in this family that the run on screen ([ranWith], not the answers being
 * edited) did not have. [onetNote] credits O*NET, whose licence asks for attribution wherever its data is shown.
 */
fun bindGaps(gaps: LinearLayout, onetNote: View, family: CareerFamily, ranWith: Set<String>, catalog: SkillCatalog) {
    gaps.removeAllViews()
    val inflater = LayoutInflater.from(gaps.context)
    val inDemand = family.inDemand.orEmpty()
    var anyInDemand = false
    gapSkills(family.commonSkills, ranWith).forEach { skill ->
        val row = ItemGapBinding.inflate(inflater, gaps, false)
        row.name.text = catalog.label(skill)
        row.desc.text = family.gapNotes?.get(skill) ?: gaps.context.getString(R.string.gap_fallback)
        val demanded = skill in inDemand
        row.demand.isVisible = demanded
        anyInDemand = anyInDemand || demanded
        // One TalkBack stop per row, so the demand label is read with the skill it belongs to.
        ViewCompat.setScreenReaderFocusable(row.root, true)
        row.root.contentDescription = listOfNotNull(row.name.text, row.desc.text, row.demand.text.takeIf { demanded })
            .joinToString(". ")
        gaps.addView(row.root)
    }
    onetNote.isVisible = anyInDemand
}
