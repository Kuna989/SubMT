package pl.submt.ui.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.testing.invoke
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.submt.domain.model.DataError
import pl.submt.domain.usecase.DeleteSubscriptionUseCase
import pl.submt.domain.usecase.ObserveSubscriptionUseCase
import pl.submt.domain.usecase.SaveSubscriptionUseCase
import pl.submt.domain.validation.SubscriptionValidator
import pl.submt.testing.FIXED_CLOCK
import pl.submt.testing.FakeSubscriptionRepository
import pl.submt.testing.MainDispatcherRule
import pl.submt.testing.subscription
import pl.submt.ui.navigation.SubscriptionDetailsRoute
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class SubscriptionDetailsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val netflix = subscription(id = 1, name = "Netflix", firstPaymentDate = LocalDate.of(2026, 1, 15))
    private val repository = FakeSubscriptionRepository(listOf(netflix))

    private fun viewModel(id: Long = 1) = SubscriptionDetailsViewModel(
        savedStateHandle = SavedStateHandle(route = SubscriptionDetailsRoute(id)),
        observeSubscription = ObserveSubscriptionUseCase(repository),
        deleteSubscription = DeleteSubscriptionUseCase(repository),
        saveSubscription = SaveSubscriptionUseCase(repository, SubscriptionValidator(FIXED_CLOCK), FIXED_CLOCK),
        clock = FIXED_CLOCK,
    )

    @Test
    fun showsSubscription_withNextThreePayments() = runTest {
        viewModel().uiState.test {
            val state = expectMostRecentItem() as SubscriptionDetailsUiState.Ready

            assertEquals(netflix, state.subscription)
            assertEquals(
                listOf(LocalDate.of(2026, 12, 15), LocalDate.of(2027, 1, 15), LocalDate.of(2027, 2, 15)),
                state.upcomingPayments,
            )
        }
    }

    @Test
    fun missingSubscription_showsNotFound() = runTest {
        viewModel(id = 42).uiState.test {
            assertEquals(SubscriptionDetailsUiState.Error(DataError.NOT_FOUND), expectMostRecentItem())
        }
    }

    @Test
    fun markCancelled_updatesSubscription_andHidesUpcomingPayments() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            expectMostRecentItem()

            viewModel.setActive(false)

            val state = expectMostRecentItem() as SubscriptionDetailsUiState.Ready
            assertFalse(state.subscription.isActive)
            assertTrue(state.upcomingPayments.isEmpty())
            assertFalse(repository.all.single().isActive)
        }
    }

    @Test
    fun delete_removesSubscription_andSendsDeletedEvent() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            expectMostRecentItem()

            viewModel.delete()

            assertEquals(SubscriptionDetailsEvent.Deleted, viewModel.eventFlow.first())
            // No "not found" flash while the screen closes.
            assertEquals(SubscriptionDetailsUiState.Loading, expectMostRecentItem())
            assertTrue(repository.all.isEmpty())
        }
    }

    @Test
    fun deleteFailure_isReported_andSubscriptionStaysVisible() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            expectMostRecentItem()
            repository.failWith = IllegalStateException("disk I/O error")

            viewModel.delete()

            assertEquals(SubscriptionDetailsEvent.Failed(DataError.DATABASE), viewModel.eventFlow.first())
            assertTrue(expectMostRecentItem() is SubscriptionDetailsUiState.Ready)
        }
    }
}
