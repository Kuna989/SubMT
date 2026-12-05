package pl.submt.ui.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.testing.invoke
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.submt.data.settings.AppSettings
import pl.submt.domain.model.BillingCycle
import pl.submt.domain.model.DataError
import pl.submt.domain.model.Money
import pl.submt.domain.model.SubscriptionCategory
import pl.submt.domain.usecase.ObserveSubscriptionUseCase
import pl.submt.domain.usecase.SaveSubscriptionUseCase
import pl.submt.domain.validation.SubscriptionField
import pl.submt.domain.validation.SubscriptionValidator
import pl.submt.domain.validation.ValidationError
import pl.submt.testing.CREATED_AT
import pl.submt.testing.FIXED_CLOCK
import pl.submt.testing.FakeSubscriptionRepository
import pl.submt.testing.MainDispatcherRule
import pl.submt.testing.TODAY
import pl.submt.testing.fakeSettings
import pl.submt.testing.subscription
import pl.submt.ui.navigation.SubscriptionEditRoute
import java.time.LocalDate

/** Runs on Robolectric because reading the type-safe route from SavedStateHandle needs Android's Bundle. */
@RunWith(AndroidJUnit4::class)
class SubscriptionEditViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val netflix = subscription(id = 1, name = "Netflix", amountMinor = 4_300, notes = "Family plan")
    private val repository = FakeSubscriptionRepository(listOf(netflix))
    private val settings = MutableStateFlow(AppSettings(baseCurrency = "EUR", defaultReminderDays = 5))

    private fun viewModel(route: SubscriptionEditRoute = SubscriptionEditRoute()): SubscriptionEditViewModel {
        val validator = SubscriptionValidator(FIXED_CLOCK)
        return SubscriptionEditViewModel(
            savedStateHandle = SavedStateHandle(route = route),
            observeSubscription = ObserveSubscriptionUseCase(repository),
            saveSubscription = SaveSubscriptionUseCase(repository, validator, FIXED_CLOCK),
            validator = validator,
            settingsRepository = fakeSettings(settings),
            clock = FIXED_CLOCK,
        )
    }

    private fun SubscriptionEditViewModel.fillValidForm() {
        onNameChange("Spotify")
        onAmountChange("23,99")
        onBillingCycleChange(BillingCycle.MONTHLY)
        onCategoryChange(SubscriptionCategory.MUSIC)
    }

    @Test
    fun newForm_usesDefaultsFromSettings_andToday() {
        val state = viewModel().uiState.value

        assertTrue(state.isNew)
        assertFalse(state.isLoading)
        assertEquals("EUR", state.form.currency)
        assertEquals(5, state.form.reminderDays)
        assertEquals(TODAY, state.form.firstPaymentDate)
    }

    @Test
    fun editForm_isFilledFromStoredSubscription() {
        val state = viewModel(SubscriptionEditRoute(subscriptionId = 1)).uiState.value

        assertFalse(state.isNew)
        assertEquals("Netflix", state.form.name)
        assertEquals("43.00", state.form.amount)
        assertEquals("Family plan", state.form.notes)
    }

    @Test
    fun editForm_forMissingSubscription_showsNotFound() {
        val state = viewModel(SubscriptionEditRoute(subscriptionId = 99)).uiState.value

        assertEquals(DataError.NOT_FOUND, state.loadError)
    }

    @Test
    fun errorsAreHiddenUntilFirstSave() {
        val viewModel = viewModel()

        viewModel.onNameChange("")

        assertTrue(viewModel.uiState.value.errors.isEmpty())
    }

    @Test
    fun saveWithEmptyForm_showsRequiredErrors_andSavesNothing() {
        val viewModel = viewModel()

        viewModel.save()

        val errors = viewModel.uiState.value.errors
        assertEquals(ValidationError.REQUIRED, errors[SubscriptionField.NAME])
        assertEquals(ValidationError.REQUIRED, errors[SubscriptionField.AMOUNT])
        assertEquals(1, repository.all.size)
    }

    @Test
    fun afterFirstSave_errorsUpdateWhileTyping() {
        val viewModel = viewModel()
        viewModel.save()

        viewModel.onNameChange("Spotify")
        viewModel.onAmountChange("abc")

        val errors = viewModel.uiState.value.errors
        assertNull(errors[SubscriptionField.NAME])
        assertEquals(ValidationError.INVALID_NUMBER, errors[SubscriptionField.AMOUNT])
    }

    @Test
    fun zeroAmount_isRejectedByValidator() {
        val viewModel = viewModel()
        viewModel.fillValidForm()
        viewModel.onAmountChange("0")

        viewModel.save()

        assertEquals(ValidationError.NOT_POSITIVE, viewModel.uiState.value.errors[SubscriptionField.AMOUNT])
    }

    @Test
    fun validNewSubscription_isSaved_andSavedEventSent() = runTest {
        val viewModel = viewModel()
        viewModel.fillValidForm()
        viewModel.onReminderEnabledChange(false)

        viewModel.save()

        assertEquals(SubscriptionEditEvent.Saved, viewModel.eventFlow.first())
        val saved = repository.all.single { it.name == "Spotify" }
        assertEquals(Money(2_399, "EUR"), saved.price)
        assertEquals(SubscriptionCategory.MUSIC, saved.category)
        assertNull(saved.reminderDaysBefore)
    }

    @Test
    fun editing_keepsIdAndCreationDate() = runTest {
        val viewModel = viewModel(SubscriptionEditRoute(subscriptionId = 1))
        viewModel.onAmountChange("49.00")
        viewModel.onFirstPaymentDateChange(LocalDate.of(2026, 2, 1))

        viewModel.save()

        assertEquals(SubscriptionEditEvent.Saved, viewModel.eventFlow.first())
        val updated = repository.all.single()
        assertEquals(1L, updated.id)
        assertEquals(CREATED_AT, updated.createdAt)
        assertEquals(4_900L, updated.price.amountMinor)
        assertEquals(LocalDate.of(2026, 2, 1), updated.firstPaymentDate)
    }

    @Test
    fun databaseFailure_isReported_andFormStaysEditable() = runTest {
        repository.failWith = IllegalStateException("disk I/O error")
        val viewModel = viewModel()
        viewModel.fillValidForm()

        viewModel.save()

        assertEquals(SubscriptionEditEvent.SaveFailed(DataError.DATABASE), viewModel.eventFlow.first())
        assertFalse(viewModel.uiState.value.isSaving)
        assertEquals("Spotify", viewModel.uiState.value.form.name)
    }

    @Test
    fun nextPaymentPreview_followsSelectedCycle() {
        val viewModel = viewModel()
        viewModel.onFirstPaymentDateChange(LocalDate.of(2026, 1, 25))
        viewModel.onBillingCycleChange(BillingCycle.QUARTERLY)

        assertEquals(LocalDate.of(2027, 1, 25), viewModel.uiState.value.nextPaymentPreview(TODAY))
    }
}
