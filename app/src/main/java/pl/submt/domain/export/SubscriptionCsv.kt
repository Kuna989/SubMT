package pl.submt.domain.export

import pl.submt.domain.model.Subscription
import pl.submt.domain.validation.AmountParser
import java.time.LocalDate

/**
 * Builds a CSV file (RFC 4180) with all subscriptions.
 *
 * - UTF-8 with BOM, so Excel shows Polish characters correctly.
 * - Fields containing commas, quotes or line breaks are quoted; quotes are doubled.
 * - Text that a spreadsheet would treat as a formula (starting with =, +, -, @, tab or CR)
 *   is prefixed with an apostrophe to prevent CSV / formula injection.
 * - Amounts use a dot as decimal separator and dates use ISO-8601, so the file is
 *   machine-readable regardless of the phone's language.
 */
object SubscriptionCsv {

    val HEADER = listOf(
        "name",
        "amount",
        "currency",
        "billing_cycle",
        "first_payment_date",
        "next_payment_date",
        "monthly_cost",
        "yearly_cost",
        "category",
        "reminder_days_before",
        "active",
        "notes",
    )

    private const val BOM = "\uFEFF"
    private const val LINE_END = "\r\n"
    private val FORMULA_PREFIXES = setOf('=', '+', '-', '@', '\t', '\r')

    fun build(subscriptions: List<Subscription>, today: LocalDate): String = buildString {
        append(BOM)
        appendRow(HEADER)
        subscriptions.forEach { subscription ->
            appendRow(subscription.toRow(today))
        }
    }

    private fun Subscription.toRow(today: LocalDate): List<String> = listOf(
        name,
        AmountParser.format(price.amountMinor),
        price.currencyCode,
        billingCycle.name,
        firstPaymentDate.toString(),
        nextPaymentDate(today).toString(),
        AmountParser.format(monthlyCost.amountMinor),
        AmountParser.format(yearlyCost.amountMinor),
        category.name,
        reminderDaysBefore?.toString().orEmpty(),
        isActive.toString(),
        notes.orEmpty(),
    )

    private fun StringBuilder.appendRow(fields: List<String>) {
        fields.joinTo(this, separator = ",") { escape(it) }
        append(LINE_END)
    }

    internal fun escape(value: String): String {
        val safe = if (value.firstOrNull() in FORMULA_PREFIXES) "'$value" else value
        val needsQuotes = safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}
