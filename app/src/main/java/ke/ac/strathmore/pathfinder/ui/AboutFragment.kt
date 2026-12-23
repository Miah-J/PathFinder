package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.RadioGroup
import androidx.appcompat.graphics.drawable.DrawableWrapperCompat
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.chip.Chip
import com.google.android.material.radiobutton.MaterialRadioButton
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.databinding.FragmentAboutBinding

/** The model clips years of coding to 0-50, so the stepper does too. */
internal const val MAX_YEARS = 50

/**
 * The years after one "+" ([step] 1) or "-" ([step] -1). The first "+" gives 1, "-" does nothing while years are unset,
 * and the value stays within 0..[MAX_YEARS]. Null means nothing changes, so no roll and no haptic.
 */
internal fun steppedYears(current: Int?, step: Int): Int? {
    val next = if (current == null) (if (step > 0) 1 else return null) else current + step
    return next.takeIf { it in 0..MAX_YEARS }
}

/** The quick pick that stands for this many years and more. */
internal const val TEN_PLUS = 10

/** Whether the quick pick [preset] is checked for [years]: its own number, or "10+" for 10 and more. */
internal fun presetChecked(preset: Int, years: Int?): Boolean =
    years != null && (if (preset == TEN_PLUS) years >= TEN_PLUS else preset == years)

/**
 * Whether a tap on the quick pick [picked] changes [years]. A tap on the pick that is already checked changes nothing,
 * and the pick stays checked: the chip unchecks itself on every tap, so the screen draws the years again.
 */
internal fun pickChangesYears(picked: Int, years: Int?): Boolean = !presetChecked(picked, years)

/** Where a quick pick's count starts: the number on screen (mid-count or not), or 0 while years show the dash. */
internal fun countStart(shown: String): Int = shown.toIntOrNull() ?: 0

/**
 * Tells a real click on +/- from the release that ends a hold, which has already stepped. Only the click straight after
 * a hold is skipped; a hold that ends some other way (cancelled, slid off, stopped at 0 or 50) gets no click, so it
 * must not swallow the next keyboard, Switch Access or TalkBack click.
 */
internal class HoldClicks {
    private var skipNext = false

    /** A finger went down: nothing has repeated yet. */
    fun pressed() { skipNext = false }

    /** The hold stepped at least once, so the release that ends it is not one more step. */
    fun repeated() { skipNext = true }

    /** The hold ended without a click to come. */
    fun ended() { skipNext = false }

    /** True when this click should step. */
    fun click(): Boolean {
        val step = !skipNext
        skipNext = false
        return step
    }
}

class AboutFragment : Fragment(R.layout.fragment_about) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentAboutBinding? = null
    private val b get() = _b!!
    private val presets = listOf(0, 1, 2, 3, 5, TEN_PLUS)
    private var regular: Typeface? = null
    private var strong: Typeface? = null
    private var counter: ValueAnimator? = null
    /** True while the years move (a roll, a count or a hold); the readout stays silent until they settle. */
    private var quiet = false
    private var holding = false
    private var rolling = false
    /** Each +/- button with its pending hold repeat, so none can fire after the view is gone. */
    private val holdRepeats = mutableListOf<Pair<View, Runnable>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisX()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentAboutBinding.bind(view)
        view.padForSystemBars(top = true, bottom = true)
        vm.warmUp() // a match follows these answers; see AppViewModel.warmUp
        setupStepHeader(b.header, Step.ABOUT, getString(R.string.about_title))
        b.header.root.scrollAwayWithLargeText()
        regular = ResourcesCompat.getFont(requireContext(), R.font.dm_sans_regular)
        strong = ResourcesCompat.getFont(requireContext(), R.font.dm_sans_semibold)

        buildEducationOptions()
        buildPresets()
        holdToRepeat(b.btnMinus, -1)
        holdToRepeat(b.btnPlus, 1)
        b.btnContinue.setOnClickListener { findNavController().navigateFrom(R.id.aboutFragment, R.id.toSkills) }

        renderYears()
        renderContinue()

        // Opened from Profile to change an answer: the change is already kept, so the button just goes back.
        if (arguments?.getBoolean(ARG_EDITING) == true) {
            b.header.progress.isVisible = false
            b.header.eyebrow.isVisible = false
            b.btnContinue.setText(R.string.done)
            b.btnContinue.setOnClickListener {
                // A second quick tap would go back one screen further.
                val nav = findNavController()
                if (shouldNavigate(nav.currentDestination?.id, R.id.aboutFragment)) nav.navigateUp()
            }
        }
    }

    private fun buildEducationOptions() {
        val ctx = requireContext()
        SkillCatalog.education.forEach { edu ->
            val rb = MaterialRadioButton(ctx).apply {
                id = View.generateViewId()
                tag = edu.id
                text = edu.label
                textSize = 16f
                setTextColor(ContextCompat.getColor(ctx, R.color.pf_ink))
                background = ctx.gateSelectorFades(ContextCompat.getDrawable(ctx, R.drawable.bg_option)!!.mutate())
                // Reference indicator (filled check / grey ring) instead of the Material radio dot, wrapped so the
                // check alone can pop when chosen.
                isUseMaterialThemeColors = false
                buttonTintList = null
                val indicator = ContextCompat.getDrawable(ctx, R.drawable.radio_pf)!!.mutate()
                buttonDrawable = PopDrawable(ctx.gateSelectorFades(indicator))
                minHeight = 56.dp
                setPadding(14.dp, 0, 18.dp, 0)
                isChecked = vm.draft.value.educationId == edu.id
                typeface = if (isChecked) strong else regular
            }
            b.eduGroup.addView(rb, RadioGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        // The row fills over EFFECT (bg_option's fade), the check pops, and SEGMENT fires.
        b.eduGroup.setOnCheckedChangeListener { group, checkedId ->
            for (i in 0 until group.childCount) {
                val rb = group.getChildAt(i) as MaterialRadioButton
                rb.typeface = if (rb.id == checkedId) strong else regular
            }
            val chosen = group.findViewById<MaterialRadioButton>(checkedId)
            chosen?.feel(Feel.SEGMENT)
            if (requireContext().motionEnabled()) (chosen?.buttonDrawable as? PopDrawable)?.pop()
            vm.setEducation(chosen?.tag as String?)
            renderContinue()
        }
    }

    private fun buildPresets() {
        presets.forEach { n ->
            val chip = layoutInflater.inflate(R.layout.chip_preset, b.yearPresets, false) as Chip
            chip.id = View.generateViewId()
            chip.tag = n
            chip.text = if (n == TEN_PLUS) getString(R.string.years_ten_plus) else n.toString()
            chip.contentDescription =
                if (n == TEN_PLUS) getString(R.string.years_ten_plus_desc)
                else resources.getQuantityString(R.plurals.years_count, n, n)
            chip.isCheckedIconVisible = false
            // A tap on the checked pick changes nothing, but the chip has unchecked itself: draw the years again.
            chip.setOnClickListener {
                if (pickYears(n)) it.feel(Feel.SEGMENT) else renderYears()
            }
            b.yearPresets.addView(chip)
        }
    }

    /**
     * Tap steps once (SEGMENT); hold repeats every [Motion.HOLD_REPEAT] after [Motion.HOLD_DELAY] (SEGMENT_REPEAT).
     * At 0 and [MAX_YEARS] the button is disabled, so a hold just stops there without a buzz.
     */
    @SuppressLint("ClickableViewAccessibility") // the touch listener only times the hold; taps still go to performClick
    private fun holdToRepeat(button: View, step: Int) {
        val clicks = HoldClicks()
        lateinit var repeat: Runnable
        fun stop(clickToCome: Boolean) {
            button.removeCallbacks(repeat)
            if (!clickToCome) clicks.ended()
            if (holding) {
                holding = false
                settleReadout()
            }
        }
        repeat = Runnable {
            if (_b == null) return@Runnable // posted before the view was destroyed
            // TalkBack hears the value the hold ends on, not every step on the way.
            holding = true
            quietReadout()
            if (!stepYears(step)) return@Runnable stop(clickToCome = false)
            button.feel(Feel.SEGMENT_REPEAT)
            clicks.repeated()
            // At 0 or 50 the button is now disabled, so no click will end this hold.
            if (!button.isEnabled) stop(clickToCome = false)
            else button.postDelayed(repeat, Motion.HOLD_REPEAT)
        }
        holdRepeats += button to repeat
        val slop = ViewConfiguration.get(button.context).scaledTouchSlop
        button.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    clicks.pressed()
                    v.postDelayed(repeat, Motion.HOLD_DELAY)
                }
                // A release on the button is followed by its click; the click decides whether it steps.
                MotionEvent.ACTION_UP -> stop(clickToCome = v.isEnabled && v.isPressed)
                MotionEvent.ACTION_CANCEL -> stop(clickToCome = false)
                // Sliding off the button stops the hold, the same point at which it stops counting as a press.
                MotionEvent.ACTION_MOVE ->
                    if (event.x < -slop || event.y < -slop || event.x > v.width + slop || event.y > v.height + slop) {
                        stop(clickToCome = false)
                    }
            }
            false
        }
        button.setOnClickListener { v ->
            if (clicks.click() && stepYears(step)) v.feel(Feel.SEGMENT)
        }
    }

    /**
     * Moves years one up or down with the odometer roll. Years start unset: the first "+" gives 1, and "-" does
     * nothing until there is a value. Returns false when nothing changed (unset, or at a bound).
     */
    private fun stepYears(step: Int): Boolean {
        if (_b == null) return false
        val next = steppedYears(vm.draft.value.years, step) ?: return false
        stopCount()
        val before = b.yearsValue.text.toString()
        // Quiet before the value changes, or TalkBack hears it now and again when the roll ends.
        if (requireContext().motionEnabled()) quietReadout()
        vm.setYears(next)
        renderYears()
        renderContinue()
        roll(before, direction = step)
        return true
    }

    /**
     * A quick pick counts to its value over [Motion.VALUE_COUNT], from the number on screen (a second pick can land
     * mid-count). TalkBack hears only the value it lands on.
     */
    private fun pickYears(n: Int): Boolean {
        if (!pickChangesYears(n, vm.draft.value.years)) return false
        val shown = countStart(b.yearsValue.text.toString())
        val counts = shown != n && requireContext().motionEnabled()
        // Quiet before the value changes, or TalkBack hears it now and again when the count lands.
        if (counts) quietReadout() else stopCount()
        vm.setYears(n)
        renderYears()
        renderContinue()
        if (counts) countFrom(shown, n) else settleReadout()
        return true
    }

    /**
     * The old value rolls out one way while the new one rolls in from the direction of change. When the number gets
     * wider or narrower (9 to 10), the unit glides to its new place instead of jumping under the outgoing digits.
     */
    private fun roll(old: String, direction: Int) {
        if (!requireContext().motionEnabled()) return
        val value = b.yearsValue
        val out = b.yearsValueOut
        val unit = b.yearsUnit
        value.animate().cancel()
        out.animate().cancel()
        unit.animate().cancel()

        // The unit is laid out after the new value on the next pass; start it where it is now and let it settle,
        // keeping pace with whichever number is wider: it follows narrower digits as the old ones leave, and makes
        // room early for wider ones as they arrive.
        val shift = value.paint.measureText(old) - value.paint.measureText(value.text.toString())
        val narrower = shift > 0
        unit.translationX += if (unit.layoutDirection == View.LAYOUT_DIRECTION_RTL) -shift else shift
        unit.animate().translationX(0f)
            .setDuration(if (narrower) Motion.EFFECT else Motion.VALUE_IN)
            .setInterpolator(if (narrower) Motion.EMPHASIZED_ACCELERATE else Motion.EMPHASIZED_DECELERATE)
            .start()

        out.text = old
        out.visibility = View.VISIBLE
        out.alpha = 1f
        out.translationY = 0f
        out.animate().translationY(-direction * ROLL_DP.dpF).alpha(0f)
            .setDuration(Motion.EFFECT).setInterpolator(Motion.EMPHASIZED_ACCELERATE)
            .withEndAction { out.visibility = View.INVISIBLE }
            .start()

        value.translationY = direction * ROLL_DP.dpF
        value.alpha = 0f
        rolling = true
        // VALUE_IN is the longest part of the roll, so its end is when the readout has settled.
        value.animate().translationY(0f).alpha(1f)
            .setDuration(Motion.VALUE_IN).setInterpolator(Motion.EMPHASIZED_DECELERATE)
            .withEndAction {
                rolling = false
                settleReadout()
            }
            .start()
    }

    private fun countFrom(from: Int, to: Int) {
        if (!requireContext().motionEnabled()) return
        stopCount()
        b.yearsValue.animate().cancel()
        rolling = false
        b.yearsValue.translationY = 0f
        b.yearsValue.alpha = 1f
        b.yearsValueOut.visibility = View.INVISIBLE
        b.yearsUnit.animate().cancel()
        b.yearsUnit.translationX = 0f
        quietReadout()
        counter = ValueAnimator.ofInt(from, to).apply {
            duration = Motion.VALUE_COUNT
            interpolator = Motion.STANDARD_DECELERATE
            // The unit agrees with each number shown, so counting 5 to 1 never reads "4 year".
            addUpdateListener {
                val shown = it.animatedValue as Int
                _b?.yearsValue?.text = shown.toString()
                _b?.yearsUnit?.text = resources.getQuantityString(R.plurals.years_unit, shown)
            }
            doOnEnd { anim ->
                if (counter !== anim) return@doOnEnd // stopped on purpose; whatever replaced it speaks
                counter = null
                if (_b != null) {
                    renderYears() // the final number and unit
                    settleReadout()
                }
            }
            start()
        }
    }

    /** Stops a running count without its end speaking: the caller draws and speaks the value that replaces it. */
    private fun stopCount() {
        val running = counter
        counter = null
        running?.cancel()
    }

    /** While values run past quickly, the readout's live region is off and its description waits. */
    private fun quietReadout() {
        if (quiet || _b == null) return
        quiet = true
        b.yearsReadout.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
        b.yearsReadout.contentDescription = null
    }

    /** Speaks once nothing is moving: no hold repeating, no count running, no roll still arriving. */
    private fun settleReadout() {
        if (holding || counter != null || rolling) return
        speakReadout()
    }

    /** Turns the live region back on and gives it the final description: one announcement for the whole run. */
    private fun speakReadout() {
        if (!quiet || _b == null) return
        quiet = false
        b.yearsReadout.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        describeYears()
    }

    /** Shows the years, or a dash with no preset picked until the user chooses (zero is a real answer). */
    private fun renderYears() {
        val y = vm.draft.value.years
        if (y == null) {
            b.yearsValue.setText(R.string.years_unset)
            b.yearsUnit.text = ""
        } else if (counter == null) {
            // A running count draws its own numbers and unit; it calls back here when it ends.
            b.yearsValue.text = y.toString()
            b.yearsUnit.text = resources.getQuantityString(R.plurals.years_unit, y)
        }
        if (!quiet) describeYears()
        setStepper(b.btnMinus, enabled = y != null && y > 0)
        setStepper(b.btnPlus, enabled = y == null || y < MAX_YEARS)
        for (i in 0 until b.yearPresets.childCount) {
            val chip = b.yearPresets.getChildAt(i) as Chip
            chip.isChecked = presetChecked(chip.tag as Int, y)
        }
    }

    private fun describeYears() {
        val y = vm.draft.value.years
        b.yearsReadout.contentDescription =
            if (y == null) getString(R.string.years_unset_desc)
            else getString(R.string.years_readout_desc, resources.getQuantityString(R.plurals.years_count, y, y))
    }

    private fun setStepper(button: View, enabled: Boolean) {
        button.isEnabled = enabled
        button.alpha = if (enabled) 1f else 0.4f
    }

    /** Continue needs an education level and a number of years. */
    private fun renderContinue() {
        val ready = vm.canContinue
        b.btnContinue.setEnabledFading(ready)
        b.hint.visibility = if (ready) View.GONE else View.VISIBLE
    }

    override fun onDestroyView() {
        holdRepeats.forEach { (button, repeat) -> button.removeCallbacks(repeat) }
        holdRepeats.clear()
        val running = counter
        counter = null
        running?.cancel()
        quiet = false
        holding = false
        rolling = false
        super.onDestroyView()
        _b = null
    }

    /**
     * Draws the radio indicator and can pop it: the check scales up from [POP_FROM] on [Motion.POP] around its own
     * centre (inset 18dp, 22dp wide; see radio_pf.xml), so the row's text never moves.
     */
    private class PopDrawable(inner: Drawable) : DrawableWrapperCompat(inner) {
        private var scale = 1f
        private var popping: SpringAnimation? = null

        fun pop() {
            popping?.cancel()
            popping = SpringAnimation(FloatValueHolder(POP_FROM)).apply {
                // A bare value holder counts in pixels, so 0.6 to 1 would already look "settled" and end at once.
                setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE)
                spring = SpringForce(1f).setStiffness(Motion.POP.stiffness).setDampingRatio(Motion.POP.damping)
                addUpdateListener { _, value, _ -> scale = value; invalidateSelf() }
                start()
            }
        }

        override fun draw(canvas: Canvas) {
            if (scale == 1f) return super.draw(canvas)
            val save = canvas.save()
            canvas.scale(scale, scale, bounds.left + INDICATOR_CENTRE_DP.dpF, bounds.exactCenterY())
            super.draw(canvas)
            canvas.restoreToCount(save)
        }
    }

    private companion object {
        /** How far the digits travel when they roll. */
        const val ROLL_DP = 12f
        /** Where the check starts its pop. */
        const val POP_FROM = 0.6f
        /** 18dp inset plus half of the 22dp indicator. */
        const val INDICATOR_CENTRE_DP = 29f
    }
}
