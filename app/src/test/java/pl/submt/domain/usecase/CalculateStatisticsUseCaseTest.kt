package pl.submt.domain.usecase

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import pl.submt.domain.model.*
import pl.submt.domain.repository.ExchangeRateRepository
import pl.submt.testing.TODAY
import pl.submt.testing.subscription
import java.net.UnknownHostException

class CalculateStatisticsUseCaseTest {
    private val savedTable = ExchangeRateTable(
        mapOf("EUR" to "4.20".toBigDecimal(), "USD" to "4.00".toBigDecimal()), TODAY, RateRefreshError.CONNECTION,
    )

    private fun calculator(fetch: suspend () -> ExchangeRateTable) =
        CalculateStatisticsUseCase(object : ExchangeRateRepository {
            override suspend fun latestTable() = fetch()
        })

    @Test
    fun mixedCurrenciesAndCyclesUseOneSnapshotAndExcludeInactivePlans() = runTest {
        val repository = mockk<ExchangeRateRepository>()
        coEvery { repository.latestTable() } returns savedTable
        val calculate = CalculateStatisticsUseCase(repository)
        val plans = listOf(
            subscription(amountMinor = 1000, currency = "EUR"),
            subscription(amountMinor = 300, cycle = BillingCycle.WEEKLY),
            subscription(amountMinor = 600, currency = "USD", cycle = BillingCycle.QUARTERLY, category = SubscriptionCategory.MUSIC),
            subscription(amountMinor = 1200, cycle = BillingCycle.YEARLY, category = SubscriptionCategory.MUSIC),
            subscription(currency = "GBP", isActive = false),
        )

        val result = calculate(plans, "PLN")
        coVerify(exactly = 1) { repository.latestTable() }
        assertSame(savedTable, result.rateTable)
        assertEquals(Money(6400, "PLN"), result.monthly)
        assertEquals(Money(76800, "PLN"), result.yearly)
        assertEquals(listOf(SubscriptionCategory.STREAMING, SubscriptionCategory.MUSIC), result.categories.map { it.category })
        assertEquals(listOf(5500L, 900L), result.categories.map { it.monthly.amountMinor })
        assertEquals(listOf(66000L, 10800L), result.categories.map { it.yearly.amountMinor })
    }

    @Test
    fun emptyAndDomesticOnlyStatisticsWorkOffline() = runTest {
        val calculate = calculator { error("Unexpected NBP request") }
        val empty = calculate(emptyList(), "PLN")
        assertEquals(Money.zero("PLN"), empty.monthly)
        assertTrue(empty.categories.isEmpty())
        val result = calculate(listOf(subscription(amountMinor = 100, cycle = BillingCycle.YEARLY)), "PLN")
        assertEquals(Money(8, "PLN"), result.monthly)
        assertEquals(Money(100, "PLN"), result.yearly)
        assertNull(result.rateTable)
    }

    @Test
    fun missingQuoteOrEmptyCacheDoesNotProducePartialTotals() = runTest {
        val plans = listOf(subscription(), subscription(currency = "GBP"))
        val missing = runCatching { calculator { savedTable }(plans, "PLN") }.exceptionOrNull()
        assertEquals("GBP", (missing as MissingExchangeRate).currencyCode)
        val offline = RatesUnavailableException(RateRefreshError.CONNECTION, UnknownHostException())
        assertSame(offline, runCatching { calculator { throw offline }(plans, "PLN") }.exceptionOrNull())
    }
}
