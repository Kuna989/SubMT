package pl.submt.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import pl.submt.ui.calendar.CalendarRouteContent
import pl.submt.ui.settings.SettingsScreen
import pl.submt.ui.statistics.StatisticsRouteContent
import pl.submt.ui.subscriptions.SubscriptionDetailsRouteContent
import pl.submt.ui.subscriptions.SubscriptionEditRouteContent
import pl.submt.ui.subscriptions.SubscriptionsRouteContent

@Composable
fun SubMtNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    calendarContent: @Composable () -> Unit = { CalendarRouteContent() },
    statisticsContent: @Composable () -> Unit = { StatisticsRouteContent() },
) {
    NavHost(
        navController = navController,
        startDestination = SubscriptionsRoute,
        modifier = modifier,
    ) {
        composable<SubscriptionsRoute> {
            SubscriptionsRouteContent(
                onAddSubscription = { navController.navigate(SubscriptionEditRoute()) },
                onOpenSubscription = { id -> navController.navigate(SubscriptionDetailsRoute(id)) },
            )
        }

        composable<SubscriptionDetailsRoute> {
            SubscriptionDetailsRouteContent(
                onNavigateUp = navController::navigateUp,
                onEdit = { id -> navController.navigate(SubscriptionEditRoute(id)) },
                onDeleted = { navController.popBackStack<SubscriptionsRoute>(inclusive = false) },
            )
        }

        composable<SubscriptionEditRoute> {
            SubscriptionEditRouteContent(
                onNavigateUp = navController::navigateUp,
                onSaved = navController::navigateUp,
            )
        }

        composable<CalendarRoute> {
            calendarContent()
        }

        composable<StatisticsRoute> {
            statisticsContent()
        }

        composable<SettingsRoute> {
            SettingsScreen()
        }
    }
}
