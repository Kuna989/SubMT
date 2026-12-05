package pl.submt.ui.subscriptions

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import pl.submt.data.settings.AppSettings
import pl.submt.domain.model.BillingCycle
import pl.submt.domain.model.DataError
import pl.submt.domain.model.Money
import pl.submt.domain.model.RateRefreshError
import pl.submt.domain.usecase.CalculateStatisticsUseCase
import pl.submt.domain.usecase.DeleteSubscriptionUseCase
import pl.submt.domain.usecase.ExportSubscriptionsUseCase
import pl.submt.domain.usecase.ObserveSubscriptionsUseCase
import pl.submt.domain.usecase.RestoreSubscriptionUseCase
import pl.submt.testing.FIXED_CLOCK
import pl.submt.testing.FakeDocumentWriter
import pl.submt.testing.FakeExchangeRateRepository
import pl.submt.testing.FakeSubscriptionRepository
import pl.submt.testing.MainDispatcherRule
import pl.submt.testing.fakeSettings
import pl.submt.testing.subscription
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val netflix = subscription(id = 1, name = "Netflix", amountMinor = 4_300, firstPaymentDate = LocalDate.of(2026, 1, 25))
    private val spotify = subscription(id = 2, name = "Spotify", amountMinor = 2_399, firstPaymentDate = LocalDate.of(2026, 1, 22))
    private val icloud = subscription(
        id = 3, name = "iCloud", amountMinor = 1_200, currency = "EUR",
        cycle = BillingCycle.YEARLY, firstPaymentDate = LocalDate.of(2026, 3, 1),
    )

    private val repository = FakeSubscriptionRepository(listOf(netflix, spotify, icloud))
    private val rates = FakeExchangeRateRepository()
    private val writer = FakeDocumentWriter()
    private val settings = MutableStateFlow(AppSettings(baseCurrency = "PLN"))

    private fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) = SubscriptionsViewModel(
        savedStateHandle = savedState,
        observeSubscriptions = ObserveSubscriptionsUseCase(repository),
        settingsRepository = fakeSettings(settings),
        calculateStatistics = CalculateStatisticsUseCase(rates),
        deleteSubscription = DeleteSubscriptionUseCase(repository),
        restoreSubscription = RestoreSubscriptionUseCase(repository),
        exportSubscriptions = ExportSubscriptionsUseCase(repository, writer, FIXED_CLOCK),
        clock = FIXED_CLOCK,
        defaultDispatcher = mainDispatcherRule.dispatcher,
    )

    @Test
    fun showsSubscriptionsSortedByName_withNextPaymentDates() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            val state = expectMostRecentItem()

            assertFalse(state.isLoading)
            assertTrue(state.hasSubscriptions)
            assertEquals(listOf("iCloud", "Netflix", "Spotify"), state.items.map { it.subscription.name })
            assertEquals(LocalDate.of(2026, 11, 25), state.items.single { it.id == 1L }.nextPaymentDate)
        }
    }

    @Test
    fun monthlyTotal_convertsForeignCurrenciesToBaseCurrency() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            val total = expectMostRecentItem().monthlyTotal as MonthlyTotal.Ready

            // 43.00 + 23.99 + (12.00 EUR / 12 months = 1.00 EUR * 4.25) = 71.24 PLN
            assertEquals(Money(7_124, "PLN"), total.total)
        }
    }

    @Test
    fun monthlyTotal_withoutRates_reportsWhyItIsUnavailable() = runTest {
        rates.table = null
        val viewModel = viewModel()
        viewModel.uiState.test {
            assertEquals(MonthlyTotal.NoRates(RateRefreshError.CONNECTION), expectMostRecentItem().monthlyTotal)
        }
    }

    @Test
    fun search_filtersByNameIgnoringCase_andIsKeptInSavedState() = runTest {
        val savedState = SavedStateHandle()
        val viewModel = viewModel(savedState)
        viewModel.uiState.test {
            viewModel.onQueryChange("NET")

            val state = expectMostRecentItem()
            assertEquals(listOf("Netflix"), state.items.map { it.subscription.name })
            assertEquals("NET", savedState.get<String>("query"))
        }
    }

    @Test
    fun search_restoredAfterProcessDeath() = runTest {
        val viewModel = viewModel(SavedStateHandle(mapOf("query" to "spot", "sort" to "PRICE")))
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals("spot", state.query)
            assertEquals(SubscriptionSort.PRICE, state.sort)
            assertEquals(listOf("Spotify"), state.items.map { it.subscription.name })
        }
    }

    @Test
    fun sortByNextPayment_andByPrice() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            viewModel.onSortChange(SubscriptionSort.NEXT_PAYMENT)
            assertEquals(listOf("Spotify", "Netflix", "iCloud"), expectMostRecentItem().items.map { it.subscription.name })

            viewModel.onSortChange(SubscriptionSort.PRICE)
            assertEquals(listOf("Netflix", "Spotify", "iCloud"), expectMostRecentItem().items.map { it.subscription.name })
        }
    }

    @Test
    fun cancelledSubscriptions_areListedLast() = runTest {
        repository.updateSubscription(icloud.copy(name = "Apple", isActive = false))
        val viewModel = viewModel()
        viewModel.uiState.test {
            assertEquals(listOf("Netflix", "Spotify", "Apple"), expectMostRecentItem().items.map { it.subscription.name })
        }
    }

    @Test
    fun delete_removesItem_andUndoRestoresIt() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            viewModel.delete(1)
            val event = viewModel.eventFlow.first() as SubscriptionsEvent.Deleted
            assertEquals(netflix, event.subscription)
            assertEquals(listOf("iCloud", "Spotify"), expectMostRecentItem().items.map { it.subscription.name })

            viewModel.undoDelete(event.subscription)
            assertEquals(listOf("iCloud", "Netflix", "Spotify"), expectMostRecentItem().items.map { it.subscription.name })
        }
    }

    @Test
    fun deleteFailure_isReportedAsEvent() = runTest {
        repository.failWith = IllegalStateException("disk I/O error")
        val viewModel = viewModel()

        viewModel.delete(1)

        assertEquals(SubscriptionsEvent.Failed(DataError.DATABASE), viewModel.eventFlow.first())
    }

    @Test
    fun export_writesFile_andReportsCount() = runTest {
        val viewModel = viewModel()

        viewModel.export("content://export.csv")

        assertEquals(SubscriptionsEvent.Exported(3), viewModel.eventFlow.first())
        assertTrue(writer.written.getValue("content://export.csv").contains("Netflix"))
    }

    @Test
    fun export_failure_isReported() = runTest {
        writer.failWith = IOException("disk full")
        val viewModel = viewModel()

        viewModel.export("content://export.csv")

        assertEquals(SubscriptionsEvent.Failed(DataError.FILE_WRITE), viewModel.eventFlow.first())
    }

    @Test
    fun emptyDatabase_isNotLoading_andHasNoSubscriptions() = runTest {
        val viewModel = SubscriptionsViewModel(
            SavedStateHandle(),
            ObserveSubscriptionsUseCase(FakeSubscriptionRepository()),
            fakeSettings(settings),
            CalculateStatisticsUseCase(rates),
            DeleteSubscriptionUseCase(repository),
            RestoreSubscriptionUseCase(repository),
            ExportSubscriptionsUseCase(repository, writer, FIXED_CLOCK),
            FIXED_CLOCK,
            UnconfinedTestDispatcher(testScheduler),
        )
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertFalse(state.isLoading)
            assertFalse(state.hasSubscriptions)
            assertEquals(MonthlyTotal.Ready(Money.zero("PLN"), null, null), state.monthlyTotal)
        }
    }
}
