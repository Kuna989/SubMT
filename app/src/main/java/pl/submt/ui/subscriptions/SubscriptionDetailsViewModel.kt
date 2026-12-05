package pl.submt.ui.subscriptions

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.submt.domain.model.DataError
import pl.submt.domain.model.DataResult
import pl.submt.domain.model.Subscription
import pl.submt.domain.payment.PaymentSchedule
import pl.submt.domain.usecase.DeleteSubscriptionUseCase
import pl.submt.domain.usecase.ObserveSubscriptionUseCase
import pl.submt.domain.usecase.SaveSubscriptionResult
import pl.submt.domain.usecase.SaveSubscriptionUseCase
import pl.submt.ui.navigation.SubscriptionDetailsRoute
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

sealed interface SubscriptionDetailsUiState {
    data object Loading : SubscriptionDetailsUiState
    data class Error(val error: DataError) : SubscriptionDetailsUiState
    data class Ready(
        val subscription: Subscription,
        /** The next few payments, starting today. Empty for a cancelled subscription. */
        val upcomingPayments: List<LocalDate>,
    ) : SubscriptionDetailsUiState
}

sealed interface SubscriptionDetailsEvent {
    data object Deleted : SubscriptionDetailsEvent
    data class Failed(val error: DataError) : SubscriptionDetailsEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubscriptionDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    observeSubscription: ObserveSubscriptionUseCase,
    private val deleteSubscription: DeleteSubscriptionUseCase,
    private val saveSubscription: SaveSubscriptionUseCase,
    private val clock: Clock,
) : ViewModel() {

    private val subscriptionId = savedStateHandle.toRoute<SubscriptionDetailsRoute>().subscriptionId

    private val reload = MutableStateFlow(0)

    /** Set while deleting, so the screen does not flash "not found" before it closes. */
    private val deleting = MutableStateFlow(false)

    private val events = Channel<SubscriptionDetailsEvent>(Channel.BUFFERED)
    val eventFlow: Flow<SubscriptionDetailsEvent> = events.receiveAsFlow()

    val uiState: StateFlow<SubscriptionDetailsUiState> = reload
        .flatMapLatest {
            combine(observeSubscription(subscriptionId), deleting) { subscription, isDeleting ->
                when {
                    isDeleting -> SubscriptionDetailsUiState.Loading
                    subscription == null -> SubscriptionDetailsUiState.Error(DataError.NOT_FOUND)
                    else -> SubscriptionDetailsUiState.Ready(subscription, upcomingPayments(subscription))
                }
            }.catch { failure ->
                if (failure !is SQLiteException && failure !is IOException) throw failure
                emit(SubscriptionDetailsUiState.Error(DataError.DATABASE))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubscriptionDetailsUiState.Loading)

    private fun upcomingPayments(subscription: Subscription): List<LocalDate> =
        if (!subscription.isActive) {
            emptyList()
        } else {
            PaymentSchedule.nextPayments(
                subscription.firstPaymentDate,
                subscription.billingCycle,
                LocalDate.now(clock),
                UPCOMING_COUNT,
            )
        }

    fun retry() = reload.update { it + 1 }

    fun delete() {
        if (deleting.value) return
        deleting.value = true
        viewModelScope.launch {
            when (val result = deleteSubscription(subscriptionId)) {
                is DataResult.Success -> events.send(SubscriptionDetailsEvent.Deleted)
                is DataResult.Error -> {
                    deleting.value = false
                    events.send(SubscriptionDetailsEvent.Failed(result.error))
                }
            }
        }
    }

    /** Marks a subscription as cancelled (kept for history, excluded from totals) or active again. */
    fun setActive(active: Boolean) {
        val current = (uiState.value as? SubscriptionDetailsUiState.Ready)?.subscription ?: return
        viewModelScope.launch {
            val result = saveSubscription(current.copy(isActive = active))
            if (result is SaveSubscriptionResult.Error) events.send(SubscriptionDetailsEvent.Failed(result.error))
        }
    }

    private companion object {
        const val UPCOMING_COUNT = 3
    }
}
