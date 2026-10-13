package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.LayoutRes
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.ChangeBounds
import androidx.transition.Fade
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.CareerCatalog
import ke.ac.strathmore.pathfinder.data.Lead
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.ScoreReading
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.databinding.ItemMatchHeaderBinding
import ke.ac.strathmore.pathfinder.databinding.ItemMatchOtherBinding
import ke.ac.strathmore.pathfinder.databinding.ItemMatchTopBinding

/**
 * The results screen as one route: header, "You are here", the closest match as a big stop,
 * then the other families as smaller stops that expand in place. [RouteDecoration] draws the line and stops.
 */
class MatchesAdapter(
    private val catalog: CareerCatalog,
    private val skillCatalog: SkillCatalog,
    private val onOpen: (String) -> Unit,
    /** Opens "How to read your scores" for the closest match's score. */
    private val onExplain: (topScore: Int) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed interface Item {
        data class Header(val subtitle: String) : Item
        data object Origin : Item
        data class Top(val rec: Recommendation, val lead: Lead) : Item
        data class Other(val rec: Recommendation) : Item
        data object Note : Item
    }

    private var items: List<Item> = emptyList()
    private var skills: Set<String> = emptySet()
    private var expanded: String? = null
    private var list: RecyclerView? = null

    /** Called after a row opens or closes, with the open family and its position (both null when none is open). */
    var onExpandedChanged: ((label: String?, position: Int?) -> Unit)? = null

    /** Opens [label]'s row on the next [submit], for example when coming back from Career family. */
    fun restoreExpanded(label: String?) {
        expanded = label
    }

    /** Position of the open row, or null when none is open. */
    fun expandedPosition(): Int? = expanded?.let(::positionOf)

    private fun positionOf(label: String): Int? =
        items.indexOfFirst { it is Item.Other && it.rec.label == label }.takeIf { it >= 0 }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        list = recyclerView
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        list = null
    }

    fun submit(results: List<Recommendation>, userSkills: Set<String>, subtitle: String) {
        skills = userSkills
        val others = results.drop(1)
        items = buildList {
            add(Item.Header(subtitle))
            if (results.isNotEmpty()) {
                add(Item.Origin)
                add(Item.Top(results.first(), ScoreReading.lead(results)))
                others.forEach { add(Item.Other(it)) }
                add(Item.Note)
            }
        }
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    /** How the route draws the stop at [position], or null where the route has no stop. */
    fun strengthAt(position: Int): Strength? = when (val item = items.getOrNull(position)) {
        Item.Origin -> Strength.ORIGIN
        is Item.Top -> Strength.TOP
        is Item.Other -> RouteGeometry.strengthFor(item.rec.score, isTop = false)
        else -> null
    }

    override fun getItemViewType(position: Int) = when (items[position]) {
        is Item.Header -> TYPE_HEADER
        Item.Origin -> TYPE_ORIGIN
        is Item.Top -> TYPE_TOP
        is Item.Other -> TYPE_OTHER
        Item.Note -> TYPE_NOTE
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderVH(ItemMatchHeaderBinding.inflate(inf, parent, false))
            TYPE_TOP -> TopVH(ItemMatchTopBinding.inflate(inf, parent, false))
            TYPE_OTHER -> OtherVH(ItemMatchOtherBinding.inflate(inf, parent, false))
            TYPE_ORIGIN -> PlainVH(inf.inflate(R.layout.item_match_origin, parent, false))
            else -> PlainVH(inf.inflate(R.layout.item_match_note, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Item.Header -> (holder as HeaderVH).bind(item)
            is Item.Top -> (holder as TopVH).bind(item)
            is Item.Other -> (holder as OtherVH).bind(item)
            else -> Unit
        }
    }

    /** A toggle only re-renders the open state, so the row animates in place instead of cross-fading. */
    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: MutableList<Any>) {
        val item = items[position]
        if (PAYLOAD_TOGGLE in payloads && holder is OtherVH && item is Item.Other) {
            holder.renderOpen(expanded == item.rec.label, animate = true)
        } else {
            onBindViewHolder(holder, position)
        }
    }

    private class PlainVH(v: View) : RecyclerView.ViewHolder(v)

    private class HeaderVH(val b: ItemMatchHeaderBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: Item.Header) {
            b.subtitle.text = item.subtitle
        }
    }

    private inner class TopVH(val b: ItemMatchTopBinding) : RecyclerView.ViewHolder(b.root) {
        init { b.card.softPress() }

        fun bind(item: Item.Top) {
            val rec = item.rec
            val context = b.root.context
            val name = catalog.displayName(rec.label)
            val lead = leadText(context, item.lead)
            b.name.text = name
            b.score.text = "${rec.score}%"
            b.lead.text = lead
            b.lead.isVisible = lead != null
            b.reason.text = whyText(context, rec, top = true)
            b.card.contentDescription = context.getString(
                R.string.match_top_desc, name, rec.score, listOfNotNull(lead, b.reason.text).joinToString(". ")
            )
            b.btnExplain.setOnClickListener { onExplain(rec.score) }
            ViewCompat.replaceAccessibilityAction(
                b.card, AccessibilityActionCompat.ACTION_CLICK, context.getString(R.string.explore_route), null
            )
            b.card.setOnClickListener { onOpen(rec.label) }
        }
    }

    private inner class OtherVH(val b: ItemMatchOtherBinding) : RecyclerView.ViewHolder(b.root) {
        private var score = 0

        init { b.card.softPress() }

        fun bind(item: Item.Other) {
            val rec = item.rec
            val family = catalog.find(rec.label)
            val strong = RouteGeometry.strengthFor(rec.score, isTop = false) == Strength.STRONG

            b.name.text = catalog.displayName(rec.label)
            b.reason.text = whyText(b.root.context, rec, top = false)
            score = rec.score
            b.score.text = "${rec.score}%"
            b.score.setTextColor(b.root.context.getColor(if (strong) R.color.pf_accent else R.color.pf_muted))

            if (family != null) {
                b.roles.text = family.roles.joinToString(", ") { it.name } + "."
                val have = family.commonSkills.filter { it in skills }
                val add = family.commonSkills.filterNot { it in skills }.take(3)
                fillChips(b.have, have, R.layout.chip_static)
                b.have.visibility = if (have.isEmpty()) View.GONE else View.VISIBLE
                b.haveNone.visibility = if (have.isEmpty()) View.VISIBLE else View.GONE
                fillChips(b.add, add, R.layout.chip_soft)
                b.addGroup.visibility = if (add.isEmpty()) View.GONE else View.VISIBLE
            }

            b.rowHeader.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnClickListener
                it.feel(Feel.SEGMENT)
                toggle(rec.label, pos)
            }
            b.btnDetails.setOnClickListener { onOpen(rec.label) }
            renderOpen(expanded == rec.label, animate = false)
        }

        fun renderOpen(open: Boolean, animate: Boolean) {
            val motion = animate && b.root.context.motionEnabled()
            b.details.visibility = if (open) View.VISIBLE else View.GONE
            if (motion) {
                b.chevron.animate().rotation(if (open) 180f else 0f)
                    .setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD).start()
            } else {
                b.chevron.rotation = if (open) 180f else 0f
            }
            // Contents rise in top to bottom while the card grows; closing fades them with the shrinking card.
            if (open && motion) {
                rise(b.details.children.filter { it.visibility == View.VISIBLE }.toList(),
                    stagger = Motion.STAGGER_DETAIL, distance = 8f.dpF)
            }
            val context = b.root.context
            val name = b.name.text
            b.rowHeader.contentDescription = context.getString(R.string.match_row_desc, name, score, b.reason.text)
            ViewCompat.setStateDescription(
                b.rowHeader, context.getString(if (open) R.string.row_expanded else R.string.row_collapsed)
            )
            ViewCompat.replaceAccessibilityAction(
                b.rowHeader, AccessibilityActionCompat.ACTION_CLICK,
                context.getString(if (open) R.string.row_collapse else R.string.row_show_details), null
            )
        }
    }

    /**
     * Opens [label]'s row, closing any other, or closes it when it is already open. One transition moves every row at
     * once: the card grows, the rows below slide down with it, and a closing row's contents fade as it shrinks.
     */
    private fun toggle(label: String, position: Int) {
        val previous = expanded
        expanded = if (previous == label) null else label
        list?.let { if (it.context.motionEnabled()) TransitionManager.beginDelayedTransition(it, rowTransition()) }
        notifyItemChanged(position, PAYLOAD_TOGGLE)
        if (previous != null && previous != label) positionOf(previous)?.let { notifyItemChanged(it, PAYLOAD_TOGGLE) }
        onExpandedChanged?.invoke(expanded, expanded?.let { position })
    }

    private fun rowTransition() = TransitionSet()
        .setOrdering(TransitionSet.ORDERING_TOGETHER)
        .addTransition(ChangeBounds())
        .addTransition(Fade(Fade.OUT))
        .setDuration(Motion.ENTER)
        .setInterpolator(Motion.EMPHASIZED_DECELERATE)

    private fun fillChips(group: ChipGroup, skillNames: List<String>, @LayoutRes chipLayout: Int) {
        group.removeAllViews()
        val inflater = LayoutInflater.from(group.context)
        skillNames.forEach { name ->
            val chip = inflater.inflate(chipLayout, group, false) as Chip
            chip.text = skillCatalog.label(name)
            group.addView(chip)
        }
    }

    /** "12 points ahead of Data & AI", "Close call: Data & AI is 3 points behind", or null when there is no runner-up. */
    private fun leadText(context: Context, lead: Lead): String? = when (lead) {
        is Lead.Clear -> context.getString(R.string.lead_clear, lead.points, catalog.displayName(lead.runnerUp))
        is Lead.Close ->
            if (lead.points == 0) context.getString(R.string.lead_tied, catalog.displayName(lead.runnerUp))
            else context.resources.getQuantityString(
                R.plurals.lead_close, lead.points, lead.points, catalog.displayName(lead.runnerUp)
            )
        Lead.Alone -> null
    }

    private fun whyText(context: Context, rec: Recommendation, top: Boolean): String {
        val reasons = rec.reasons.ifEmpty {
            catalog.find(rec.label)?.commonSkills?.filter { it in skills }?.take(3).orEmpty()
        }.map { skillCatalog.label(it) }
        return when {
            // Under 10% the skills barely overlap, so a "leads here" reason would overstate it.
            !ScoreReading.showsReason(rec.score) || reasons.isEmpty() -> context.getString(R.string.little_overlap)
            top -> "${joinNatural(reasons)} ${if (reasons.size == 1) "carries" else "carry"} most of this match."
            else -> "${joinNatural(reasons)} ${if (reasons.size == 1) "leads" else "lead"} here"
        }
    }

    companion object {
        const val TYPE_HEADER = 0
        const val TYPE_ORIGIN = 1
        const val TYPE_TOP = 2
        const val TYPE_OTHER = 3
        const val TYPE_NOTE = 4
        private const val PAYLOAD_TOGGLE = "toggle"
    }
}
