package dev.trackmyparcel.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dev.trackmyparcel.android.MainActivity
import dev.trackmyparcel.android.R
import dev.trackmyparcel.android.TrackMyParcelApp
import dev.trackmyparcel.android.notification.NotificationChannels
import dev.trackmyparcel.core.model.ParcelSection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Scrollable compact obsidian-indigo Home-Screen widget displaying active parcels.
 */
class ParcelWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val count = runCatching {
                    val app = appContext as TrackMyParcelApp
                    app.container.repository.getAllSnapshot().count { it.section == ParcelSection.IN_TRANSIT }
                }.getOrDefault(0)

                for (appWidgetId in appWidgetIds) {
                    val views = RemoteViews(appContext.packageName, R.layout.widget_parcel_list)
                    views.setTextViewText(R.id.widget_count, count.toString())

                    // Bind scrollable RemoteViewsService
                    val serviceIntent = Intent(appContext, ParcelWidgetService::class.java).apply {
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    }
                    views.setRemoteAdapter(R.id.widget_list, serviceIntent)
                    views.setEmptyView(R.id.widget_list, R.id.widget_empty)

                    // Header opens main app
                    val openAppIntent = Intent(appContext, MainActivity::class.java)
                    val openAppPending = PendingIntent.getActivity(
                        appContext,
                        appWidgetId,
                        openAppIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_title, openAppPending)

                    // "+" button opens Add Parcel sheet directly
                    val addIntent = Intent(appContext, MainActivity::class.java).apply {
                        putExtra(EXTRA_OPEN_ADD, true)
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val addPending = PendingIntent.getActivity(
                        appContext,
                        appWidgetId + 1000,
                        addIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_add_btn, addPending)

                    // Item tap template opens ParcelDetailScreen for the clicked parcel ID
                    val detailTemplate = Intent(appContext, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val detailPending = PendingIntent.getActivity(
                        appContext,
                        appWidgetId + 2000,
                        detailTemplate,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    )
                    views.setPendingIntentTemplate(R.id.widget_list, detailPending)

                    appWidgetManager.updateAppWidget(appWidgetId, views)
                    appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_list)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_ADD = "dev.trackmyparcel.EXTRA_OPEN_ADD"
        const val EXTRA_PARCEL_ID = NotificationChannels.EXTRA_PARCEL_ID

        /** Call after any local DB change or background sync so all placed widgets stay fresh. */
        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, ParcelWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return
                val intent = Intent(context, ParcelWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
