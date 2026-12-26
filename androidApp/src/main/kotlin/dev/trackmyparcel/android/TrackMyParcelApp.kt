package dev.trackmyparcel.android

import android.app.Application
import dev.trackmyparcel.android.di.AppContainer
import dev.trackmyparcel.android.notification.NotificationChannels
import dev.trackmyparcel.android.worker.WorkScheduler

class TrackMyParcelApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationChannels.ensureCreated(this)
        WorkScheduler.applySettings(this, container.settingsStore.settings.value)
    }
}
