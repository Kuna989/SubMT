package pl.submt.ui.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.submt.R
import pl.submt.domain.model.BillingCycle
import pl.submt.domain.model.SubscriptionCategory
import pl.submt.domain.validation.SubscriptionField
import pl.submt.domain.validation.SubscriptionValidator
import pl.submt.domain.validation.ValidationError
import pl.submt.ui.components.DropdownField
import pl.submt.ui.components.PlaceholderContent
import pl.submt.ui.components.SubMtTopAppBar
import pl.submt.ui.format.labelRes
import pl.submt.ui.format.messageRes
import pl.submt.ui.format.rememberUiFormatter
import pl.submt.ui.format.toErrorText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Callbacks of the form, grouped to keep the composable signatures short. */
data class SubscriptionFormActions(
    val onNameChange: (String) -> Unit = {},
    val onAmountChange: (String) -> Unit = {},
    val onCurrencyChange: (String) -> Unit = {},
    val onBillingCycleChange: (BillingCycle) -> Unit = {},
    val onFirstPaymentDateChange: (LocalDate) -> Unit = {},
    val onCategoryChange: (SubscriptionCategory) -> Unit = {},
    val onReminderEnabledChange: (Boolean) -> Unit = {},
    val onReminderDaysChange: (Int) -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onActiveChange: (Boolean) -> Unit = {},
    val onSave: () -> Unit = {},
)

@Composable
fun SubscriptionEditRouteContent(
    onNavigateUp: () -> Unit,
    onSaved: () -> Unit,
    viewModel: SubscriptionEditViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                SubscriptionEditEvent.Saved -> onSaved()
                is SubscriptionEditEvent.SaveFailed ->
                    snackbarHostState.showSnackbar(resources.getString(event.error.messageRes()))
            }
        }
    }

    SubscriptionEditScreen(
        state = state,
        today = viewModel.today,
        snackbarHostState = snackbarHostState,
        onNavigateUp = onNavigateUp,
        actions = SubscriptionFormActions(
            onNameChange = viewModel::onNameChange,
            onAmountChange = viewModel::onAmountChange,
            onCurrencyChange = viewModel::onCurrencyChange,
            onBillingCycleChange = viewModel::onBillingCycleChange,
            onFirstPaymentDateChange = viewModel::onFirstPaymentDateChange,
            onCategoryChange = viewModel::onCategoryChange,
            onReminderEnabledChange = viewModel::onReminderEnabledChange,
            onReminderDaysChange = viewModel::onReminderDaysChange,
            onNotesChange = viewModel::onNotesChange,
            onActiveChange = viewModel::onActiveChange,
            onSave = viewModel::save,
        ),
    )
}

@Composable
fun SubscriptionEditScreen(
    state: SubscriptionEditUiState,
    today: LocalDate,
    snackbarHostState: SnackbarHostState,
    onNavigateUp: () -> Unit,
    actions: SubscriptionFormActions,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(
        if (state.isNew) R.string.title_add_subscription else R.string.title_edit_subscription,
    )
    Scaffold(
        modifier = modifier,
        topBar = { SubMtTopAppBar(title = title, onNavigateUp = onNavigateUp) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                state.isLoading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                state.loadError != null -> PlaceholderContent(
                    icon = Icons.Outlined.ErrorOutline,
                    message = stringResource(state.loadError.messageRes()),
                )
                else -> SubscriptionFormContent(state, today, actions)
            }
        }
    }
}

@Composable
private fun SubscriptionFormContent(
    state: SubscriptionEditUiState,
    today: LocalDate,
    actions: SubscriptionFormActions,
) {
    val form = state.form
    val formatter = rememberUiFormatter()
    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = form.name,
            onValueChange = actions.onNameChange,
            label = { Text(stringResource(R.string.field_name)) },
            singleLine = true,
            isError = SubscriptionField.NAME in state.errors,
            supportingText = {
                FieldSupportingText(
                    error = state.errors[SubscriptionField.NAME],
                    counter = "${form.name.trim().length} / ${SubscriptionValidator.NAME_MAX_LENGTH}",
                )
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = form.amount,
                onValueChange = actions.onAmountChange,
                label = { Text(stringResource(R.string.field_amount)) },
                placeholder = { Text("0.00") },
                singleLine = true,
                isError = SubscriptionField.AMOUNT in state.errors,
                supportingText = { FieldSupportingText(error = state.errors[SubscriptionField.AMOUNT]) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1.4f),
            )
            DropdownField(
                label = stringResource(R.string.field_currency),
                selected = form.currency,
                options = SubscriptionEditViewModel.CURRENCIES,
                optionLabel = { it },
                onSelect = actions.onCurrencyChange,
                modifier = Modifier.weight(1f),
            )
        }

        DropdownField(
            label = stringResource(R.string.field_billing_cycle),
            selected = form.billingCycle,
            options = BillingCycle.entries,
            optionLabel = { stringResource(it.labelRes()) },
            onSelect = actions.onBillingCycleChange,
            modifier = Modifier.fillMaxWidth(),
        )

        DateField(
            date = form.firstPaymentDate,
            displayText = formatter.date(form.firstPaymentDate),
            error = state.errors[SubscriptionField.FIRST_PAYMENT_DATE],
            hint = stringResource(R.string.next_payment_on, formatter.date(state.nextPaymentPreview(today))),
            onDateChange = actions.onFirstPaymentDateChange,
        )

        DropdownField(
            label = stringResource(R.string.field_category),
            selected = form.category,
            options = SubscriptionCategory.entries,
            optionLabel = { stringResource(it.labelRes()) },
            onSelect = actions.onCategoryChange,
            modifier = Modifier.fillMaxWidth(),
        )

        SwitchRow(
            label = stringResource(R.string.field_reminder),
            checked = form.reminderEnabled,
            onCheckedChange = actions.onReminderEnabledChange,
        )
        if (form.reminderEnabled) {
            DropdownField(
                label = stringResource(R.string.field_reminder_days),
                selected = form.reminderDays,
                options = SubscriptionValidator.REMINDER_DAYS_RANGE.toList(),
                optionLabel = { days -> reminderDaysLabel(days) },
                onSelect = actions.onReminderDaysChange,
                modifier = Modifier.fillMaxWidth(),
            )
            state.errors[SubscriptionField.REMINDER_DAYS]?.let { FieldSupportingText(error = it) }
        }

        if (!state.isNew) {
            SwitchRow(
                label = stringResource(R.string.field_active),
                checked = form.isActive,
                onCheckedChange = actions.onActiveChange,
            )
        }

        OutlinedTextField(
            value = form.notes,
            onValueChange = actions.onNotesChange,
            label = { Text(stringResource(R.string.field_notes)) },
            minLines = 2,
            maxLines = 5,
            isError = SubscriptionField.NOTES in state.errors,
            supportingText = {
                FieldSupportingText(
                    error = state.errors[SubscriptionField.NOTES],
                    counter = "${form.notes.trim().length} / ${SubscriptionValidator.NOTES_MAX_LENGTH}",
                )
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

        if (state.errors.isNotEmpty()) {
            Text(
                stringResource(R.string.validation_fix_errors),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }

        Button(
            onClick = actions.onSave,
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.isSaving) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(8.dp))
            }
            Text(stringResource(R.string.action_save))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(
    date: LocalDate,
    displayText: String,
    error: ValidationError?,
    hint: String,
    onDateChange: (LocalDate) -> Unit,
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = displayText,
        onValueChange = {},
        readOnly = true,
        label = { Text(stringResource(R.string.field_first_payment)) },
        trailingIcon = {
            IconButton(onClick = { showPicker = true }) {
                Icon(Icons.Outlined.CalendarMonth, contentDescription = stringResource(R.string.action_choose_date))
            }
        },
        isError = error != null,
        supportingText = { FieldSupportingText(error = error, counter = if (error == null) hint else null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (showPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = date.toUtcMillis())
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { onDateChange(it.toLocalDate()) }
                    showPicker = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    // The whole row is one toggle target (bigger touch area, read as a single switch by TalkBack).
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Error message when the field is invalid, otherwise an optional hint / character counter. */
@Composable
private fun FieldSupportingText(error: ValidationError?, counter: String? = null) {
    when {
        error != null -> {
            val text = error.toErrorText()
            Text(
                stringResource(text.res, *text.args.toTypedArray()),
                color = MaterialTheme.colorScheme.error,
            )
        }
        counter != null -> Text(counter)
    }
}

@Composable
private fun reminderDaysLabel(days: Int): String = when (days) {
    0 -> stringResource(R.string.reminder_same_day)
    else -> LocalResources.current.getQuantityString(R.plurals.reminder_days_before, days, days)
}

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
