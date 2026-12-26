package dev.trackmyparcel.android.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.trackmyparcel.android.MainActivity
import dev.trackmyparcel.android.R
import dev.trackmyparcel.core.model.Parcel

object NotificationChannels {
    const val DELIVERING_TODAY = "delivering_today"
    const val DELIVERY_UPDATES = "delivery_updates"
    const val GROUP_TODAY = "dev.trackmyparcel.TODAY_GROUP"
    const val EXTRA_PARCEL_ID = "extra_parcel_id"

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

    fun hasPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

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
    }
}
