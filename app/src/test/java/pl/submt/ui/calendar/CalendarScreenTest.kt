package pl.submt.ui.calendar

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.submt.R
import pl.submt.domain.usecase.ObserveUpcomingPaymentsUseCase
import pl.submt.testing.FIXED_CLOCK
import pl.submt.testing.FakeSubscriptionRepository
import pl.submt.testing.subscription
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@RunWith(AndroidJUnit4::class)
class CalendarScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun selectsDayWithTwoPaymentsAndNavigatesAcrossYearBoundary() {
        val paymentDate = LocalDate.of(2026, 12, 31)
        val repository = FakeSubscriptionRepository(listOf(
            subscription(id = 1, name = "Music", firstPaymentDate = paymentDate),
            subscription(id = 2, name = "Video", firstPaymentDate = paymentDate),
        ))
        val savedState = SavedStateHandle(mapOf("selectedDay" to paymentDate.minusDays(1).toEpochDay()))
        val model = CalendarViewModel(savedState, FIXED_CLOCK, ObserveUpcomingPaymentsUseCase(repository, Dispatchers.Unconfined))
        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.setContent {
            val state by model.state.collectAsState()
            CalendarScreen(state, model::selectDate, model::moveMonth, model::selectToday, model::retry)
        }

        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        list.performScrollToNode(hasText(context.getString(R.string.calendar_empty)))
        list.performScrollToIndex(0)
        val locale = context.resources.configuration.locales[0]
        val dateLabel = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(paymentDate)
        val dayLabel = context.getString(R.string.calendar_day_count, dateLabel, 2)
        compose.onNodeWithContentDescription(dayLabel).performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
            .assertIsSelected()
        for (name in listOf("Music", "Video")) {
            list.performScrollToNode(hasText(name))
            compose.onNodeWithText(name).assertIsDisplayed()
        }

        list.performScrollToIndex(0)
        compose.onNodeWithContentDescription(context.getString(R.string.calendar_next)).performClick()
        compose.waitForIdle()
        org.junit.Assert.assertEquals(paymentDate.plusMonths(1).toEpochDay(), savedState.get<Long>("selectedDay"))
        list.performScrollToNode(hasText("Video"))
        list.performScrollToIndex(0)
        compose.onNodeWithContentDescription(context.getString(R.string.calendar_previous)).performClick()
        compose.waitForIdle()
        org.junit.Assert.assertEquals(paymentDate.toEpochDay(), savedState.get<Long>("selectedDay"))
    }
}
