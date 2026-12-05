package pl.submt.ui.statistics

import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.submt.data.settings.AppSettings
import pl.submt.data.settings.SettingsRepository
import pl.submt.domain.model.ExchangeRateTable
import pl.submt.domain.model.Money
import pl.submt.domain.model.RateRefreshError
import pl.submt.domain.model.RatesUnavailableException
import pl.submt.domain.repository.ExchangeRateRepository
import pl.submt.domain.usecase.CalculateStatisticsUseCase
import pl.submt.domain.usecase.ObserveSubscriptionsUseCase
import pl.submt.testing.FakeSubscriptionRepository
import pl.submt.testing.TODAY
import pl.submt.testing.subscription
import java.net.SocketTimeoutException

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsViewModelTest {
    @Test
    fun updatesTotalsOnSubscriptionAndBaseCurrencyChanges() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        var viewModel: StatisticsViewModel? = null
        try {
            val preferences = MutableStateFlow(AppSettings())
            val settings = mockk<SettingsRepository>()
            every { settings.settings } returns preferences
            val subscriptions = FakeSubscriptionRepository()
            val rates = mockk<ExchangeRateRepository>()
            val cached = ExchangeRateTable(mapOf("EUR" to "4.20".toBigDecimal()), TODAY, RateRefreshError.TIMEOUT)
            coEvery { rates.latestTable() } returns cached
            val model = StatisticsViewModel(
                ObserveSubscriptionsUseCase(subscriptions), settings, CalculateStatisticsUseCase(rates), dispatcher,
            ).also { viewModel = it }

            model.state.test {
                assertEquals(StatisticsUiState.Loading, awaitItem())
                assertEquals(Money.zero("PLN"), (awaitItem() as StatisticsUiState.Ready).statistics.monthly)
                subscriptions.addSubscription(subscription(amountMinor = 1000, currency = "EUR"))
                val converted = (awaitItem() as StatisticsUiState.Ready).statistics
                assertEquals(Money(4200, "PLN"), converted.monthly)
                assertEquals(Money(50400, "PLN"), converted.yearly)
                assertEquals(cached, converted.rateTable)
                preferences.value = AppSettings(baseCurrency = "EUR")
                val native = (awaitItem() as StatisticsUiState.Ready).statistics
                assertEquals(Money(1000, "EUR"), native.monthly)
                assertEquals(null, native.rateTable)
            }
        } finally {
            viewModel?.viewModelScope?.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retriesAfterTimeoutWithNoSavedRates() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        var viewModel: StatisticsViewModel? = null
        try {
            val settings = mockk<SettingsRepository>()
            every { settings.settings } returns MutableStateFlow(AppSettings())
            val subscriptions = FakeSubscriptionRepository(listOf(subscription(id = 1, amountMinor = 1000, currency = "USD")))
            val rates = mockk<ExchangeRateRepository>()
            coEvery { rates.latestTable() } throws RatesUnavailableException(RateRefreshError.TIMEOUT, SocketTimeoutException())
            val model = StatisticsViewModel(
                ObserveSubscriptionsUseCase(subscriptions), settings, CalculateStatisticsUseCase(rates), dispatcher,
            ).also { viewModel = it }

            model.state.test {
                assertEquals(StatisticsUiState.Loading, awaitItem())
                assertEquals(StatisticsUiState.NoRates(RateRefreshError.TIMEOUT), awaitItem())
                coEvery { rates.latestTable() } returns ExchangeRateTable(mapOf("USD" to "4".toBigDecimal()), TODAY)
                model.refresh()
                // StateFlow może pominąć krótki stan ładowania, gdy kurs jest dostępny od razu.
                val next = awaitItem()
                val ready = (if (next == StatisticsUiState.Loading) awaitItem() else next) as StatisticsUiState.Ready
                assertEquals(Money(4000, "PLN"), ready.statistics.monthly)
            }
        } finally {
            viewModel?.viewModelScope?.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
