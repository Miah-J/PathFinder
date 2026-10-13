package ke.ac.strathmore.pathfinder.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.transition.AutoTransition
import androidx.transition.Transition
import androidx.transition.TransitionListenerAdapter
import androidx.transition.TransitionManager
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.MainActivity
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.CareerFamily
import ke.ac.strathmore.pathfinder.databinding.FragmentFamilyBinding
import ke.ac.strathmore.pathfinder.databinding.ItemGapBinding
import ke.ac.strathmore.pathfinder.databinding.ItemRoleBinding
import kotlinx.coroutines.launch

class FamilyFragment : Fragment(R.layout.fragment_family) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentFamilyBinding? = null
    private val b get() = _b!!
    private var feedbackId: Long? = null
    private var darkIcons: Boolean? = null
    /** Counts down to the white status icons halfway through arriving. */
    private var iconTimer: ValueAnimator? = null
    /** True from a fresh entry until the enter transition starts and takes over the status icons. */
    private var heroIconsWaiting = false

    private val reasons = listOf(
        "I would not enjoy this work",
        "I am missing too many of the skills",
        "These jobs seem hard to find in Kenya",
        "Something else"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisZ()
        // Arriving, the hero fades in over the light screen it replaces, so the white icons wait until halfway
        // through the transition (counted from when it really starts, which a slow phone can delay).
        (enterTransition as? Transition)?.addListener(object : TransitionListenerAdapter() {
            override fun onTransitionStart(transition: Transition, isReverse: Boolean) {
                if (_b == null || isReverse || !heroIconsWaiting) return
                heroIconsWaiting = false
                changeIconsHalfway { _b?.let { updateStatusBar(it.scroll.scrollY) } }
            }
        })
        // Leaving, the hero fades out first, so the icons turn dark as soon as the transition starts. A back swipe
        // that is let go of plays the transition back to its start: the hero is in view again, and so are white icons.
        (returnTransition as? Transition)?.addListener(object : TransitionListenerAdapter() {
            override fun onTransitionStart(transition: Transition, isReverse: Boolean) {
                if (_b == null) return
                iconTimer?.cancel()
                if (!isReverse) setHeroIcons(false)
            }

            override fun onTransitionEnd(transition: Transition, isReverse: Boolean) {
                val binding = _b ?: return
                iconTimer?.cancel()
                if (isReverse) updateStatusBar(binding.scroll.scrollY)
            }
        })
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentFamilyBinding.bind(view)
        val label = requireArguments().getString("family").orEmpty()
        val family = vm.repo.catalog.find(label)
        if (family == null) { findNavController().navigateUp(); return }

        b.btnBack.setOnClickListener { findNavController().navigateUp() }

        // The hero runs under the status bar (white icons). When it scrolls away, the scrim fades in
        // behind the bar and the icons turn dark again.
        view.padForSystemBars(top = false, bottom = true) { insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top
            b.hero.updatePadding(top = top + 16.dp)
            b.statusScrim.layoutParams = b.statusScrim.layoutParams.apply { height = top }
        }
        b.scroll.setOnScrollChangeListener { _: View, _: Int, y: Int, _: Int, _: Int -> updateStatusBar(y) }
        // A fresh entry with motion waits for the enter transition (see onCreate). Otherwise (motion off, or the
        // screen rebuilt after a configuration change) the icons are set at once.
        heroIconsWaiting = savedInstanceState == null && enterTransition != null
        if (!heroIconsWaiting) updateStatusBar(0)

        // Hero
        val score = vm.scoreFor(label)
        val isTop = vm.results.value.firstOrNull()?.label == label
        b.eyebrow.text = if (isTop) getString(R.string.your_closest) else "Career family"
        b.name.text = family.name
        b.score.text = score?.let { "$it%" } ?: ""
        b.score.contentDescription = score?.let { "$it percent match" }
        b.scoreCaption.isVisible = score != null
        b.description.text = family.description

        bindRoles(family)
        bindFits(family, label)
        bindGaps(family)
        bindFeedback(label)

        bindSaveButton(label)
        b.btnShare.setOnClickListener { share(family, score) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.saved.collect { list -> renderSave(list.any { it.label == label }) }
            }
        }
    }

    /**
     * The Save button's scale has one driver, a spring. The press squeeze (springs down on touch, back on release) and
     * the pop on click use the same spring, so they hand over smoothly. The style's press StateListAnimator would
     * animate the same property and fight the pop, so it is removed here.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun bindSaveButton(label: String) {
        val button = b.btnSave
        button.stateListAnimator = null
        button.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.springScale(PRESSED_SCALE)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.springScale(1f)
            }
            false // the click still goes through
        }
        button.setOnClickListener {
            val wasSaved = vm.isSaved(label)
            vm.toggleSave(label)
            // A small squeeze that springs back, then the haptic that says whether it was switched on or off.
            it.springTo(DynamicAnimation.SCALE_X, 1f, Motion.POP, from = POP_FROM_SCALE)
            it.springTo(DynamicAnimation.SCALE_Y, 1f, Motion.POP, from = POP_FROM_SCALE)
            it.feel(if (wasSaved) Feel.TOGGLE_OFF else Feel.TOGGLE_ON)
        }
    }

    private fun View.springScale(target: Float) {
        springTo(DynamicAnimation.SCALE_X, target, Motion.SETTLE)
        springTo(DynamicAnimation.SCALE_Y, target, Motion.SETTLE)
    }

    private fun updateStatusBar(scrollY: Int) {
        val binding = _b ?: return
        val scrim = binding.statusScrim.layoutParams.height
        val fadeStart = binding.hero.height - scrim - 24.dp
        val t = if (binding.hero.height == 0) 0f else ((scrollY - fadeStart) / 24f.dpF).coerceIn(0f, 1f)
        binding.statusScrim.alpha = t
        setHeroIcons(t <= 0.5f)
    }

    /**
     * Runs [change] halfway through a screen transition. The wait is an animator rather than a plain delay, so it
     * stretches with the system animation speed exactly as the transition does.
     */
    private fun changeIconsHalfway(change: () -> Unit) {
        iconTimer?.cancel()
        iconTimer = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.SCREEN / 2
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) { if (!cancelled) change() }
            })
            start()
        }
    }

    /** White status icons while the hero is under the status bar, the theme's icons otherwise. */
    private fun setHeroIcons(overHero: Boolean) {
        val dark = !overHero
        if (dark == darkIcons) return
        darkIcons = dark
        (activity as? MainActivity)?.setStatusIconsLight(overHero)
    }

    private fun renderSave(saved: Boolean) {
        val ctx = requireContext()
        val primary = ContextCompat.getColor(ctx, R.color.pf_primary)
        val white = ContextCompat.getColor(ctx, R.color.pf_on_primary)
        val deep = ContextCompat.getColor(ctx, R.color.pf_primary_deep)
        b.btnSave.text = getString(if (saved) R.string.saved else R.string.save)
        b.btnSave.setIconResource(if (saved) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark)
        b.btnSave.backgroundTintList = ColorStateList.valueOf(if (saved) white else deep)
        b.btnSave.setTextColor(if (saved) primary else white)
        b.btnSave.iconTint = ColorStateList.valueOf(if (saved) primary else white)
        b.savedStatus.visibility = if (saved) View.VISIBLE else View.GONE
    }

    private fun bindRoles(family: CareerFamily) {
        b.roles.removeAllViews()
        // Roles are stops on one light line that starts at the first stop and ends at the last.
        family.roles.forEachIndexed { i, role ->
            val row = ItemRoleBinding.inflate(layoutInflater, b.roles, false)
            row.name.text = role.name
            row.desc.text = role.desc
            val lp = row.line.layoutParams as FrameLayout.LayoutParams
            if (i == 0) lp.topMargin = ROLE_STOP_CENTER.dp
            if (i == family.roles.lastIndex) lp.height = ROLE_STOP_CENTER.dp - lp.topMargin
            row.line.visibility = if (family.roles.size > 1) View.VISIBLE else View.INVISIBLE
            row.line.layoutParams = lp
            b.roles.addView(row.root)
        }
    }

    /** The skills from the run on screen (not the answers being edited) that are common in this family. */
    private fun bindFits(family: CareerFamily, label: String) {
        val ranWith = vm.runProfile.value?.skills ?: vm.skills.value
        val have = family.commonSkills.filter { it in ranWith }.ifEmpty { vm.reasonsFor(label) }
        b.fits.removeAllViews()
        have.forEach { skill ->
            val chip = layoutInflater.inflate(R.layout.chip_static, b.fits, false) as Chip
            chip.text = vm.repo.skillCatalog.label(skill)
            b.fits.addView(chip)
        }
        if (have.isEmpty()) b.fitsBody.setText(R.string.fits_none)
    }

    private fun bindGaps(family: CareerFamily) {
        b.gaps.removeAllViews()
        val inDemand = family.inDemand.orEmpty()
        var anyInDemand = false
        family.commonSkills.filterNot { it in vm.skills.value }.take(3).forEach { skill ->
            val row = ItemGapBinding.inflate(layoutInflater, b.gaps, false)
            row.name.text = vm.repo.skillCatalog.label(skill)
            row.desc.text = family.gapNotes?.get(skill) ?: "Common in this family"
            val demanded = skill in inDemand
            row.demand.isVisible = demanded
            anyInDemand = anyInDemand || demanded
            // One TalkBack stop per row, so the demand label is read with the skill it belongs to.
            ViewCompat.setScreenReaderFocusable(row.root, true)
            row.root.contentDescription = listOfNotNull(row.name.text, row.desc.text, row.demand.text.takeIf { demanded })
                .joinToString(". ")
            b.gaps.addView(row.root)
        }
        // O*NET's licence asks for attribution wherever its data is shown.
        b.onetNote.isVisible = anyInDemand
    }

    /** "Does this match feel right?" -> optional reason -> thanks. Stored in Room for the evaluation. */
    private fun bindFeedback(label: String) {
        b.btnYes.setOnClickListener {
            it.feel(Feel.CONFIRM)
            vm.recordFeedback(label, fits = true, reason = null) { feedbackId = it }
            showThanks("Your answer helps us measure how well PathFinder works for students here.")
        }
        b.btnNo.setOnClickListener { it.feel(Feel.SEGMENT); showReasons(label) }
        b.btnChange.setOnClickListener {
            animateFeedback()
            feedbackId?.let { vm.deleteFeedback(it) }
            feedbackId = null
            b.fbTitle.setText(R.string.fb_question)
            b.fbAsk.visibility = View.VISIBLE
            b.fbReasons.visibility = View.GONE
            b.fbDone.visibility = View.GONE
        }
    }

    /** Feedback steps swap in place; a short cross-fade keeps the card from jumping. */
    private fun animateFeedback() {
        val content = b.scroll.getChildAt(0) as ViewGroup
        TransitionManager.beginDelayedTransition(content, AutoTransition().setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE))
    }

    private fun showReasons(label: String) {
        animateFeedback()
        b.fbTitle.setText(R.string.fb_why)
        b.fbAsk.visibility = View.GONE
        b.fbReasons.visibility = View.VISIBLE
        b.fbReasons.removeAllViews()
        reasons.forEachIndexed { i, text ->
            val btn = layoutInflater.inflate(R.layout.button_reason, b.fbReasons, false) as MaterialButton
            btn.text = text
            (btn.layoutParams as LinearLayout.LayoutParams).topMargin = if (i == 0) 0 else 8.dp
            btn.setOnClickListener {
                it.feel(Feel.CONFIRM)
                vm.recordFeedback(label, fits = false, reason = text) { feedbackId = it }
                showThanks("Noted: “$text”. Answers like this show us where the model misses for Kenyan students.")
            }
            b.fbReasons.addView(btn)
        }
    }

    private fun showThanks(message: String) {
        animateFeedback()
        b.fbTitle.setText(R.string.fb_thanks)
        b.fbAsk.visibility = View.GONE
        b.fbReasons.visibility = View.GONE
        b.fbDone.visibility = View.VISIBLE
        b.fbThanks.text = message
    }

    /** Plain-text summary a student can send to the Careers Office from any app. */
    private fun share(family: CareerFamily, score: Int?) {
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
                val all = results.joinToString(", ") { getString(R.string.share_match, catalog.displayName(it.label), it.score) }
                appendLine(getString(R.string.share_all, all))
            }
            val mySkills = ranWith.map { skills.label(it) }.sortedWith(String.CASE_INSENSITIVE_ORDER)
            appendLine(getString(R.string.share_my_skills, mySkills.joinToString(", ")))
            val gaps = family.commonSkills.filterNot { it in ranWith }.take(3)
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

    override fun onDestroyView() {
        iconTimer?.cancel()
        iconTimer = null
        heroIconsWaiting = false
        (activity as? MainActivity)?.setStatusIconsLight(false)
        darkIcons = null
        super.onDestroyView()
        _b = null
    }

    private companion object {
        /** Role stop centre from the row top: 18dp margin + half the 14dp stop. */
        const val ROLE_STOP_CENTER = 25
        /** Save button scale while a finger is down. */
        const val PRESSED_SCALE = 0.96f
        /** Save button scale the pop starts from. */
        const val POP_FROM_SCALE = 0.92f
    }
}
