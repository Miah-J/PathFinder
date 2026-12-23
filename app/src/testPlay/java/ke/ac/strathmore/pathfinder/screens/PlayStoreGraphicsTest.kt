package ke.ac.strathmore.pathfinder.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.Repository
import ke.ac.strathmore.pathfinder.ui.CompareFragment
import ke.ac.strathmore.pathfinder.ui.RouteMapView
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The pictures of the Google Play listing, drawn by the app itself, so the listing always shows the app as it is: eight
 * screens at 1080 x 1920 (9:16, what Play asks for), the 512 px icon and the 1024 x 500 feature graphic. The matches
 * are the phone model's own for the profile shown. tools/export_store_graphics.py copies them to docs/store/graphics.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(qualifiers = "w432dp-h768dp-400dpi")
@Suppress("TooManyFunctions") // one per picture
class PlayStoreGraphicsTest(private val look: Look) : ScreenTest(look) {

    /** The store shows the app at normal text size, in light mode and once in dark. */
    private fun lightOnly(block: () -> Unit) = if (look == Look.LIGHT_100) block() else Unit

    private fun openWithMatches() {
        val result = runBlocking { Repository(app).recommend(STUDENT) }
        seedRun(profile = STUDENT, results = result.recommendations, modelVersion = requireNotNull(result.modelVersion))
        launch()
        navigate(R.id.matchesFragment)
    }

    @Test
    fun matches() = lightOnly {
        openWithMatches()
        shot("store_1_matches")
    }

    @Test
    fun matchesInTheDark() {
        if (look != Look.DARK_100) return
        openWithMatches()
        shot("store_7_matches")
    }

    @Test
    fun skills() = lightOnly {
        launch()
        vm.setEducation(STUDENT.educationId)
        vm.setYears(STUDENT.years)
        STUDENT.skills.forEach { vm.setSkill(it, true) }
        navigate(R.id.skillsFragment)
        shot("store_2_skills")
    }

    @Test
    fun family() = lightOnly {
        openWithMatches()
        navigate(R.id.familyPagerFragment, bundleOf("family" to "Data/AI"))
        shot("store_3_family")
    }

    @Test
    fun planner() = lightOnly {
        openWithMatches()
        navigate(R.id.plannerFragment, bundleOf("family" to "Data/AI"))
        shot("store_4_planner")
    }

    @Test
    fun compare() = lightOnly {
        openWithMatches()
        navigate(R.id.compareFragment, CompareFragment.args("Data/AI", "Web Developer"))
        shot("store_5_compare")
    }

    @Test
    fun interests() = lightOnly {
        launch()
        vm.setEducation(STUDENT.educationId)
        vm.setYears(STUDENT.years)
        STUDENT.skills.forEach { vm.setSkill(it, true) }
        vm.setWants(linkedSetOf("Python", "SQL", "Pandas"))
        navigate(R.id.interestsFragment)
        shot("store_6_interests")
    }

    @Test
    fun privacy() = lightOnly {
        openWithMatches()
        navigate(R.id.profileFragment)
        tap(R.string.privacy_title)
        shot("store_8_privacy")
    }

    /** The launcher icon as a full square: Play rounds the corners itself. */
    @Test
    fun icon() = lightOnly {
        val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(ContextCompat.getColor(app, R.color.ic_launcher_background))
        // A launcher shows the middle 72 of the adaptive icon's 108 dp, so the layer is drawn half as big again.
        val margin = ICON_PX / 4
        requireNotNull(ContextCompat.getDrawable(app, R.drawable.ic_launcher_foreground)).apply {
            setBounds(-margin, -margin, ICON_PX + margin, ICON_PX + margin)
            draw(canvas)
        }
        capture(bitmap, "store_icon")
    }

    /** The feature graphic: the name and what the app does, beside Welcome's own map of the six families. */
    @Test
    @Config(qualifiers = "w683dp-h333dp-hdpi")
    fun featureGraphic() = lightOnly {
        val context = ContextThemeWrapper(app, R.style.Theme_PathFinder)
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val welcome = LayoutInflater.from(context).inflate(R.layout.fragment_welcome, null)
        val map = welcome.findViewById<RouteMapView>(R.id.route_map)
        (map.parent as ViewGroup).removeView(map)
        map.finish()

        val words = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(ImageView(context).apply { setImageResource(R.drawable.ic_logo) }, dp(56), dp(56))
            addView(
                TextView(context).apply {
                    setTextAppearance(R.style.PF_Hero)
                    typeface = context.resources.getFont(R.font.space_grotesk_bold)
                    text = "PathFinder"
                    textSize = 48f
                },
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addView(
                TextView(context).apply {
                    setTextAppearance(R.style.PF_Body)
                    typeface = context.resources.getFont(R.font.dm_sans_regular)
                    text = "See which tech careers your skills fit, and what to learn next."
                    textSize = 22f
                },
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val root = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(40), 0, dp(32), 0)
            setBackgroundColor(ContextCompat.getColor(context, R.color.pf_bg))
            addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(map, LinearLayout.LayoutParams(dp(MAP_DP), ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { marginStart = dp(28) })
        }
        root.measure(
            MeasureSpec.makeMeasureSpec(FEATURE_W, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(FEATURE_H, MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, FEATURE_W, FEATURE_H)
        val bitmap = Bitmap.createBitmap(FEATURE_W, FEATURE_H, Bitmap.Config.ARGB_8888)
        (root as View).draw(Canvas(bitmap).apply { drawColor(Color.WHITE) })
        capture(bitmap, "store_feature")
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(bitmap: Bitmap, name: String) = bitmap.captureRoboImage(
        "src/test/snapshots/$name.png",
        RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f))
    )

    companion object {
        private const val ICON_PX = 512
        private const val FEATURE_W = 1024
        private const val FEATURE_H = 500
        private const val MAP_DP = 290

        /** A second-year student who has met a bit of everything. */
        private val STUDENT = Profile(
            educationId = "some",
            years = 2,
            skills = linkedSetOf("Python", "SQL", "JavaScript", "HTML/CSS", "PostgreSQL", "Pandas"),
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
