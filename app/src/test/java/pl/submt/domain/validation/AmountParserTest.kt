package pl.submt.domain.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountParserTest {

    @Test
    fun acceptsCommaAndDotAsDecimalSeparator() {
        assertEquals(2_999L, AmountParser.parseMinor("29,99"))
        assertEquals(2_999L, AmountParser.parseMinor("29.99"))
    }

    @Test
    fun acceptsWholeNumbersAndOneDecimalPlace() {
        assertEquals(4_300L, AmountParser.parseMinor("43"))
        assertEquals(4_350L, AmountParser.parseMinor("43,5"))
        assertEquals(5L, AmountParser.parseMinor("0.05"))
    }

    @Test
    fun ignoresSurroundingWhitespaceAndThousandsSpaces() {
        assertEquals(129_900L, AmountParser.parseMinor(" 1 299,00 "))
        assertEquals(129_900L, AmountParser.parseMinor("1 299,00"))
    }

    @Test
    fun rejectsInvalidInput() {
        listOf("", "abc", "12,999", "1,2,3", "-5", "+5", "12.", ",50", "1e3", "12 zł").forEach { text ->
            assertNull("'$text' should be rejected", AmountParser.parseMinor(text))
        }
    }

    @Test
    fun rejectsNumbersThatWouldOverflow() {
        assertNull(AmountParser.parseMinor("9999999999999"))
    }

    @Test
    fun formatsMinorUnitsForTheForm() {
        assertEquals("43.00", AmountParser.format(4_300))
        assertEquals("0.05", AmountParser.format(5))
        assertEquals("29,99", AmountParser.format(2_999, decimalSeparator = ','))
    }

    @Test
    fun formatThenParse_roundTrips() {
        listOf(1L, 99L, 100L, 2_999L, 1_000_000L).forEach { amount ->
            assertEquals(amount, AmountParser.parseMinor(AmountParser.format(amount)))
        }
    }
}
