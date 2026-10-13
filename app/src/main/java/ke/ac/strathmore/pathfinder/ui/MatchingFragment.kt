package ke.ac.strathmore.pathfinder.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.FragmentMatchingBinding
import kotlinx.coroutines.launch
import java.text.NumberFormat

class MatchingFragment : Fragment(R.layout.fragment_matching) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentMatchingBinding? = null
    private val b get() = _b!!
    private var pulse: ObjectAnimator? = null
    private var shownDone = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisX()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentMatchingBinding.bind(view)
        view.padForSystemBars(top = true, bottom = true)

        if (vm.matchState.value == MatchState.Idle) vm.runMatching()

        b.footnote.text = getString(
            R.string.matching_footnote, NumberFormat.getIntegerInstance().format(vm.repo.skillCatalog.trainRows)
        )

        // A run that is already saving can't be cancelled; it reaches Done a moment later and shows "See my matches".
        b.btnCancel.setOnClickListener { if (vm.cancelMatching()) findNavController().navigateUp() }
        b.btnErrorBack.setOnClickListener { vm.cancelMatching(); findNavController().navigateUp() }
        b.btnSee.setOnClickListener { findNavController().navigate(R.id.toMatches) }
        b.btnRetry.setOnClickListener { vm.runMatching() }
        b.btnOpenSaved.setOnClickListener { findNavController().navigate(R.id.toSaved) }

        if (requireContext().motionEnabled()) {
            pulse = ObjectAnimator.ofFloat(b.skeleton, View.ALPHA, 1f, 0.45f).apply {
                duration = 900
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.matchState.collect { render(it) }
            }
        }
    }

    private fun render(state: MatchState) {
        when (state) {
            is MatchState.Running -> showLoading(state.step, done = false)
            MatchState.Done -> showLoading(3, done = true)
            is MatchState.Failed -> {
                b.loadingGroup.visibility = View.GONE
                b.errorGroup.visibility = View.VISIBLE
            }
            MatchState.Idle -> showLoading(0, done = false)
        }
    }

    private fun showLoading(step: Int, done: Boolean) {
        b.loadingGroup.visibility = View.VISIBLE
        b.errorGroup.visibility = View.GONE
        b.progress.setProgressCompat(step, requireContext().motionEnabled())

        val rows = listOf(
            Triple(b.s1Icon, b.s1Label, 0),
            Triple(b.s2Icon, b.s2Label, 1),
            Triple(b.s3Icon, b.s3Label, 2)
        )
        rows.forEach { (icon, label, i) -> styleStep(icon, label, i, step) }

        b.title.setText(if (done) R.string.matching_title_done else R.string.matching_title)
        b.sub.setText(if (done) R.string.matching_sub_done else R.string.matching_sub)
        b.skeleton.visibility = if (done) View.GONE else View.VISIBLE
        b.btnSee.visibility = if (done) View.VISIBLE else View.GONE
        b.footnote.visibility = if (done) View.GONE else View.VISIBLE
        if (done && !shownDone) {
            shownDone = true
            pulse?.cancel()
            b.root.feel(Feel.CONFIRM)
            if (requireContext().motionEnabled()) {
                b.title.alpha = 0f
                b.title.animate().alpha(1f).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD).start()
                rise(listOf(b.btnSee), distance = 16f.dpF)
            }
        }
    }

    private fun styleStep(icon: ImageView, label: TextView, index: Int, step: Int) {
        val ctx = requireContext()
        when {
            index < step -> {
                icon.setImageResource(R.drawable.dot_done)
                icon.setPadding(0, 0, 0, 0)
                label.setTextColor(ContextCompat.getColor(ctx, R.color.pf_ink))
            }
            index == step -> {
                icon.setImageResource(R.drawable.dot_current)
                label.setTextColor(ContextCompat.getColor(ctx, R.color.pf_ink))
            }
            else -> {
                icon.setImageResource(R.drawable.dot_wait)
                label.setTextColor(ContextCompat.getColor(ctx, R.color.pf_disabled_ink))
            }
        }
        icon.contentDescription = null
    }

    override fun onDestroyView() {
        super.onDestroyView()
        pulse?.cancel()
        _b = null
    }
}
