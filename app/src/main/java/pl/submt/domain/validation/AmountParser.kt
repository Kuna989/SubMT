package pl.submt.domain.validation

/**
 * Parses an amount typed by the user into minor units (grosze / cents).
 *
 * Accepts both decimal separators used in Poland and abroad ("12,99" and "12.99"),
 * at most two decimal places and spaces as thousands separators ("1 299,00").
 * Everything else – letters, signs, several separators – is rejected, so the form can
 * show "not a valid number" instead of silently guessing.
 */
object AmountParser {

    private val AMOUNT_REGEX = Regex("""(\d{1,12})(?:[.,](\d{1,2}))?""")

    /** @return amount in minor units, or null when [text] is not a valid amount. */
    fun parseMinor(text: String): Long? {
        val compact = text.trim().filterNot { it == ' ' || it == ' ' || it == ' ' }
        val match = AMOUNT_REGEX.matchEntire(compact) ?: return null
        val whole = match.groupValues[1].toLong()
        val fraction = match.groupValues[2].padEnd(2, '0').ifEmpty { "00" }.toLong()
        return whole * 100 + fraction
    }

    /** Formats minor units back into form text, e.g. 4300 -> "43.00". */
    fun format(amountMinor: Long, decimalSeparator: Char = '.'): String {
        val whole = amountMinor / 100
        val fraction = (amountMinor % 100).toString().padStart(2, '0')
        return "$whole$decimalSeparator$fraction"
    }
}
