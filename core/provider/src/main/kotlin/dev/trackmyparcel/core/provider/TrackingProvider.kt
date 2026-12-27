package dev.trackmyparcel.core.provider

import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.SyncError
import dev.trackmyparcel.core.model.TrackingEvent
import kotlinx.datetime.LocalDate

data class FetchRequest(
    val parcelId: ParcelId,
    val courierId: CourierId,
    val canonicalUrl: String?,
    val trackingNumber: String?,
    val destinationHint: GeoPlace? = null,
    val etag: String? = null
)

data class ProviderSnapshot(
    val stage: ShipmentStage,
    val events: List<TrackingEvent> = emptyList(),
    val orderedDate: LocalDate? = null,
    val carrierExpectedDate: LocalDate? = null,
    val currentLocation: GeoPlace? = null,
    val origin: GeoPlace? = null,
    val destination: GeoPlace? = null,
    val actualDeliveredDate: LocalDate? = null,
    val etag: String? = null,
    val suggestedTitle: String? = null,
    val storeName: String? = null,
    val trackingUrl: String? = null
)

sealed interface FetchResult {
    data class Updated(val snapshot: ProviderSnapshot) : FetchResult
    data object NotModified : FetchResult
    data class Failed(val error: SyncError) : FetchResult
}

interface TrackingProvider {
    val id: String
    val supportedCouriers: Set<CourierId>
    val capability: ProviderCapability
    fun canHandle(request: FetchRequest): Boolean
    suspend fun fetch(request: FetchRequest): FetchResult
}

class ProviderRegistry(
    private val providers: List<TrackingProvider>,
    private val fallback: TrackingProvider = ManualOnlyProvider(),
    private val closedEcosystemCouriers: Set<CourierId> = emptySet()
) {
    /** Single deterministic resolution order: closed-ecosystem -> PUBLIC_API -> BYOK_API -> STRUCTURED_PAGE -> MANUAL_ONLY. */
    fun resolve(request: FetchRequest): TrackingProvider {
        if (request.courierId in closedEcosystemCouriers) return fallback
        val priority = listOf(
            ProviderCapability.PUBLIC_API,
            ProviderCapability.BYOK_API,
            ProviderCapability.STRUCTURED_PAGE,
            ProviderCapability.MANUAL_ONLY
        )
        for (cap in priority) {
            val match = providers.firstOrNull { provider ->
                provider.capability == cap && provider.canHandle(request)
            }
            if (match != null) return match
        }
        return fallback
    }
}

class ManualOnlyProvider : TrackingProvider {
    override val id: String = "manual_only"
    override val supportedCouriers: Set<CourierId> = emptySet()
    override val capability: ProviderCapability = ProviderCapability.MANUAL_ONLY
    override fun canHandle(request: FetchRequest): Boolean = true
    override suspend fun fetch(request: FetchRequest): FetchResult =
        FetchResult.Failed(SyncError.UnsupportedFormat)
}

/** Shared stage keyword classifier used by structured-page & courier providers. */
object StageClassifier {
    fun classify(rawStatus: String?): ShipmentStage? {
        val text = rawStatus?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            "delivered" in text && "out for" !in text && "not delivered" !in text -> ShipmentStage.DELIVERED
            "out for delivery" in text || "with delivery courier" in text -> ShipmentStage.OUT_FOR_DELIVERY
            "returned to sender" in text || "return to origin" in text || "rto" in text -> ShipmentStage.RETURNED_TO_SENDER
            "cancelled" in text || "canceled" in text -> ShipmentStage.CANCELLED
            "delivery attempt failed" in text || "attempted delivery" in text || "undelivered" in text -> ShipmentStage.DELIVERY_ATTEMPT_FAILED
            "customs" in text || "clearance delay" in text -> ShipmentStage.CUSTOMS_HOLD
            "exception" in text || "delayed" in text || "on hold" in text -> ShipmentStage.EXCEPTION
            "label created" in text || "shipping label" in text || "manifested" in text || "order placed" in text -> ShipmentStage.LABEL_CREATED
            "in transit" in text || "departed" in text || "arrived" in text || "hub" in text || "shipped" in text || "dispatched" in text -> ShipmentStage.IN_TRANSIT
            else -> null
        }
    }
}
