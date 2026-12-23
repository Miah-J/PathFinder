package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.AppViewModel.Deletion
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.FragmentPrivacyBinding
import ke.ac.strathmore.pathfinder.databinding.ViewProfilePrivacyBinding
import kotlinx.coroutines.launch

/**
 * Privacy and your data (play): what PathFinder keeps on the phone, what Android backup does with it, and "Delete
 * everything", which asks first and then starts the app over at Welcome.
 */
class PrivacyFragment : Fragment(R.layout.fragment_privacy) {

    private val vm: AppViewModel by activityViewModels()
    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisX()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentPrivacyBinding.bind(view)
        view.padForSystemBars(top = false, bottom = false) { insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            b.topBar.updatePadding(top = bars.top + TOP_PADDING_DP.dp)
            b.scroll.updatePadding(bottom = bars.bottom)
        }
        // Each kind of data is one TalkBack stop: its name and what it holds.
        listOf(b.keptAnswers, b.keptMatches, b.keptPlans).forEach { ViewCompat.setScreenReaderFocusable(it, true) }
        b.btnBack.setOnClickListener { findNavController().navigateUp() }
        b.btnDelete.setOnClickListener { confirmDelete() }
        // A rotation closes the dialog with the screen, so it is opened again.
        if (savedInstanceState?.getBoolean(STATE_ASKING) == true) confirmDelete()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.deletion.collect { render(b, it) }
            }
        }
    }

    private fun render(b: FragmentPrivacyBinding, deletion: Deletion) {
        b.btnDelete.isEnabled = deletion != Deletion.RUNNING
        when (deletion) {
            Deletion.NONE, Deletion.RUNNING -> Unit
            Deletion.DONE -> {
                vm.deletionSeen()
                b.root.feel(Feel.CONFIRM)
                findNavController().navigateFrom(
                    R.id.privacyFragment, R.id.toWelcomeAfterDelete, bundleOf(WelcomeFragment.ARG_DELETED to true)
                )
            }
            Deletion.FAILED -> {
                vm.deletionSeen()
                b.root.feel(Feel.REJECT)
                pfSnackbar(R.string.privacy_failed).show()
            }
        }
    }

    /** Names what goes and says it can't be undone. "Keep my data" is the way out, and so is a tap outside. */
    private fun confirmDelete() {
        if (dialog != null) return
        dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.privacy_dialog_title)
            .setMessage(R.string.privacy_dialog_body)
            .setPositiveButton(R.string.privacy_delete) { _, _ -> vm.deleteEverything() }
            .setNegativeButton(R.string.privacy_keep, null)
            .setOnDismissListener { dialog = null }
            .show()
        val danger = ContextCompat.getColor(requireContext(), R.color.pf_danger)
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(danger)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_ASKING, dialog != null)
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        super.onDestroyView()
    }

    private companion object {
        const val STATE_ASKING = "asking"
        const val TOP_PADDING_DP = 12
    }
}

/** Profile's way in (play): a card with one row, added to [content] at [index]. */
internal fun addPrivacyRow(content: ViewGroup, index: Int, onOpen: () -> Unit) {
    val row = ViewProfilePrivacyBinding.inflate(LayoutInflater.from(content.context), content, false)
    row.privacyItem.softPress()
    row.privacyItem.setOnClickListener { onOpen() }
    content.addView(row.root, index)
}
