package ke.ac.strathmore.pathfinder.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.transition.ChangeBounds
import androidx.transition.Fade
import androidx.transition.Transition
import androidx.transition.TransitionListenerAdapter
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.snackbar.Snackbar
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.MainActivity
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.CareerFamily
import ke.ac.strathmore.pathfinder.databinding.FragmentFamilyBinding
import ke.ac.strathmore.pathfinder.databinding.ItemGapBinding
import ke.ac.strathmore.pathfinder.databinding.ItemRoleBinding
import kotlinx.coroutines.launch

/**
 * How far the status bar's scrim has turned from the hero's colour (0) to the screen colour (1) at [scrollY]: it
 * turns over the last [fade] px before the hero's end reaches the bottom of the [scrimHeight] bar. 0 before the hero
 * is laid out. All values in pixels.
 */
internal fun scrimToScreen(scrollY: Int, heroHeight: Int, scrimHeight: Int, fade: Float): Float {
    if (heroHeight == 0) return 0f
    val fadeStart = heroHeight - scrimHeight - fade
    return ((scrollY - fadeStart) / fade).coerceIn(0f, 1f)
}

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
    /** True once the sections have risen in. Coming back to this screen shows them at once. */
    private var entered = false
    /** Whether the Save button shows saved; null until it is first drawn for this view. */
    private var shownSaved: Boolean? = null
    /** Set by a tap on Save or Undo, so only a change the person made animates (never the first draw). */
    private var saveChangePending = false
    private var saveFill: ValueAnimator? = null
    private var snackbar: Snackbar? = null
    private var answerFill: ValueAnimator? = null
    /** Holds the next feedback step until the chosen answer has filled and the others have faded. */
    private var feedbackStep: ValueAnimator? = null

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

        // The hero runs under the status bar (white icons), behind a scrim in its own colour. When it scrolls away,
        // the scrim turns to the screen colour and the icons turn dark again (updateStatusBar).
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
        b.eyebrow.text = if (isTop) getString(R.string.your_closest) else getString(R.string.career_family)
        b.name.text = inlineName(family.name)
        // At 200% text a long word ("development") would otherwise split in the middle, and "&" start a line.
        b.name.keepWordsWhole(minSp = MIN_NAME_SP)
        b.score.text = score?.let { "$it%" } ?: ""
        b.score.contentDescription = score?.let { getString(R.string.family_score_desc, it) }
        b.score.isVisible = score != null
        b.scoreCaption.isVisible = score != null
        b.description.text = family.description

        bindRoles(family)
        bindFits(family, label)
        bindGaps(family)
        bindFeedback(label)

        bindSaveButton(label)
        renderSave(vm.isSaved(label))
        b.btnShare.setOnClickListener { share(family, score) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.saved.collect { list -> renderSave(list.any { it.label == label }) }
            }
        }

        // The sections rise in one after another as the hero lands, once. A screen rebuilt later shows them at once.
        if (savedInstanceState == null && !entered) {
            val sections = listOf(b.sectionRoles, b.sectionFits, b.sectionGaps, b.feedback, b.sectionTalk)
            rise(sections, startDelay = Motion.SCREEN / 2, distance = 16f.dpF)
        }
        entered = true
    }

    /**
     * The Save button's scale has one driver, its press spring ([springOnPress]). The new state shows in the icon and
     * label ([renderSave]), so the tap itself needs no second squeeze.
     */
    private fun bindSaveButton(label: String) {
        val button = b.btnSave
        button.springOnPress(Motion.SMALL_PRESSED_SCALE)
        // The button is a layout, so TalkBack is told it is a button. Its description says Save or Saved.
        ViewCompat.setAccessibilityDelegate(button, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Button::class.java.name
            }
        })
        button.setOnClickListener { toggleSave(label) }
    }

    /**
     * Saves or removes the family, plays the matching haptic and confirms in a snackbar with Undo. The snackbar floats
     * over the screen, so the hero keeps its height. Undo after a removal puts back the score and date first saved.
     */
    private fun toggleSave(label: String) {
        val wasSaved = vm.saved.value.firstOrNull { it.label == label }
        saveChangePending = true
        snackbar?.dismiss()
        if (wasSaved == null) {
            vm.toggleSave(label)
            b.btnSave.feel(Feel.TOGGLE_ON)
            snackbar = undoSnackbar(R.string.saved_snack) { undo ->
                saveChangePending = true
                undo.feel(Feel.TOGGLE_OFF)
                vm.unsave(label)
            }
        } else {
            vm.unsave(label)
            b.btnSave.feel(Feel.TOGGLE_OFF)
            snackbar = undoSnackbar(R.string.removed_snack) { undo ->
                saveChangePending = true
                undo.feel(Feel.TOGGLE_ON)
                vm.restoreSaved(wasSaved)
            }
        }
    }

    /**
     * The scrim behind the status bar is always opaque, so nothing that scrolls up (Back, Save) ever shows under the
     * icons. While the hero is under the bar it has the hero's colour, which at the top is invisible against the hero
     * itself; as the hero's end passes under the bar it turns to the screen colour and the icons turn dark.
     */
    private fun updateStatusBar(scrollY: Int) {
        val binding = _b ?: return
        val t = scrimToScreen(scrollY, binding.hero.height, binding.statusScrim.layoutParams.height, 24f.dpF)
        val context = binding.root.context
        binding.statusScrim.setBackgroundColor(
            ColorUtils.blendARGB(context.getColor(R.color.pf_primary), context.getColor(R.color.pf_bg), t)
        )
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

    /**
     * Shows Save or Saved. After a tap or Undo the change animates: the fill changes colour and the labels cross-fade
     * over [Motion.EFFECT], and the filled bookmark pops in from small on [Motion.POP] (removing is a plain cross-fade).
     * The first draw, and any change with motion off, shows the state at once.
     */
    private fun renderSave(saved: Boolean) {
        val binding = _b ?: return
        if (saved == shownSaved) return
        val animate = shownSaved != null && saveChangePending && requireContext().motionEnabled()
        shownSaved = saved
        saveChangePending = false
        val button = binding.btnSave
        button.contentDescription = getString(if (saved) R.string.saved else R.string.save)
        button.isActivated = saved // the ripple colour follows the fill
        val fill = ContextCompat.getColor(requireContext(), if (saved) R.color.pf_on_primary else R.color.pf_primary_deep)
        val arriving = if (saved) listOf(binding.savedIcon, binding.savedLabel) else listOf(binding.saveIcon, binding.saveLabel)
        val leaving = if (saved) listOf(binding.saveIcon, binding.saveLabel) else listOf(binding.savedIcon, binding.savedLabel)
        saveFill?.cancel()
        if (!animate) {
            (arriving + leaving).forEach { it.animate().cancel() }
            arriving.forEach { it.alpha = 1f }
            leaving.forEach { it.alpha = 0f }
            button.backgroundTintList = ColorStateList.valueOf(fill)
            return
        }
        leaving.forEach { it.animate().alpha(0f).setDuration(Motion.EFFECT).setInterpolator(Motion.EMPHASIZED_ACCELERATE).start() }
        arriving.forEach { it.animate().alpha(1f).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD).start() }
        if (saved) {
            binding.savedIcon.springTo(DynamicAnimation.SCALE_X, 1f, Motion.POP, from = ICON_POP_FROM)
            binding.savedIcon.springTo(DynamicAnimation.SCALE_Y, 1f, Motion.POP, from = ICON_POP_FROM)
        }
        // From the colour on screen, so a second tap mid-change turns back smoothly.
        val from = button.backgroundTintList?.defaultColor ?: fill
        saveFill = ValueAnimator.ofArgb(from, fill).apply {
            duration = Motion.EFFECT
            interpolator = Motion.STANDARD
            addUpdateListener { button.backgroundTintList = ColorStateList.valueOf(it.animatedValue as Int) }
            start()
        }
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

    /** Common skills in this family that the run on screen did not have (not the answers being edited). */
    private fun bindGaps(family: CareerFamily) {
        b.gaps.removeAllViews()
        val inDemand = family.inDemand.orEmpty()
        var anyInDemand = false
        val ranWith = vm.runProfile.value?.skills ?: vm.skills.value
        family.commonSkills.filterNot { it in ranWith }.take(3).forEach { skill ->
            val row = ItemGapBinding.inflate(layoutInflater, b.gaps, false)
            row.name.text = vm.repo.skillCatalog.label(skill)
            row.desc.text = family.gapNotes?.get(skill) ?: getString(R.string.gap_fallback)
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

    /**
     * "Does this match feel right?" -> optional reason -> thanks. Stored in Room for the evaluation. Each step's title
     * is the card's only live region, so TalkBack says where the card has moved to.
     */
    private fun bindFeedback(label: String) {
        b.btnYes.setOnClickListener {
            if (feedbackStep != null) return@setOnClickListener
            it.feel(Feel.CONFIRM)
            vm.recordFeedback(label, fits = true, reason = null) { id -> feedbackId = id }
            choose(b.btnYes, others = listOf(b.btnNo)) { showThanks(getString(R.string.fb_thanks_fits)) }
        }
        b.btnNo.setOnClickListener {
            if (feedbackStep != null) return@setOnClickListener
            it.feel(Feel.SEGMENT)
            choose(b.btnNo, others = listOf(b.btnYes)) { showReasons(label) }
        }
        b.btnChange.setOnClickListener {
            feedbackId?.let { vm.deleteFeedback(it) }
            feedbackId = null
            animateCardChange(fadeIn = true)
            listOf(b.btnYes, b.btnNo).forEach { unfill(it) }
            b.fbTitle.setText(R.string.fb_question)
            b.fbAsk.visibility = View.VISIBLE
            b.fbReasons.visibility = View.GONE
            b.fbDone.visibility = View.GONE
            focusCardTitle()
        }
    }

    /**
     * Each change to the feedback card hides the button TalkBack was on, which would leave its focus nowhere, so the
     * focus moves to the card's title. Without a screen reader this does nothing.
     */
    private fun focusCardTitle() {
        b.fbTitle.post {
            _b?.fbTitle?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    }

    /**
     * The chosen answer fills over [Motion.EFFECT] while the others fade out over [Motion.EXIT], then [next] moves the
     * card on, so the choice is seen before it goes. With motion off the card moves on at once.
     */
    private fun choose(chosen: MaterialButton, others: List<View>, next: () -> Unit) {
        if (!requireContext().motionEnabled()) {
            next()
            return
        }
        fill(chosen)
        // No start delay: the reasons keep the one their entrance stagger set on the same animator.
        others.forEach {
            it.animate().alpha(0f).setStartDelay(0).setDuration(Motion.EXIT).setInterpolator(Motion.EMPHASIZED_ACCELERATE).start()
        }
        feedbackStep = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.EXIT
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    feedbackStep = null
                    if (!cancelled) next()
                }
            })
            start()
        }
    }

    /** Fills an outlined answer button with the primary colour, its outline and text following. */
    private fun fill(button: MaterialButton) {
        val ctx = requireContext()
        val colours = listOf(
            R.color.pf_bg to R.color.pf_primary,
            R.color.pf_line to R.color.pf_primary,
            R.color.pf_ink to R.color.pf_on_primary
        ).map { (from, to) -> ContextCompat.getColor(ctx, from) to ContextCompat.getColor(ctx, to) }
        val blend = ArgbEvaluator()
        answerFill?.cancel()
        answerFill = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.EFFECT
            interpolator = Motion.STANDARD
            addUpdateListener {
                val (bg, stroke, text) = colours.map { (from, to) -> blend.evaluate(it.animatedFraction, from, to) as Int }
                button.backgroundTintList = ColorStateList.valueOf(bg)
                button.strokeColor = ColorStateList.valueOf(stroke)
                button.setTextColor(text)
            }
            start()
        }
    }

    /** Puts an answer button back to its outlined look (the colours set in the layout and style). */
    private fun unfill(button: MaterialButton) {
        val ctx = requireContext()
        button.animate().cancel()
        button.alpha = 1f
        button.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.pf_bg))
        button.strokeColor = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.pf_line))
        button.setTextColor(ContextCompat.getColor(ctx, R.color.pf_ink))
    }

    /**
     * Animates the next change to the feedback card: the card and everything under it move to their new size
     * ([ChangeBounds], [Motion.ENTER]) while the old content fades out and, with [fadeIn], the new content fades in.
     * With motion off the change happens at once.
     */
    private fun animateCardChange(fadeIn: Boolean) {
        if (!requireContext().motionEnabled()) return
        val change = TransitionSet()
            .setOrdering(TransitionSet.ORDERING_TOGETHER)
            .addTransition(Fade(Fade.OUT).setDuration(Motion.EFFECT).setInterpolator(Motion.EMPHASIZED_ACCELERATE))
            .addTransition(ChangeBounds().setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE))
        if (fadeIn) change.addTransition(Fade(Fade.IN).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD))
        TransitionManager.beginDelayedTransition(b.scroll.getChildAt(0) as ViewGroup, change)
    }

    /** The card grows to fit the reasons, which arrive one after another. */
    private fun showReasons(label: String) {
        animateCardChange(fadeIn = false)
        b.fbTitle.setText(R.string.fb_why)
        b.fbAsk.visibility = View.GONE
        b.fbReasons.visibility = View.VISIBLE
        b.fbReasons.removeAllViews()
        val buttons = reasons.mapIndexed { i, text ->
            val btn = layoutInflater.inflate(R.layout.button_reason, b.fbReasons, false) as MaterialButton
            btn.text = text
            (btn.layoutParams as LinearLayout.LayoutParams).topMargin = if (i == 0) 0 else 8.dp
            btn.setOnClickListener {
                if (feedbackStep != null) return@setOnClickListener
                it.feel(Feel.CONFIRM)
                vm.recordFeedback(label, fits = false, reason = text) { id -> feedbackId = id }
                choose(btn, others = b.fbReasons.children.filter { other -> other !== btn }.toList()) {
                    showThanks(getString(R.string.fb_thanks_reason, text))
                }
            }
            b.fbReasons.addView(btn)
            btn
        }
        rise(buttons, stagger = Motion.STAGGER_DETAIL, distance = 8f.dpF)
        focusCardTitle()
    }

    /** The thanks cross-fades in where the question or reasons were. */
    private fun showThanks(message: String) {
        animateCardChange(fadeIn = true)
        b.fbTitle.setText(R.string.fb_thanks)
        b.fbAsk.visibility = View.GONE
        b.fbReasons.visibility = View.GONE
        b.fbDone.visibility = View.VISIBLE
        b.fbThanks.text = message
        focusCardTitle()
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
        saveFill?.cancel()
        saveFill = null
        answerFill?.cancel()
        answerFill = null
        feedbackStep?.cancel()
        feedbackStep = null
        // Undo belongs to this screen, so it goes with it.
        snackbar?.dismiss()
        snackbar = null
        shownSaved = null
        saveChangePending = false
        heroIconsWaiting = false
        (activity as? MainActivity)?.setStatusIconsLight(false)
        darkIcons = null
        super.onDestroyView()
        _b = null
    }

    private companion object {
        /** Role stop centre from the row top: 18dp margin + half the 14dp stop. */
        const val ROLE_STOP_CENTER = 25
        /** The filled bookmark's scale as it starts to pop in. */
        const val ICON_POP_FROM = 0.6f
    }
}
