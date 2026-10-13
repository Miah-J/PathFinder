package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.core.content.res.ResourcesCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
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

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(vm.saved, vm.runs) { saved, runs -> saved to runs }
                        .collect { (saved, runs) -> render(saved, runs) }
                }
            }
        }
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

    private fun watchConnection() {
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
        // New matches come from the remote model, so updating waits for a connection.
        binding.offline.visibility = if (online) View.GONE else View.VISIBLE
        binding.btnUpdate.isEnabled = online
        binding.updateNote.visibility = if (online) View.GONE else View.VISIBLE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        callback?.let {
            val cm = requireContext().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.unregisterNetworkCallback(it)
        }
        callback = null
        _b = null
    }
}
