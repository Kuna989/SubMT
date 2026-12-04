package pl.submt.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import pl.submt.MainActivity
import pl.submt.R
import pl.submt.domain.model.UpcomingPayment
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object PaymentNotifications {
    const val CHANNEL_ID = "payment_reminders"

    fun createChannel(context: Context) {
        val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL_ID, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT,
        ))
    }

    fun needsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    fun enabled(context: Context): Boolean {
        val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
        return !needsPermission(context) && manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL_ID)?.importance.let { it != null && it != NotificationManager.IMPORTANCE_NONE }
    }

    fun post(context: Context, payment: UpcomingPayment, tag: String): Boolean {
        if (!enabled(context)) return false
        val locale = context.resources.configuration.locales[0]
        val date = payment.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
        val amount = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }.format(BigDecimal.valueOf(payment.amount.amountMinor, 2))
        val openApp = PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_payment_reminder)
            .setContentTitle(context.getString(R.string.reminder_title, payment.subscription.name))
            .setContentText(context.getString(R.string.reminder_body, amount, payment.amount.currencyCode, date))
            .setContentIntent(openApp)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        return try {
            requireNotNull(context.getSystemService(NotificationManager::class.java)).notify(tag, 1, notification)
            true
        } catch (failure: SecurityException) {
            if (enabled(context)) throw failure
            false
        }
    }
}
