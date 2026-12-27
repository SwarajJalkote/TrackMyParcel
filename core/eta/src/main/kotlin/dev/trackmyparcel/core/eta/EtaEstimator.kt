package dev.trackmyparcel.core.eta

import dev.trackmyparcel.core.model.DayRange
import dev.trackmyparcel.core.model.EtaAssessment
import dev.trackmyparcel.core.model.EtaConfidence
import dev.trackmyparcel.core.model.EtaReason
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.model.RouteProgress
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.TimingStatus
import dev.trackmyparcel.core.model.TrackingEvent
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Pure, deterministic ETA and early/late window estimator.
 * Single owner of expectedDate, earliestDate, latestDate, timingStatus, and reasons.
 */
class EtaEstimator(
    private val geoCatalog: GeoCatalog = OfflineGeoCatalog()
) {
    fun estimate(
        stage: ShipmentStage,
        carrierExpectedDate: LocalDate?,
        userExpectedDateOverride: LocalDate?,
        actualDeliveredDate: LocalDate?,
        currentLocation: GeoPlace?,
        destination: GeoPlace?,
        events: List<TrackingEvent>,
        now: Instant,
        timeZone: TimeZone,
        origin: GeoPlace? = null,
        orderedDate: LocalDate? = null
    ): EtaAssessment {
        val today = now.toLocalDateTime(timeZone).date
        val resolvedOrigin = (origin ?: events.minByOrNull { it.occurredAt }?.location)?.let(geoCatalog::resolve)
        val resolvedCurrent = currentLocation?.let(geoCatalog::resolve)
        val resolvedDest = destination?.let(geoCatalog::resolve)
        val distanceKm = if (resolvedCurrent != null && resolvedDest != null) {
            geoCatalog.distanceKm(resolvedCurrent, resolvedDest)
        } else {
            null
        }
        val effectiveTargetDate = userExpectedDateOverride ?: carrierExpectedDate
        val routeProgress = computeRouteProgress(
            stage = stage,
            origin = resolvedOrigin,
            current = resolvedCurrent,
            destination = resolvedDest,
            remainingKm = distanceKm,
            today = today,
            orderedDate = orderedDate,
            expectedDate = effectiveTargetDate
        )

        // Terminal states: preserve factual date and compute early/late vs carrier ETA.
        if (stage.isTerminal) {
            val reference = actualDeliveredDate ?: userExpectedDateOverride ?: carrierExpectedDate
            val delta = if (actualDeliveredDate != null && carrierExpectedDate != null) {
                val diff = carrierExpectedDate.daysUntil(actualDeliveredDate)
                DayRange(diff, diff)
            } else {
                null
            }
            val timing = when {
                stage != ShipmentStage.DELIVERED -> TimingStatus.UNKNOWN
                delta == null -> TimingStatus.ON_TRACK
                delta.maxDays < 0 -> TimingStatus.LIKELY_EARLY
                delta.minDays > 0 -> TimingStatus.DELAYED
                else -> TimingStatus.ON_TRACK
            }
            val reasons = buildList {
                if (carrierExpectedDate != null) add(EtaReason.CarrierStated(carrierExpectedDate))
            }
            return EtaAssessment(
                expectedDate = reference,
                earliestDate = reference,
                latestDate = reference,
                timingStatus = timing,
                deltaDaysFromCarrier = delta,
                confidence = if (reference != null) EtaConfidence.HIGH else EtaConfidence.LOW,
                reasons = reasons,
                routeProgress = routeProgress
            )
        }

        val reasons = mutableListOf<EtaReason>()
        val isInternational = resolvedCurrent?.countryCode != null &&
            resolvedDest?.countryCode != null &&
            !resolvedCurrent.countryCode.equals(resolvedDest.countryCode, ignoreCase = true)

        // Out for delivery short-circuit: delivering today.
        if (stage == ShipmentStage.OUT_FOR_DELIVERY) {
            reasons.add(EtaReason.OutForDelivery(today))
            val delta = carrierExpectedDate?.let {
                val d = it.daysUntil(today)
                DayRange(d, d)
            }
            return EtaAssessment(
                expectedDate = today,
                earliestDate = today,
                latestDate = today,
                timingStatus = TimingStatus.ARRIVING_TODAY,
                deltaDaysFromCarrier = delta,
                confidence = EtaConfidence.HIGH,
                reasons = reasons,
                routeProgress = routeProgress
            )
        }

        val baseDate = userExpectedDateOverride ?: carrierExpectedDate
        if (userExpectedDateOverride != null) {
            reasons.add(EtaReason.UserOverride(userExpectedDateOverride))
        } else if (carrierExpectedDate != null) {
            reasons.add(EtaReason.CarrierStated(carrierExpectedDate))
        }

        val distanceDaysRange: DayRange? = distanceKm?.let { km ->
            val minDays = if (km < 80) 0 else floor(km / FAST_ROAD_KM_PER_DAY).toInt().coerceAtLeast(1)
            val maxDays = if (km < 80) 1 else ceil(km / SLOW_ROAD_KM_PER_DAY).toInt().coerceAtLeast(minDays + 1)
            if (isInternational) {
                DayRange(minDays + 2, maxDays + 5)
            } else {
                DayRange(minDays, maxDays)
            }
        }

        if (distanceKm != null && distanceDaysRange != null) {
            reasons.add(EtaReason.DistanceEstimate(distanceKm, distanceDaysRange))
        }
        if (isInternational) {
            reasons.add(
                EtaReason.InternationalCustoms(
                    fromCountry = resolvedCurrent!!.countryCode!!,
                    toCountry = resolvedDest!!.countryCode!!
                )
            )
        }

        val expectedDate: LocalDate? = baseDate ?: when {
            distanceDaysRange != null -> {
                val mid = (distanceDaysRange.minDays + distanceDaysRange.maxDays) / 2
                today.plus(DatePeriod(days = mid))
            }
            stage == ShipmentStage.LABEL_CREATED || stage == ShipmentStage.AWAITING_UPDATE -> null
            else -> today.plus(DatePeriod(days = 4))
        }

        if (expectedDate == null) {
            return EtaAssessment(
                expectedDate = null,
                earliestDate = null,
                latestDate = null,
                timingStatus = TimingStatus.UNKNOWN,
                deltaDaysFromCarrier = null,
                confidence = EtaConfidence.LOW,
                reasons = reasons + EtaReason.InsufficientData,
                routeProgress = routeProgress
            )
        }

        var earliest = if (distanceDaysRange != null) {
            minOf(expectedDate, today.plus(DatePeriod(days = distanceDaysRange.minDays)))
        } else {
            expectedDate
        }
        var latest = if (distanceDaysRange != null) {
            maxOf(expectedDate, today.plus(DatePeriod(days = distanceDaysRange.maxDays)))
        } else {
            expectedDate.plus(DatePeriod(days = 1))
        }

        var timingStatus = TimingStatus.ON_TRACK
        var confidence = when {
            userExpectedDateOverride != null -> EtaConfidence.HIGH
            carrierExpectedDate != null && distanceKm != null -> EtaConfidence.HIGH
            carrierExpectedDate != null -> EtaConfidence.MEDIUM
            distanceKm != null -> EtaConfidence.MEDIUM
            else -> EtaConfidence.LOW
        }

        // Close to destination while carrier still says 2+ days out -> possible early delivery.
        if (distanceKm != null && distanceKm <= CLOSE_DISTANCE_KM && !isInternational &&
            stage == ShipmentStage.IN_TRANSIT && today.daysUntil(expectedDate) >= 2
        ) {
            earliest = today.plus(DatePeriod(days = 1))
            timingStatus = TimingStatus.LIKELY_EARLY
            reasons.add(EtaReason.CloseToDestination(distanceKm))
        }

        // Far from destination while carrier says tomorrow -> possible late delivery.
        if (distanceKm != null && distanceKm >= FAR_DISTANCE_KM &&
            today.daysUntil(expectedDate) in 0..1 && stage == ShipmentStage.IN_TRANSIT
        ) {
            val adjustedLate = today.plus(DatePeriod(days = distanceDaysRange!!.maxDays.coerceAtLeast(2)))
            latest = maxOf(latest, adjustedLate)
            timingStatus = TimingStatus.LIKELY_LATE
            confidence = lowerConfidence(confidence)
        }

        // International customs / carrier exceptions widen late window.
        if (stage == ShipmentStage.EXCEPTION ||
            stage == ShipmentStage.DELIVERY_ATTEMPT_FAILED ||
            stage == ShipmentStage.CUSTOMS_HOLD
        ) {
            latest = maxOf(latest, today.plus(DatePeriod(days = 3)))
            timingStatus = TimingStatus.LIKELY_LATE
            confidence = lowerConfidence(confidence)
            reasons.add(EtaReason.CarrierException)
        }

        // Stale tracking check (>48h without scan while in transit).
        val latestScan = events.maxByOrNull { it.occurredAt }
        if (latestScan != null && stage == ShipmentStage.IN_TRANSIT) {
            val hoursSince = (now - latestScan.occurredAt).inWholeHours
            if (hoursSince >= STALE_HOURS_THRESHOLD) {
                val extraDays = if (hoursSince >= 96) 2 else 1
                latest = maxOf(latest, expectedDate.plus(DatePeriod(days = extraDays)))
                if (timingStatus == TimingStatus.ON_TRACK || timingStatus == TimingStatus.LIKELY_EARLY) {
                    timingStatus = TimingStatus.LIKELY_LATE
                }
                confidence = lowerConfidence(confidence)
                reasons.add(EtaReason.StaleTracking(hoursSince))
            }
        }

        // Weekend (Sunday) buffer when shipping window crosses a Sunday.
        if (spansSunday(today, latest) && today.daysUntil(latest) >= 2 && stage == ShipmentStage.IN_TRANSIT) {
            latest = latest.plus(DatePeriod(days = 1))
            reasons.add(EtaReason.WeekendBuffer)
        }

        // Overdue / arriving today precedence.
        val daysToExpected = today.daysUntil(expectedDate)
        when {
            daysToExpected < 0 -> {
                timingStatus = TimingStatus.DELAYED
                latest = maxOf(latest, today.plus(DatePeriod(days = 1)))
                reasons.add(EtaReason.PassedExpectedDate(-daysToExpected))
            }
            daysToExpected == 0 && timingStatus != TimingStatus.LIKELY_LATE -> {
                timingStatus = TimingStatus.ARRIVING_TODAY
            }
        }

        // Clamp earliest not before today for active orders.
        earliest = maxOf(earliest, today)
        latest = maxOf(latest, earliest)

        val deltaFromCarrier = carrierExpectedDate?.let { stated ->
            DayRange(
                minDays = stated.daysUntil(earliest),
                maxDays = stated.daysUntil(latest)
            )
        }

        return EtaAssessment(
            expectedDate = expectedDate,
            earliestDate = earliest,
            latestDate = latest,
            timingStatus = timingStatus,
            deltaDaysFromCarrier = deltaFromCarrier,
            confidence = confidence,
            reasons = reasons.distinct(),
            routeProgress = routeProgress
        )
    }

    private fun computeRouteProgress(
        stage: ShipmentStage,
        origin: GeoPlace?,
        current: GeoPlace?,
        destination: GeoPlace?,
        remainingKm: Int?,
        today: LocalDate,
        orderedDate: LocalDate?,
        expectedDate: LocalDate?
    ): RouteProgress {
        val originLabel = origin?.shortCityLabel()
        val destLabel = destination?.shortCityLabel()
        val currentLabel = current?.shortCityLabel() ?: when (stage) {
            ShipmentStage.DELIVERED -> destLabel
            else -> null
        }

        if (stage == ShipmentStage.DELIVERED) {
            return RouteProgress(
                originLabel = originLabel,
                currentLabel = currentLabel,
                destinationLabel = destLabel,
                fraction = 1f,
                distanceRemainingKm = 0,
                isDistanceBased = remainingKm != null
            )
        }
        if (stage == ShipmentStage.CANCELLED || stage == ShipmentStage.RETURNED_TO_SENDER) {
            return RouteProgress(
                originLabel = originLabel,
                currentLabel = currentLabel,
                destinationLabel = destLabel,
                fraction = 0f,
                distanceRemainingKm = null,
                isDistanceBased = false
            )
        }
        if (stage == ShipmentStage.OUT_FOR_DELIVERY) {
            return RouteProgress(
                originLabel = originLabel,
                currentLabel = currentLabel ?: "Out for delivery",
                destinationLabel = destLabel,
                fraction = 0.90f,
                distanceRemainingKm = remainingKm,
                isDistanceBased = false
            )
        }

        val totalKm = if (origin != null && destination != null) {
            geoCatalog.distanceKm(origin, destination)
        } else {
            null
        }
        if (totalKm != null && remainingKm != null && totalKm > 20) {
            val rawFraction = (totalKm - remainingKm).toFloat() / totalKm.toFloat()
            return RouteProgress(
                originLabel = originLabel,
                currentLabel = currentLabel,
                destinationLabel = destLabel,
                fraction = rawFraction.coerceIn(0.12f, 0.92f),
                distanceRemainingKm = remainingKm,
                isDistanceBased = true
            )
        }

        // Date-elapsed progress when orderedDate and expectedDate are known (updates smoothly when user edits dates).
        if (orderedDate != null && expectedDate != null) {
            val totalDays = orderedDate.daysUntil(expectedDate)
            val elapsedDays = orderedDate.daysUntil(today)
            val dateFraction = when {
                totalDays <= 0 -> if (today >= expectedDate) 0.85f else 0.12f
                elapsedDays <= 0 -> 0.08f
                else -> (elapsedDays.toFloat() / totalDays.toFloat()).coerceIn(0.10f, 0.88f)
            }
            return RouteProgress(
                originLabel = originLabel,
                currentLabel = currentLabel,
                destinationLabel = destLabel,
                fraction = dateFraction,
                distanceRemainingKm = remainingKm,
                isDistanceBased = false
            )
        }

        val stageFraction = when (stage) {
            ShipmentStage.AWAITING_UPDATE -> 0.05f
            ShipmentStage.LABEL_CREATED -> 0.14f
            ShipmentStage.IN_TRANSIT -> 0.50f
            ShipmentStage.CUSTOMS_HOLD -> 0.62f
            ShipmentStage.EXCEPTION -> 0.68f
            ShipmentStage.DELIVERY_ATTEMPT_FAILED -> 0.85f
            ShipmentStage.OUT_FOR_DELIVERY -> 0.90f
            ShipmentStage.DELIVERED -> 1f
            ShipmentStage.CANCELLED, ShipmentStage.RETURNED_TO_SENDER -> 0f
        }
        return RouteProgress(
            originLabel = originLabel,
            currentLabel = currentLabel,
            destinationLabel = destLabel,
            fraction = stageFraction,
            distanceRemainingKm = remainingKm,
            isDistanceBased = false
        )
    }

    private fun GeoPlace.shortCityLabel(): String =
        label.substringBefore(',').trim().ifEmpty { label }

    private fun spansSunday(start: LocalDate, end: LocalDate): Boolean {
        if (end <= start) return false
        var cursor = start.plus(DatePeriod(days = 1))
        var steps = 0
        while (cursor <= end && steps < 14) {
            if (cursor.dayOfWeek == DayOfWeek.SUNDAY) return true
            cursor = cursor.plus(DatePeriod(days = 1))
            steps++
        }
        return false
    }

    private fun lowerConfidence(c: EtaConfidence): EtaConfidence = when (c) {
        EtaConfidence.HIGH -> EtaConfidence.MEDIUM
        EtaConfidence.MEDIUM -> EtaConfidence.LOW
        EtaConfidence.LOW -> EtaConfidence.LOW
    }

    companion object {
        private const val FAST_ROAD_KM_PER_DAY = 650.0
        private const val SLOW_ROAD_KM_PER_DAY = 320.0
        private const val CLOSE_DISTANCE_KM = 160
        private const val FAR_DISTANCE_KM = 900
        private const val STALE_HOURS_THRESHOLD = 48L
    }
}
