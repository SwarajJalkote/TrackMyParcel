package dev.trackmyparcel.android.ui

import dev.trackmyparcel.core.model.EtaReason
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.SyncError
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime

object Formatters {
    private val monthNames = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    fun formatDate(date: LocalDate, now: Instant = Clock.System.now()): String {
        val today = now.toLocalDateTime(TimeZone.currentSystemDefault()).date
        return when (today.daysUntil(date)) {
            0 -> "Today"
            1 -> "Tomorrow"
            -1 -> "Yesterday"
            else -> "${date.dayOfMonth} ${monthNames[date.monthNumber - 1]}"
        }
    }

    fun formatDateAbsolute(date: LocalDate): String =
        "${date.dayOfMonth} ${monthNames[date.monthNumber - 1]}"

    fun formatWindow(earliest: LocalDate?, latest: LocalDate?): String? {
        if (earliest == null || latest == null) return null
        if (earliest == latest) return null
        return "${formatDateAbsolute(earliest)} – ${formatDateAbsolute(latest)}"
    }

    fun formatRelativeTime(instant: Instant, now: Instant = Clock.System.now()): String {
        val delta = now - instant
        return when {
            delta.inWholeMinutes < 1 -> "just now"
            delta.inWholeMinutes < 60 -> "${delta.inWholeMinutes}m ago"
            delta.inWholeHours < 24 -> "${delta.inWholeHours}h ago"
            else -> "${delta.inWholeDays}d ago"
        }
    }

    fun describeReason(reason: EtaReason): String = when (reason) {
        is EtaReason.CarrierStated -> "Carrier estimates arrival on ${formatDate(reason.date)}"
        is EtaReason.UserOverride -> "Using your expected date (${formatDate(reason.date)})"
        is EtaReason.OutForDelivery -> "Courier marked this out for delivery today"
        is EtaReason.DistanceEstimate ->
            "~${reason.kmRemaining} km remaining (typical ${reason.estimatedDays.minDays}–${reason.estimatedDays.maxDays} days)"
        is EtaReason.CloseToDestination ->
            "Only ~${reason.kmRemaining} km from destination — may arrive early"
        is EtaReason.InternationalCustoms ->
            "Cross-border shipment (${reason.fromCountry} → ${reason.toCountry}) — customs buffer added"
        is EtaReason.StaleTracking ->
            "No tracking scan in ${reason.hoursSinceLastScan} hours — window widened"
        is EtaReason.PassedExpectedDate ->
            "Past expected date by ${reason.daysOverdue} day${if (reason.daysOverdue == 1) "" else "s"}"
        EtaReason.CarrierException -> "Carrier reported an exception or hold"
        EtaReason.WeekendBuffer -> "Includes +1 day Sunday/weekend transit buffer"
        EtaReason.InsufficientData -> "Add a destination or expected date for a tighter window"
    }

    fun describeSyncError(error: SyncError): String = when (error) {
        SyncError.Offline -> "Offline — showing saved data"
        is SyncError.RateLimited -> "Rate limited — retrying later"
        is SyncError.RequiresUserAuthOrCaptcha -> "Sign-in or CAPTCHA required — open link"
        is SyncError.MissingApiKey -> "Add API key for ${error.providerId} in Settings"
        SyncError.NotFound -> "Tracking link returned 404"
        SyncError.UnsupportedFormat -> "Manual tracking (no public structured feed)"
        is SyncError.HttpFailure -> "Couldn't auto-fetch (HTTP ${error.code}) — open link"
        is SyncError.Unknown -> error.message
    }

    fun parcelHeadline(parcel: Parcel): String {
        val title = parcel.title.trim()
        val store = parcel.storeName?.trim()
        return if (!store.isNullOrEmpty() && !store.equals(title, ignoreCase = true) &&
            !title.contains(store, ignoreCase = true)
        ) {
            "$title - $store"
        } else {
            title
        }
    }

    fun deliveryDeltaBadge(parcel: Parcel): String? {
        val delta = parcel.eta.deltaDaysFromCarrier ?: return null
        val diff = delta.minDays
        return when {
            diff < 0 -> "${-diff}d early"
            diff > 0 -> "${diff}d late"
            else -> "On time"
        }
    }
}
