package ke.ac.strathmore.pathfinder.ui

/**
 * A family name as it appears inside a sentence ("12 points ahead of Data & AI"): the "&" is joined to the words
 * around it with no-break spaces, so a line never ends on "Data" with "& AI" below. Names without "&" still wrap
 * between their words.
 */
fun inlineName(name: String): String = name.replace(" & ", "\u00A0&\u00A0")
