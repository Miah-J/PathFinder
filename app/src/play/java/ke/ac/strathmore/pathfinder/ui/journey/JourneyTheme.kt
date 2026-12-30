package ke.ac.strathmore.pathfinder.ui.journey

import android.content.Context
import android.content.res.TypedArray
import android.graphics.Paint
import android.util.TypedValue
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.core.content.res.use
import ke.ac.strathmore.pathfinder.R

/**
 * PathFinder's look for Compose. The colours are the pf_ colour resources and the type is the PF text styles, both read
 * when the theme is composed, so a value changed in XML changes here too and dark mode follows from values-night.
 */
@Composable
internal fun JourneyTheme(content: @Composable () -> Unit) {
    val ink = colorResource(R.color.pf_ink)
    val muted = colorResource(R.color.pf_muted)
    val soft = colorResource(R.color.pf_soft)
    val surface = colorResource(R.color.pf_surface)
    val onPrimary = colorResource(R.color.pf_on_primary)
    // Every role Journey uses is set below, so it does not matter that the starting point is a light scheme.
    val colors = lightColorScheme(
        primary = colorResource(R.color.pf_accent),
        onPrimary = onPrimary,
        // Fills behind white text; the accent above is for text, icons and lines.
        primaryContainer = colorResource(R.color.pf_primary),
        onPrimaryContainer = onPrimary,
        secondaryContainer = soft,
        onSecondaryContainer = ink,
        background = colorResource(R.color.pf_bg),
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = soft,
        onSurfaceVariant = muted,
        // Menus.
        surfaceContainer = colorResource(R.color.pf_raised),
        outline = colorResource(R.color.pf_outline),
        outlineVariant = colorResource(R.color.pf_line)
    )
    val shapes = Shapes(
        medium = RoundedCornerShape(dimensionResource(R.dimen.pf_radius_control)),
        large = RoundedCornerShape(dimensionResource(R.dimen.pf_radius_panel))
    )
    MaterialTheme(colorScheme = colors, typography = pfTypography(), shapes = shapes, content = content)
}

/** The PF text styles under the Material names nearest to their use. */
@Composable
private fun pfTypography(): Typography {
    val context = LocalContext.current
    return remember(context, LocalConfiguration.current) {
        val label = context.pfTextStyle(R.style.PF_Label)
        Typography(
            displaySmall = context.pfTextStyle(R.style.PF_Display),
            titleLarge = context.pfTextStyle(R.style.PF_Title),
            titleMedium = context.pfTextStyle(R.style.PF_Number),
            bodyLarge = context.pfTextStyle(R.style.PF_Body),
            bodyMedium = context.pfTextStyle(R.style.PF_Small),
            bodySmall = context.pfTextStyle(R.style.PF_Caption),
            labelLarge = label,
            labelMedium = context.pfTextStyle(R.style.PF_Eyebrow)
        )
    }
}

/**
 * A text style from styles.xml as Compose sees it: its font, its size in sp, letter spacing and line height. The colour
 * is left out: a Text takes its own from the colour scheme.
 */
internal fun Context.pfTextStyle(@StyleRes style: Int): TextStyle {
    val fontId = read(style, android.R.attr.fontFamily) { getResourceId(0, 0) }
    val size = read(style, android.R.attr.textSize) {
        TypedValue().also { getValue(0, it) }.let { TypedValue.complexToFloat(it.data) }
    }
    val spacing = read(style, android.R.attr.letterSpacing) { getFloat(0, 0f) }
    val lineMultiplier = read(style, android.R.attr.lineSpacingMultiplier) { getFloat(0, 1f) }
    val balanced = read(style, android.R.attr.breakStrategy) { getInt(0, 0) } != 0
    return TextStyle(
        fontFamily = FontFamily(Font(fontId)),
        fontSize = size.sp,
        letterSpacing = spacing.em,
        lineHeight = (naturalLineHeight(fontId) * lineMultiplier).em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Proportional, LineHeightStyle.Trim.None),
        fontFeatureSettings = read(style, android.R.attr.fontFeatureSettings) { getString(0) },
        lineBreak = if (balanced) LineBreak.Heading else LineBreak.Simple,
        hyphens = Hyphens.None
    )
}

/** One attribute at a time: obtainStyledAttributes with several needs them sorted by their numeric ids. */
private inline fun <T> Context.read(@StyleRes style: Int, @AttrRes attr: Int, get: TypedArray.() -> T): T =
    obtainStyledAttributes(style, intArrayOf(attr)).use { it.get() }

/** The font's own line height as a multiple of its size, which android:lineSpacingMultiplier multiplies. */
private fun Context.naturalLineHeight(fontId: Int): Float {
    val paint = Paint().apply {
        typeface = ResourcesCompat.getFont(this@naturalLineHeight, fontId)
        textSize = METRICS_SIZE
    }
    return paint.fontMetrics.run { descent - ascent } / METRICS_SIZE
}

private const val METRICS_SIZE = 100f
