package ke.ac.strathmore.pathfinder.ui

import android.text.Layout
import android.text.TextPaint
import android.util.TypedValue
import android.widget.TextView
import ke.ac.strathmore.pathfinder.R

/**
 * The smallest a family name set large may shrink to keep its words whole (sp, so it still follows font size).
 * Android scales large text non-linearly, so at 200% this is within 5% of a 26sp name: there a long word stacks
 * rather than shrinks ([NameRow]).
 */
const val MIN_NAME_SP = 22f

/** The same for a family name in a Matches row, which starts smaller; the type scale's floor. */
const val MIN_ROW_NAME_SP = 13f

/** The share of a view's width a shrunk word is fitted to. */
internal const val FIT_SLACK = 0.97f

/**
 * A family name as it is set, on its own (a Matches card or row, the Career family hero) or inside a sentence ("12
 * points ahead of Data & AI"): the "&" is joined to the word before it with a no-break space, so a line never starts
 * with "&". The space after it still breaks, so a long name such as "Systems & embedded" can wrap between its words
 * at large text instead of splitting inside one.
 */
fun inlineName(name: String): String = name.replace(" & ", "\u00A0& ")

/**
 * The text size at which the longest word fits the [available] width: [current] when it already fits, otherwise
 * scaled down in proportion, but never below [min]. All values in pixels.
 */
internal fun wholeWordTextSize(current: Float, longestWord: Float, available: Float, min: Float): Float =
    if (longestWord <= available || longestWord <= 0f) current
    else maxOf(min, current * available / longestWord)

/** Where a family name sits against its score, and the text size it takes there (px). */
internal data class NameFit(val stacked: Boolean, val size: Float)

/**
 * Fits a family name whose [longestWord] is that wide at its [base] size. Beside its score it has the [beside] width,
 * stacked above the score the [full] width. The name stays beside the score while shrinking to no less than [min]
 * fits that word, and while the rest of its column [restFits] there with every word whole too; otherwise it stacks at
 * its full size, shrinking to [min] only if even the full width needs it. All values in pixels.
 */
internal fun fitName(
    base: Float,
    longestWord: Float,
    beside: Float,
    full: Float,
    min: Float,
    restFits: Boolean = true
): NameFit {
    val besideSize = wholeWordTextSize(base, longestWord, beside, min = 0f)
    return if (restFits && besideSize >= min) NameFit(stacked = false, size = besideSize)
    else NameFit(stacked = true, size = wholeWordTextSize(base, longestWord, full, min))
}

/**
 * The pieces of [text] a line can't break inside: words end at spaces and line breaks, but not at a no-break space,
 * so a family name's "Data" and "&" ([inlineName]) are one piece.
 */
internal fun words(text: CharSequence): List<String> = text.split(' ', '\n').filter { it.isNotEmpty() }

/** The width of the widest unbreakable piece of [text] ([words]) with this paint. */
internal fun TextPaint.longestWord(text: CharSequence): Float =
    words(text).maxOfOrNull { measureText(it) } ?: 0f

/**
 * Keeps every word of this view's text whole, for family names set large ("Web development" at 200% text). Lines
 * still break between words, but a single word wider than the view no longer splits in the middle: the text shrinks
 * just enough for that word to fit, down to [minSp] (scaled by the user's font size, like any sp). A name that fits
 * keeps its style's size. Hyphenation is off, so no word is split with a hyphen either. For a name with a score
 * beside it, use [NameRow].
 */
fun TextView.keepWordsWhole(minSp: Float) {
    hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
    // Already watching. The listener runs when the view's bounds change, so a new text that keeps them is not re-fitted.
    if (getTag(R.id.pf_whole_words_base) != null) return
    setTag(R.id.pf_whole_words_base, textSize)
    val min = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, minSp, resources.displayMetrics)
    addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
        val tv = view as TextView
        val base = tv.getTag(R.id.pf_whole_words_base) as Float
        // A little under the exact width, so rounding in the line breaker can't leave the word a hair too wide.
        val available = (tv.width - tv.totalPaddingLeft - tv.totalPaddingRight) * FIT_SLACK
        if (available <= 0f) return@addOnLayoutChangeListener
        val measure = TextPaint(tv.paint).apply { textSize = base }
        val longest = measure.longestWord(tv.text)
        val size = wholeWordTextSize(base, longest, available, min)
        // Changing the size lays the view out again; the next pass computes the same size and stops here.
        if (size != tv.textSize) tv.post { tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, size) }
    }
}
