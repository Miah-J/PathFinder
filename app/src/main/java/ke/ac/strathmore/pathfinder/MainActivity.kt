package ke.ac.strathmore.pathfinder

import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import ke.ac.strathmore.pathfinder.databinding.ActivityMainBinding
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var nav: NavController
    private val vm: AppViewModel by viewModels()
    private var lastInsets: WindowInsetsCompat? = null

    private val topLevel = setOf(R.id.matchesFragment, R.id.savedFragment)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        WindowInsetsControllerCompat(window, binding.root).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            lastInsets = insets
            applyInsets()
            insets
        }

        nav = (supportFragmentManager.findFragmentById(R.id.nav_host) as NavHostFragment).navController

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
            val show = destination.id in topLevel
            binding.bottomNav.visibility = if (show) View.VISIBLE else View.GONE
            binding.bottomNav.menu.findItem(destination.id)?.isChecked = true
            applyInsets()
        }

        // Returning user: skip onboarding and open their last matches (works offline).
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                val hasRun = vm.hasEarlierRun.filterNotNull().first()
                if (hasRun && nav.currentDestination?.id == R.id.welcomeFragment) {
                    nav.navigate(R.id.matchesFragment, null, navOptions {
                        popUpTo(R.id.welcomeFragment) { inclusive = true }
                    })
                }
            }
        }
    }

    /** Edge-to-edge: pad for system bars; the bottom nav pads itself when it is visible. */
    private fun applyInsets() {
        val insets = lastInsets ?: return
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        val navVisible = binding.bottomNav.visibility == View.VISIBLE
        val bottom = if (navVisible) 0 else maxOf(bars.bottom, ime.bottom)
        binding.root.setPadding(bars.left, bars.top, bars.right, bottom)
    }
}
