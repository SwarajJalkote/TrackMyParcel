package dev.trackmyparcel.android.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import dev.trackmyparcel.android.R
import dev.trackmyparcel.android.TrackMyParcelApp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ParcelSection
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.TimingStatus
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate

class ParcelWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        ParcelRemoteViewsFactory(applicationContext)
}

private class ParcelRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var parcels: List<Parcel> = emptyList()

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        val app = context.applicationContext as TrackMyParcelApp
        parcels = runCatching {
            runBlocking {
                app.container.repository.getAllSnapshot()
                    .filter { it.section == ParcelSection.IN_TRANSIT }
                    .sortedWith(
                        compareBy<Parcel> {
                            if (it.stage == ShipmentStage.OUT_FOR_DELIVERY || it.eta.timingStatus == TimingStatus.ARRIVING_TODAY) 0 else 1
                        }.thenBy { it.effectiveExpectedDate ?: LocalDate(9999, 12, 31) }
                            .thenByDescending { it.updatedAt }
                    )
            }
        }.getOrDefault(emptyList())
    }

    override fun onDestroy() {
        parcels = emptyList()
    }

    override fun getCount(): Int = parcels.size

    override fun getViewAt(position: Int): RemoteViews {
        val parcel = parcels.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_parcel_item)
        val app = context.applicationContext as TrackMyParcelApp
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

        val etaLabel = when {
            expected != null -> Formatters.formatDate(expected)
            else -> "No date"
        }
        views.setTextViewText(R.id.widget_item_eta, etaLabel)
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
            putExtra(ParcelWidgetProvider.EXTRA_PARCEL_ID, parcel.id.value)
        }
        views.setOnClickFillInIntent(R.id.widget_item_root, fillInIntent)
        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = parcels.getOrNull(position)?.id?.value?.hashCode()?.toLong() ?: position.toLong()
    override fun hasStableIds(): Boolean = true
}
