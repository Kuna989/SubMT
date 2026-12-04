package pl.submt.domain.payment

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.submt.domain.model.BillingCycle
import pl.submt.testing.subscription
import java.time.LocalDate

class PaymentRemindersTest {
    private val today = LocalDate.of(2028, 2, 27)

    @Test
    fun usesIndividualLeadTimesAndSkipsDisabledSubscriptions() {
        val leapDayPlan = subscription(id = 1, firstPaymentDate = LocalDate.of(2028, 1, 31), reminderDaysBefore = 2)
        val sameDayPlan = subscription(id = 2, firstPaymentDate = today, reminderDaysBefore = 0)
        val plans = listOf(leapDayPlan, sameDayPlan, leapDayPlan.copy(id = 3, isActive = false),
            leapDayPlan.copy(id = 4, reminderDaysBefore = null), leapDayPlan.copy(id = 5, reminderDaysBefore = 1))

        assertEquals(listOf(1L to today.plusDays(2), 2L to today),
            dueReminders(plans, today, today).map { it.subscription.id to it.date })
    }

    @Test
    fun recoversMissedRemindersOnlyWhilePaymentIsStillUpcoming() {
        val weekly = subscription(cycle = BillingCycle.WEEKLY, firstPaymentDate = today.minusDays(6), reminderDaysBefore = 3)
        assertEquals(listOf(today.plusDays(1)), dueReminders(listOf(weekly), today, today.minusDays(10)).map { it.date })
    }

    @Test
    fun longLeadTimeCanTargetALaterWeeklyPayment() {
        val weekly = subscription(cycle = BillingCycle.WEEKLY, firstPaymentDate = today.plusDays(2), reminderDaysBefore = 30)
        assertEquals(listOf(today.plusDays(30)), dueReminders(listOf(weekly), today, today).map { it.date })
    }
}
