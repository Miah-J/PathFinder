package ke.ac.strathmore.pathfinder.ui

import android.app.Activity
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.snackbar.Snackbar
import ke.ac.strathmore.pathfinder.R

/*
 * Every screen pads its own root for the system bars and the bottom navigation. The activity used to pad the one
 * container all screens share, so when the next screen needed different padding, the screen still on its way out
 * changed size and jumped in the middle of the transition.
 */

/** A screen root's padding from its layout file, plus what the bars add to it. Kept in a view tag. */
private class RootPadding(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    var bars: Insets = Insets.NONE
    var bottomNav = 0
    /** The system navigation bar's height, kept even when the screen leaves the bottom to the bottom navigation. */
    var systemBottom = 0
    /** True while the bottom navigation is away and the screen leaves its space out ([setBottomNavAway]). */
    var navAway = false
    /** True while [followKeyboard] carries a footer with the sliding keyboard; the padding leaves the keyboard out. */
    var keyboardMoving = false
}

private fun View.rootPadding(): RootPadding =
    getTag(R.id.pf_root_padding) as? RootPadding
        ?: RootPadding(paddingLeft, paddingTop, paddingRight, paddingBottom).also { setTag(R.id.pf_root_padding, it) }

private fun View.applyRootPadding() {
    val p = rootPadding()
    setPadding(
        p.left + p.bars.left,
        p.top + p.bars.top,
        p.right + p.bars.right,
        p.bottom + bottomInset(p.bars.bottom, p.bottomNav, p.systemBottom, p.navAway)
    )
}

/**
 * What a screen root adds at its bottom: the system bar it pads for ([bars]) plus the bottom navigation's height
 * ([bottomNav], which already covers the gesture bar under it). While the bottom navigation is away ([navAway]) its
 * space is left out and the screen reaches down to the system navigation bar ([systemBottom]) instead.
 */
internal fun bottomInset(bars: Int, bottomNav: Int, systemBottom: Int, navAway: Boolean): Int =
    if (navAway) maxOf(bars, systemBottom) else bars + bottomNav

/**
 * What a screen pads for: the side bars and cut-outs always, the top and bottom only when asked, and the keyboard
 * only on a screen you type in ([ime]).
 */
internal fun screenInsets(bars: Insets, keyboard: Insets, top: Boolean, bottom: Boolean, ime: Boolean): Insets =
    Insets.of(
        bars.left,
        if (top) bars.top else 0,
        bars.right,
        // The keyboard covers the navigation bar, so the bottom is whichever of the two is taller.
        if (bottom) maxOf(bars.bottom, if (ime) keyboard.bottom else 0) else 0
    )

/**
 * Pads this screen root for the status bar ([top]) and the navigation bar ([bottom]). Only a screen you type in sets
 * [ime], so its bottom also makes room for the keyboard; on any other screen a keyboard still closing from the last
 * screen would pad it for a moment and then jump. [onInsets] gets the same insets for anything else on the screen that
 * needs them. The insets stop at this root, so nothing inside the screen pads for them a second time.
 */
fun View.padForSystemBars(
    top: Boolean,
    bottom: Boolean,
    ime: Boolean = false,
    onInsets: ((WindowInsetsCompat) -> Unit)? = null
) {
    rootPadding() // remember the layout padding before anything is added to it
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        v.rootPadding().systemBottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
        v.rootPadding().bars = screenInsets(
            insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()),
            insets.getInsets(WindowInsetsCompat.Type.ime()),
            top,
            bottom,
            ime && !v.rootPadding().keyboardMoving
        )
        v.applyRootPadding()
        onInsets?.invoke(insets)
        WindowInsetsCompat.CONSUMED
    }
    // A new screen is attached after the window last handed out insets, so ask for them again.
    doOnAttach { ViewCompat.requestApplyInsets(it) }
}

/** True while the keyboard is sliding and [followKeyboard] is carrying this screen's footer with it. */
val View.keyboardMoving: Boolean get() = rootPadding().keyboardMoving

/** How far a footer laid out above the navigation bar must rise to sit on top of a keyboard [keyboard] tall. */
internal fun keyboardLift(keyboard: Int, navigationBar: Int): Int = (keyboard - navigationBar).coerceAtLeast(0)

/**
 * Makes [footer] ride on top of the keyboard frame by frame as it opens or closes. Call it on a screen root padded with
 * `ime = true`. Without it, Android hands the screen the keyboard's final height before the keyboard has moved, so the
 * layout jumps in one frame. While the keyboard slides, the root's padding leaves it out and the footer is lifted by
 * however much keyboard shows above the navigation bar. When it stops, the padding takes the keyboard back and the
 * lift returns to zero in the same frame, so nothing moves. [onStart] says whether the keyboard is opening.
 * Android 11 and later; on older phones the window resizes in one step, as before.
 */
fun View.followKeyboard(footer: View, onStart: (opening: Boolean) -> Unit) {
    val root = this
    val callback = object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
        private var keyboard: WindowInsetsAnimationCompat? = null

        override fun onPrepare(animation: WindowInsetsAnimationCompat) {
            if (animation.typeMask and WindowInsetsCompat.Type.ime() == 0) return
            keyboard = animation
            root.rootPadding().keyboardMoving = true
        }

        override fun onStart(
            animation: WindowInsetsAnimationCompat,
            bounds: WindowInsetsAnimationCompat.BoundsCompat
        ): WindowInsetsAnimationCompat.BoundsCompat {
            if (animation == keyboard) {
                // The window already reports where the keyboard will end up.
                onStart(ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime()) == true)
            }
            return bounds
        }

        override fun onProgress(
            insets: WindowInsetsCompat,
            runningAnimations: List<WindowInsetsAnimationCompat>
        ): WindowInsetsCompat {
            if (keyboard == null) return insets
            val lift = keyboardLift(
                insets.getInsets(WindowInsetsCompat.Type.ime()).bottom,
                insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            )
            footer.translationY = -lift.toFloat()
            return insets
        }

        override fun onEnd(animation: WindowInsetsAnimationCompat) {
            if (animation != keyboard) return
            keyboard = null
            root.rootPadding().keyboardMoving = false
            footer.translationY = 0f
            // Apply the final padding now rather than on a later pass, so the footer does not drop for a frame.
            ViewCompat.getRootWindowInsets(root)?.let { ViewCompat.dispatchApplyWindowInsets(root, it) }
        }
    }
    ViewCompat.setWindowInsetsAnimationCallback(footer, callback)
}

/** How far below its place the bottom navigation sits: nothing while shown, its own height while hidden. */
internal fun navBarOffset(shown: Boolean, height: Int): Float = if (shown) 0f else height.toFloat()

/**
 * The bottom navigation floats over the top-level screens. This adds its height, which includes the gesture bar it
 * pads for, to the bottom of this screen's root, and again whenever that height changes (the insets changed).
 * Call it from onViewCreated, after [padForSystemBars].
 */
fun Fragment.padForBottomNav() {
    val root = requireView()
    val navBar = requireActivity().findViewById<View>(R.id.nav_bar)
    fun update() {
        val padding = root.rootPadding()
        if (padding.bottomNav == navBar.height) return
        padding.bottomNav = navBar.height
        root.applyRootPadding()
    }
    val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> update() }
    navBar.addOnLayoutChangeListener(listener)
    viewLifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = navBar.removeOnLayoutChangeListener(listener)
    })
    update()
}

/**
 * Leaves the bottom navigation's space out of this screen root's bottom padding while the bar is away ([away]), so the
 * screen's own bottom edge sits just above the system navigation bar. For a screen set up with [padForBottomNav].
 */
fun View.setBottomNavAway(away: Boolean) {
    val padding = rootPadding()
    if (padding.navAway == away) return
    padding.navAway = away
    applyRootPadding()
}

/**
 * Keeps a snackbar that has no anchor above the navigation bar. From Android 11 every view gets the window insets and
 * Material lifts the snackbar by the bar's height itself. Before Android 11 a screen root that consumes the insets (as
 * ours do) stops them reaching views added after it, so the snackbar would sit under a 3-button bar. There its bottom
 * margin gets the bar's height here instead. Call after setting any anchor and before show().
 */
fun Snackbar.aboveSystemBars(): Snackbar {
    val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<Activity>().firstOrNull()
    val window = activity?.window ?: return this
    val insets = ViewCompat.getRootWindowInsets(window.decorView)
    val bars = insets?.getInsets(WindowInsetsCompat.Type.systemBars())?.bottom ?: 0
    val lift = snackbarLift(Build.VERSION.SDK_INT, anchored = anchorView != null, barsBottom = bars)
    // Material keeps the margin set here as the snackbar's own and adds any inset it receives on top.
    if (lift > 0) view.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin += lift }
    return this
}

/** How far [aboveSystemBars] lifts a snackbar: the bar's height before Android 11 when nothing anchors it, else 0. */
internal fun snackbarLift(sdk: Int, anchored: Boolean, barsBottom: Int): Int =
    if (anchored || sdk >= Build.VERSION_CODES.R) 0 else barsBottom
