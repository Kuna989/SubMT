package pl.submt.domain.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.submt.domain.model.BillingCycle
import pl.submt.domain.model.SubscriptionCategory
import pl.submt.testing.TODAY
import pl.submt.testing.subscription
import java.time.LocalDate

class SubscriptionCsvTest {

    private fun lines(csv: String) = csv.removePrefix("\uFEFF").split("\r\n").dropLast(1)

    @Test
    fun startsWithBomAndHeader_endsEachLineWithCrLf() {
        val csv = SubscriptionCsv.build(emptyList(), TODAY)

        assertTrue(csv.startsWith("\uFEFF"))
        assertEquals(listOf(SubscriptionCsv.HEADER.joinToString(",")), lines(csv))
        assertTrue(csv.endsWith("\r\n"))
    }

    @Test
    fun writesOneRowPerSubscriptionWithComputedValues() {
        val netflix = subscription(
            name = "Netflix",
            amountMinor = 4_300,
            cycle = BillingCycle.MONTHLY,
            firstPaymentDate = LocalDate.of(2026, 1, 15),
            category = SubscriptionCategory.STREAMING,
            reminderDaysBefore = 3,
        )

        val row = lines(SubscriptionCsv.build(listOf(netflix), TODAY))[1]

        assertEquals("Netflix,43.00,PLN,MONTHLY,2026-01-15,2026-12-15,43.00,516.00,STREAMING,3,true,", row)
    }

    @Test
    fun emptyReminder_isEmptyField() {
        val row = lines(SubscriptionCsv.build(listOf(subscription(reminderDaysBefore = null)), TODAY))[1]

        assertEquals("", row.split(",")[9])
    }

    @Test
    fun quotesFieldsWithCommasQuotesAndNewLines() {
        assertEquals("\"Disney+, Hulu\"", SubscriptionCsv.escape("Disney+, Hulu"))
        assertEquals("\"The \"\"Best\"\" plan\"", SubscriptionCsv.escape("The \"Best\" plan"))
        assertEquals("\"line 1\nline 2\"", SubscriptionCsv.escape("line 1\nline 2"))
        assertEquals("Spotify", SubscriptionCsv.escape("Spotify"))
    }

    @Test
    fun neutralisesSpreadsheetFormulas() {
        assertEquals("'=HYPERLINK(\"\"x\"\")".let { "\"$it\"" }, SubscriptionCsv.escape("=HYPERLINK(\"x\")"))
        assertEquals("'+48 123", SubscriptionCsv.escape("+48 123"))
        assertEquals("'-1", SubscriptionCsv.escape("-1"))
        assertEquals("'@SUM(A1)", SubscriptionCsv.escape("@SUM(A1)"))
    }

    @Test
    fun keepsPolishCharacters() {
        val csv = SubscriptionCsv.build(listOf(subscription(name = "Siłownia Żabka", notes = "zniżka")), TODAY)

        assertTrue(csv.contains("Siłownia Żabka"))
        assertTrue(csv.contains("zniżka"))
    }
}
