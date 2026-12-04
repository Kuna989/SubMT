package pl.submt.ui.statistics

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import pl.submt.data.settings.SettingsRepository
import pl.submt.di.DefaultDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import pl.submt.domain.model.RateRefreshError
import pl.submt.domain.model.RatesUnavailableException
import pl.submt.domain.usecase.CalculateStatisticsUseCase
import pl.submt.domain.usecase.MissingExchangeRate
import pl.submt.domain.usecase.ObserveSubscriptionsUseCase
import pl.submt.domain.usecase.SubscriptionStatistics
import javax.inject.Inject

sealed interface StatisticsUiState {
    data object Loading : StatisticsUiState
    data class Ready(val statistics: SubscriptionStatistics) : StatisticsUiState
    data object StorageError : StatisticsUiState
    data class NoRates(val reason: RateRefreshError) : StatisticsUiState
    data class MissingCurrency(val code: String) : StatisticsUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatisticsViewModel @Inject constructor(
    observeSubscriptions: ObserveSubscriptionsUseCase,
    settingsRepository: SettingsRepository,
    calculateStatistics: CalculateStatisticsUseCase,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val refreshCount = MutableStateFlow(0)

    val state = refreshCount.flatMapLatest {
        combine(
            observeSubscriptions(activeOnly = true),
            settingsRepository.settings.map { it.baseCurrency }.distinctUntilChanged(),
        ) { subscriptions, currency -> subscriptions to currency }.mapLatest { (subscriptions, currency) ->
            try {
                StatisticsUiState.Ready(calculateStatistics(subscriptions, baseCurrency = currency))
            } catch (failure: RatesUnavailableException) {
                StatisticsUiState.NoRates(failure.reason)
            } catch (failure: MissingExchangeRate) {
                StatisticsUiState.MissingCurrency(failure.currencyCode)
            }
        }.onStart { emit(StatisticsUiState.Loading) }
            .catch { failure ->
                if (failure !is SQLiteException && failure !is java.io.IOException) throw failure
                emit(StatisticsUiState.StorageError)
            }
    }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatisticsUiState.Loading)

    fun refresh() = refreshCount.update { it + 1 }
}
