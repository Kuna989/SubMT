package pl.submt.ui.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.submt.R
import pl.submt.domain.model.DataError
import pl.submt.ui.components.CategoryIcon
import pl.submt.ui.components.PlaceholderContent
import pl.submt.ui.components.SubMtTopAppBar
import pl.submt.ui.format.labelRes
import pl.submt.ui.format.messageRes
import pl.submt.ui.format.pricePerCycleRes
import pl.submt.ui.format.rememberUiFormatter
import java.time.ZoneId

@Composable
fun SubscriptionDetailsRouteContent(
    onNavigateUp: () -> Unit,
    onEdit: (Long) -> Unit,
    onDeleted: () -> Unit,
    viewModel: SubscriptionDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                SubscriptionDetailsEvent.Deleted -> onDeleted()
                is SubscriptionDetailsEvent.Failed ->
                    snackbarHostState.showSnackbar(resources.getString(event.error.messageRes()))
            }
        }
    }

    SubscriptionDetailsScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onNavigateUp = onNavigateUp,
        onEdit = onEdit,
        onDelete = viewModel::delete,
        onSetActive = viewModel::setActive,
        onRetry = viewModel::retry,
    )
}

@Composable
fun SubscriptionDetailsScreen(
    state: SubscriptionDetailsUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateUp: () -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: () -> Unit,
    onSetActive: (Boolean) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val ready = state as? SubscriptionDetailsUiState.Ready

    Scaffold(
        modifier = modifier,
        topBar = {
            SubMtTopAppBar(
                title = ready?.subscription?.name ?: stringResource(R.string.title_subscription_details),
                onNavigateUp = onNavigateUp,
                actions = {
                    if (ready != null) {
                        IconButton(onClick = { onEdit(ready.subscription.id) }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (state) {
                SubscriptionDetailsUiState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                is SubscriptionDetailsUiState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PlaceholderContent(
                        icon = Icons.Outlined.ErrorOutline,
                        message = stringResource(state.error.messageRes()),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (state.error == DataError.DATABASE) {
                        Button(onClick = onRetry) { Text(stringResource(R.string.rates_retry)) }
                    }
                }
                is SubscriptionDetailsUiState.Ready -> DetailsContent(state, onSetActive)
            }
        }
    }

    if (confirmDelete && ready != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_message, ready.subscription.name)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun DetailsContent(state: SubscriptionDetailsUiState.Ready, onSetActive: (Boolean) -> Unit) {
    val subscription = state.subscription
    val formatter = rememberUiFormatter()
    Column(
        Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CategoryIcon(subscription.category, enabled = subscription.isActive)
            Column {
                Text(
                    stringResource(subscription.billingCycle.pricePerCycleRes(), formatter.money(subscription.price)),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(
                        if (subscription.isActive) R.string.subscription_active else R.string.subscription_cancelled,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (subscription.isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(Modifier.padding(vertical = 8.dp)) {
                DetailRow(stringResource(R.string.monthly_cost), formatter.money(subscription.monthlyCost))
                DetailRow(stringResource(R.string.yearly_cost), formatter.money(subscription.yearlyCost))
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                DetailRow(stringResource(R.string.field_billing_cycle), stringResource(subscription.billingCycle.labelRes()))
                DetailRow(stringResource(R.string.field_category), stringResource(subscription.category.labelRes()))
                DetailRow(stringResource(R.string.field_first_payment), formatter.date(subscription.firstPaymentDate))
                DetailRow(stringResource(R.string.field_reminder), reminderText(subscription.reminderDaysBefore))
                DetailRow(
                    stringResource(R.string.added_on),
                    formatter.date(subscription.createdAt.atZone(ZoneId.systemDefault()).toLocalDate()),
                )
            }
        }

        if (state.upcomingPayments.isNotEmpty()) {
            Section(stringResource(R.string.upcoming_payments)) {
                state.upcomingPayments.forEach { date ->
                    DetailRow(formatter.date(date), formatter.money(subscription.price))
                }
            }
        }

        subscription.notes?.let { notes ->
            Section(stringResource(R.string.field_notes)) {
                Text(notes, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }

        OutlinedButton(onClick = { onSetActive(!subscription.isActive) }, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(
                    if (subscription.isActive) R.string.action_mark_cancelled else R.string.action_mark_active,
                ),
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            title,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        content()
    }
}

/** Label and value read together by TalkBack ("Monthly cost, 43,00 zł"). */
@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
private fun reminderText(days: Int?): String = when (days) {
    null -> stringResource(R.string.reminder_off)
    0 -> stringResource(R.string.reminder_same_day)
    else -> LocalResources.current.getQuantityString(R.plurals.reminder_days_before, days, days)
}
