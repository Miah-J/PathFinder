package ke.ac.strathmore.pathfinder.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Time to the first frame (and to fully drawn) of Welcome, cold, warm and hot, ten times each. [compilation] is None
 * (nothing compiled ahead: the worst case) or Partial (the baseline profile compiled, as an install from Play gets it).
 */
@LargeTest
@RunWith(Parameterized::class)
class StartupBenchmark(private val compilation: CompilationMode) {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun cold() = start(StartupMode.COLD)

    @Test
    fun warm() = start(StartupMode.WARM)

    @Test
    fun hot() = start(StartupMode.HOT)

    private fun start(mode: StartupMode) = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilation,
        startupMode = mode,
        iterations = ITERATIONS,
        setupBlock = { pressHome() }
    ) {
        startActivityAndWait()
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun modes(): List<CompilationMode> = compilationModes()
    }
}

/** Ten runs per benchmark, as the plan asks. */
const val ITERATIONS = 10

/** None and Partial; Partial uses the APK's baseline profile when it has one (and only warms up when it has none). */
fun compilationModes(): List<CompilationMode> = listOf(
    CompilationMode.None(),
    CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.UseIfAvailable)
)
