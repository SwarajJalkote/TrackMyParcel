package dev.trackmyparcel.android.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.trackmyparcel.android.TrackMyParcelApp
import dev.trackmyparcel.android.settings.AppSettings
import dev.trackmyparcel.core.data.SyncTrigger
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import java.util.concurrent.TimeUnit

class ParcelSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as TrackMyParcelApp
        val container = app.container
        container.syncEngine.refreshActiveParcels(SyncTrigger.BACKGROUND_PERIODIC)
        dev.trackmyparcel.android.widget.ParcelWidgetProvider.refreshAll(applicationContext)
        if (container.settingsStore.settings.value.notifyDeliveringToday) {
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val candidates = container.repository.getDeliveringTodayCandidates(today)
            if (candidates.isNotEmpty() && container.notifier.notifyDeliveringToday(candidates)) {
                container.repository.markTodayNotified(candidates.map { it.id }, today)
            }
        }
        return Result.success()
    }
}

/**
 * Local-only (offline-capable) morning worker checking if any parcel is due today.
 */
class DailyDeliveryCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as TrackMyParcelApp
        val container = app.container
        val settings = container.settingsStore.settings.value
        if (settings.notifyDeliveringToday) {
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val candidates = container.repository.getDeliveringTodayCandidates(today)
            if (candidates.isNotEmpty() && container.notifier.notifyDeliveringToday(candidates)) {
                container.repository.markTodayNotified(candidates.map { it.id }, today)
            }
        }
        WorkScheduler.scheduleNextDailyCheck(applicationContext, settings)
        return Result.success()
    }
}

object WorkScheduler {
    private const val WORK_PERIODIC_SYNC = "parcel_periodic_sync"
    private const val WORK_DAILY_CHECK = "daily_delivery_check"

    fun applySettings(context: Context, settings: AppSettings) {
        val wm = WorkManager.getInstance(context)
        if (!settings.autoRefreshEnabled || settings.syncIntervalHours <= 0) {
            wm.cancelUniqueWork(WORK_PERIODIC_SYNC)
        } else {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<ParcelSyncWorker>(
                settings.syncIntervalHours.toLong(),
                TimeUnit.HOURS,
                1,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_PERIODIC_SYNC,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        if (settings.notifyDeliveringToday) {
            scheduleNextDailyCheck(context, settings)
        } else {
            wm.cancelUniqueWork(WORK_DAILY_CHECK)
        }
    }

    fun scheduleNextDailyCheck(context: Context, settings: AppSettings) {
        val tz = TimeZone.currentSystemDefault()
        val now = Clock.System.now()
        val nowLocal = now.toLocalDateTime(tz)
        var target = LocalDateTime(
            date = nowLocal.date,
            time = kotlinx.datetime.LocalTime(settings.morningAlertHour, settings.morningAlertMinute)
        )
        if (target <= nowLocal) {
            target = LocalDateTime(
                date = nowLocal.date.plus(DatePeriod(days = 1)),
                time = kotlinx.datetime.LocalTime(settings.morningAlertHour, settings.morningAlertMinute)
            )
        }
        val delayMs = (target.toInstant(tz) - now).inWholeMilliseconds.coerceAtLeast(60_000L)
        val request = OneTimeWorkRequestBuilder<DailyDeliveryCheckWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_DAILY_CHECK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
