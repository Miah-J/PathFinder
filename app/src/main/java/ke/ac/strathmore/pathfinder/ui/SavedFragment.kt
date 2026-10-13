package ke.ac.strathmore.pathfinder.ui

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.animation.addListener
import androidx.core.content.res.ResourcesCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.transition.ChangeBounds
import androidx.transition.Fade
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import androidx.transition.TransitionValues
import androidx.transition.Visibility
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
import ke.ac.strathmore.pathfinder.data.StudyPrefs
import ke.ac.strathmore.pathfinder.databinding.DialogStudyCodeBinding
import ke.ac.strathmore.pathfinder.databinding.FragmentSavedBinding
import ke.ac.strathmore.pathfinder.databinding.ItemRoleBinding
import ke.ac.strathmore.pathfinder.databinding.ItemSavedFamilyBinding
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything here comes from Room, so it opens with no connection. */
class SavedFragment : Fragment(R.layout.fragment_saved) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentSavedBinding? = null
    private val b get() = _b!!
    private var callback: ConnectivityManager.NetworkCallback? = null
    /** The connection state on screen; null until this view has shown one. */
    private var shownOnline: Boolean? = null
    private var joinDialog: AlertDialog? = null
    private var snackbar: Snackbar? = null
    private val dateFormat = SimpleDateFormat("d MMM yyyy", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fadeThrough()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentSavedBinding.bind(view)
        view.padForSystemBars(top = true, bottom = false)
        padForBottomNav()
        b.btnUpdate.setOnClickListener { vm.resetMatchState(); findNavController().navigate(R.id.toSkillsFromSaved) }
        b.btnBuild.setOnClickListener { findNavController().navigate(R.id.toAboutFromSaved) }

        watchConnection()
        setUpStudy()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(vm.saved, vm.runs) { saved, runs -> saved to runs }
                        .collect { (saved, runs) -> render(saved, runs) }
                }
                launch { vm.studyCode.collect { renderStudy(it) } }
            }
        }
    }

    /** The Phase 2 study card. Builds without a study key never show it. */
    private fun setUpStudy() {
        if (!vm.studyAvailable) return
        b.study.visibility = View.VISIBLE
        // Drawn now, before the view is attached, so opening Saved doesn't announce the card.
        renderStudy(vm.studyCode.value)
        b.btnStudy.setOnClickListener {
            if (vm.studyCode.value == null) showJoinDialog() else vm.stopSharing()
        }
    }

    private fun renderStudy(code: String?) {
        if (!vm.studyAvailable) return
        val joined = code != null
        b.studyTitle.visibility = if (joined) View.GONE else View.VISIBLE
        b.studyStatus.visibility = if (joined) View.VISIBLE else View.GONE
        val status = if (joined) getString(R.string.study_joined, code) else ""
        // Only on a real change: the status is a live region, and TalkBack reads it each time its text is set.
        if (b.studyStatus.text.toString() != status) b.studyStatus.text = status
        b.btnStudy.setText(if (joined) R.string.study_stop else R.string.study_enter_code)
    }

    /** "Join the study". The dialog stays open, with the error under the field, until the code is a real one. */
    private fun showJoinDialog() {
        val builder = MaterialAlertDialogBuilder(requireContext())
        val field = DialogStudyCodeBinding.inflate(LayoutInflater.from(builder.context))
        val dialog = builder
            .setTitle(R.string.study_dialog_title)
            .setMessage(R.string.study_dialog_body)
            .setView(field.root)
            .setPositiveButton(R.string.study_join, null)
            .setNegativeButton(R.string.cancel, null)
            .create()

        fun join() {
            val code = StudyPrefs.parseCode(field.code.text?.toString().orEmpty())
            if (code == null) {
                field.codeLayout.error = getString(R.string.study_code_error)
                return
            }
            vm.joinStudy(code)
            dialog.dismiss()
        }

        field.code.doAfterTextChanged { field.codeLayout.error = null }
        field.code.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { join(); true } else false
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { join() }
            field.code.requestFocus()
        }
        dialog.setOnDismissListener { if (joinDialog === dialog) joinDialog = null }
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        joinDialog = dialog
        dialog.show()
    }

    private fun render(saved: List<SavedFamilyEntity>, runs: List<RunEntity>) {
        val empty = saved.isEmpty() && runs.isEmpty()
        b.empty.visibility = if (empty) View.VISIBLE else View.GONE
        b.content.visibility = if (empty) View.GONE else View.VISIBLE
        val catalog = vm.repo.catalog

        b.savedList.removeAllViews()
        saved.forEach { s ->
            val row = ItemSavedFamilyBinding.inflate(layoutInflater, b.savedList, false)
            row.name.text = catalog.displayName(s.label)
            row.desc.text = "${s.score}% when you saved it"
            row.root.softPress()
            row.root.contentDescription = "${catalog.displayName(s.label)}, ${s.score} percent when you saved it"
            row.root.setOnClickListener {
                findNavController().navigate(R.id.toFamilyFromSaved, bundleOf("family" to s.label))
            }
            row.btnMore.contentDescription = getString(R.string.saved_more, catalog.displayName(s.label))
            row.btnMore.setOnClickListener { showRowMenu(it, s) }
            // The same action from TalkBack's actions menu, without finding the small button.
            ViewCompat.addAccessibilityAction(row.root, getString(R.string.remove_from_saved)) { view, _ ->
                remove(view, s)
                true
            }
            b.savedList.addView(row.root)
        }

        b.runs.removeAllViews()
        val heading = ResourcesCompat.getFont(requireContext(), R.font.space_grotesk_medium)
        runs.forEachIndexed { i, run ->
            val older = runs.getOrNull(i + 1)
            val row = ItemRoleBinding.inflate(layoutInflater, b.runs, false)
            row.meta.visibility = View.VISIBLE
            row.metaLeft.text = dateFormat.format(Date(run.createdAt))
            row.metaRight.text = "${run.skillCount} skills"
            row.name.text = catalog.displayName(run.topLabel)
            row.name.typeface = heading
            row.name.textSize = 17f
            row.metaLeft.textSize = 14f
            row.desc.textSize = 13f
            row.value.visibility = View.VISIBLE
            row.value.text = "${run.topScore}%"
            row.desc.text = when {
                older == null -> "Your first run."
                older.topLabel != run.topLabel -> "${catalog.displayName(run.topLabel)} moved to the top, ahead of ${catalog.displayName(older.topLabel)}."
                else -> "Still your closest match, ${older.topScore}% last time."
            }
            // Newest run is a filled stop. The line runs from the newest stop to the oldest.
            if (i == 0) row.stop.setBackgroundResource(R.drawable.stop_small_filled)
            val lp = row.line.layoutParams as FrameLayout.LayoutParams
            if (i == 0) lp.topMargin = 25.dp
            if (i == runs.lastIndex) lp.height = 25.dp - lp.topMargin
            row.line.visibility = if (runs.size > 1) View.VISIBLE else View.INVISIBLE
            row.line.layoutParams = lp
            b.runs.addView(row.root)
        }
    }

    /** The overflow on a saved family. It holds one action for now: Remove from Saved. */
    private fun showRowMenu(anchor: View, family: SavedFamilyEntity) {
        PopupMenu(requireContext(), anchor).apply {
            menu.add(R.string.remove_from_saved)
            setOnMenuItemClickListener {
                remove(anchor, family)
                true
            }
            show()
        }
    }

    /** Removes [family] at once and offers Undo, which puts it back with the score and date it was saved with. */
    private fun remove(source: View, family: SavedFamilyEntity) {
        source.feel(Feel.TOGGLE_OFF)
        vm.unsave(family.label)
        snackbar?.dismiss()
        snackbar = undoSnackbar(R.string.removed_snack, anchor = requireActivity().findViewById(R.id.nav_bar)) { undo ->
            undo.feel(Feel.TOGGLE_ON)
            vm.restoreSaved(family)
        }
    }

    private fun watchConnection() {
        shownOnline = null
        val cm = requireContext().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        setOnline(cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { view?.post { setOnline(true) } }
            override fun onLost(network: Network) { view?.post { setOnline(false) } }
        }
        cm.registerDefaultNetworkCallback(cb)
        callback = cb
    }

    private fun setOnline(online: Boolean) {
        val binding = _b ?: return
        if (online == shownOnline) return
        val firstShow = shownOnline == null
        shownOnline = online
        // A change while the screen is open moves: the banner drops in or slides away, and what is below follows it.
        if (!firstShow && binding.root.isLaidOut && binding.root.context.motionEnabled()) {
            TransitionManager.beginDelayedTransition(binding.offline.parent as ViewGroup, connectionTransition(online))
        }
        // New matches come from the remote model, so updating waits for a connection.
        binding.offline.visibility = if (online) View.GONE else View.VISIBLE
        binding.btnUpdate.setEnabledFading(online)
        binding.updateNote.visibility = if (online) View.GONE else View.VISIBLE
    }

    /**
     * Going offline the banner arrives (ENTER, decelerating); coming back online it leaves (EXIT, accelerating), faster.
     * Only the banner accelerates away: the content that stays moves on the standard curve, and the reason line fades
     * on the same curve and timing as the button's colours, so the two change together.
     */
    private fun connectionTransition(online: Boolean): TransitionSet {
        val bannerTime = if (online) Motion.EXIT else Motion.ENTER
        return TransitionSet()
            .setOrdering(TransitionSet.ORDERING_TOGETHER)
            .addTransition(
                DropFromTop().addTarget(R.id.offline).setDuration(bannerTime)
                    .setInterpolator(if (online) Motion.EMPHASIZED_ACCELERATE else Motion.EMPHASIZED_DECELERATE)
            )
            .addTransition(
                ChangeBounds().excludeTarget(R.id.offline, true).setDuration(bannerTime).setInterpolator(Motion.STANDARD)
            )
            .addTransition(Fade().addTarget(R.id.update_note).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD))
    }

    /**
     * The offline banner drops in from just above its own top edge, and goes back up the same way. A change that
     * interrupts a slide carries on from where the banner is, instead of jumping it back to rest first.
     */
    private class DropFromTop : Visibility() {
        override fun onAppear(
            sceneRoot: ViewGroup, view: View, startValues: TransitionValues?, endValues: TransitionValues?
        ): Animator {
            // At rest the banner is reset to 0 and fully opaque; anything else means a slide away was interrupted.
            val interrupted = view.translationY != 0f || view.alpha < 1f
            return slide(
                view,
                from = if (interrupted) view.translationY else -view.height.toFloat(), to = 0f,
                alphaFrom = if (interrupted) view.alpha else 0f, alphaTo = 1f
            )
        }

        override fun onDisappear(
            sceneRoot: ViewGroup, view: View, startValues: TransitionValues?, endValues: TransitionValues?
        ): Animator = slide(view, from = view.translationY, to = -view.height.toFloat(), alphaFrom = view.alpha, alphaTo = 0f)

        private fun slide(view: View, from: Float, to: Float, alphaFrom: Float, alphaTo: Float): Animator {
            var cancelled = false
            return ObjectAnimator.ofPropertyValuesHolder(
                view,
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, from, to),
                PropertyValuesHolder.ofFloat(View.ALPHA, alphaFrom, alphaTo)
            ).apply {
                // Back to rest only when the slide finished; a cancelled one hands its position to the next slide.
                addListener(
                    onCancel = { cancelled = true },
                    onEnd = {
                        if (!cancelled) {
                            view.translationY = 0f
                            view.alpha = 1f
                        }
                    }
                )
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        joinDialog?.dismiss()
        joinDialog = null
        snackbar?.dismiss()
        snackbar = null
        callback?.let {
            val cm = requireContext().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.unregisterNetworkCallback(it)
        }
        callback = null
        _b = null
    }
}
