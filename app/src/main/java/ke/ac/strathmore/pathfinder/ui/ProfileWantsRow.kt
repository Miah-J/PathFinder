package ke.ac.strathmore.pathfinder.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.google.android.material.chip.Chip
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.databinding.ViewProfileWantsBinding

/**
 * Profile's "Want to work with" row (play, R.bool.pf_interests): added to the end of the answers [card], it shows the
 * Interests answers as soft chips and opens Interests to change them ([onOpen]), with the same Change pattern and one
 * TalkBack stop, as the other rows. No wants (the step skipped, or a run from before it existed) reads as not answered.
 */
internal class ProfileWantsRow(card: ViewGroup, onOpen: () -> Unit) {

    private val b = ViewProfileWantsBinding.inflate(LayoutInflater.from(card.context), card, true)
    private var shown: List<String>? = null

    init {
        b.wantsItem.softPress()
        b.wantsItem.setOnClickListener { onOpen() }
    }

    fun render(wants: Set<String>, catalog: SkillCatalog) {
        val res = b.root.resources
        val labels = wants.map { catalog.label(it) }
        val value = if (labels.isEmpty()) res.getString(R.string.profile_no_wants) else res.joinNatural(labels)
        b.wantsItem.contentDescription =
            profileRowDescription(res.getString(R.string.profile_wants), value, res.getString(R.string.profile_change))
        b.wantsChips.isVisible = labels.isNotEmpty()
        b.wantsNone.isVisible = labels.isEmpty()
        if (labels == shown) return
        shown = labels
        b.wantsChips.removeAllViews()
        val inflater = LayoutInflater.from(b.root.context)
        labels.forEach { label ->
            b.wantsChips.addView(
                (inflater.inflate(R.layout.chip_soft, b.wantsChips, false) as Chip).apply {
                    text = label
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
            )
        }
    }
}
