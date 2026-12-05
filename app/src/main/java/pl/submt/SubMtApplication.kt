package pl.submt

import android.app.Application
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import pl.submt.reminders.PaymentNotifications
import pl.submt.reminders.PaymentReminderWorker

@HiltAndroidApp
class SubMtApplication : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        PaymentNotifications.createChannel(this)
        PaymentReminderWorker.schedule(this)
    }
}
