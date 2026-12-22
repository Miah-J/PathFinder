package ke.ac.strathmore.pathfinder.benchmark

import android.os.SystemClock
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

/** The play flavour's benchmark build (R8 on, debug key, profileable). Both build types here install this id. */
const val PACKAGE = "ke.ac.strathmore.pathfinder.play.bench"

/** How long a screen may take to show what a step waits for before the run fails. */
private const val WAIT_MS = 10_000L

/** Long enough for the Matches reveal (trunk 900 ms after a 350 ms delay, then the rows and counts) to finish. */
private const val REVEAL_SETTLE_MS = 2_500L

/** Long enough for a fling, a swipe or a pick's springs to come to rest before the next one. */
private const val SETTLE_MS = 600L

private const val EDUCATION = "At university, no degree yet"

/** Skills picked in the Skills flows: six of the Languages tab's most used options, as a typical student would. */
val SKILLS = listOf("Python", "JavaScript", "SQL", "HTML/CSS", "Java", "TypeScript")

/** Starts from nothing: the app's data cleared (as a new user), the process gone, then the first screen. */
fun MacrobenchmarkScope.startAsNewUser() {
    device.executeShellCommand("pm clear $PACKAGE")
    startActivityAndWait()
}

/** Welcome, then About: some university and two years of coding, then Skills. */
fun MacrobenchmarkScope.openSkills() {
    find(res("btn_start")).click()
    find(By.text(EDUCATION)).click()
    repeat(2) { findBelow(res("btn_plus")).click() }
    find(res("btn_continue")).click()
    find(res("chips"))
    device.waitForIdle()
}

/** Picks [skills] on the Languages tab, letting each pick's springs and the live strip settle as a student would. */
fun MacrobenchmarkScope.pickSkills(skills: List<String> = SKILLS) {
    for (skill in skills) {
        // Inside the chip grid: the same name can also show in the picks tray and the "Often used with" row.
        val chip = find(res("chips")).wait(Until.findObject(By.text(skill)), WAIT_MS) ?: error("No $skill chip")
        chip.click()
        SystemClock.sleep(SETTLE_MS)
    }
}

/** "Find my matches", then waits until the reveal has finished. */
fun MacrobenchmarkScope.findMatches() {
    find(res("btn_find")).click()
    find(res("explore"))
    SystemClock.sleep(REVEAL_SETTLE_MS)
}

/** Flings the Matches list down and back up. */
fun MacrobenchmarkScope.scrollMatches() {
    val list = find(res("list"))
    list.setGestureMargin(device.displayWidth / GESTURE_MARGIN_PARTS)
    list.fling(Direction.DOWN)
    SystemClock.sleep(SETTLE_MS)
    list.fling(Direction.UP)
    SystemClock.sleep(SETTLE_MS)
}

/** "Explore this route" on the closest match: the Career family pager opens on that family. */
fun MacrobenchmarkScope.openFamily() {
    find(res("explore")).click()
    find(res("pager"))
    SystemClock.sleep(SETTLE_MS)
}

/** Swipes the Career family pager [pages] pages on, then back. */
fun MacrobenchmarkScope.swipeFamilies(pages: Int = PAGER_SWIPES) {
    val pager = find(res("pager"))
    pager.setGestureMargin(device.displayWidth / GESTURE_MARGIN_PARTS)
    repeat(pages) {
        pager.swipe(Direction.LEFT, SWIPE_PERCENT)
        SystemClock.sleep(SETTLE_MS)
    }
    repeat(pages) {
        pager.swipe(Direction.RIGHT, SWIPE_PERCENT)
        SystemClock.sleep(SETTLE_MS)
    }
}

private fun res(id: String): BySelector = By.res(PACKAGE, id)

private fun MacrobenchmarkScope.find(selector: BySelector): UiObject2 =
    device.wait(Until.findObject(selector), WAIT_MS) ?: error("Nothing on screen matches $selector")

/** [selector] on screen, or found by scrolling the screen's scrolling content down (UiAutomator sees only the screen). */
private fun MacrobenchmarkScope.findBelow(selector: BySelector): UiObject2 {
    device.findObject(selector)?.let { return it }
    val content = find(By.scrollable(true))
    content.setGestureMargin(device.displayHeight / GESTURE_MARGIN_PARTS)
    return content.scrollUntil(Direction.DOWN, Until.findObject(selector)) ?: error("Nothing below matches $selector")
}

private const val GESTURE_MARGIN_PARTS = 5
private const val PAGER_SWIPES = 3
private const val SWIPE_PERCENT = 0.8f
