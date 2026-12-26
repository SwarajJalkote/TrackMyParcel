package dev.trackmyparcel.core.model

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@JvmInline
@Serializable
value class ParcelId(val value: String)

@JvmInline
@Serializable
value class CourierId(val value: String) {
    companion object {
        val GENERIC = CourierId("generic")
    }
}

@Serializable
enum class ParcelSection(val displayName: String) {
    IN_TRANSIT("In Transit"),
    DELIVERED("Delivered"),
    CANCELLED("Cancelled")
}

@Serializable
enum class ShipmentStage(val displayLabel: String) {
    AWAITING_UPDATE("Awaiting update"),
    LABEL_CREATED("Label created"),
    IN_TRANSIT("In transit"),
    CUSTOMS_HOLD("Customs hold"),
    OUT_FOR_DELIVERY("Out for delivery"),
    DELIVERY_ATTEMPT_FAILED("Delivery attempt failed"),
    EXCEPTION("Exception"),
    DELIVERED("Delivered"),
    CANCELLED("Cancelled"),
    RETURNED_TO_SENDER("Returned to sender");

    val section: ParcelSection
        get() = when (this) {
            DELIVERED -> ParcelSection.DELIVERED
            CANCELLED, RETURNED_TO_SENDER -> ParcelSection.CANCELLED
            else -> ParcelSection.IN_TRANSIT
        }

    val isTerminal: Boolean
        get() = section != ParcelSection.IN_TRANSIT
}

@Serializable
enum class ProviderCapability(val displayLabel: String) {
    PUBLIC_API("Public API"),
    STRUCTURED_PAGE("Structured web page"),
    BYOK_API("BYOK API key"),
    MANUAL_ONLY("Manual tracking")
}

@Serializable
data class GeoPlace(
    val label: String,
    val countryCode: String? = null,
    val regionCode: String? = null,
    val postalCode: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    val hasCoordinates: Boolean get() = latitude != null && longitude != null
}

@Serializable
data class TrackingEvent(
    val id: String,
    val occurredAt: Instant,
    val description: String,
    val location: GeoPlace? = null,
    val inferredStage: ShipmentStage? = null
) {
    companion object {
        fun deterministicId(
            parcelId: ParcelId,
            occurredAt: Instant,
            locationLabel: String?,
            description: String
        ): String {
            val normalized = "${parcelId.value}|${occurredAt.toEpochMilliseconds()}|" +
                "${locationLabel.orEmpty().trim().lowercase()}|${description.trim().lowercase()}"
            return fnv1a64Hex(normalized)
        }
    }
}

@Serializable
data class DayRange(
    val minDays: Int,
    val maxDays: Int
) {
    init {
        require(minDays <= maxDays) { "minDays ($minDays) must be <= maxDays ($maxDays)" }
    }
}

@Serializable
enum class TimingStatus(val displayLabel: String) {
    ARRIVING_TODAY("Arriving today"),
    LIKELY_EARLY("Likely early"),
    ON_TRACK("On track"),
    LIKELY_LATE("Likely late"),
    DELAYED("Delayed"),
    UNKNOWN("No estimate")
}

@Serializable
enum class EtaConfidence(val displayLabel: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low")
}

@Serializable
sealed interface EtaReason {
    @Serializable data class CarrierStated(val date: LocalDate) : EtaReason
    @Serializable data class UserOverride(val date: LocalDate) : EtaReason
    @Serializable data class OutForDelivery(val localDate: LocalDate) : EtaReason
    @Serializable data class DistanceEstimate(val kmRemaining: Int, val estimatedDays: DayRange) : EtaReason
    @Serializable data class CloseToDestination(val kmRemaining: Int) : EtaReason
    @Serializable data class InternationalCustoms(val fromCountry: String, val toCountry: String) : EtaReason
    @Serializable data class StaleTracking(val hoursSinceLastScan: Long) : EtaReason
    @Serializable data class PassedExpectedDate(val daysOverdue: Int) : EtaReason
    @Serializable data object CarrierException : EtaReason
    @Serializable data object WeekendBuffer : EtaReason
    @Serializable data object InsufficientData : EtaReason
}

@Serializable
data class RouteProgress(
    val originLabel: String? = null,
    val currentLabel: String? = null,
    val destinationLabel: String? = null,
    val fraction: Float = 0f,
    val distanceRemainingKm: Int? = null,
    val isDistanceBased: Boolean = false
)

@Serializable
data class EtaAssessment(
    val expectedDate: LocalDate? = null,
    val earliestDate: LocalDate? = null,
    val latestDate: LocalDate? = null,
    val timingStatus: TimingStatus = TimingStatus.UNKNOWN,
    val deltaDaysFromCarrier: DayRange? = null,
    val confidence: EtaConfidence = EtaConfidence.LOW,
    val reasons: List<EtaReason> = emptyList(),
    val routeProgress: RouteProgress = RouteProgress()
)

@Serializable
sealed interface SyncError {
    @Serializable data object Offline : SyncError
    @Serializable data class RateLimited(val retryAfterSeconds: Long? = null) : SyncError
    @Serializable data class RequiresUserAuthOrCaptcha(val trackingUrl: String) : SyncError
    @Serializable data class MissingApiKey(val providerId: String) : SyncError
    @Serializable data object NotFound : SyncError
    @Serializable data object UnsupportedFormat : SyncError
    @Serializable data class HttpFailure(val code: Int, val message: String? = null) : SyncError
    @Serializable data class Unknown(val message: String) : SyncError
}

@Serializable
data class SyncMetadata(
    val lastAttemptAt: Instant? = null,
    val lastSuccessAt: Instant? = null,
    val consecutiveFailures: Int = 0,
    val nextEligibleAt: Instant? = null,
    val lastError: SyncError? = null,
    val lastNotifiedTodayDate: LocalDate? = null,
    val lastNotifiedStage: ShipmentStage? = null
)

@Serializable
data class Parcel(
    val id: ParcelId,
    val title: String,
    val storeName: String? = null,
    val trackingUrl: String,
    val canonicalUrl: String?,
    val courierId: CourierId,
    val trackingNumber: String?,
    val capability: ProviderCapability,
    val stage: ShipmentStage,
    val currentLocation: GeoPlace? = null,
    val origin: GeoPlace? = null,
    val destination: GeoPlace? = null,
    val orderedDate: LocalDate? = null,
    val carrierExpectedDate: LocalDate? = null,
    val userExpectedDateOverride: LocalDate? = null,
    val actualDeliveredDate: LocalDate? = null,
    val events: List<TrackingEvent> = emptyList(),
    val eta: EtaAssessment = EtaAssessment(),
    val sync: SyncMetadata = SyncMetadata(),
    val notes: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant
) {
    val section: ParcelSection get() = stage.section
    val effectiveExpectedDate: LocalDate? get() = userExpectedDateOverride ?: carrierExpectedDate ?: eta.expectedDate
}

/** Pure-Kotlin FNV-1a 64-bit hash — deterministic across JVM, Native, and JS/Wasm. */
fun fnv1a64Hex(input: String): String {
    var hash = -0x340d631b7bdddcdbL // 0xcbf29ce484222325UL
    val prime = 0x100000001b3L
    for (byte in input.encodeToByteArray()) {
        hash = hash xor (byte.toLong() and 0xffL)
        hash *= prime
    }
    return hash.toULong().toString(16).padStart(16, '0')
}
