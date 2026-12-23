package ke.ac.strathmore.pathfinder.ui

import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every family line must stay 3:1 or better (WCAG non-text contrast) on the screens it is drawn on, in both themes.
 * Reads the colour resources themselves, so changing a token in lines.xml or colors.xml is checked by the build.
 */
class LineContrastTest {

    private fun colours(vararg files: String): Map<String, String> {
        val out = HashMap<String, String>()
        val re = Regex("""<color name="([a-z_0-9]+)"[^>]*>#([0-9A-Fa-f]{6,8})</color>""")
        for (f in files) {
            val file = File(f)
            if (!file.exists()) continue
            re.findAll(file.readText()).forEach { out[it.groupValues[1]] = it.groupValues[2].takeLast(6) }
        }
        return out
    }

    private fun luminance(hex: String): Double {
        fun channel(i: Int): Double {
            val c = hex.substring(i, i + 2).toInt(16) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(0) + 0.7152 * channel(2) + 0.0722 * channel(4)
    }

    private fun ratio(a: String, b: String): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun check(theme: String, c: Map<String, String>) {
        val surfaces = listOf("pf_bg", "pf_surface", "pf_soft", "pf_raised")
        val lines = c.keys.filter { it.startsWith("pf_family_line_") } + "pf_trunk"
        assertTrue("$theme: six family lines", lines.size == 7)
        for (line in lines) for (s in surfaces) {
            val r = ratio(c.getValue(line), c.getValue(s))
            assertTrue("$theme: $line on $s is ${"%.2f".format(r)}:1, under 3:1", r >= 3.0)
        }
    }

    @Test
    fun linesReachThreeToOneInLight() = check(
        "light",
        colours("src/main/res/values/colors.xml", "src/main/res/values/lines.xml", "src/play/res/values/colors.xml")
    )

    @Test
    fun linesReachThreeToOneInDark() = check(
        "dark",
        colours(
            "src/main/res/values/colors.xml", "src/main/res/values/lines.xml", "src/play/res/values/colors.xml",
            "src/main/res/values-night/colors.xml", "src/main/res/values-night/lines.xml",
            "src/play/res/values-night/colors.xml"
        )
    )
}
