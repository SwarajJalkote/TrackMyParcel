package dev.trackmyparcel.android.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import dev.trackmyparcel.android.TrackMyParcelApp
import dev.trackmyparcel.android.widget.ParcelWidgetProvider
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ShipmentStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles inline notification actions (e.g., "Mark delivered") off the main thread.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != NotificationChannels.ACTION_MARK_DELIVERED) return
        val rawId = intent.getStringExtra(NotificationChannels.EXTRA_PARCEL_ID) ?: return
        val parcelId = ParcelId(rawId)
        val app = context.applicationContext as? TrackMyParcelApp ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.repository.markStageManually(parcelId, ShipmentStage.DELIVERED)
                app.container.repository.markStageNotified(parcelId, ShipmentStage.DELIVERED)
                NotificationManagerCompat.from(context).cancel(rawId.hashCode())
                ParcelWidgetProvider.refreshAll(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
