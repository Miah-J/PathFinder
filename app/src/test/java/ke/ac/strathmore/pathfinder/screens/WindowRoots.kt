package ke.ac.strathmore.pathfinder.screens

import android.view.View

/**
 * The root views of every window on screen, oldest first, read from the framework's WindowManagerGlobal (Robolectric
 * runs the real one). Lets a test reach a bottom sheet or dialog, which lives in its own window.
 */
internal object WindowRoots {
    fun views(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val field = global.getDeclaredField("mViews").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        return (field.get(instance) as List<View>).toList()
    }
}
