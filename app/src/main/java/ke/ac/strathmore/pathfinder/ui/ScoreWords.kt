package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import android.util.TypedValue
import androidx.annotation.ColorRes
import androidx.core.content.res.ResourcesCompat
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Resemblance
import ke.ac.strathmore.pathfinder.data.ResemblanceBands

/**
 * The resemblance word beside a score: "44%" then "Partial" on one baseline, the score shown once in one form. Only
 * builds with `pf_score_words` show it (the play flavour); elsewhere the score stays the number alone. The bands and
 * the words come from resources, placeholders until the calibration file fixes them.
 */
class ScoreWords(private val context: Context) {
    val enabled = context.resources.getBoolean(R.bool.pf_score_words)
    private val bands = with(context.resources) {
        ResemblanceBands(
            strong = getInteger(R.integer.pf_resemblance_strong_min),
            partial = getInteger(R.integer.pf_resemblance_partial_min),
            slight = getInteger(R.integer.pf_resemblance_slight_min)
        )
    }
    private val font: Typeface? by lazy { ResourcesCompat.getFont(context, R.font.dm_sans_regular) }

    /** "Partial", or null where words are off. */
    fun short(score: Int): String? = if (enabled) context.getString(shortRes(bands.of(score))) else null

    /** "44 percent, Partial resemblance" for TalkBack, or null where words are off. */
    fun spoken(score: Int): String? {
        if (!enabled) return null
        val word = context.getString(longRes(bands.of(score)))
        return context.resources.getQuantityString(R.plurals.score_with_word, score, score, word)
    }

    /**
     * What follows the number in the score's text: "%" alone, or "%" and the word set small in body type and
     * [color], after a space that keeps it on the number's line until the line is too narrow.
     */
    fun suffix(score: Int, @ColorRes color: Int): CharSequence {
        val word = short(score) ?: return PERCENT
        val text = SpannableString("$PERCENT $word")
        val start = PERCENT.length + 1
        val size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, WORD_SP, context.resources.displayMetrics)
        text.setSpan(AbsoluteSizeSpan(size.toInt()), start - 1, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(ForegroundColorSpan(context.getColor(color)), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        font?.let { text.setSpan(FontSpan(it), start - 1, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        return text
    }

    /** A typeface for a run of text; TypefaceSpan(Typeface) needs API 28. */
    private class FontSpan(private val typeface: Typeface) : MetricAffectingSpan() {
        override fun updateDrawState(paint: TextPaint) {
            paint.typeface = typeface
            paint.letterSpacing = 0f
        }

        override fun updateMeasureState(paint: TextPaint) = updateDrawState(paint)
    }

    private companion object {
        const val PERCENT = "%"
        /** The word's size, PF.Small. */
        const val WORD_SP = 14f

        fun shortRes(r: Resemblance) = when (r) {
            Resemblance.STRONG -> R.string.resemblance_strong
            Resemblance.PARTIAL -> R.string.resemblance_partial
            Resemblance.SLIGHT -> R.string.resemblance_slight
            Resemblance.LITTLE -> R.string.resemblance_little
        }

        fun longRes(r: Resemblance) = when (r) {
            Resemblance.STRONG -> R.string.resemblance_strong_long
            Resemblance.PARTIAL -> R.string.resemblance_partial_long
            Resemblance.SLIGHT -> R.string.resemblance_slight_long
            Resemblance.LITTLE -> R.string.resemblance_little_long
        }
    }
}
