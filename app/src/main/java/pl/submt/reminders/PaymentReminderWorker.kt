package pl.submt.reminders

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.annotation.Keep
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.submt.domain.payment.dueReminders
import pl.submt.domain.repository.SubscriptionRepository
import java.time.Clock
import java.time.LocalDate
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ReminderDependencies {
    fun subscriptionRepository(): SubscriptionRepository
    fun clock(): Clock
}

@Keep
class PaymentReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        if (!PaymentNotifications.enabled(context)) return@withContext Result.success()
        val dependencies = EntryPointAccessors.fromApplication(context, ReminderDependencies::class.java)
        val today = LocalDate.now(dependencies.clock())
        val history = context.getSharedPreferences("payment_reminder_history", Context.MODE_PRIVATE)
        val lastCheck = LocalDate.ofEpochDay(history.getLong(LAST_CHECK, today.toEpochDay()))
        val subscriptions = try {
            dependencies.subscriptionRepository().getSubscriptions()
        } catch (_: SQLiteException) {
            return@withContext Result.retry()
        }
        for (payment in dueReminders(subscriptions, today, lastCheck)) {
            val tag = "payment/${payment.subscription.id}/${payment.date}"
            if (history.contains(tag)) continue
            if (!PaymentNotifications.post(context, payment, tag)) return@withContext Result.success()
            // Stały identyfikator zastępuje to samo powiadomienie po przerwaniu zadania w trakcie zapisu.
            if (!history.edit().putLong(tag, payment.date.toEpochDay()).commit()) return@withContext Result.retry()
        }
        val update = history.edit().putLong(LAST_CHECK, today.toEpochDay())
        for ((key, value) in history.all) {
            if (key.startsWith("payment/") && value is Long && value < today.toEpochDay()) update.remove(key)
        }
        if (update.commit()) Result.success() else Result.retry()
    }

    companion object {
        private const val LAST_CHECK = "last_check_day"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<PaymentReminderWorker>(1, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "payment_reminders", ExistingPeriodicWorkPolicy.KEEP, request,
            )
        }
    }
}
