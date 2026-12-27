package dev.trackmyparcel.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import dev.trackmyparcel.android.MainActivity
import dev.trackmyparcel.android.R
import dev.trackmyparcel.android.TrackMyParcelApp
import dev.trackmyparcel.android.notification.NotificationChannels
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ParcelSection
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.TimingStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/**
 * Scrollable compact obsidian-indigo Home-Screen widget displaying active parcels.
 * Uses API 31+ [RemoteViews.RemoteCollectionItems] (no RemoteViewsService or runBlocking).
 */
class ParcelWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = appContext as TrackMyParcelApp
                val activeParcels = runCatching {
                    app.container.repository.getAllSnapshot()
                        .filter { it.section == ParcelSection.IN_TRANSIT }
                        .sortedWith(
                            compareBy<Parcel> {
                                if (it.stage == ShipmentStage.OUT_FOR_DELIVERY ||
                                    it.eta.timingStatus == TimingStatus.ARRIVING_TODAY
                                ) 0 else 1
                            }.thenBy { it.effectiveExpectedDate ?: LocalDate(9999, 12, 31) }
                                .thenByDescending { it.updatedAt }
                        )
                }.getOrDefault(emptyList())

                val itemsBuilder = RemoteViews.RemoteCollectionItems.Builder()
                    .setHasStableIds(true)
                    .setViewTypeCount(1)
                activeParcels.take(MAX_WIDGET_ITEMS).forEach { parcel ->
                    itemsBuilder.addItem(
                        parcel.id.value.hashCode().toLong(),
                        buildItemView(app, appContext, parcel)
                    )
                }
                val items = itemsBuilder.build()

                for (appWidgetId in appWidgetIds) {
                    val views = RemoteViews(appContext.packageName, R.layout.widget_parcel_list)
                    views.setTextViewText(R.id.widget_count, activeParcels.size.toString())
                    views.setRemoteAdapter(R.id.widget_list, items)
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
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun buildItemView(app: TrackMyParcelApp, context: Context, parcel: Parcel): RemoteViews {
        val courierName = app.container.linkParser.courierDisplayName(parcel.courierId)
        val isClosed = app.container.linkParser.isClosedEcosystem(parcel.courierId)
        val expected = parcel.effectiveExpectedDate
        val isUrgent = parcel.stage == ShipmentStage.OUT_FOR_DELIVERY ||
            parcel.eta.timingStatus == TimingStatus.ARRIVING_TODAY

        val views = RemoteViews(context.packageName, R.layout.widget_parcel_item)
        views.setTextViewText(R.id.widget_item_title, Formatters.parcelHeadline(parcel))

        val hub = parcel.currentLocation?.label
            ?.substringBefore(',')?.substringBefore('_')?.substringBefore('(')?.trim()
        val subtitleParts = buildList {
            add(courierName)
            when {
                hub != null -> add("In $hub")
                isClosed && parcel.stage == ShipmentStage.AWAITING_UPDATE -> add("In $courierName app")
                parcel.orderedDate != null -> add("Ordered ${Formatters.formatDateAbsolute(parcel.orderedDate!!)}")
                else -> add(parcel.stage.displayLabel)
            }
        }
        views.setTextViewText(R.id.widget_item_subtitle, subtitleParts.joinToString(" · "))

        views.setTextViewText(
            R.id.widget_item_eta,
            expected?.let { Formatters.formatDate(it) } ?: "No date"
        )
        views.setInt(
            R.id.widget_item_eta,
            "setBackgroundResource",
            if (isUrgent) R.drawable.widget_badge_accent else R.drawable.widget_badge_muted
        )

        val accentColor = when {
            isUrgent -> Color.parseColor("#FF5B6EFF")
            parcel.eta.timingStatus == TimingStatus.DELAYED -> Color.parseColor("#FFEF4444")
            expected != null -> Color.parseColor("#FFBE185D")
            else -> Color.parseColor("#FF64748B")
        }
        views.setInt(R.id.widget_accent_bar, "setBackgroundColor", accentColor)

        val fillInIntent = Intent().apply {
            putExtra(EXTRA_PARCEL_ID, parcel.id.value)
        }
        views.setOnClickFillInIntent(R.id.widget_item_root, fillInIntent)
        return views
    }

    companion object {
        const val EXTRA_OPEN_ADD = "dev.trackmyparcel.EXTRA_OPEN_ADD"
        const val EXTRA_PARCEL_ID = NotificationChannels.EXTRA_PARCEL_ID
        private const val MAX_WIDGET_ITEMS = 25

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
