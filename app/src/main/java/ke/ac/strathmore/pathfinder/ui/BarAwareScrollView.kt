package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import androidx.core.view.isEmpty
import androidx.core.widget.NestedScrollView

/**
 * A scroll view that brings a view into the space between its paddings. NestedScrollView measures against its full
 * height, so when TalkBack or the keyboard moved to the last line of a screen padded for the bottom navigation
 * ([padForBottomNav]), that line stopped behind the bar.
 */
class BarAwareScrollView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : NestedScrollView(context, attrs) {

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int =
        if (isEmpty()) {
            0
        } else {
            scrollDelta(rect.top, rect.bottom, scrollY + paddingTop, scrollY + height - paddingBottom)
        }
}

/**
 * How far to scroll so that [top]..[bottom] fits between [visibleTop] and [visibleBottom]: the shortest way, nothing
 * when it already fits or fills the space, and its start when it is taller than the space and lies below it.
 */
internal fun scrollDelta(top: Int, bottom: Int, visibleTop: Int, visibleBottom: Int): Int {
    val fits = bottom - top <= visibleBottom - visibleTop
    return when {
        bottom > visibleBottom && top > visibleTop -> if (fits) bottom - visibleBottom else top - visibleTop
        top < visibleTop && bottom < visibleBottom -> if (fits) top - visibleTop else bottom - visibleBottom
        else -> 0
    }
}
