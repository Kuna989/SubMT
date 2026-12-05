package pl.submt.ui.subscriptions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.submt.R
import pl.submt.ui.components.CategoryIcon
import pl.submt.ui.components.PlaceholderContent
import pl.submt.ui.components.SubMtTopAppBar
import pl.submt.ui.format.UiFormatter
import pl.submt.ui.format.labelRes
import pl.submt.ui.format.messageRes
import pl.submt.ui.format.pricePerCycleRes
import pl.submt.ui.format.rateErrorRes
import pl.submt.ui.format.rememberUiFormatter
import java.time.LocalDate

/** List screen wired to its ViewModel: handles snackbars and the CSV file picker. */
@Composable
fun SubscriptionsRouteContent(
    onAddSubscription: () -> Unit,
    onOpenSubscription: (Long) -> Unit,
    viewModel: SubscriptionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(CSV_MIME_TYPE),
    ) { uri -> uri?.let { viewModel.export(it.toString()) } }

    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is SubscriptionsEvent.Deleted -> {
                    val result = snackbarHostState.showSnackbar(
                        message = resources.getString(R.string.subscription_deleted, event.subscription.name),
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(event.subscription)
                }
                is SubscriptionsEvent.Exported -> snackbarHostState.showSnackbar(
                    resources.getQuantityString(R.plurals.export_done, event.count, event.count),
                )
                is SubscriptionsEvent.Failed -> snackbarHostState.showSnackbar(
                    resources.getString(event.error.messageRes()),
                )
            }
        }
    }

    SubscriptionsScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onQueryChange = viewModel::onQueryChange,
        onSortChange = viewModel::onSortChange,
        onAddSubscription = onAddSubscription,
        onOpenSubscription = onOpenSubscription,
        onDelete = viewModel::delete,
        onExport = { exportLauncher.launch("submt-${LocalDate.now()}.csv") },
        onRetry = viewModel::retry,
    )
}

/** Stateless list screen – everything it shows comes from [state], so it is easy to preview and test. */
@Composable
fun SubscriptionsScreen(
    state: SubscriptionsUiState,
    snackbarHostState: SnackbarHostState,
    onQueryChange: (String) -> Unit,
    onSortChange: (SubscriptionSort) -> Unit,
    onAddSubscription: () -> Unit,
    onOpenSubscription: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onExport: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val formatter = rememberUiFormatter()
    Scaffold(
        modifier = modifier,
        topBar = {
            SubMtTopAppBar(
                title = stringResource(R.string.nav_subscriptions),
                actions = {
                    SortMenu(selected = state.sort, onSortChange = onSortChange)
                    IconButton(onClick = onExport, enabled = state.hasSubscriptions) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = stringResource(R.string.action_export_csv))
                    }
                },
            )
        },
        floatingActionButton = {
            val addLabel = stringResource(R.string.action_add_subscription)
            ExtendedFloatingActionButton(
                onClick = onAddSubscription,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(addLabel) },
                // Material 3 clears the label's semantics inside the FAB, so without this
                // TalkBack would announce an unlabeled button.
                modifier = Modifier.semantics { contentDescription = addLabel },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            // On tablets / landscape the list keeps a readable width instead of stretching.
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                when {
                    state.isLoading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.loadError -> LoadError(onRetry)
                    !state.hasSubscriptions -> PlaceholderContent(
                        icon = Icons.Outlined.Subscriptions,
                        message = stringResource(R.string.subscriptions_empty),
                    )
                    else -> SubscriptionList(
                        state = state,
                        formatter = formatter,
                        onQueryChange = onQueryChange,
                        onOpenSubscription = onOpenSubscription,
                        onDelete = onDelete,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionList(
    state: SubscriptionsUiState,
    formatter: UiFormatter,
    onQueryChange: (String) -> Unit,
    onOpenSubscription: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // Bottom padding keeps the last row visible above the floating action button.
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item(key = "total") {
            MonthlyTotalCard(state.monthlyTotal, formatter)
        }
        item(key = "search") {
            SearchField(state.query, onQueryChange)
        }
        if (state.items.isEmpty()) {
            item(key = "no-results") {
                PlaceholderContent(
                    icon = Icons.Outlined.SearchOff,
                    message = stringResource(R.string.search_no_results, state.query.trim()),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        items(state.items, key = { it.id }) { item ->
            SwipeToDeleteRow(
                item = item,
                formatter = formatter,
                onClick = { onOpenSubscription(item.id) },
                onDelete = { onDelete(item.id) },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun MonthlyTotalCard(total: MonthlyTotal, formatter: UiFormatter) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            Modifier
                .padding(20.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.monthly_total_label),
                style = MaterialTheme.typography.titleSmall,
            )
            when (total) {
                MonthlyTotal.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp))
                is MonthlyTotal.Ready -> {
                    Text(
                        formatter.money(total.total),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    total.cachedRatesError?.let { error ->
                        Text(
                            stringResource(
                                R.string.rates_cached,
                                stringResource(error.rateErrorRes()),
                                total.ratesDate?.let(formatter::date).orEmpty(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                is MonthlyTotal.NoRates -> Text(
                    stringResource(R.string.rates_unavailable, stringResource(total.reason.rateErrorRes())),
                    style = MaterialTheme.typography.bodyMedium,
                )
                is MonthlyTotal.MissingRate -> Text(
                    stringResource(R.string.stats_missing_rate, total.currencyCode),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp),
        placeholder = { Text(stringResource(R.string.search_hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.search_clear))
                }
            }
        },
        singleLine = true,
    )
}

@Composable
private fun SwipeToDeleteRow(
    item: SubscriptionListItem,
    formatter: UiFormatter,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val deleteLabel = stringResource(R.string.action_delete)
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        onDismiss = { value -> if (value == SwipeToDismissBoxValue.EndToStart) onDelete() },
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
        // Swiping is not available to TalkBack / switch users, so deleting is also
        // offered as an accessibility action on the row.
        modifier = Modifier.semantics {
            customActions = listOf(CustomAccessibilityAction(deleteLabel) { onDelete(); true })
        },
    ) {
        SubscriptionRow(item, formatter, onClick)
    }
}

@Composable
private fun SubscriptionRow(item: SubscriptionListItem, formatter: UiFormatter, onClick: () -> Unit) {
    val subscription = item.subscription
    val price = stringResource(subscription.billingCycle.pricePerCycleRes(), formatter.money(subscription.price))
    val secondLine = if (subscription.isActive) {
        stringResource(R.string.next_payment_on, formatter.date(item.nextPaymentDate))
    } else {
        stringResource(R.string.subscription_cancelled)
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { CategoryIcon(subscription.category, enabled = subscription.isActive) },
        headlineContent = {
            Text(subscription.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            Text("$secondLine · ${stringResource(subscription.category.labelRes())}")
        },
        trailingContent = {
            Text(price, style = MaterialTheme.typography.labelLarge)
        },
        colors = ListItemDefaults.colors(
            headlineColor = if (subscription.isActive) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        ),
    )
}

@Composable
private fun SortMenu(selected: SubscriptionSort, onSortChange: (SubscriptionSort) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.action_sort))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Text(
                stringResource(R.string.action_sort),
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { heading() },
                style = MaterialTheme.typography.labelLarge,
            )
            SubscriptionSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes())) },
                    leadingIcon = { RadioButton(selected = option == selected, onClick = null) },
                    onClick = {
                        onSortChange(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun LoadError(onRetry: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.error_database),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyLarge,
        )
        Row(Modifier.padding(top = 16.dp)) {
            Button(onClick = onRetry) { Text(stringResource(R.string.rates_retry)) }
        }
    }
}

private fun SubscriptionSort.labelRes(): Int = when (this) {
    SubscriptionSort.NAME -> R.string.sort_name
    SubscriptionSort.NEXT_PAYMENT -> R.string.sort_next_payment
    SubscriptionSort.PRICE -> R.string.sort_price
}

private const val CSV_MIME_TYPE = "text/csv"
