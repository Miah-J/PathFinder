package ke.ac.strathmore.pathfinder.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.CareerCatalog
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.databinding.ItemMatchHeaderBinding
import ke.ac.strathmore.pathfinder.databinding.ItemMatchOtherBinding
import ke.ac.strathmore.pathfinder.databinding.ItemMatchTopBinding

/**
 * The results screen as one route line: header, "You are here", the closest match as a big stop,
 * then the other families as smaller stops that expand in place.
 */
class MatchesAdapter(
    private val catalog: CareerCatalog,
    private val onOpen: (String) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed interface Item {
        data class Header(val subtitle: String, val demo: Boolean) : Item
        data object Origin : Item
        data class Top(val rec: Recommendation) : Item
        data class Other(val rec: Recommendation, val isLast: Boolean) : Item
        data object Note : Item
    }

    private var items: List<Item> = emptyList()
    private var skills: Set<String> = emptySet()
    private var expanded: String? = null

    fun submit(results: List<Recommendation>, userSkills: Set<String>, subtitle: String, demo: Boolean) {
        skills = userSkills
        val others = results.drop(1)
        items = buildList {
            add(Item.Header(subtitle, demo))
            if (results.isNotEmpty()) {
                add(Item.Origin)
                add(Item.Top(results.first()))
                others.forEachIndexed { i, r -> add(Item.Other(r, i == others.lastIndex)) }
                add(Item.Note)
            }
        }
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun getItemViewType(position: Int) = when (items[position]) {
        is Item.Header -> 0
        Item.Origin -> 1
        is Item.Top -> 2
        is Item.Other -> 3
        Item.Note -> 4
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return when (viewType) {
            0 -> HeaderVH(ItemMatchHeaderBinding.inflate(inf, parent, false))
            2 -> TopVH(ItemMatchTopBinding.inflate(inf, parent, false))
            3 -> OtherVH(ItemMatchOtherBinding.inflate(inf, parent, false))
            1 -> PlainVH(inf.inflate(R.layout.item_match_origin, parent, false))
            else -> PlainVH(inf.inflate(R.layout.item_match_note, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Item.Header -> (holder as HeaderVH).bind(item)
            is Item.Top -> (holder as TopVH).bind(item.rec)
            is Item.Other -> (holder as OtherVH).bind(item)
            else -> Unit
        }
    }

    private class PlainVH(v: View) : RecyclerView.ViewHolder(v)

    private class HeaderVH(val b: ItemMatchHeaderBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: Item.Header) {
            b.subtitle.text = item.subtitle
            b.demo.visibility = if (item.demo) View.VISIBLE else View.GONE
        }
    }

    private inner class TopVH(val b: ItemMatchTopBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(rec: Recommendation) {
            b.name.text = catalog.displayName(rec.label)
            b.score.text = "${rec.score}%"
            b.reason.text = whyText(rec, top = true)
            b.card.contentDescription = "Closest match: ${catalog.displayName(rec.label)}, ${rec.score} percent"
            b.btnExplore.setOnClickListener { onOpen(rec.label) }
        }
    }

    private inner class OtherVH(val b: ItemMatchOtherBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: Item.Other) {
            val rec = item.rec
            val family = catalog.find(rec.label)
            val open = expanded == rec.label
            val strong = rec.score >= 15

            b.name.text = catalog.displayName(rec.label)
            b.reason.text = whyText(rec, top = false)
            b.score.text = "${rec.score}%"
            b.score.setTextColor(b.root.context.getColor(if (strong) R.color.pf_primary else R.color.pf_muted))

            val size = if (strong) 22.dp else 16.dp
            b.stop.setBackgroundResource(if (strong) R.drawable.stop_mid else R.drawable.stop_weak)
            (b.stop.layoutParams as FrameLayout.LayoutParams).apply {
                width = size; height = size; topMargin = 10.dp + 33.dp - size / 2
            }.also { b.stop.layoutParams = it }

            // The route line stops at the last family's stop.
            (b.trunk.layoutParams as FrameLayout.LayoutParams).apply {
                height = if (item.isLast) 10.dp + 33.dp else ViewGroup.LayoutParams.MATCH_PARENT
            }.also { b.trunk.layoutParams = it }

            b.details.visibility = if (open) View.VISIBLE else View.GONE
            b.chevron.rotation = if (open) 180f else 0f
            ViewCompat.setStateDescription(b.rowHeader, if (open) "Expanded" else "Collapsed")
            b.rowHeader.contentDescription = "${catalog.displayName(rec.label)}, ${rec.score} percent. ${b.reason.text}"

            if (family != null) {
                b.roles.text = family.roles.joinToString(", ") { it.name } + "."
                val have = family.commonSkills.filter { it in skills }
                val add = family.commonSkills.filterNot { it in skills }.take(3)
                b.have.text = if (have.isEmpty()) "None from your profile yet" else have.joinToString(", ")
                b.add.text = add.joinToString(", ")
            }

            b.rowHeader.setOnClickListener {
                val previous = expanded
                expanded = if (open) null else rec.label
                notifyItemChanged(bindingAdapterPosition)
                if (previous != null && previous != rec.label) {
                    val prevIndex = items.indexOfFirst { it is Item.Other && it.rec.label == previous }
                    if (prevIndex >= 0) notifyItemChanged(prevIndex)
                }
            }
            b.btnDetails.setOnClickListener { onOpen(rec.label) }
        }
    }

    private fun whyText(rec: Recommendation, top: Boolean): String {
        val reasons = rec.reasons.ifEmpty {
            catalog.find(rec.label)?.commonSkills?.filter { it in skills }?.take(3).orEmpty()
        }
        return when {
            reasons.isEmpty() -> "Little overlap with your skills yet"
            top -> "${joinNatural(reasons)} carry most of this match."
            else -> "${joinNatural(reasons)} point here"
        }
    }

    private fun joinNatural(list: List<String>): String = when (list.size) {
        1 -> list[0]
        2 -> "${list[0]} and ${list[1]}"
        else -> list.dropLast(1).joinToString(", ") + " and " + list.last()
    }
}
