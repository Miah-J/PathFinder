package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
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
        data class Header(val subtitle: String, val resultsFrom: String?) : Item
        data object Origin : Item
        data class Top(val rec: Recommendation, val lead: Lead) : Item
        data class Other(val rec: Recommendation) : Item
        data object Note : Item
    }

    private var items: List<Item> = emptyList()
    private var skills: Set<String> = emptySet()
    private var expanded: String? = null

    /** While matching runs: the route's rows as skeletons with the real rows' shape, and no header or note yet. */
    private var skeleton = false

    /**
     * During a reveal, the positions whose stop the route has reached. Any other row is bound hidden behind its
     * skeleton, so a row scrolled into view mid-reveal still waits for its stop. Null when no reveal is running.
     */
    private var revealed: MutableSet<Int>? = null

    /**
     * Shows [results]. With [reveal] each row stays behind its skeleton until [reveal] is called for its position;
     * [resultsFrom] is the "Results from" line shown under the subtitle while offline, or null.
     */
    fun submit(
        results: List<Recommendation>,
        userSkills: Set<String>,
        subtitle: String,
        resultsFrom: String? = null,
        reveal: Boolean = false
    ) {
        skeleton = false
        revealed = if (reveal) mutableSetOf() else null
        skills = userSkills
        val others = results.drop(1)
        items = buildList {
            add(Item.Header(subtitle, resultsFrom))
            if (results.isNotEmpty()) {
                add(Item.Origin)
                add(Item.Top(results.first(), ScoreReading.lead(results)))
                others.forEach { add(Item.Other(it)) }
                add(Item.Note)
            }
        }
        notifyDataSetChanged()
    }

    /**
     * The loading state: "You are here", then the closest match and the other five families as skeletons. The
     * placeholder scores only size the route's stops (two strong, three weak) while it is drawn in pale grey.
     */
    fun showSkeleton() {
        skeleton = true
        revealed = null
        items = buildList {
            add(Item.Origin)
            add(Item.Top(Recommendation("", 0), Lead.Alone))
            SKELETON_SCORES.forEach { add(Item.Other(Recommendation("", it))) }
        }
        notifyDataSetChanged()
    }

    /** The route reached [position]: that row's content takes the place of its skeleton, and its score counts up. */
    fun reveal(position: Int, holder: RecyclerView.ViewHolder?) {
        val waiting = revealed ?: return
        if (!waiting.add(position)) return
        (holder as? RouteRow)?.reveal(animate = true)
    }

    /**
     * The reveal is over. Rows still behind a skeleton (the line reached their stop while they were off screen)
     * show now, and the note under the route fades in.
     */
    fun endReveal(list: RecyclerView) {
        if (revealed == null) return
        revealed = null
        for (i in 0 until list.childCount) {
            val holder = list.getChildViewHolder(list.getChildAt(i))
            when {
                holder is RouteRow -> holder.reveal(animate = true)
                holder.itemViewType == TYPE_NOTE -> holder.itemView.animate().alpha(1f).setStartDelay(0)
                    .setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
            }
        }
    }

    /** Whether the row at [position] shows its content rather than its skeleton. */
    private fun isShown(position: Int) = !skeleton && revealed?.contains(position) != false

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
            is Item.Top -> if (skeleton) (holder as TopVH).bindSkeleton() else (holder as TopVH).bind(item)
            is Item.Other -> if (skeleton) (holder as OtherVH).bindSkeleton() else (holder as OtherVH).bind(item)
            Item.Note -> holder.itemView.alpha = if (revealed == null) 1f else 0f // fades in when the reveal ends
            Item.Origin -> Unit
        }
        if (holder is RouteRow) holder.showContent(isShown(position))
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
            b.resultsFrom.text = item.resultsFrom
            b.resultsFrom.isVisible = item.resultsFrom != null
        }
    }

    /**
     * A family row on the route. While matching runs, and during the reveal until the line reaches it, a skeleton of
     * the same shape covers its card. [reveal] swaps them: the skeleton leaves quickly and the card arrives as its
     * score counts up. The skeleton also takes taps and hides the card from TalkBack while it is in place.
     */
    private abstract class RouteRow(
        itemView: View,
        private val card: View,
        row: ViewGroup,
        skeletonLayout: Int,
        private val score: TextView,
        /** How far the card slides in from, in px; 0 to only fade. */
        private val slide: Float
    ) : RecyclerView.ViewHolder(itemView) {
        private val skeleton: View =
            LayoutInflater.from(itemView.context).inflate(skeletonLayout, row, false).also { row.addView(it) }
        /** The score the count-up ends on; set when the row is bound to a result. */
        protected var scoreValue = 0
        private var shown = true

        /** Shows the card ([show]) or the skeleton at once, as the row is bound. */
        fun showContent(show: Boolean) {
            shown = show
            card.animate().cancel()
            skeleton.animate().cancel()
            card.alpha = if (show) 1f else 0f
            card.translationX = 0f
            card.importantForAccessibility =
                if (show) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            skeleton.alpha = 1f
            skeleton.isVisible = !show
        }

        /** The route has reached this row. */
        fun reveal(animate: Boolean) {
            if (shown) return
            if (!animate || !itemView.context.motionEnabled()) {
                showContent(true)
                return
            }
            shown = true
            card.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            skeleton.animate().alpha(0f).setStartDelay(0).setDuration(Motion.QUICK_EXIT)
                .setInterpolator(Motion.STANDARD).withEndAction { skeleton.isVisible = false }.start()
            card.translationX = slide
            card.animate().alpha(1f).translationX(0f).setStartDelay(0).setDuration(Motion.ENTER)
                .setInterpolator(Motion.STANDARD_DECELERATE).start()
            score.countUp(scoreValue)
        }
    }

    private inner class TopVH(val b: ItemMatchTopBinding) :
        RouteRow(b.root, b.card, b.row, R.layout.skel_match_top, b.score, slide = 0f) {
        init { b.card.softPress() }

        /** Empty text keeps the hidden card about the height of a real one while its skeleton shows. */
        fun bindSkeleton() {
            b.name.text = ""
            b.score.text = ""
            b.lead.text = ""
            b.lead.isVisible = true
            b.reason.text = ""
        }

        fun bind(item: Item.Top) {
            val rec = item.rec
            val context = b.root.context
            val name = catalog.displayName(rec.label)
            val lead = leadText(context, item.lead)
            scoreValue = rec.score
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

    private inner class OtherVH(val b: ItemMatchOtherBinding) :
        RouteRow(b.root, b.card, b.row, R.layout.skel_match_other, b.score, slide = ROW_SLIDE.dpF) {
        init { b.card.softPress() }

        /** Empty text keeps the hidden row the height of a closed real one while its skeleton shows. */
        fun bindSkeleton() {
            b.name.text = ""
            b.reason.text = ""
            b.score.text = ""
            b.details.visibility = View.GONE
            b.chevron.rotation = 0f
        }

        fun bind(item: Item.Other) {
            val rec = item.rec
            val family = catalog.find(rec.label)
            val strong = RouteGeometry.strengthFor(rec.score, isTop = false) == Strength.STRONG
            scoreValue = rec.score

            b.name.text = catalog.displayName(rec.label)
            b.reason.text = whyText(b.root.context, rec, top = false)
            b.score.text = "${rec.score}%"
            b.score.setTextColor(b.root.context.getColor(if (strong) R.color.pf_accent else R.color.pf_muted))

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
        /** Placeholder scores for the five skeleton families: two strong stops, three weak, as results usually are. */
        private val SKELETON_SCORES = listOf(20, 16, 8, 5, 3)
        /** How far a family row slides in from as the route reaches it, in dp. */
        private const val ROW_SLIDE = 8f
    }
}
