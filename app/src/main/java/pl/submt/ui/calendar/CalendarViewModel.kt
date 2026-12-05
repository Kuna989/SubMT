package pl.submt.ui.calendar

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import pl.submt.domain.model.UpcomingPayment
import pl.submt.domain.usecase.ObserveUpcomingPaymentsUseCase
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

sealed interface MonthPayments {
    data object Loading : MonthPayments
    data class Loaded(val byDate: Map<LocalDate, List<UpcomingPayment>>) : MonthPayments
    data object ReadError : MonthPayments
}

data class CalendarUiState(val selectedDate: LocalDate, val payments: MonthPayments)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val clock: Clock,
    observePayments: ObserveUpcomingPaymentsUseCase,
) : ViewModel() {
    private val selectedEpochDay = savedState.getStateFlow("selectedDay", LocalDate.now(clock).toEpochDay())
    private val selectedDate = selectedEpochDay.map { LocalDate.ofEpochDay(it) }
    private val retryCount = MutableStateFlow(0)
    private val month = selectedDate.map { YearMonth.from(it) }.distinctUntilChanged()

    private val payments = combine(month, retryCount) { visibleMonth, _ -> visibleMonth }
        .flatMapLatest { visibleMonth ->
            observePayments(visibleMonth.atDay(1), visibleMonth.atEndOfMonth())
                .map<List<UpcomingPayment>, MonthPayments> { list -> MonthPayments.Loaded(list.groupBy { it.date }) }
                .onStart { emit(MonthPayments.Loading) }
                .catch { failure ->
                    if (failure !is SQLiteException) throw failure
                    emit(MonthPayments.ReadError)
                }
                .map { visibleMonth to it }
        }

    val state = combine(selectedDate, payments) { date, (loadedMonth, result) ->
        // Przy zmianie miesiąca nie pokazujemy płatności z poprzedniego zapytania.
        CalendarUiState(date, if (YearMonth.from(date) == loadedMonth) result else MonthPayments.Loading)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000),
        CalendarUiState(LocalDate.ofEpochDay(selectedEpochDay.value), MonthPayments.Loading))

    fun selectDate(date: LocalDate) {
        savedState["selectedDay"] = date.toEpochDay()
    }

    fun moveMonth(offset: Long) = selectDate(LocalDate.ofEpochDay(selectedEpochDay.value).plusMonths(offset))

    fun selectToday() = selectDate(LocalDate.now(clock))

    fun retry() = retryCount.update { it + 1 }
}
