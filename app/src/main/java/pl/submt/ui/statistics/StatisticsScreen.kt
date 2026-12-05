package pl.submt.ui.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.submt.R
import pl.submt.domain.model.Money
import pl.submt.domain.model.RateRefreshError
import pl.submt.domain.model.SubscriptionCategory
import pl.submt.domain.usecase.SubscriptionStatistics
import pl.submt.ui.components.SubMtTopAppBar
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency

@Composable
fun StatisticsRouteContent() {
    val viewModel = hiltViewModel<StatisticsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    StatisticsScreen(state, viewModel::refresh)
}

@Composable
fun StatisticsScreen(state: StatisticsUiState, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = { SubMtTopAppBar(title = stringResource(R.string.nav_statistics)) },
    ) { innerPadding ->
        Column(
            Modifier.padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state) {
                StatisticsUiState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                StatisticsUiState.StorageError -> Warning(stringResource(R.string.stats_storage_error), onRetry)
                is StatisticsUiState.MissingCurrency ->
                    Warning(stringResource(R.string.stats_missing_rate, state.code), onRetry)
                is StatisticsUiState.NoRates ->
                    Warning(stringResource(R.string.rates_unavailable, stringResource(state.reason.label())), onRetry)
                is StatisticsUiState.Ready -> {
                    val table = state.statistics.rateTable
                    table?.refreshError?.let { error ->
                        Warning(stringResource(R.string.rates_cached, stringResource(error.label()), table.effectiveDate.toString()), onRetry)
                    }
                    CostBreakdown(state.statistics)
                }
            }
        }
    }
}

@Composable
private fun CostBreakdown(statistics: SubscriptionStatistics) {
    val locale = LocalConfiguration.current.locales[0]
    val currencyFormat = remember(locale, statistics.monthly.currencyCode) {
        NumberFormat.getCurrencyInstance(locale).apply { currency = Currency.getInstance(statistics.monthly.currencyCode) }
    }
    fun format(cost: Money): String = currencyFormat.format(BigDecimal.valueOf(cost.amountMinor, 2))

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.stats_monthly), style = MaterialTheme.typography.labelLarge)
            Text(format(statistics.monthly), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.stats_yearly), style = MaterialTheme.typography.labelLarge)
            Text(format(statistics.yearly), style = MaterialTheme.typography.titleLarge)
        }
    }
    if (statistics.categories.isEmpty()) {
        Text(stringResource(R.string.stats_empty))
        return
    }

    Text(stringResource(R.string.stats_breakdown), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    val barColor = MaterialTheme.colorScheme.onSurfaceVariant
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    statistics.categories.forEach { costs ->
        val fraction = if (statistics.monthly.amountMinor == 0L) 0.0
            else costs.monthly.amountMinor.toDouble() / statistics.monthly.amountMinor
        val percent = remember(locale) { NumberFormat.getPercentInstance(locale) }.format(fraction)
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(costs.category.label()), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.stats_category_cost, format(costs.monthly), format(costs.yearly), percent))
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                drawRect(trackColor)
                drawRect(barColor, size = Size(size.width * fraction.toFloat(), size.height))
            }
        }
    }
}

@Composable
private fun Warning(message: String, onRetry: () -> Unit) {
    Column {
        Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        TextButton(onClick = onRetry) { Text(stringResource(R.string.rates_retry)) }
    }
}

private fun RateRefreshError.label() = when (this) {
    RateRefreshError.CONNECTION -> R.string.rates_connection
    RateRefreshError.TIMEOUT -> R.string.rates_timeout
    RateRefreshError.HTTP -> R.string.rates_http
    RateRefreshError.INVALID_RESPONSE -> R.string.rates_invalid
}

private fun SubscriptionCategory.label() = when (this) {
    SubscriptionCategory.STREAMING -> R.string.stats_streaming
    SubscriptionCategory.MUSIC -> R.string.stats_music
    SubscriptionCategory.SOFTWARE -> R.string.stats_software
    SubscriptionCategory.GAMING -> R.string.stats_gaming
    SubscriptionCategory.CLOUD -> R.string.stats_cloud
    SubscriptionCategory.NEWS -> R.string.stats_news
    SubscriptionCategory.FITNESS -> R.string.stats_fitness
    SubscriptionCategory.EDUCATION -> R.string.stats_education
    SubscriptionCategory.OTHER -> R.string.stats_other
}
