package pl.submt.ui.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.submt.data.settings.AppSettings
import pl.submt.data.settings.SettingsRepository
import pl.submt.domain.model.BillingCycle
import pl.submt.domain.model.DataError
import pl.submt.domain.model.Money
import pl.submt.domain.model.Subscription
import pl.submt.domain.model.SubscriptionCategory
import pl.submt.domain.payment.PaymentSchedule
import pl.submt.domain.usecase.ObserveSubscriptionUseCase
import pl.submt.domain.usecase.SaveSubscriptionResult
import pl.submt.domain.usecase.SaveSubscriptionUseCase
import pl.submt.domain.validation.AmountParser
import pl.submt.domain.validation.SubscriptionField
import pl.submt.domain.validation.SubscriptionValidator
import pl.submt.domain.validation.ValidationError
import pl.submt.ui.navigation.SubscriptionEditRoute
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Raw form input. Text fields are kept as typed, so invalid input is not lost while editing. */
data class SubscriptionForm(
    val name: String = "",
    val amount: String = "",
    val currency: String = "PLN",
    val billingCycle: BillingCycle = BillingCycle.MONTHLY,
    val firstPaymentDate: LocalDate,
    val category: SubscriptionCategory = SubscriptionCategory.STREAMING,
    val reminderEnabled: Boolean = true,
    val reminderDays: Int = 3,
    val notes: String = "",
    val isActive: Boolean = true,
)

data class SubscriptionEditUiState(
    val isNew: Boolean,
    val isLoading: Boolean,
    val form: SubscriptionForm,
    /** Shown only after the first save attempt, then updated live while the user fixes them. */
    val errors: Map<SubscriptionField, ValidationError> = emptyMap(),
    val isSaving: Boolean = false,
    /** Set when an existing subscription could not be loaded; the form is then not shown. */
    val loadError: DataError? = null,
) {
    /** Next payment computed from the current input, shown as a hint under the date field. */
    fun nextPaymentPreview(today: LocalDate): LocalDate =
        PaymentSchedule.nextPaymentOnOrAfter(form.firstPaymentDate, form.billingCycle, today)
}

sealed interface SubscriptionEditEvent {
    data object Saved : SubscriptionEditEvent
    data class SaveFailed(val error: DataError) : SubscriptionEditEvent
}

@HiltViewModel
class SubscriptionEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val observeSubscription: ObserveSubscriptionUseCase,
    private val saveSubscription: SaveSubscriptionUseCase,
    private val validator: SubscriptionValidator,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<SubscriptionEditRoute>()

    /** The stored subscription being edited; keeps id and creation time. */
    private var original: Subscription? = null
    private var showErrors = false

    private val _uiState = MutableStateFlow(
        SubscriptionEditUiState(
            isNew = route.isNew,
            isLoading = true,
            form = SubscriptionForm(firstPaymentDate = today()),
        ),
    )
    val uiState: StateFlow<SubscriptionEditUiState> = _uiState.asStateFlow()

    private val events = Channel<SubscriptionEditEvent>(Channel.BUFFERED)
    val eventFlow: Flow<SubscriptionEditEvent> = events.receiveAsFlow()

    val today: LocalDate get() = today()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        if (route.isNew) {
            val settings = readSettings()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    form = it.form.copy(
                        currency = settings.baseCurrency,
                        reminderDays = settings.defaultReminderDays,
                    ),
                )
            }
            return
        }

        val subscription = try {
            observeSubscription(route.subscriptionId).first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update { it.copy(isLoading = false, loadError = DataError.DATABASE) }
            return
        }
        if (subscription == null) {
            _uiState.update { it.copy(isLoading = false, loadError = DataError.NOT_FOUND) }
            return
        }
        original = subscription
        _uiState.update { it.copy(isLoading = false, form = subscription.toForm()) }
    }

    private suspend fun readSettings(): AppSettings = try {
        settingsRepository.settings.first()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Settings only provide defaults for a new form; the form still works without them.
        AppSettings()
    }

    fun onNameChange(value: String) = updateForm { copy(name = value) }
    fun onAmountChange(value: String) = updateForm { copy(amount = value.take(MAX_AMOUNT_TEXT_LENGTH)) }
    fun onCurrencyChange(value: String) = updateForm { copy(currency = value) }
    fun onBillingCycleChange(value: BillingCycle) = updateForm { copy(billingCycle = value) }
    fun onFirstPaymentDateChange(value: LocalDate) = updateForm { copy(firstPaymentDate = value) }
    fun onCategoryChange(value: SubscriptionCategory) = updateForm { copy(category = value) }
    fun onReminderEnabledChange(value: Boolean) = updateForm { copy(reminderEnabled = value) }
    fun onReminderDaysChange(value: Int) = updateForm { copy(reminderDays = value) }
    fun onNotesChange(value: String) = updateForm { copy(notes = value) }
    fun onActiveChange(value: Boolean) = updateForm { copy(isActive = value) }

    private fun updateForm(change: SubscriptionForm.() -> SubscriptionForm) {
        _uiState.update { state ->
            val form = state.form.change()
            state.copy(form = form, errors = if (showErrors) validate(form).second else emptyMap())
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving || state.isLoading || state.loadError != null) return

        showErrors = true
        val (subscription, errors) = validate(state.form)
        if (subscription == null || errors.isNotEmpty()) {
            _uiState.update { it.copy(errors = errors) }
            return
        }

        _uiState.update { it.copy(isSaving = true, errors = emptyMap()) }
        viewModelScope.launch {
            when (val result = saveSubscription(subscription)) {
                is SaveSubscriptionResult.Success -> events.send(SubscriptionEditEvent.Saved)
                is SaveSubscriptionResult.Invalid -> _uiState.update { it.copy(errors = result.errors) }
                is SaveSubscriptionResult.Error -> events.send(SubscriptionEditEvent.SaveFailed(result.error))
            }
            _uiState.update { it.copy(isSaving = false) }
        }
    }

    /**
     * Converts the form into a [Subscription] and validates it with the same rules the
     * save use case applies. Returns null as subscription when the amount is not a number.
     */
    private fun validate(form: SubscriptionForm): Pair<Subscription?, Map<SubscriptionField, ValidationError>> {
        val amountText = form.amount.trim()
        val amountMinor = AmountParser.parseMinor(amountText)
        val amountError = when {
            amountText.isEmpty() -> ValidationError.REQUIRED
            amountMinor == null -> ValidationError.INVALID_NUMBER
            else -> null
        }
        val subscription = form.toSubscription(amountMinor ?: PLACEHOLDER_AMOUNT)
        val errors = validator.validate(subscription).toMutableMap()
        amountError?.let { errors[SubscriptionField.AMOUNT] = it }
        return (if (amountMinor == null) null else subscription) to errors
    }

    private fun SubscriptionForm.toSubscription(amountMinor: Long) = Subscription(
        id = original?.id ?: Subscription.NEW_ID,
        name = name,
        price = Money(amountMinor, currency),
        billingCycle = billingCycle,
        firstPaymentDate = firstPaymentDate,
        category = category,
        reminderDaysBefore = if (reminderEnabled) reminderDays else null,
        notes = notes,
        isActive = isActive,
        createdAt = original?.createdAt ?: clock.instant(),
    )

    private fun Subscription.toForm() = SubscriptionForm(
        name = name,
        amount = AmountParser.format(price.amountMinor),
        currency = price.currencyCode,
        billingCycle = billingCycle,
        firstPaymentDate = firstPaymentDate,
        category = category,
        reminderEnabled = reminderDaysBefore != null,
        reminderDays = reminderDaysBefore ?: AppSettings().defaultReminderDays,
        notes = notes.orEmpty(),
        isActive = isActive,
    )

    private fun today(): LocalDate = LocalDate.now(clock)

    companion object {
        /** Currencies offered in the form; all are published in NBP table A, so they can be converted. */
        val CURRENCIES = listOf("PLN", "EUR", "USD", "GBP", "CHF")

        private const val MAX_AMOUNT_TEXT_LENGTH = 16

        /** Lets the validator check the other fields while the amount is still invalid. */
        private const val PLACEHOLDER_AMOUNT = 1L

        val NAME_MAX_LENGTH = SubscriptionValidator.NAME_MAX_LENGTH
        val NOTES_MAX_LENGTH = SubscriptionValidator.NOTES_MAX_LENGTH
    }
}
