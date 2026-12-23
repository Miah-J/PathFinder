package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.ChangeBounds
import androidx.transition.Fade
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.CareerCatalog
import ke.ac.strathmore.pathfinder.data.CareerFamily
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
    private val onOpen: (label: String, card: View) -> Unit,
    /** Opens "How to read your scores" for the closest match's score. */
    private val onExplain: (topScore: Int) -> Unit,
    /** "Update my matches" in the answers-changed banner. */
    private val onUpdateAnswers: () -> Unit = {},
    /** The closest match's lead line from the results, best first: the gap to the next family, or the close set. */
    private val leadFor: (List<Recommendation>) -> Lead = ScoreReading::lead,
    /** "Compare" in an open row, or null in builds without it (R.bool.pf_compare). */
    private val onCompare: ((label: String) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed interface Item {
        data class Header(
            val subtitle: String,
            val resultsFrom: String?,
            val answersChanged: Boolean,
            val updateReason: String?
        ) : Item
        data object Origin : Item
        data class Top(val rec: Recommendation, val lead: Lead) : Item
        data class Other(val rec: Recommendation) : Item
        data object Note : Item
    }

    private var items: List<Item> = emptyList()
    private var skills: Set<String> = emptySet()
    private var expanded: String? = null
    private var list: RecyclerView? = null
    /** The resemblance word beside each score, where the build shows one; made with the first row. */
    private lateinit var words: ScoreWords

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

    /** While matching runs: the route's rows as skeletons with the real rows' shape, and no header or note yet. */
    private var skeleton = false

    /**
     * During a reveal, the positions whose stop the route has reached. Any other row is bound hidden behind its
     * skeleton, so a row scrolled into view mid-reveal still waits for its stop. Null when no reveal is running.
     */
    private var revealed: MutableSet<Int>? = null

    /**
     * Shows [results]. With [reveal] each row stays behind its skeleton until [reveal] is called for its position;
     * [resultsFrom] is the "Results from" line shown under the subtitle while offline, or null; [answersChanged] shows
     * the banner offering a new run on the changed answers, with its button disabled and [updateReason] under it
     * when the run can't start yet.
     */
    fun submit(
        results: List<Recommendation>,
        userSkills: Set<String>,
        subtitle: String,
        resultsFrom: String? = null,
        reveal: Boolean = false,
        answersChanged: Boolean = false,
        updateReason: String? = null
    ) {
        skeleton = false
        revealed = if (reveal) mutableSetOf() else null
        skills = userSkills
        val others = results.drop(1)
        items = buildList {
            add(Item.Header(subtitle, resultsFrom, answersChanged, updateReason))
            if (results.isNotEmpty()) {
                add(Item.Origin)
                add(Item.Top(results.first(), leadFor(results)))
                others.forEach { add(Item.Other(it)) }
                add(Item.Note)
            }
        }
        notifyDataSetChanged()
    }

    /**
     * Changes only the header's "Results from" line and answers-changed banner, so an open row keeps its state and
     * nothing else is bound again.
     */
    fun updateHeader(resultsFrom: String?, answersChanged: Boolean, updateReason: String?) {
        val header = items.firstOrNull() as? Item.Header ?: return
        val next = header.copy(resultsFrom = resultsFrom, answersChanged = answersChanged, updateReason = updateReason)
        if (next == header) return
        items = listOf(next) + items.drop(1)
        notifyItemChanged(0)
    }

    /**
     * A run on the phone while it waits for the screen to arrive (MatchesUi.Pending): "Your matches" with the run's
     * [subtitle], and "You are here", so both slide in with the screen and the route grows from them.
     */
    fun showHeaderOnly(subtitle: String) {
        skeleton = false
        revealed = null
        val before = items.size
        items = listOf(Item.Header(subtitle, null, answersChanged = false, updateReason = null), Item.Origin)
        // The list has no item animator, so these only say which rows to rebind, remove or add.
        notifyItemRangeChanged(0, minOf(before, items.size))
        if (before > items.size) notifyItemRangeRemoved(items.size, before - items.size)
        if (before < items.size) notifyItemRangeInserted(before, items.size - before)
    }

    /**
     * Builds one of the rows the results will need and keeps it for them, so the frame that shows the results only has
     * to fill rows in. For the idle moments while the header waits alone ([showHeaderOnly]). False when all are built.
     */
    fun buildRowAhead(list: RecyclerView): Boolean {
        val pool = list.recycledViewPool
        val type = ROWS_AHEAD.entries.firstOrNull { (type, count) -> pool.getRecycledViewCount(type) < count }?.key
            ?: return false
        pool.putRecycledView(createViewHolder(list, type))
        return true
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

    /** The family line of the stop at [position] (Draft 4 colours and shapes), or null for "You" and non-stops. */
    fun lineAt(position: Int): FamilyLine? = when (val item = items.getOrNull(position)) {
        is Item.Top -> FamilyLine.of(item.rec.label)
        is Item.Other -> FamilyLine.of(item.rec.label)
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
        if (!::words.isInitialized) words = ScoreWords(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderVH(ItemMatchHeaderBinding.inflate(inf, parent, false)).also { vh ->
                vh.b.btnUpdateAnswers.setOnClickListener { onUpdateAnswers() }
            }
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
            b.answersChanged.isVisible = item.answersChanged
            // A new run needs enough skills and a connection; when it can't start, the button says why.
            b.btnUpdateAnswers.setEnabledFading(item.updateReason == null)
            // Only on a real change: the line is a live region, and TalkBack reads it each time its text is set.
            val reason = item.updateReason.orEmpty()
            if (b.updateAnswersReason.text.toString() != reason) b.updateAnswersReason.text = reason
            b.updateAnswersReason.isVisible = item.updateReason != null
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
        /** What follows the number: "%", or "%" and its resemblance word ([ScoreWords]). */
        protected var scoreSuffix: CharSequence = "%"
        /** How TalkBack reads the score when it has a word, or null for the number alone. */
        protected var scoreSpoken: String? = null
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
            score.countUp(scoreValue, scoreSuffix, scoreSpoken ?: "$scoreValue%")
        }
    }

    private inner class TopVH(val b: ItemMatchTopBinding) :
        RouteRow(b.root, b.card, b.row, R.layout.skel_match_top, b.score, slide = 0f) {
        init {
            b.card.softPress()
            // Large text on a narrow phone: "development" can't fit beside the score, so shrink or stack, never split.
            b.nameRow.fit(b.name, MIN_NAME_SP)
        }

        /** Empty text keeps the hidden card about the height of a real one while its skeleton shows. */
        fun bindSkeleton() {
            ViewCompat.setTransitionName(b.card, null)
            b.name.text = ""
            b.score.text = ""
            b.lead.text = ""
            b.lead.isVisible = true
            b.reason.text = ""
        }

        fun bind(item: Item.Top) {
            val rec = item.rec
            val context = b.root.context
            // Its "&" stays with the word before it, so a line never starts with "&" at large text.
            val name = inlineName(catalog.displayName(rec.label))
            val lead = leadText(context, item.lead, name)
            scoreValue = rec.score
            scoreSuffix = words.suffix(rec.score, R.color.pf_on_primary_soft)
            scoreSpoken = words.spoken(rec.score)
            b.name.text = name
            b.score.text = TextUtils.concat("${rec.score}", scoreSuffix)
            b.lead.text = lead
            b.lead.isVisible = lead != null
            b.reason.text = whyText(context, rec, top = true)
            val more = listOfNotNull(lead, b.reason.text).joinToString(". ")
            b.card.contentDescription =
                scoreSpoken?.let { context.getString(R.string.match_top_desc_word, name, it, more) }
                ?: context.getString(R.string.match_top_desc, name, rec.score, more)
            b.btnExplain.setOnClickListener { onExplain(rec.score) }
            ViewCompat.replaceAccessibilityAction(
                b.card, AccessibilityActionCompat.ACTION_CLICK, context.getString(R.string.explore_route), null
            )
            ViewCompat.setTransitionName(b.card, familyTransitionName(rec.label))
            b.card.setOnClickListener { onOpen(rec.label, b.card) }
        }
    }

    private inner class OtherVH(val b: ItemMatchOtherBinding) :
        RouteRow(b.root, b.card, b.row, R.layout.skel_match_other, b.score, slide = ROW_SLIDE.dpF) {
        init {
            b.card.softPress()
            b.nameRow.fit(b.name, MIN_ROW_NAME_SP)
            b.btnCompare.isVisible = onCompare != null
            if (onCompare != null && b.root.context.fontScale >= VERY_LARGE_TEXT) {
                b.rowActions.orientation = LinearLayout.VERTICAL
                b.btnCompare.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = 0 }
            }
        }

        /** The bound family whose skill chips are not made yet: a closed row does without them until it opens. */
        private var chipsDue: CareerFamily? = null

        /** Empty text keeps the hidden row the height of a closed real one while its skeleton shows. */
        fun bindSkeleton() {
            chipsDue = null
            ViewCompat.setTransitionName(b.card, null)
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

            b.name.text = inlineName(catalog.displayName(rec.label))
            b.reason.text = whyText(b.root.context, rec, top = false)
            scoreSuffix = words.suffix(rec.score, R.color.pf_muted)
            scoreSpoken = words.spoken(rec.score)
            b.score.text = TextUtils.concat("${rec.score}", scoreSuffix)
            b.score.setTextColor(b.root.context.getColor(if (strong) R.color.pf_accent else R.color.pf_muted))

            if (family != null) b.roles.text = family.roles.joinToString(", ") { it.name } + "."
            chipsDue = family

            b.rowHeader.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnClickListener
                it.feel(Feel.SEGMENT)
                toggle(rec.label, pos)
            }
            ViewCompat.setTransitionName(b.card, familyTransitionName(rec.label))
            b.btnDetails.setOnClickListener { onOpen(rec.label, b.card) }
            b.btnCompare.contentDescription = b.root.context.getString(R.string.compare_row_desc, b.name.text)
            b.btnCompare.setOnClickListener { onCompare?.invoke(rec.label) }
            renderOpen(expanded == rec.label, animate = false)
        }

        private fun fillDetails(family: CareerFamily) {
            chipsDue = null
            val have = family.commonSkills.filter { it in skills }
            val add = family.commonSkills.filterNot { it in skills }.take(3)
            fillChips(b.have, have, R.layout.chip_static)
            b.have.visibility = if (have.isEmpty()) View.GONE else View.VISIBLE
            b.haveNone.visibility = if (have.isEmpty()) View.VISIBLE else View.GONE
            fillChips(b.add, add, R.layout.chip_soft)
            b.addGroup.visibility = if (add.isEmpty()) View.GONE else View.VISIBLE
        }

        fun renderOpen(open: Boolean, animate: Boolean) {
            if (open) chipsDue?.let(::fillDetails)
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
            b.rowHeader.contentDescription =
                scoreSpoken?.let { context.getString(R.string.match_row_desc_word, name, it, b.reason.text) }
                    ?: context.getString(R.string.match_row_desc, name, scoreValue, b.reason.text)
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
        // Rows stay closed while they are skeletons or the route is drawing past them.
        if (skeleton || revealed != null) return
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

    /**
     * The lead line under the top family: "12 points ahead of Data & AI", "Close call: Data & AI is 3 points behind", or
     * null when there is no runner-up. The runner-up's "&" stays with the word before it ([inlineName]).
     */
    private fun leadText(context: Context, lead: Lead, top: CharSequence): String? = when (lead) {
        is Lead.Clear -> context.getString(R.string.lead_clear, lead.points, runnerUp(lead.runnerUp))
        is Lead.Close ->
            if (lead.points == 0) context.getString(R.string.lead_tied, runnerUp(lead.runnerUp))
            else context.resources.getQuantityString(
                R.plurals.lead_close, lead.points, lead.points, runnerUp(lead.runnerUp)
            )
        is Lead.Between -> context.getString(R.string.lead_between, top, runnerUp(lead.runnerUp))
        Lead.Several -> context.getString(R.string.lead_several)
        Lead.Alone -> null
    }

    private fun runnerUp(label: String) = inlineName(catalog.displayName(label))

    private fun whyText(context: Context, rec: Recommendation, top: Boolean): String {
        val reasons = rec.reasons.ifEmpty {
            catalog.find(rec.label)?.commonSkills?.filter { it in skills }?.take(3).orEmpty()
        }.map { skillCatalog.label(it) }
        return when {
            // Under 10% the skills barely overlap, so a "leads here" reason would overstate it.
            !ScoreReading.showsReason(rec.score) || reasons.isEmpty() -> context.getString(R.string.little_overlap)
            else -> context.resources.getQuantityString(
                if (top) R.plurals.reason_top else R.plurals.reason_row,
                reasons.size,
                context.resources.joinNatural(reasons)
            )
        }
    }

    companion object {
        const val TYPE_HEADER = 0
        const val TYPE_ORIGIN = 1
        const val TYPE_TOP = 2
        const val TYPE_OTHER = 3
        const val TYPE_NOTE = 4
        private const val PAYLOAD_TOGGLE = "toggle"
        /** The rows results bring besides the header and "You": the closest match, five families, the note. */
        private val ROWS_AHEAD = mapOf(TYPE_TOP to 1, TYPE_OTHER to 5, TYPE_NOTE to 1)
        /** Placeholder scores for the five skeleton families: two strong stops, three weak, as results usually are. */
        private val SKELETON_SCORES = listOf(20, 16, 8, 5, 3)
        /** How far a family row slides in from as the route reaches it, in dp. */
        private const val ROW_SLIDE = 8f
    }
}
