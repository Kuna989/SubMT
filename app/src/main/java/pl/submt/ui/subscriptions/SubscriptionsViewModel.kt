package pl.submt.ui.subscriptions

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.submt.data.settings.SettingsRepository
import pl.submt.di.DefaultDispatcher
import pl.submt.domain.model.DataError
import pl.submt.domain.model.DataResult
import pl.submt.domain.model.Money
import pl.submt.domain.model.RateRefreshError
import pl.submt.domain.model.RatesUnavailableException
import pl.submt.domain.model.Subscription
import pl.submt.domain.usecase.CalculateStatisticsUseCase
import pl.submt.domain.usecase.DeleteSubscriptionUseCase
import pl.submt.domain.usecase.ExportSubscriptionsUseCase
import pl.submt.domain.usecase.MissingExchangeRate
import pl.submt.domain.usecase.ObserveSubscriptionsUseCase
import pl.submt.domain.usecase.RestoreSubscriptionUseCase
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

enum class SubscriptionSort { NAME, NEXT_PAYMENT, PRICE }

/** One row of the list, with values the row needs pre-computed off the main thread. */
data class SubscriptionListItem(
    val subscription: Subscription,
    val nextPaymentDate: LocalDate,
) {
    val id: Long get() = subscription.id
}

/** Sum of the monthly costs of active subscriptions, in the base currency from Settings. */
sealed interface MonthlyTotal {
    data object Loading : MonthlyTotal

    /** [cachedRatesError] is set when the sum uses saved (possibly old) NBP rates. */
    data class Ready(
        val total: Money,
        val ratesDate: LocalDate?,
        val cachedRatesError: RateRefreshError?,
    ) : MonthlyTotal

    data class NoRates(val reason: RateRefreshError) : MonthlyTotal
    data class MissingRate(val currencyCode: String) : MonthlyTotal
}

data class SubscriptionsUiState(
    val isLoading: Boolean = true,
    val loadError: Boolean = false,
    /** True when at least one subscription exists (distinguishes "empty" from "no search results"). */
    val hasSubscriptions: Boolean = false,
    val items: List<SubscriptionListItem> = emptyList(),
    val query: String = "",
    val sort: SubscriptionSort = SubscriptionSort.NAME,
    val monthlyTotal: MonthlyTotal = MonthlyTotal.Loading,
)

/** One-off messages shown in a snackbar. */
sealed interface SubscriptionsEvent {
    data class Deleted(val subscription: Subscription) : SubscriptionsEvent
    data class Exported(val count: Int) : SubscriptionsEvent
    data class Failed(val error: DataError) : SubscriptionsEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    observeSubscriptions: ObserveSubscriptionsUseCase,
    settingsRepository: SettingsRepository,
    private val calculateStatistics: CalculateStatisticsUseCase,
    private val deleteSubscription: DeleteSubscriptionUseCase,
    private val restoreSubscription: RestoreSubscriptionUseCase,
    private val exportSubscriptions: ExportSubscriptionsUseCase,
    private val clock: Clock,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    // Search text and sort order live in SavedStateHandle, so they survive rotation and process death.
    private val query = savedStateHandle.getStateFlow(KEY_QUERY, "")
    private val sort = savedStateHandle.getStateFlow(KEY_SORT, SubscriptionSort.NAME.name)
        .map { name -> SubscriptionSort.entries.firstOrNull { it.name == name } ?: SubscriptionSort.NAME }

    private val reload = MutableStateFlow(0)
    private val events = Channel<SubscriptionsEvent>(Channel.BUFFERED)
    val eventFlow: Flow<SubscriptionsEvent> = events.receiveAsFlow()

    private sealed interface Loaded {
        data class Data(val subscriptions: List<Subscription>) : Loaded
        data object Error : Loaded
    }

    private val subscriptions: Flow<Loaded> = reload.flatMapLatest {
        observeSubscriptions()
            .map<List<Subscription>, Loaded> { Loaded.Data(it) }
            .catch { failure ->
                if (failure !is SQLiteException && failure !is IOException) throw failure
                emit(Loaded.Error)
            }
    }

    private val baseCurrency = settingsRepository.settings
        .map { it.baseCurrency }
        .catch { emit(DEFAULT_CURRENCY) }
        .distinctUntilChanged()

    private val monthlyTotal: Flow<MonthlyTotal> =
        combine(subscriptions, baseCurrency) { loaded, currency -> loaded to currency }
            .mapLatest { (loaded, currency) ->
                val list = (loaded as? Loaded.Data)?.subscriptions.orEmpty()
                try {
                    val statistics = calculateStatistics(list, currency)
                    MonthlyTotal.Ready(
                        total = statistics.monthly,
                        ratesDate = statistics.rateTable?.effectiveDate,
                        cachedRatesError = statistics.rateTable?.refreshError,
                    )
                } catch (failure: RatesUnavailableException) {
                    MonthlyTotal.NoRates(failure.reason)
                } catch (failure: MissingExchangeRate) {
                    MonthlyTotal.MissingRate(failure.currencyCode)
                }
            }
            .onStart { emit(MonthlyTotal.Loading) }

    val uiState: StateFlow<SubscriptionsUiState> =
        combine(subscriptions, query, sort, monthlyTotal) { loaded, query, sort, total ->
            when (loaded) {
                Loaded.Error -> SubscriptionsUiState(
                    isLoading = false,
                    loadError = true,
                    query = query,
                    sort = sort,
                    monthlyTotal = total,
                )
                is Loaded.Data -> SubscriptionsUiState(
                    isLoading = false,
                    hasSubscriptions = loaded.subscriptions.isNotEmpty(),
                    items = buildItems(loaded.subscriptions, query, sort),
                    query = query,
                    sort = sort,
                    monthlyTotal = total,
                )
            }
        }
            .flowOn(defaultDispatcher)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubscriptionsUiState())

    private fun buildItems(
        subscriptions: List<Subscription>,
        query: String,
        sort: SubscriptionSort,
    ): List<SubscriptionListItem> {
        val today = LocalDate.now(clock)
        val needle = query.trim()
        val items = subscriptions
            .filter { needle.isEmpty() || it.name.contains(needle, ignoreCase = true) }
            .map { SubscriptionListItem(it, it.nextPaymentDate(today)) }
        val byName = compareBy<SubscriptionListItem> { it.subscription.name.lowercase() }
        val sorted = when (sort) {
            SubscriptionSort.NAME -> items.sortedWith(byName)
            SubscriptionSort.NEXT_PAYMENT -> items.sortedWith(compareBy<SubscriptionListItem> { it.nextPaymentDate }.then(byName))
            // Prices in different currencies are compared by their monthly amount in their own currency.
            SubscriptionSort.PRICE -> items.sortedWith(
                compareByDescending<SubscriptionListItem> { it.subscription.monthlyCost.amountMinor }.then(byName),
            )
        }
        // Cancelled subscriptions go to the end, keeping the chosen order within each group.
        return sorted.sortedBy { !it.subscription.isActive }
    }

    fun onQueryChange(value: String) {
        savedStateHandle[KEY_QUERY] = value.take(MAX_QUERY_LENGTH)
    }

    fun onSortChange(value: SubscriptionSort) {
        savedStateHandle[KEY_SORT] = value.name
    }

    fun retry() = reload.update { it + 1 }

    fun delete(id: Long) {
        viewModelScope.launch {
            when (val result = deleteSubscription(id)) {
                is DataResult.Success -> events.send(SubscriptionsEvent.Deleted(result.data))
                is DataResult.Error -> events.send(SubscriptionsEvent.Failed(result.error))
            }
        }
    }

    fun undoDelete(subscription: Subscription) {
        viewModelScope.launch {
            val result = restoreSubscription(subscription)
            if (result is DataResult.Error) events.send(SubscriptionsEvent.Failed(result.error))
        }
    }

    fun export(destination: String) {
        viewModelScope.launch {
            when (val result = exportSubscriptions(destination)) {
                is DataResult.Success -> events.send(SubscriptionsEvent.Exported(result.data))
                is DataResult.Error -> events.send(SubscriptionsEvent.Failed(result.error))
            }
        }
    }

    private companion object {
        const val KEY_QUERY = "query"
        const val KEY_SORT = "sort"
        const val MAX_QUERY_LENGTH = 50
        const val DEFAULT_CURRENCY = "PLN"
    }
}
