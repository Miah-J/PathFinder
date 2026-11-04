package ke.ac.strathmore.pathfinder

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import ke.ac.strathmore.pathfinder.databinding.ActivityMainBinding
import ke.ac.strathmore.pathfinder.ui.Motion
import ke.ac.strathmore.pathfinder.ui.motionEnabled
import ke.ac.strathmore.pathfinder.ui.navBarOffset
import ke.ac.strathmore.pathfinder.ui.noTransitions
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var nav: NavController
    private val vm: AppViewModel by viewModels()

    private val topLevel = setOf(R.id.matchesFragment, R.id.savedFragment, R.id.profileFragment)
    /** Whether the bottom navigation is in view. Null until the first screen decides, which it does without motion. */
    private var navBarShown: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash stays up until we know whether this person has run PathFinder before, so a returning user goes
        // straight from the splash to their matches and never sees Welcome.
        installSplashScreen().setKeepOnScreenCondition { vm.hasEarlierRun.value == null }
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val lightBars = resources.getBoolean(R.bool.pf_light_bars)
        WindowInsetsControllerCompat(window, binding.root).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }

        // Edge-to-edge: each screen pads its own root (ui/Insets.kt). The bottom navigation floats over the screens
        // and pads itself for the gesture bar, so its surface runs to the bottom edge.
        ViewCompat.setOnApplyWindowInsetsListener(binding.navBar) { bar, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            bar.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        // While hidden it sits its own height below the screen. Keep it there if that height changes.
        binding.navBar.addOnLayoutChangeListener { bar, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (navBarShown == false && bottom - top != oldBottom - oldTop) bar.translationY = navBarOffset(false, bar.height)
        }

        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host) as NavHostFragment
        nav = navHost.navController

        binding.bottomNav.setOnItemSelectedListener { item ->
            if (nav.currentDestination?.id != item.itemId) {
                nav.navigate(item.itemId, null, navOptions {
                    launchSingleTop = true
                    popUpTo(R.id.matchesFragment) { inclusive = false }
                })
            }
            true
        }

        nav.addOnDestinationChangedListener { _, destination, _ ->
            // Matches decides for itself: the bar stays away while matching runs and arrives after the route.
            if (destination.id != R.id.matchesFragment) setNavBarShown(destination.id in topLevel)
            binding.bottomNav.menu.findItem(destination.id)?.isChecked = true
        }

        // Returning user: skip onboarding and open their last matches (works offline). This runs while the splash is
        // still up. Welcome leaves without a transition, and the switch happens now rather than on the next message,
        // so the first frame drawn is already Matches. It also runs when the activity is rebuilt (a rotation while the
        // splash waited would otherwise leave a returning user on Welcome); a restored screen other than Welcome stays.
        lifecycleScope.launch {
            val hasRun = vm.hasEarlierRun.filterNotNull().first()
            if (hasRun && nav.currentDestination?.id == R.id.welcomeFragment) {
                navHost.childFragmentManager.primaryNavigationFragment?.noTransitions()
                nav.navigate(R.id.matchesFragment, null, navOptions {
                    popUpTo(R.id.welcomeFragment) { inclusive = true }
                })
                navHost.childFragmentManager.executePendingTransactions()
            }
        }
    }

    /**
     * Slides the bottom navigation away or back with translationY only. It never changes visibility or layout, so the
     * screens behind it keep their size. While hidden, TalkBack and keyboard focus skip it.
     */
    fun setNavBarShown(shown: Boolean) {
        if (shown == navBarShown) return
        val first = navBarShown == null
        navBarShown = shown
        val bar = binding.navBar
        bar.importantForAccessibility =
            if (shown) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        bar.descendantFocusability =
            if (shown) ViewGroup.FOCUS_AFTER_DESCENDANTS else ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val offset = navBarOffset(shown, bar.height)
        bar.animate().cancel()
        if (first || !motionEnabled()) {
            bar.translationY = offset
            return
        }
        bar.animate().translationY(offset)
            .setDuration(if (shown) Motion.ENTER else Motion.EXIT)
            .setInterpolator(if (shown) Motion.EMPHASIZED_DECELERATE else Motion.EMPHASIZED_ACCELERATE)
            .start()
    }

    /** White status bar icons while a coloured hero sits under the bar ([light]); otherwise the theme's usual icons. */
    fun setStatusIconsLight(light: Boolean) {
        WindowInsetsControllerCompat(window, binding.root).isAppearanceLightStatusBars =
            !light && resources.getBoolean(R.bool.pf_light_bars)
    }
}
