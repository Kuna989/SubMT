package pl.submt.domain.payment

import pl.submt.domain.model.Subscription
import pl.submt.domain.model.UpcomingPayment
import pl.submt.domain.validation.SubscriptionValidator
import java.time.LocalDate

fun dueReminders(subscriptions: List<Subscription>, today: LocalDate, lastCheck: LocalDate): List<UpcomingPayment> =
    subscriptions.flatMap { subscription ->
        val leadDays = subscription.reminderDaysBefore
        if (!subscription.isActive || leadDays == null || leadDays !in SubscriptionValidator.REMINDER_DAYS_RANGE) {
            return@flatMap emptyList()
        }
        // Po opóźnieniu zadania nadrabiamy przypomnienia tylko o płatnościach, które jeszcze nie minęły.
        val reminderStart = minOf(lastCheck, today)
        val firstDue = maxOf(today, reminderStart.plusDays(leadDays.toLong()))
        val lastDue = today.plusDays(leadDays.toLong())
        PaymentSchedule.paymentsBetween(subscription.firstPaymentDate, subscription.billingCycle, firstDue, lastDue)
            .map { UpcomingPayment(subscription, it) }
    }
