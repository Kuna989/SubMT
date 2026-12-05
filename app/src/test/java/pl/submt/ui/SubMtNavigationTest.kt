package pl.submt.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.testing.TestNavHostController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.robolectric.annotation.Config
import pl.submt.HiltTestActivity
import pl.submt.ui.navigation.SubscriptionDetailsRoute
import pl.submt.ui.calendar.CalendarScreen
import pl.submt.ui.calendar.CalendarUiState
import pl.submt.ui.calendar.MonthPayments
import pl.submt.testing.TODAY
import pl.submt.R
import pl.submt.ui.navigation.CalendarRoute
import pl.submt.ui.navigation.SettingsRoute
import pl.submt.ui.navigation.StatisticsRoute
import pl.submt.ui.navigation.SubscriptionEditRoute
import pl.submt.ui.navigation.SubscriptionsRoute
import pl.submt.ui.statistics.StatisticsUiState
import pl.submt.ui.statistics.StatisticsScreen
import pl.submt.ui.theme.SubMtTheme
import kotlin.reflect.KClass

/**
 * Testy nawigacji Compose uruchamiane na JVM z Robolectric.
 * Ekrany korzystają z ViewModeli Hilt, więc baza danych, zegar i kursy walut
 * są podmieniane modułami z `pl.submt.testing.di` (baza w pamięci, stała data, brak sieci).
 */
@HiltAndroidTest
@Config(application = HiltTestApplication::class)
@RunWith(AndroidJUnit4::class)
class SubMtNavigationTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var navController: TestNavHostController

    @Before
    fun setUp() {
        hiltRule.inject()
        composeRule.setContent {
            navController = TestNavHostController(context).apply {
                navigatorProvider.addNavigator(ComposeNavigator())
            }
            SubMtTheme {
                SubMtApp(
                    navController = navController,
                    calendarContent = { CalendarScreen(CalendarUiState(TODAY, MonthPayments.Loading), {}, {}, {}, {}) },
                    statisticsContent = { StatisticsScreen(StatisticsUiState.Loading, {}) },
                )
            }
        }
    }

    @Test
    fun app_startsOnSubscriptionList() {
        assertCurrentRoute(SubscriptionsRoute::class)
        composeRule.onNodeWithText(string(R.string.subscriptions_empty)).assertIsDisplayed()
    }

    @Test
    fun navigationBar_opensEveryTopLevelScreen() {
        clickNavItem(R.string.nav_calendar)
        assertCurrentRoute(CalendarRoute::class)

        clickNavItem(R.string.nav_statistics)
        assertCurrentRoute(StatisticsRoute::class)

        clickNavItem(R.string.nav_settings)
        assertCurrentRoute(SettingsRoute::class)

        clickNavItem(R.string.nav_subscriptions)
        assertCurrentRoute(SubscriptionsRoute::class)
    }

    @Test
    fun switchingTabs_doesNotGrowBackStack_backReturnsToStart() {
        clickNavItem(R.string.nav_calendar)
        clickNavItem(R.string.nav_statistics)

        composeRule.runOnIdle { navController.popBackStack() }

        assertCurrentRoute(SubscriptionsRoute::class)
    }

    @Test
    fun addButton_opensFormWithoutNavigationBar_andUpReturnsToList() {
        // Przycisk można odnaleźć po etykiecie odczytywanej przez TalkBack.
        composeRule.onNodeWithContentDescription(string(R.string.action_add_subscription))
            .performClick()

        assertCurrentRoute(SubscriptionEditRoute::class)
        composeRule.onNodeWithText(string(R.string.title_add_subscription)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.subscriptions_empty)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.nav_calendar)).assertDoesNotExist()

        composeRule.onNodeWithContentDescription(string(R.string.action_navigate_up)).performClick()

        assertCurrentRoute(SubscriptionsRoute::class)
        composeRule.onNodeWithText(string(R.string.subscriptions_empty)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.nav_calendar)).assertIsDisplayed()
    }

    @Test
    fun editRoute_forExistingSubscription_showsEditTitle() {
        composeRule.runOnIdle { navController.navigate(SubscriptionEditRoute(subscriptionId = 7)) }

        composeRule.onNodeWithText(string(R.string.title_edit_subscription)).assertIsDisplayed()
    }

    @Test
    fun crudFlow_addOpenEditAndDeleteSubscription() {
        // Create
        composeRule.onNodeWithContentDescription(string(R.string.action_add_subscription)).performClick()
        textField(R.string.field_name).performTextInput("Spotify")
        textField(R.string.field_amount).performTextInput("23,99")
        composeRule.onNodeWithText(string(R.string.action_save)).performScrollTo().performClick()

        // Read: back on the list, then open details
        waitForText("Spotify")
        assertCurrentRoute(SubscriptionsRoute::class)
        composeRule.onNodeWithText("Spotify").performClick()
        assertCurrentRoute(SubscriptionDetailsRoute::class)
        composeRule.onNodeWithText(string(R.string.upcoming_payments)).performScrollTo().assertIsDisplayed()

        // Update
        composeRule.onNodeWithContentDescription(string(R.string.action_edit)).performClick()
        assertCurrentRoute(SubscriptionEditRoute::class)
        textField(R.string.field_name).performTextReplacement("Spotify Family")
        composeRule.onNodeWithText(string(R.string.action_save)).performScrollTo().performClick()
        waitForText("Spotify Family")
        assertCurrentRoute(SubscriptionDetailsRoute::class)

        // Delete (with confirmation) returns to the empty list
        composeRule.onNodeWithContentDescription(string(R.string.action_delete)).performClick()
        composeRule.onNodeWithText(string(R.string.action_delete)).performClick()
        waitForText(string(R.string.subscriptions_empty))
        assertCurrentRoute(SubscriptionsRoute::class)
    }

    @Test
    fun saveWithEmptyForm_showsValidationErrors_andStaysOnForm() {
        composeRule.onNodeWithContentDescription(string(R.string.action_add_subscription)).performClick()

        composeRule.onNodeWithText(string(R.string.action_save)).performScrollTo().performClick()

        composeRule.onNodeWithText(string(R.string.validation_fix_errors)).assertExists()
        assertCurrentRoute(SubscriptionEditRoute::class)
    }

    private fun textField(labelRes: Int) =
        composeRule.onNode(hasSetTextAction() and hasText(string(labelRes)))

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun clickNavItem(labelRes: Int) {
        composeRule.onNode(hasText(string(labelRes)) and hasClickAction()).performClick()
        composeRule.waitForIdle()
    }

    private fun assertCurrentRoute(route: KClass<*>) {
        composeRule.runOnIdle {
            val destination = navController.currentBackStackEntry?.destination
            assertTrue(
                "Expected ${route.simpleName}, was ${destination?.route}",
                destination?.hasRoute(route) == true,
            )
        }
    }

    private fun string(resId: Int): String = context.getString(resId)
}

class SubscriptionEditRouteTest {

    @Test
    fun defaultRoute_isNewSubscription() {
        assertTrue(SubscriptionEditRoute().isNew)
    }

    @Test
    fun routeWithId_isEdit() {
        val route = SubscriptionEditRoute(subscriptionId = 5)

        assertEquals(false, route.isNew)
        assertEquals(5L, route.subscriptionId)
    }
}
