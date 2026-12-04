package pl.submt.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.submt.R
import pl.submt.ui.components.SubMtTopAppBar
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
fun CalendarRouteContent() {
    val viewModel = hiltViewModel<CalendarViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    CalendarScreen(state, viewModel::selectDate, viewModel::moveMonth, viewModel::selectToday, viewModel::retry)
}

@Composable
fun CalendarScreen(
    state: CalendarUiState,
    onSelectDate: (LocalDate) -> Unit,
    onMoveMonth: (Long) -> Unit,
    onToday: () -> Unit,
    onRetry: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val monthFormat = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val amounts = remember(locale) { NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    } }
    val month = YearMonth.from(state.selectedDate)
    val byDate = (state.payments as? MonthPayments.Loaded)?.byDate.orEmpty()
    val selectedPayments = byDate[state.selectedDate].orEmpty()
    Scaffold(topBar = { SubMtTopAppBar(title = stringResource(R.string.nav_calendar)) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onMoveMonth(-1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.calendar_previous))
                    }
                    Text(month.format(monthFormat), Modifier.weight(1f).semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    }, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { onMoveMonth(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.calendar_next))
                    }
                }
                TextButton(onClick = onToday) { Text(stringResource(R.string.calendar_today)) }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    // Na wąskim ekranie przewijamy całą siatkę, aby każdy dzień miał 48 dp szerokości.
                    val gridWidth = maxOf(maxWidth, 336.dp)
                    val scrollModifier = if (gridWidth > maxWidth) {
                        Modifier.horizontalScroll(rememberScrollState())
                    } else Modifier
                    Column(scrollModifier) {
                        Column(Modifier.width(gridWidth).selectableGroup()) {
                            MonthGrid(state.selectedDate, byDate.mapValues { it.value.size }, locale, dateFormat, onSelectDate)
                        }
                    }
                }
                Text(dateFormat.format(state.selectedDate), Modifier.padding(vertical = 12.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium)
            }
            when (state.payments) {
                MonthPayments.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                MonthPayments.ReadError -> item {
                    Text(stringResource(R.string.calendar_error), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.calendar_retry)) }
                }
                is MonthPayments.Loaded -> {
                    if (selectedPayments.isEmpty()) item {
                        Text(stringResource(R.string.calendar_empty), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    items(selectedPayments, key = { it.subscription.id }) { payment ->
                        ListItem(
                            headlineContent = { Text(payment.subscription.name) },
                            trailingContent = {
                                val amount = amounts.format(BigDecimal.valueOf(payment.amount.amountMinor, 2))
                                Text(stringResource(R.string.calendar_amount, amount, payment.amount.currencyCode))
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthGrid(
    selectedDate: LocalDate,
    paymentCounts: Map<LocalDate, Int>,
    locale: Locale,
    dateFormat: DateTimeFormatter,
    onSelectDate: (LocalDate) -> Unit,
) {
    val month = YearMonth.from(selectedDate)
    val firstWeekday = WeekFields.of(locale).firstDayOfWeek
    val leadingCells = Math.floorMod(month.atDay(1).dayOfWeek.value - firstWeekday.value, 7)
    Row {
        repeat(7) { index ->
            val weekday = firstWeekday.plus(index.toLong())
            Text(weekday.getDisplayName(TextStyle.SHORT, locale), Modifier.weight(1f),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
        }
    }
    repeat((leadingCells + month.lengthOfMonth() + 6) / 7) { week ->
        Row {
            repeat(7) { column ->
                val day = week * 7 + column - leadingCells + 1
                if (day !in 1..month.lengthOfMonth()) {
                    Spacer(Modifier.weight(1f))
                } else {
                    val date = month.atDay(day)
                    val selected = date == selectedDate
                    val count = paymentCounts[date] ?: 0
                    val dateLabel = dateFormat.format(date)
                    val label = if (count > 0) stringResource(R.string.calendar_day_count, dateLabel, count) else dateLabel
                    val background = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    Box(Modifier.weight(1f).heightIn(min = 48.dp)
                        .background(background, MaterialTheme.shapes.small)
                        .selectable(selected, role = Role.RadioButton, onClick = { onSelectDate(date) })
                        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // Pełna data i liczba płatności są już etykietą całego pola.
                            Text(day.toString(), Modifier.clearAndSetSemantics { },
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface)
                            if (count > 0) {
                                val markerColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.primary
                                Spacer(Modifier.size(5.dp).background(markerColor, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}
