package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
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
 * The results screen as one route line: header, "You are here", the closest match as a big stop,
 * then the other families as smaller stops that expand in place.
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
        data class Other(val rec: Recommendation, val isLast: Boolean) : Item
        data object Note : Item
    }

    private var items: List<Item> = emptyList()
    private var skills: Set<String> = emptySet()
    private var expanded: String? = null

    fun submit(results: List<Recommendation>, userSkills: Set<String>, subtitle: String) {
        skills = userSkills
        val others = results.drop(1)
        items = buildList {
            add(Item.Header(subtitle))
            if (results.isNotEmpty()) {
                add(Item.Origin)
                add(Item.Top(results.first(), ScoreReading.lead(results)))
                others.forEachIndexed { i, r -> add(Item.Other(r, i == others.lastIndex)) }
                add(Item.Note)
            }
        }
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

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
            b.card.contentDescription =
                "Closest match: $name, ${rec.score} percent. ${listOfNotNull(lead, b.reason.text).joinToString(". ")}"
            b.btnExplain.setOnClickListener { onExplain(rec.score) }
            ViewCompat.replaceAccessibilityAction(b.card, AccessibilityActionCompat.ACTION_CLICK, "Explore this route", null)
            b.card.setOnClickListener { onOpen(rec.label) }
        }
    }

    private inner class OtherVH(val b: ItemMatchOtherBinding) : RecyclerView.ViewHolder(b.root) {
        init { b.card.softPress() }

        fun bind(item: Item.Other) {
            val rec = item.rec
            val family = catalog.find(rec.label)
            val strong = rec.score >= 15

            b.name.text = catalog.displayName(rec.label)
            b.reason.text = whyText(b.root.context, rec, top = false)
            b.score.text = "${rec.score}%"
            b.score.setTextColor(b.root.context.getColor(if (strong) R.color.pf_accent else R.color.pf_muted))

            // Stop size says how strong the match is; each includes a 5dp halo of the screen colour.
            val size = if (strong) 32.dp else 26.dp
            b.stop.setBackgroundResource(if (strong) R.drawable.route_stop_mid else R.drawable.route_stop_weak)
            (b.stop.layoutParams as FrameLayout.LayoutParams).apply {
                width = size; height = size; topMargin = STOP_CENTER.dp - size / 2
            }.also { b.stop.layoutParams = it }

            // The route line ends at the last family's stop.
            listOf(b.trunk, b.track).forEach { line ->
                (line.layoutParams as FrameLayout.LayoutParams).apply {
                    height = if (item.isLast) STOP_CENTER.dp else ViewGroup.LayoutParams.MATCH_PARENT
                }.also { line.layoutParams = it }
            }

            if (family != null) {
                b.roles.text = family.roles.joinToString(", ") { it.name } + "."
                val have = family.commonSkills.filter { it in skills }
                val add = family.commonSkills.filterNot { it in skills }.take(3)
                b.have.text = if (have.isEmpty()) "None from your profile yet"
                else have.joinToString(", ") { skillCatalog.label(it) }
                b.add.text = add.joinToString(", ") { skillCatalog.label(it) }
                b.addGroup.visibility = if (add.isEmpty()) View.GONE else View.VISIBLE
            }

            b.rowHeader.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnClickListener
                it.feel(Feel.SEGMENT)
                val previous = expanded
                val opening = previous != rec.label
                expanded = if (opening) rec.label else null
                notifyItemChanged(pos, PAYLOAD_TOGGLE)
                if (previous != null && previous != rec.label) {
                    val prevIndex = items.indexOfFirst { o -> o is Item.Other && o.rec.label == previous }
                    if (prevIndex >= 0) notifyItemChanged(prevIndex, PAYLOAD_TOGGLE)
                }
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
            // Contents settle in top to bottom when opening; closing is instant (exits are faster than entrances).
            if (open && motion) {
                b.details.children.forEachIndexed { i, child ->
                    child.alpha = 0f
                    child.translationY = (-6f).dpF
                    child.animate().alpha(1f).translationY(0f)
                        .setStartDelay(i * Motion.STAGGER)
                        .setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
                }
            }
            val name = b.name.text
            b.rowHeader.contentDescription = "$name, ${b.score.text.toString().removeSuffix("%")} percent. ${b.reason.text}"
            ViewCompat.setStateDescription(b.rowHeader, if (open) "Expanded" else "Collapsed")
            ViewCompat.replaceAccessibilityAction(
                b.rowHeader, AccessibilityActionCompat.ACTION_CLICK, if (open) "Collapse" else "Show details", null
            )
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
        /** Distance from a family row's top to its stop centre: 10dp padding + half the 66dp header. */
        private const val STOP_CENTER = 43
    }
}
