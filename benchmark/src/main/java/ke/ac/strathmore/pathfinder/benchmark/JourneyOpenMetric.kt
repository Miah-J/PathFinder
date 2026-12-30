package ke.ac.strathmore.pathfinder.benchmark

import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.TraceMetric
import androidx.benchmark.traceprocessor.ExperimentalTraceProcessorApi
import androidx.benchmark.traceprocessor.TraceProcessor

/**
 * The time from the tap on the Journey tab to the end of the frame that builds the screen, read from the trace. That
 * frame is the first to compose several parts at once (the title, the chart and the lists); frames before it hold only
 * the empty theme, while the runs are read.
 */
@OptIn(ExperimentalMetricApi::class, ExperimentalTraceProcessorApi::class)
class JourneyOpenMetric : TraceMetric() {

    private class Slice(val name: String, val start: Long, val end: Long)

    override fun getMeasurements(captureInfo: CaptureInfo, traceSession: TraceProcessor.Session): List<Measurement> {
        val slices = traceSession.query(
            """
            SELECT slice.name AS name, slice.ts AS ts, slice.dur AS dur
            FROM slice
            JOIN thread_track ON slice.track_id = thread_track.id
            JOIN thread USING (utid)
            JOIN process USING (upid)
            WHERE process.name = '${captureInfo.targetPackageName}' AND thread.is_main_thread = 1
            ORDER BY slice.ts
            """
        ).map { Slice(it.string("name"), it.long("ts"), it.long("ts") + it.long("dur")) }.toList()

        val composed = slices.filter { it.name == "Compose:recompose" }
        val built = slices.firstOrNull { frame ->
            frame.name.startsWith("Choreographer#doFrame") &&
                composed.count { it.start >= frame.start && it.end <= frame.end } >= PARTS
        } ?: error("No frame builds Journey. On the main thread: ${slices.map { it.name }.distinct().take(LISTED)}")
        val tap = slices.last { it.name.startsWith("deliverInputEvent") && it.start < built.start }
        return listOf(
            Measurement("journeyOpenMs", (built.end - tap.start) / NANOS_PER_MS),
            Measurement("journeyBuildFrameMs", (built.end - built.start) / NANOS_PER_MS)
        )
    }

    private companion object {
        const val PARTS = 3
        const val LISTED = 80
        const val NANOS_PER_MS = 1_000_000.0
    }
}
