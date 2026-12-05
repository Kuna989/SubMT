package pl.submt.domain.usecase

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.submt.domain.model.Money
import pl.submt.domain.repository.ExchangeRateRepository

class ConvertMoneyUseCaseTest {
    private val repository = mockk<ExchangeRateRepository> {
        coEvery { ratesInPln() } returns mapOf(
            "USD" to "3.805".toBigDecimal(),
            "EUR" to "4.23".toBigDecimal(),
        )
    }
    private val converter = ConvertMoneyUseCase(repository)

    @Test
    fun acceptsSameCurrencyWithoutReadingRates() = runTest {
        assertEquals(Money(1250, "USD"), converter(Money(1250, "USD"), "USD"))
        coVerify(exactly = 0) { repository.ratesInPln() }
    }

    @Test
    fun roundsHalfAGroszUp() = runTest {
        assertEquals(Money(381, "PLN"), converter(Money(100, "USD"), "PLN"))
    }

    @Test
    fun convertsBetweenForeignCurrenciesWithoutIntermediateRounding() = runTest {
        assertEquals(Money(4, "EUR"), converter(Money(5, "USD"), "EUR"))
    }

    @Test
    fun dividesByBaseCurrencyRateWhenConvertingFromPln() = runTest {
        assertEquals(Money(10000, "EUR"), converter(Money(42300, "PLN"), "EUR"))
    }

    @Test
    fun missingQuoteIdentifiesTheCurrency() = runTest {
        val error = runCatching { converter(Money(250, "GBP"), "PLN") }.exceptionOrNull()
        assertEquals("GBP", (error as MissingExchangeRate).currencyCode)
    }
}
