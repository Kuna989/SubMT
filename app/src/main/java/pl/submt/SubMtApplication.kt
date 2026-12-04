package pl.submt

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import pl.submt.reminders.PaymentNotifications
import pl.submt.reminders.PaymentReminderWorker

@HiltAndroidApp
class SubMtApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PaymentNotifications.createChannel(this)
        PaymentReminderWorker.schedule(this)
    }
}
