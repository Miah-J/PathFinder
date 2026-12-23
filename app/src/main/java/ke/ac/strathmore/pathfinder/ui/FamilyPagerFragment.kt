package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.os.SystemClock
import android.view.View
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
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.FragmentFamilyPagerBinding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Career family version 2 (play, R.bool.pf_family_pager): the six families of the run on screen in a pager, in rank
 * order, opened on the family that was tapped. Back, Save and the family indicator float over the pages and scroll away
 * with the page on screen; Save always speaks for that page's family. Share and Plan this route sit in a bar at the
 * bottom; Plan this route opens the Route planner for the family on screen. The family order and the page survive
 * process death.
 */
class FamilyPagerFragment : Fragment(R.layout.fragment_family_pager), FamilyPageHost {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentFamilyPagerBinding? = null
    private val b get() = _b!!
    private val statusBar = HeroStatusBar(this, R.color.pf_hero_top)
    private var save: SaveToggle? = null
    private lateinit var families: List<String>
    private var startPage = 0
    /** The page whose sections rise in: the opened one, on a fresh entry only. -1 once it has been made. */
    private var arrivePage = -1
    private val pages = HashMap<String, FamilyPageFragment>()
    /** The pager's position, fractional while it slides; the top bar and status bar follow it. */
    private var position = 0f
    private var settledPage = -1
    /** The page Save speaks for. The pager also reports the page it is already on, each time it builds another. */
    private var selectedPage = -1
    /** Opened from a Matches card with the container transform on: the card grows into this screen. */
    private var transform = false

    private val _top = MutableStateFlow(0)
    private val _bottom = MutableStateFlow(0)
    override val topClearance: StateFlow<Int> = _top.asStateFlow()
    override val bottomClearance: StateFlow<Int> = _bottom.asStateFlow()

    private val current: String get() = families[(_b?.pager?.currentItem ?: startPage).coerceIn(families.indices)]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        transform = useContainerTransform(
            flag = resources.getBoolean(R.bool.pf_container_transform),
            motion = requireContext().motionEnabled(),
            fromMatches = requireArguments().getBoolean(ARG_TRANSFORM),
            restored = savedInstanceState != null
        )
        if (transform) containerTransformIn() else sharedAxisZ()
        statusBar.watchTransitions()
        val opened = requireArguments().getString("family").orEmpty()
        val ranked = vm.results.value.map { it.label }
        families = savedInstanceState?.getStringArrayList(KEY_FAMILIES) ?: pagerFamilies(ranked, opened)
        startPage = savedInstanceState?.getInt(KEY_PAGE) ?: pagerStart(ranked, opened)
        if (savedInstanceState == null) arrivePage = startPage
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentFamilyPagerBinding.bind(view)
        b.btnBack.setOnClickListener { findNavController().navigateUp() }
        if (transform) {
            // The screen answers to the card of the family on screen, so a swipe changes which card it shrinks into.
            ViewCompat.setTransitionName(view, familyTransitionName(families[startPage]))
            requireActivity().onBackPressedDispatcher.addCallback(
                viewLifecycleOwner,
                ContainerBack(this, target = { this.view }, onFade = statusBar::watchReturn) {
                    findNavController().navigateUp()
                }
            )
        }

        // The hero runs under the status bar behind a scrim in its own colour; the action bar clears the gesture bar.
        view.padForSystemBars(top = false, bottom = false) { insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            b.topBar.updatePadding(top = bars.top + 16.dp)
            b.statusScrim.layoutParams = b.statusScrim.layoutParams.apply { height = bars.top }
            b.bottomBar.updatePadding(bottom = bars.bottom + 14.dp)
        }
        b.topBar.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> _top.value = v.height }
        b.bottomBar.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> _bottom.value = v.height }

        bindPager()
        val catalog = vm.repo.catalog
        b.stops.setFamilies(families, families.map { catalog.displayName(it) })
        b.stops.setPosition(startPage, 0f)
        b.stops.onPick = { b.pager.setCurrentItem(it, requireContext().motionEnabled()) }

        save = SaveToggle(this, vm, b.btnSave, b.saveIcon, b.savedIcon, b.saveLabel, b.savedLabel).also {
            it.bind { current }
            it.render(vm.isSaved(current))
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.saved.collect { list -> save?.render(list.any { it.label == current }) }
            }
        }
        b.btnShare.setOnClickListener {
            catalog.find(current)?.let { shareFamilySummary(vm, it, vm.scoreFor(current)) }
        }
        b.btnPlan.setOnClickListener {
            val args = bundleOf(PlannerFragment.ARG_FAMILY to current)
            findNavController().navigateFrom(R.id.familyPagerFragment, R.id.toPlanner, args)
        }

        statusBar.attach(
            b.statusScrim,
            heroHeight = { pages[current]?.heroHeight ?: 0 },
            scrollY = { pagedScroll() },
            freshEntry = savedInstanceState == null
        )
    }

    private fun bindPager() {
        val pager = b.pager
        pager.adapter = object : FragmentStateAdapter(childFragmentManager, viewLifecycleOwner.lifecycle) {
            override fun getItemCount() = families.size
            override fun createFragment(position: Int): Fragment {
                val arrive = position == arrivePage
                if (arrive) arrivePage = -1
                return FamilyPageFragment.newInstance(families[position], arrive)
            }
        }
        pager.offscreenPageLimit = 1
        pager.setCurrentItem(startPage, false)
        position = startPage.toFloat()
        settledPage = startPage
        selectedPage = startPage
        // The hero's name and score lag at half the page's speed. With motion off pages change without it.
        if (requireContext().motionEnabled()) {
            val rtl = pager.layoutDirection == View.LAYOUT_DIRECTION_RTL
            pager.setPageTransformer { page, offset ->
                val direction = if (rtl) -1 else 1
                page.findViewById<View>(R.id.hero_text)?.translationX = heroParallax(offset, page.width) * direction
            }
        }
        pager.registerOnPageChangeCallback(pageChanges)
        lastMoved = SystemClock.uptimeMillis()
        pager.postDelayed(buildPages, BUILD_PAGES_AFTER)
    }

    /** When a page last moved, in either direction ([SystemClock.uptimeMillis]). */
    private var lastMoved = 0L

    /**
     * Builds the pages further away once the screen has settled, one step at a time and only while nothing moves.
     * Otherwise each swipe builds the page after next in its first frame, which holds the finger up.
     */
    private val buildPages = object : Runnable {
        override fun run() {
            val pager = _b?.pager ?: return
            if (pager.offscreenPageLimit >= families.lastIndex) return
            val still = pager.scrollState == ViewPager2.SCROLL_STATE_IDLE &&
                SystemClock.uptimeMillis() - lastMoved >= BUILD_PAGES_GAP
            if (still) pager.offscreenPageLimit += 1
            pager.postDelayed(this, BUILD_PAGES_GAP)
        }
    }

    private val pageChanges = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageScrolled(page: Int, offset: Float, offsetPixels: Int) {
            position = page + offset
            lastMoved = SystemClock.uptimeMillis()
            _b?.stops?.setPosition(page, offset)
            followPage()
        }

        override fun onPageSelected(page: Int) {
            if (page == selectedPage) return
            selectedPage = page
            // Save now speaks for another family: its state shows at once, never as a change.
            save?.forget()
            save?.render(vm.isSaved(families[page]))
            if (transform) _b?.root?.let { ViewCompat.setTransitionName(it, familyTransitionName(families[page])) }
        }

        override fun onPageScrollStateChanged(state: Int) {
            val pager = _b?.pager ?: return
            if (state == ViewPager2.SCROLL_STATE_IDLE && pager.currentItem != settledPage) {
                settledPage = pager.currentItem
                pager.feel(Feel.SEGMENT)
            }
        }
    }

    /** The page's vertical scroll, blended between two pages while the pager slides. */
    private fun pagedScroll(): Int {
        val first = position.toInt().coerceIn(families.indices)
        val next = (first + 1).coerceAtMost(families.lastIndex)
        val t = position - first
        val a = pages[families[first]]?.scrollY ?: 0
        val z = pages[families[next]]?.scrollY ?: 0
        return (a + (z - a) * t).toInt()
    }

    /** Back, Save and the indicator scroll away with the page under the status bar's scrim. */
    private fun followPage() {
        val binding = _b ?: return
        binding.topBar.translationY = -pagedScroll().toFloat()
        statusBar.update()
    }

    override fun pageShown(label: String, page: FamilyPageFragment) {
        pages[label] = page
        followPage()
    }

    override fun pageGone(label: String) {
        pages.remove(label)
    }

    override fun pageScrolled(label: String) {
        lastMoved = SystemClock.uptimeMillis()
        followPage()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(KEY_FAMILIES, ArrayList(families))
        outState.putInt(KEY_PAGE, _b?.pager?.currentItem ?: startPage)
    }

    override fun onDestroyView() {
        startPage = b.pager.currentItem
        b.pager.removeCallbacks(buildPages)
        b.pager.unregisterOnPageChangeCallback(pageChanges)
        // The adapter stays: its pages live in childFragmentManager, and a rebuilt view restores them from its state.
        save?.release()
        save = null
        statusBar.detach()
        pages.clear()
        super.onDestroyView()
        _b = null
    }

    companion object {
        private const val KEY_FAMILIES = "families"
        private const val KEY_PAGE = "page"
        /** The further pages are built this long after the screen opens, once its entrance is over. */
        private const val BUILD_PAGES_AFTER = 1000L
        /** Between building steps, and how long nothing must have moved before one. */
        private const val BUILD_PAGES_GAP = 200L

        /** True when Matches opens the screen from a card with the container transform. */
        const val ARG_TRANSFORM = "transform"
    }
}
