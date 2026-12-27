package dev.trackmyparcel.android.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.trackmyparcel.android.MainActivity
import dev.trackmyparcel.android.R
import dev.trackmyparcel.android.di.AppContainer
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.SyncError
import dev.trackmyparcel.core.model.TimingStatus
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

object NotificationChannels {
    const val DELIVERING_TODAY = "delivering_today"
    const val DELIVERY_UPDATES = "delivery_updates"
    const val GROUP_TODAY = "dev.trackmyparcel.TODAY_GROUP"
    const val EXTRA_PARCEL_ID = "extra_parcel_id"
    const val ACTION_MARK_DELIVERED = "dev.trackmyparcel.ACTION_MARK_DELIVERED"

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val todayChannel = NotificationChannel(
            DELIVERING_TODAY,
            context.getString(R.string.channel_today_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_today_desc)
        }
        val updatesChannel = NotificationChannel(
            DELIVERY_UPDATES,
            context.getString(R.string.channel_updates_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_updates_desc)
        }
        manager.createNotificationChannel(todayChannel)
        manager.createNotificationChannel(updatesChannel)
    }
}

class AndroidDeliveryNotifier(private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

    fun notifyDeliveringToday(parcels: List<Parcel>): Boolean {
        if (parcels.isEmpty() || !hasPermission()) return false
        NotificationChannels.ensureCreated(context)
        val manager = NotificationManagerCompat.from(context)

        if (parcels.size == 1) {
            val parcel = parcels.first()
            val notification = NotificationCompat.Builder(context, NotificationChannels.DELIVERING_TODAY)
                .setSmallIcon(R.drawable.ic_stat_parcel)
                .setContentTitle("Delivering today: ${parcel.title}")
                .setContentText(parcel.currentLocation?.label?.let { "Last seen at $it" } ?: parcel.stage.displayLabel)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(parcelPendingIntent(parcel.id.value))
                .addAction(
                    R.drawable.ic_stat_parcel,
                    "Mark delivered",
                    markDeliveredPendingIntent(parcel.id.value)
                )
                .build()
            manager.notify(parcel.id.value.hashCode(), notification)
            return true
        }

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle("${parcels.size} parcels arriving today")
        parcels.take(5).forEach { inboxStyle.addLine(it.title) }

        val summary = NotificationCompat.Builder(context, NotificationChannels.DELIVERING_TODAY)
            .setSmallIcon(R.drawable.ic_stat_parcel)
            .setContentTitle("${parcels.size} parcels arriving today")
            .setContentText(parcels.joinToString(", ") { it.title })
            .setStyle(inboxStyle)
            .setGroup(NotificationChannels.GROUP_TODAY)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(homePendingIntent())
            .build()
        manager.notify(SUMMARY_NOTIFICATION_ID, summary)
        return true
    }

    fun notifyStatusUpdate(parcel: Parcel, title: String, body: String): Boolean {
        if (!hasPermission()) return false
        NotificationChannels.ensureCreated(context)
        val notification = NotificationCompat.Builder(context, NotificationChannels.DELIVERY_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_parcel)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(parcelPendingIntent(parcel.id.value))
            .build()
        NotificationManagerCompat.from(context)
            .notify(parcel.id.value.hashCode() + STATUS_NOTIFICATION_OFFSET, notification)
        return true
    }

    private fun parcelPendingIntent(parcelId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationChannels.EXTRA_PARCEL_ID, parcelId)
        }
        return PendingIntent.getActivity(
            context,
            parcelId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun markDeliveredPendingIntent(parcelId: String): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationChannels.ACTION_MARK_DELIVERED
            putExtra(NotificationChannels.EXTRA_PARCEL_ID, parcelId)
        }
        return PendingIntent.getBroadcast(
            context,
            parcelId.hashCode() + ACTION_REQUEST_OFFSET,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun homePendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            SUMMARY_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val SUMMARY_NOTIFICATION_ID = 1001
        private const val STATUS_NOTIFICATION_OFFSET = 20_000
        private const val ACTION_REQUEST_OFFSET = 5_000
    }
}

/**
 * Single owner for evaluating local parcel state against notification preferences (offline-safe).
 */
object NotificationDispatcher {
    private val DELAY_STAGES = setOf(
        ShipmentStage.EXCEPTION,
        ShipmentStage.DELIVERY_ATTEMPT_FAILED,
        ShipmentStage.CUSTOMS_HOLD
    )

    suspend fun dispatch(container: AppContainer) {
        if (!container.notifier.hasPermission()) return
        val settings = container.settingsStore.settings.value

        if (settings.notifyDeliveringToday) {
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val candidates = container.repository.getDeliveringTodayCandidates(today)
            if (candidates.isNotEmpty() && container.notifier.notifyDeliveringToday(candidates)) {
                container.repository.markTodayNotified(candidates.map { it.id }, today)
            }
        }

        if (!settings.notifyDelaysAndErrors && !settings.notifyDelivered) return
        val parcels = container.repository.getAllSnapshot()

        for (parcel in parcels) {
            if (settings.notifyDelivered &&
                parcel.stage == ShipmentStage.DELIVERED &&
                parcel.sync.lastNotifiedStage != ShipmentStage.DELIVERED
            ) {
                val body = parcel.actualDeliveredDate
                    ?.let { "Delivered on ${Formatters.formatDateAbsolute(it)}" }
                    ?: "Marked as delivered"
                if (container.notifier.notifyStatusUpdate(parcel, "Delivered: ${parcel.title}", body)) {
                    container.repository.markStageNotified(parcel.id, ShipmentStage.DELIVERED)
                }
                continue
            }

            if (!settings.notifyDelaysAndErrors || parcel.stage.isTerminal) continue
            if (parcel.sync.lastNotifiedStage == parcel.stage) continue

            val error = parcel.sync.lastError
            when {
                parcel.stage in DELAY_STAGES || parcel.eta.timingStatus == TimingStatus.DELAYED -> {
                    val title = if (parcel.stage in DELAY_STAGES) {
                        "${parcel.stage.displayLabel}: ${parcel.title}"
                    } else {
                        "Delayed: ${parcel.title}"
                    }
                    val body = parcel.currentLocation?.label?.let { "Last seen at $it" }
                        ?: parcel.stage.displayLabel
                    if (container.notifier.notifyStatusUpdate(parcel, title, body)) {
                        container.repository.markStageNotified(parcel.id, parcel.stage)
                    }
                }
                parcel.capability != ProviderCapability.MANUAL_ONLY &&
                    parcel.sync.consecutiveFailures >= 2 &&
                    error != null &&
                    error !is SyncError.Offline &&
                    error !is SyncError.UnsupportedFormat -> {
                    if (container.notifier.notifyStatusUpdate(
                            parcel,
                            "Tracking issue: ${parcel.title}",
                            Formatters.describeSyncError(error)
                        )
                    ) {
                        container.repository.markStageNotified(parcel.id, parcel.stage)
                    }
                }
            }
        }
    }
}
