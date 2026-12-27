# TrackMyParcel — V1.0 Architecture & Engineering Plan

> **Status:** Approved & In Implementation  
> **License:** MIT (`LICENSE` already present — Copyright 2026 Swaraj Jalkote)  
> **Target (V1.0):** Android 14+ (`minSdk = 34`, `targetSdk = 35`) phone app (open-source, local-first, zero backend required)  
> **Guiding Principle:** Every piece of state has **one owner**, every task has **one way to do it**, and callers know **as little as possible**.

---

## 1. System Trace — Every Surface This App Touches

Before picking an architecture, here is every system boundary V1.0 interacts with:

| System | Touchpoint | Constraint / Reality |
|---|---|---|
| **User Input & OS Entry Points** | Manual paste URL, Android Share Sheet (`ACTION_SEND` `text/plain`), optional clipboard prompt on "Add" screen, manual edit/override | Must not silently read clipboard on app launch (Android 10+ privacy toast & UX trust). |
| **URL Normalization & Link Parsing** | Strip tracking/UTM params, enforce `https://`, extract courier + tracking number via declarative rules | Same link pasted twice must deduplicate cleanly; unknown links must still work as manual/tracked entries. |
| **Public Tracking Sources** | Public JSON endpoints, structured HTML metadata (`application/ld+json` `ParcelDelivery`), optional user-supplied BYOK API keys (e.g. 17TRACK / TrackingMore / carrier dev keys) | Many retailers/couriers do **not** expose unauthenticated public APIs, and some use CAPTCHA/auth. We **never** bypass CAPTCHA/bot gates; providers declare capability and degrade gracefully. |
| **ETA & Early/Late Engine** | Pure computation over carrier ETA + latest scan location + destination + offline city/region gazetteer + stage heuristics + scan staleness | No GPS permission, no geocoding network calls in V1.0. Output must be explainable (typed reasons). |
| **Local Persistence** | Single source of truth for parcels, tracking events, refresh metadata, user overrides, provider configs | Offline-first; survives app restarts, OS updates, and schema migrations cleanly. |
| **Background Sync & Throttling** | Occasional refresh on app open (respecting per-parcel staleness TTL) + periodic WorkManager sync (`CONNECTED`, battery not low) | Must not hammer public endpoints or drain battery; per-host backoff + `Retry-After` respect. |
| **Notifications** | Morning local check for parcels arriving **today** (`OUT_FOR_DELIVERY` or `expectedDate == today`), plus optional status transition alerts | Works even offline using the already-stored ETA. Requires `POST_NOTIFICATIONS` on Android 13+. |
| **Android OS & Permissions** | `INTERNET`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED` (via WorkManager), `POST_NOTIFICATIONS` (API 33+ runtime) | Zero sensitive permissions (no SMS, no Location, no Exact Alarm, no Storage, no Contacts). |
| **Open-Source Supply Chain** | Pure-Kotlin `:core:*` modules (zero Play Services), MIT license, no hardcoded API keys or telemetry. Note: `:androidApp` uses unbundled Google Play Services ML Kit Text Recognition (`19.0.1`) for optional on-device screenshot OCR (`v1.1.0`), which affects de-Googled / F-Droid builds unless gated into a FOSS flavor. | Keep core dependencies FOSS-friendly and minimal. |

---

## 2. Two Architectural Shapes (Trade-off Comparison)

Following the *architect* discipline, here are two genuinely distinct shapes before locking in code.

### Shape A — Classic Android-First Clean Architecture
- **Modules:** `:app` (Hilt, Compose, WorkManager, Nav), `:domain` (JVM interfaces + use cases + entities), `:data` (Retrofit, OkHttp, Room, DataStore), `:core:eta`, `:core:providers`.
- **Pros:** Most familiar to Android contributors; huge ecosystem examples; fast initial setup.
- **Cons:**
  - Ties data layer (`Room` + `Retrofit` + `OkHttp` + `Hilt`) directly to the JVM/Android ecosystem.
  - When expanding to **iOS, iPadOS, macOS, and Web**, the networking, provider parsers, persistence, and sync coordinator must be rewritten or wrapped awkwardly.
  - Classic Clean Architecture boilerplate often creates 1:1 `UseCase` classes and 3 duplicate model hierarchies (`Entity` → `Domain` → `Dto` → `UiModel`) where callers leak details anyway.

### Shape B — KMP-Ready Shared Core + Thin Android Shell *(Recommended)*
- **Core Modules (pure Kotlin, zero `android.*` imports):**
  - `:core:model` — immutable domain models, state machine enums, typed errors (`kotlinx.datetime`, `kotlinx.serialization`).
  - `:core:parser` — URL canonicalization, courier registry & regex matchers.
  - `:core:provider` — `TrackingProvider` SPI + HTTP providers via **Ktor Client** (no Retrofit/OkHttp leak in core) + structured JSON-LD extractor.
  - `:core:eta` — pure deterministic `EtaEstimator` + bundled offline `GeoCatalog` interface.
  - `:core:data` — **SQLDelight** (or Room KMP) database, single `ParcelRepository` owning all reads/writes, `SyncEngine` owning refresh throttling & deduplication.
- **Platform Shell (V1.0 only ships Android):**
  - `:androidApp` — Jetpack Compose + Material 3 UI, `WorkManager` adapters, `NotificationManager` notifier, Share Sheet `Activity`/intent handler, thin `AppContainer` (manual constructor DI — or Koin later when KMP targets ship), ViewModels exposing immutable `UiState`.
- **Pros:**
  - **One owner per state:** `ParcelRepository` is the sole writer to the DB; `SyncEngine` is the sole owner of refresh eligibility/backoff; `EtaEstimator` is the sole owner of date windows; `NotificationScheduler` + `NotificationState` in DB owns "already notified today".
  - **One way to do each task:** One `ParcelStatus` → `ParcelSection` mapping function, one `RefreshParcelUseCase`/method on `SyncEngine`, one `UrlParser` entry point.
  - **Callers know least:** UI/ViewModels only talk to `ParcelRepository` (reactive `Flow`) and `SyncEngine` (`suspend fun refresh...`); they never know about HTTP status codes, JSON-LD, courier regexes, or SQLite.
  - **Zero-rewrite future expansion:** Adding iOS, iPad, macOS, and Web later only requires adding platform HTTP engines (`Darwin`/`JS`), DB drivers (`Native`/`WebWorker`), and UI shells (Compose Multiplatform or SwiftUI/React).
  - **Pure-Kotlin core:** No Google Play Services, no Hilt kapt/KSP bloat in `:core:*`, ultra-fast unit tests on JVM without Robolectric. (`:androidApp` optionally uses Play Services ML Kit for on-device screenshot OCR as of `v1.1.0`.)
- **Cons:**
  - Slightly steeper upfront discipline (must keep `android.*` out of `:core:*` and use `kotlinx.datetime` / `Ktor` instead of `java.time` / `Retrofit`).
  - SQLDelight `.sq` files have a minor learning curve (mitigated because schema is small: ~4 tables).

### Decision Matrix

| Criterion | Shape A (Android-first) | Shape B (KMP-ready Core + Thin Android Shell) |
|---|---|---|
| Single owner per state | Medium (logic often splits across UseCases/Workers/VMs) | **High** (enforced at module boundary) |
| Minimal caller knowledge | Medium (Retrofit/Room exceptions leak easily) | **High** (typed `FetchResult` sealed interface) |
| Android 9+ compatibility | Yes | **Yes** (`kotlinx.datetime` works on API 28 without desugaring headaches) |
| Reuse for iOS / macOS / iPad / Web | Low (rewrite networking + DB) | **High** (100% of core logic reused verbatim) |
| V1.0 complexity overhead | Low | **Low** (do *not* add iOS/Web Gradle targets in V1.0; keep modules JVM-pure) |
| Unit test speed | Fast | **Instant** (no Android SDK in `:core:*`) |

> **Chosen Shape:** **Shape B** — build the V1.0 Android app with **pure-Kotlin `:core:*` modules** (using `Ktor`, `kotlinx.serialization`, `kotlinx.datetime`, `SQLDelight`) and a **thin `:androidApp` shell** (Jetpack Compose, Material 3, WorkManager, Android Notifications, manual `AppContainer` DI). We explicitly **defer** configuring Kotlin Multiplatform Apple/JS Gradle targets until V1.1+, avoiding premature build-system pain while keeping zero `android.*` dependencies in core.

---

## 3. V1.0 Scope & Non-Goals

### In Scope (V1.0)
- Add a parcel by pasting a tracking link (or sharing from browser/SMS/email apps via Android Share Sheet).
- Auto-detect courier + tracking ID when supported; otherwise allow selecting courier or tracking manually.
- Optional user-supplied metadata: custom nickname (e.g. *"Mechanical Keyboard"*), destination city/country/postal code, manual expected date override.
- Fetch latest tracking status & events via **public APIs / structured public pages** (plus optional BYOK aggregator key in Settings).
- Occasional automatic refresh on **app open** (throttled by staleness TTL) + **periodic background sync** (WorkManager) + manual pull-to-refresh.
- Maintain **expected delivery date**, plus **earliest / latest possible date window** and **Early / On Track / Likely Late / Delayed** indicator with plain-language reasons.
- **3 main sections** (tabs):
  1. **In Transit** *(recommended rename of "being delivered" — alternatives: "On the Way", "Active", "En Route")*
  2. **Delivered**
  3. **Cancelled** *(includes cancelled orders and returned-to-sender/RTO with distinct badge)*
- **Android Notification** when an order is expected to be **delivered today** (or transitions to *Out for Delivery*), deduplicated to once per parcel per day, plus optional notification on status changes.
- Search, sort (soonest ETA first, recently updated, alphabetical), edit, mark delivered/cancelled manually, delete, export/import JSON backup (via Storage Access Framework).
- Light / Dark / Dynamic Color (Material You on Android 12+) themes.

### Explicit Non-Goals (V1.0)
- No user accounts, cloud sync, or developer-hosted backend server.
- No SMS/email inbox scraping (`READ_SMS`, Gmail OAuth).
- No live GPS tracking or interactive map view.
- No bypassing CAPTCHAs, login walls, or anti-bot protections.
- No paid third-party tracking subscription bundled into the app.
- No Apple/Web binaries shipped in V1.0 (architecture supports them; builds come later).

---

## 4. High-Level Design (HLD)

```mermaid
flowchart TD
    subgraph OS["Android OS (API 28+/29+)"]
        SHARE["Share Sheet / Deep Link"]
        WM["WorkManager (Sync & Daily Today-Check)"]
        NM["NotificationManager"]
        NET["ConnectivityManager"]
    end

    subgraph APP[":androidApp (Thin Android Shell)"]
        UI["Compose UI (3 Tabs + Detail + Add + Settings)"]
        VM["ViewModels (StateFlow UiState)"]
        WORK["ParcelSyncWorker & DailyDeliveryCheckWorker"]
        NOTIF["AndroidDeliveryNotifier"]
        DI["AppContainer (manual DI)"]
    end

    subgraph CORE["Pure Kotlin Core Modules (Zero android.* deps)"]
        REPO["ParcelRepository (Single Source of Truth)"]
        SYNC["SyncEngine (TTL, Dedup, Backoff, Diff)"]
        PARSER["TrackingLinkParser & CourierRegistry"]
        PROV["TrackingProvider SPI (Public API / JSON-LD / BYOK / Manual)"]
        ETA["EtaEstimator + Offline GeoCatalog"]
        DB[("SQLDelight Local SQLite DB")]
    end

    EXT["Public Courier APIs / Structured Pages"]

    SHARE --> UI
    UI --> VM
    VM --> REPO
    VM --> SYNC
    VM --> PARSER
    WM --> WORK
    WORK --> SYNC
    WORK --> REPO
    WORK --> NOTIF
    NOTIF --> NM
    NET --> WORK

    SYNC --> REPO
    SYNC --> PROV
    SYNC --> ETA
    PROV --> EXT
    REPO --> DB
    REPO --> ETA
    DI -.wires.-> VM
    DI -.wires.-> WORK
```

### Data Flow — Adding & Refreshing a Parcel
1. User pastes or shares a URL → `TrackingLinkParser.parse(rawInput)` returns `ParsedLink(canonicalUrl, detectedCourierId, trackingNumber, parseConfidence)`.
2. `ParcelRepository.addParcel(...)` persists a `Parcel` immediately with initial `ShipmentStage.AWAITING_UPDATE` (so the UI shows it instantaneously, even offline) and deduplicates on `(canonicalUrl)` or `(courierId, trackingNumber)`.
3. `SyncEngine.refreshParcel(id, trigger = USER_ADD)` checks provider capability & rate limits, calls the selected `TrackingProvider.fetch(request)`, maps the result into normalized `TrackingEvent`s + carrier ETA, runs `EtaEstimator.estimate(...)`, and commits atomically via `ParcelRepository.applySyncResult(...)`.
4. `DailyDeliveryCheckWorker` runs locally every morning (even offline!) and checks DB rows where `isDueToday && lastTodayNotifiedDate != today`. If any match, `AndroidDeliveryNotifier` posts a single grouped notification (or summary + per-parcel items).
5. `ParcelSyncWorker` runs periodically when connected (default: every 24h, configurable 1h/6h/12h/24h/Off) to refresh active `IN_TRANSIT` parcels only. Terminal parcels (`DELIVERED`, `CANCELLED`) are **never** polled again automatically.

### Three-Section Mapping Rule (Single Owner)

Every parcel has one canonical `ShipmentStage`, and one pure property maps it to its UI tab (`ParcelSection`):

```mermaid
stateDiagram-v2
    [*] --> AWAITING_UPDATE
    AWAITING_UPDATE --> LABEL_CREATED
    LABEL_CREATED --> IN_TRANSIT
    AWAITING_UPDATE --> IN_TRANSIT
    IN_TRANSIT --> OUT_FOR_DELIVERY
    IN_TRANSIT --> EXCEPTION
    IN_TRANSIT --> CUSTOMS_HOLD
    CUSTOMS_HOLD --> IN_TRANSIT
    EXCEPTION --> IN_TRANSIT
    EXCEPTION --> OUT_FOR_DELIVERY
    OUT_FOR_DELIVERY --> DELIVERY_ATTEMPT_FAILED
    DELIVERY_ATTEMPT_FAILED --> OUT_FOR_DELIVERY
    OUT_FOR_DELIVERY --> DELIVERED
    IN_TRANSIT --> DELIVERED
    AWAITING_UPDATE --> CANCELLED
    LABEL_CREATED --> CANCELLED
    IN_TRANSIT --> CANCELLED
    EXCEPTION --> RETURNED_TO_SENDER
    DELIVERY_ATTEMPT_FAILED --> RETURNED_TO_SENDER
    DELIVERED --> [*]
    CANCELLED --> [*]
    RETURNED_TO_SENDER --> [*]
```

| UI Section (`ParcelSection`) | Included `ShipmentStage` values | Auto-refreshed? |
|---|---|---|
| **In Transit** | `AWAITING_UPDATE`, `LABEL_CREATED`, `IN_TRANSIT`, `CUSTOMS_HOLD`, `OUT_FOR_DELIVERY`, `DELIVERY_ATTEMPT_FAILED`, `EXCEPTION` | Yes (per TTL) |
| **Delivered** | `DELIVERED` | No (user can manually re-check if disputed) |
| **Cancelled** | `CANCELLED`, `RETURNED_TO_SENDER` | No |

> **Why keep `RETURNED_TO_SENDER` in `Cancelled`?** Because V1.0 explicitly specifies **3 sections**. Keeping `ShipmentStage` granular while mapping cleanly to 3 `ParcelSection` buckets gives users both a clean 3-tab UI *and* accurate status badges ("Returned to Sender" vs "Cancelled").

---

## 5. Module Structure

```text
TrackMyParcel/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/libs.versions.toml
├── core/
│   ├── model/                 # Pure Kotlin: Parcel, TrackingEvent, EtaAssessment, Errors
│   ├── parser/                # Pure Kotlin: URL normalizer, courier matcher rules (JSON resource)
│   ├── provider/              # Pure Kotlin: TrackingProvider SPI, Ktor client, JSON-LD parser,
│   │                          #   public courier adapters, BYOK adapter interface, ManualOnly fallback
│   ├── eta/                   # Pure Kotlin: EtaEstimator, Haversine, bundled GeoCatalog (cities/regions)
│   └── data/                  # Pure Kotlin: SQLDelight schema, ParcelRepository, SyncEngine, BackupCodec
├── androidApp/                # Android shell (minSdk 29 or 28 — see Open Decisions)
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── res/xml/network_security_config.xml
│       ├── kotlin/dev/trackmyparcel/android/
│       │   ├── TrackMyParcelApp.kt
│       │   ├── di/AppContainer.kt
│       │   ├── worker/        # ParcelSyncWorker, DailyDeliveryCheckWorker, WorkScheduler
│       │   ├── notification/  # NotificationChannels, AndroidDeliveryNotifier
│       │   ├── share/         # ShareLinkActivity / intent parsing helper
│       │   ├── ui/
│       │   │   ├── theme/     # Material 3 Light/Dark/Dynamic theme
│       │   │   ├── nav/       # Navigation Compose routes
│       │   │   ├── home/      # 3-tab screen (In Transit / Delivered / Cancelled)
│       │   │   ├── add/       # Add / Edit parcel sheet or screen
│       │   │   ├── detail/    # Parcel detail, timeline, ETA breakdown card
│       │   │   └── settings/  # Sync interval, notification prefs, BYOK keys, backup/export
│       │   └── MainActivity.kt
└── docs/                      # (Optional) copy of this architecture plan & provider guide
```

---

## 6. Low-Level Design (LLD) — Core Types & Signatures

### 6.1 `:core:model`

```kotlin
package dev.trackmyparcel.core.model

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@JvmInline
@Serializable
value class ParcelId(val value: String)

@JvmInline
@Serializable
value class CourierId(val value: String) // e.g., "delhivery", "indiapost", "usps", "ups", "generic"

@Serializable
enum class ParcelSection { IN_TRANSIT, DELIVERED, CANCELLED }

@Serializable
enum class ShipmentStage {
    AWAITING_UPDATE,
    LABEL_CREATED,
    IN_TRANSIT,
    CUSTOMS_HOLD,
    OUT_FOR_DELIVERY,
    DELIVERY_ATTEMPT_FAILED,
    EXCEPTION,
    DELIVERED,
    CANCELLED,
    RETURNED_TO_SENDER;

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
enum class ProviderCapability {
    PUBLIC_API,        // Unauthenticated official/public JSON endpoint
    STRUCTURED_PAGE,   // Public HTML page with schema.org JSON-LD / meta tags
    BYOK_API,          // Works only if user configured their own API key
    MANUAL_ONLY        // Link stored + opened in browser; user updates status/ETA manually
}

@Serializable
data class GeoPlace(
    val label: String,           // e.g., "Pune, MH, IN"
    val countryCode: String?,    // ISO 3166-1 alpha-2, e.g., "IN"
    val regionCode: String?,     // e.g., "MH"
    val postalCode: String?,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Serializable
data class TrackingEvent(
    val id: String,              // Deterministic hash(parcelId, occurredAt, location, normalizedMessage)
    val occurredAt: Instant,
    val description: String,
    val location: GeoPlace?,
    val inferredStage: ShipmentStage?
)

@Serializable
enum class TimingStatus {
    ON_TRACK,
    LIKELY_EARLY,
    LIKELY_LATE,
    DELAYED,
    ARRIVING_TODAY,
    UNKNOWN
}

@Serializable
enum class EtaConfidence { HIGH, MEDIUM, LOW }

@Serializable
sealed interface EtaReason {
    @Serializable data class CarrierStated(val date: LocalDate) : EtaReason
    @Serializable data class UserOverride(val date: LocalDate) : EtaReason
    @Serializable data class OutForDelivery(val localDate: LocalDate) : EtaReason
    @Serializable data class DistanceEstimate(val kmRemaining: Int, val estimatedDays: IntRange) : EtaReason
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
    val expectedDate: LocalDate?,
    val earliestDate: LocalDate?,
    val latestDate: LocalDate?,
    val timingStatus: TimingStatus,
    val deltaDaysFromCarrier: DayRange?,   // e.g., -1..+1 relative to carrier ETA
    val confidence: EtaConfidence,
    val reasons: List<EtaReason>,
    val routeProgress: RouteProgress = RouteProgress()
)

@Serializable
data class SyncMetadata(
    val lastAttemptAt: Instant?,
    val lastSuccessAt: Instant?,
    val consecutiveFailures: Int = 0,
    val nextEligibleAt: Instant? = null,
    val lastError: SyncError? = null,
    val lastNotifiedTodayDate: LocalDate? = null,
    val lastNotifiedStage: ShipmentStage? = null
)

@Serializable
sealed interface SyncError {
    @Serializable data object Offline : SyncError
    @Serializable data class RateLimited(val retryAfterSeconds: Long?) : SyncError
    @Serializable data class RequiresUserAuthOrCaptcha(val trackingUrl: String) : SyncError
    @Serializable data class MissingApiKey(val providerId: String) : SyncError
    @Serializable data object NotFound : SyncError
    @Serializable data object UnsupportedFormat : SyncError
    @Serializable data class HttpFailure(val code: Int, val message: String?) : SyncError
    @Serializable data class Unknown(val message: String) : SyncError
}

@Serializable
data class Parcel(
    val id: ParcelId,
    val title: String,
    val trackingUrl: String,
    val canonicalUrl: String,
    val courierId: CourierId,
    val trackingNumber: String?,
    val capability: ProviderCapability,
    val stage: ShipmentStage,
    val currentLocation: GeoPlace?,
    val origin: GeoPlace?,
    val destination: GeoPlace?,
    val carrierExpectedDate: LocalDate?,
    val userExpectedDateOverride: LocalDate?,
    val actualDeliveredDate: LocalDate?,
    val events: List<TrackingEvent>,
    val eta: EtaAssessment,
    val sync: SyncMetadata,
    val notes: String?,
    val createdAt: Instant,
    val updatedAt: Instant
)
```

### 6.2 `:core:parser`

```kotlin
package dev.trackmyparcel.core.parser

data class ParsedLink(
    val rawInput: String,
    val canonicalUrl: String?,     // null if user pasted bare tracking number
    val courierId: CourierId,
    val trackingNumber: String?,
    val suggestedTitle: String?,
    val confidence: Float          // 0.0..1.0
)

interface TrackingLinkParser {
    /** Accepts a full URL, pasted share message containing a URL, or bare tracking ID. */
    fun parse(rawInput: String): ParsedLink
}
```

**Normalization rules (single place):**
- Extract first `http(s)://` URL if user shares a multi-line message (e.g. *"Your order is shipped! Track here: https://..."*).
- Upgrade `http://` → `https://` for known HTTPS hosts; reject non-HTTP schemes (`javascript:`, `intent:`, `file:`).
- Strip volatile query parameters (`utm_*`, `fbclid`, `gclid`, `ref`, `mc_eid`) while preserving tracking parameters (`trackingNumber`, `id`, `awb`, `code`, `order`).
- Rule definitions live in a declarative JSON asset (`courier_rules.json`) so open-source contributors can add a courier **without writing Kotlin code** when it's just URL/ID matching!

### 6.3 `:core:provider`

```kotlin
package dev.trackmyparcel.core.provider

data class FetchRequest(
    val parcelId: ParcelId,
    val courierId: CourierId,
    val canonicalUrl: String?,
    val trackingNumber: String?,
    val destinationHint: GeoPlace?,
    val etag: String? = null
)

data class ProviderSnapshot(
    val stage: ShipmentStage,
    val events: List<TrackingEvent>,
    val carrierExpectedDate: LocalDate?,
    val currentLocation: GeoPlace?,
    val origin: GeoPlace?,
    val destination: GeoPlace?,
    val actualDeliveredDate: LocalDate?,
    val etag: String? = null,
    val suggestedTitle: String? = null
)

sealed interface FetchResult {
    data class Updated(val snapshot: ProviderSnapshot) : FetchResult
    data object NotModified : FetchResult // HTTP 304
    data class Failed(val error: SyncError) : FetchResult
}

interface TrackingProvider {
    val id: String
    val supportedCouriers: Set<CourierId>
    val capability: ProviderCapability
    fun canHandle(request: FetchRequest): Boolean
    suspend fun fetch(request: FetchRequest): FetchResult
}
```

**Provider Registry & Resolution Order (one way to resolve):**
1. Exact match `PUBLIC_API` provider for `courierId`
2. Configured `BYOK_API` aggregator (only if user entered an API key in Settings — stored encrypted)
3. `STRUCTURED_PAGE` provider (only fetches HTTPS page, parses `<script type="application/ld+json">` `ParcelDelivery` / `Order` schema and OpenGraph tags — stops immediately with `RequiresUserAuthOrCaptcha` if HTTP 401/403 or login/CAPTCHA wall detected!)
4. `MANUAL_ONLY` fallback (never errors; preserves link for 1-tap browser open and manual ETA/status editing)

> **Honesty & Open-Source Note:** Major marketplaces (Amazon, Flipkart, etc.) generally lock live tracking behind authenticated sessions. Documenting this clearly in the UI (*"This carrier requires browser sign-in — tap Open Link or enter an expected date"*) prevents broken promises and respects anti-bot rules.

### 6.4 `:core:eta`

```kotlin
package dev.trackmyparcel.core.eta

interface GeoCatalog {
    fun resolve(place: GeoPlace): GeoPlace // fills lat/lon from bundled offline dataset if missing
    fun distanceKm(from: GeoPlace, to: GeoPlace): Int? // Haversine great-circle distance
}

class EtaEstimator(private val geoCatalog: GeoCatalog) {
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
        origin: GeoPlace? = null
    ): EtaAssessment
}
```

**Deterministic Rules inside `EtaEstimator`:**
1. **Terminal states** (`DELIVERED`, `CANCELLED`, `RETURNED_TO_SENDER`): return `expectedDate = actualDeliveredDate ?: effectiveDate`, `timingStatus = ON_TRACK` (or `UNKNOWN`). Actual delivery performance badge (`X days early` / `On time` / `X days late`) is computed by comparing `actualDeliveredDate` vs `carrierExpectedDate`.
2. **Base expected date**: `userExpectedDateOverride ?: carrierExpectedDate ?: distanceBaselineDate`.
3. **Out for delivery**: `expectedDate = today`, `earliest = today`, `latest = today`, `timingStatus = ARRIVING_TODAY`, `confidence = HIGH`.
4. **Due today**: if `!isTerminal && expectedDate == today`, `timingStatus = ARRIVING_TODAY`.
5. **Distance + velocity adjustment** (when both `currentLocation` and `destination` resolve in `GeoCatalog`):
   - Domestic road heuristic: ~450 km/day average, ~650 km/day fast bound, ~300 km/day slow bound.
   - If `distanceKm < 150` and `stage == IN_TRANSIT` and `baseExpectedDate >= today + 2 days` → flag `LIKELY_EARLY` (`earliest = today + 1`, reason: `CloseToDestination`).
   - If `distanceKm > 800` and `baseExpectedDate == today + 1` (and no air-hub scan keyword) → flag `LIKELY_LATE` (`latest = today + 3`, reason: `DistanceEstimate`).
   - If `origin/current.countryCode != destination.countryCode` → add customs buffer (+2 to +5 days) and reason `InternationalCustoms`.
6. **Staleness & exceptions**:
   - `now - latestEvent.occurredAt > 48h` (in transit) → widen `latestDate` by +1..2 days, add `StaleTracking`, downgrade confidence.
   - `stage == EXCEPTION` or `DELIVERY_ATTEMPT_FAILED` or `CUSTOMS_HOLD` → `timingStatus = LIKELY_LATE` (or `DELAYED` if overdue).
   - `today > baseExpectedDate` and not delivered → `timingStatus = DELAYED`, reason `PassedExpectedDate`.
7. **Weekend buffer**: if computed transit spans Sunday (or regional non-delivery day), widen `latestDate` by +1 day with `WeekendBuffer`.
8. **Route progress (`RouteProgress`)**: single owner for the source → current → destination flow bar (defaulting `origin` to the earliest event's location when carrier origin is absent, and shortening labels to the city name):
   - **Terminal:** `DELIVERED` → `1.0` (`distanceRemainingKm = 0`); `CANCELLED` / `RETURNED_TO_SENDER` → `0.0`.
   - **Distance-based:** when `origin`, `currentLocation`, and `destination` resolve in `GeoCatalog` and `totalKm > 20`, `fraction = ((totalKm - remainingKm) / totalKm).coerceIn(0.12f, 0.92f)`, `isDistanceBased = true`.
   - **Stage-based fallback:** `AWAITING_UPDATE` `0.05`, `LABEL_CREATED` `0.14`, `IN_TRANSIT` `0.50`, `CUSTOMS_HOLD` `0.62`, `EXCEPTION` `0.68`, `DELIVERY_ATTEMPT_FAILED` `0.85`, `OUT_FOR_DELIVERY` `0.90`.

### 6.5 `:core:data` — SQLDelight Schema & Core Interfaces

```sql
CREATE TABLE parcels (
    id TEXT PRIMARY KEY NOT NULL,
    title TEXT NOT NULL,
    tracking_url TEXT NOT NULL,
    canonical_url TEXT,
    courier_id TEXT NOT NULL,
    tracking_number TEXT,
    capability TEXT NOT NULL,
    stage TEXT NOT NULL,
    origin_json TEXT,
    current_location_json TEXT,
    destination_json TEXT,
    carrier_expected_date TEXT,           -- ISO-8601 YYYY-MM-DD
    user_expected_date_override TEXT,
    actual_delivered_date TEXT,
    notes TEXT,
    etag TEXT,
    last_attempt_at INTEGER,              -- epoch millis
    last_success_at INTEGER,
    consecutive_failures INTEGER NOT NULL DEFAULT 0,
    next_eligible_at INTEGER,
    last_error_json TEXT,
    last_notified_today_date TEXT,        -- prevents duplicate "today" alerts
    last_notified_stage TEXT,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE UNIQUE INDEX idx_parcels_canonical_url
    ON parcels(canonical_url) WHERE canonical_url IS NOT NULL;
CREATE UNIQUE INDEX idx_parcels_courier_tracking
    ON parcels(courier_id, tracking_number) WHERE tracking_number IS NOT NULL;
CREATE INDEX idx_parcels_stage ON parcels(stage);

CREATE TABLE tracking_events (
    id TEXT PRIMARY KEY NOT NULL,
    parcel_id TEXT NOT NULL REFERENCES parcels(id) ON DELETE CASCADE,
    occurred_at INTEGER NOT NULL,
    description TEXT NOT NULL,
    location_json TEXT,
    inferred_stage TEXT
);

CREATE INDEX idx_events_parcel_time ON tracking_events(parcel_id, occurred_at DESC);

CREATE TABLE host_rate_limits (
    host TEXT PRIMARY KEY NOT NULL,
    next_allowed_at INTEGER NOT NULL,
    consecutive_429 INTEGER NOT NULL DEFAULT 0
);
```

```kotlin
interface ParcelRepository {
    fun observeAll(): Flow<List<Parcel>>
    fun observeBySection(section: ParcelSection): Flow<List<Parcel>>
    fun observeById(id: ParcelId): Flow<Parcel?>
    suspend fun getDeliveringTodayCandidates(today: LocalDate): List<Parcel>
    suspend fun addOrGetExisting(draft: NewParcelDraft): AddResult
    suspend fun updateUserFields(id: ParcelId, update: UserParcelUpdate)
    suspend fun markStageManually(id: ParcelId, stage: ShipmentStage, deliveredDate: LocalDate? = null)
    suspend fun applySyncResult(id: ParcelId, result: FetchResult, now: Instant)
    suspend fun markTodayNotified(ids: List<ParcelId>, date: LocalDate)
    suspend fun delete(id: ParcelId)
    suspend fun exportJson(): String
    suspend fun importJson(json: String): ImportSummary
}

interface SyncEngine {
    /** Called on app open (respects staleness TTL) or pull-to-refresh (bypassTtl = true). */
    suspend fun refreshActiveParcels(trigger: SyncTrigger): SyncBatchReport
    suspend fun refreshParcel(id: ParcelId, trigger: SyncTrigger): FetchResult
}

enum class SyncTrigger(val bypassTtl: Boolean) {
    APP_OPEN(false),
    BACKGROUND_PERIODIC(false),
    USER_PULL(true),
    USER_ADD(true),
    DETAIL_OPEN(false)
}
```

**Throttling & Backoff Policy (single owner: `SyncEngine`):**
- On `APP_OPEN`: only fetch active parcels where `now - lastAttemptAt > 6 hours` (configurable) and `now >= nextEligibleAt`.
- On `DETAIL_OPEN`: only fetch if `now - lastAttemptAt > 15 minutes`.
- On `USER_PULL`: bypass TTL, still respect per-host `429 Retry-After` safety floor (e.g., 30s).
- Exponential backoff on repeated failures: `15m → 1h → 4h → 12h → 24h cap`.
- Max concurrency: `3` simultaneous network requests, 1 per host at a time.

---

## 7. Notifications Strategy (Android 9+)

| Notification Channel | Channel ID | Default Importance | Purpose |
|---|---|---|---|
| **Delivering Today** | `delivering_today` | `IMPORTANCE_HIGH` | Daily alert when `OUT_FOR_DELIVERY` or `effectiveExpectedDate == today`. Grouped summary if 2+ parcels. |
| **Delivery Updates** *(opt-in toggle)* | `delivery_updates` | `IMPORTANCE_DEFAULT` | Stage changes (e.g., *Shipped*, *Delayed*, *Delivered*, *Cancelled*). |

**How "delivered today" fires reliably without `SCHEDULE_EXACT_ALARM`:**
1. On app start (and on boot via WorkManager auto-reschedule), `WorkScheduler` enqueues a **DailyDeliveryCheckWorker** targeted at the user's preferred morning window (default `08:30` local time, flex window `±30 min`) using `ExistingWorkPolicy.KEEP`.
2. When it runs, it reads **local DB only** (works offline!):
   - Finds all `IN_TRANSIT` parcels where `eta.timingStatus == ARRIVING_TODAY` or `eta.expectedDate == today`.
   - Filters out any parcel where `sync.lastNotifiedTodayDate == today`.
   - Posts notification(s) with deep-link `PendingIntent` to `ParcelDetail` (and "Mark Delivered" action button!).
   - Calls `repository.markTodayNotified(ids, today)`.
   - Re-enqueues next day's morning run.
3. Also, whenever `SyncEngine` finishes refreshing a parcel during the day and it *newly* becomes `OUT_FOR_DELIVERY` (and wasn't notified today), it triggers the same notifier check immediately!

---

## 8. Android Device Permissions Matrix

| Permission | Type | API Level | Why Needed | When Requested |
|---|---|---|---|---|
| `android.permission.INTERNET` | Normal | All (28+) | Fetch public tracking APIs / structured pages | Install-time (automatic) |
| `android.permission.ACCESS_NETWORK_STATE` | Normal | All (28+) | Skip sync when offline; avoid wasted retries | Install-time (automatic) |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Normal | All (28+) | Auto-merged by WorkManager so scheduled syncs & morning alerts survive reboot | Install-time (automatic) |
| `android.permission.POST_NOTIFICATIONS` | **Runtime (Dangerous)** | **Android 13+ (API 33+)** | Post "Delivering today" and status update notifications | **Contextual only**: shown after user adds their first parcel OR taps "Enable notifications" in Settings (with rationale sheet first; app works 100% if denied) |

### Permissions Explicitly **NOT** Requested
- `READ_SMS` / `RECEIVE_SMS` — privacy invasive & restricted.
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` — destination is text + offline gazetteer.
- `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM` — unnecessary for morning delivery window; WorkManager is battery-friendly.
- `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` — backup/restore uses Storage Access Framework (`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`).
- `CAMERA` — deferred until optional barcode/QR scanning in a later release.
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — respect OS Doze.
- `QUERY_ALL_PACKAGES` — unnecessary; browser links use standard `ACTION_VIEW`.

### Security & Hardening Details
- `res/xml/network_security_config.xml`: `cleartextTrafficPermitted="false"` globally (HTTPS only).
- **BYOK API Keys** (optional, in Settings): encrypted via Android Keystore / Tink AES-256-GCM (avoid deprecated `EncryptedSharedPreferences`).
- **Backup (`android:allowBackup`)**: exclude encrypted key prefs from auto-backup; use explicit user-triggered JSON export/import.
- **Share Sheet validation**: sanitize incoming `ACTION_SEND` text length (e.g., max 4 KB) before regex matching to prevent ReDoS/memory abuse.
- **Web opening**: use Custom Tabs or `ACTION_VIEW` with `https://` scheme validation only.

---

## 9. UI / UX Design (V1.0 Phone)

### Navigation Map
```mermaid
flowchart LR
    HOME["HomeScreen (3 Tabs)"] --> T1["In Transit"]
    HOME --> T2["Delivered"]
    HOME --> T3["Cancelled"]
    HOME --> ADD["Add / Share Parcel Sheet"]
    HOME --> SETTINGS["Settings Screen"]
    T1 --> DETAIL["Parcel Detail Screen"]
    T2 --> DETAIL
    T3 --> DETAIL
    DETAIL --> EDIT["Edit Parcel / Override ETA"]
```

### Key Screens
1. **Home Screen (3 Tabs + Search + Sort)**
   - Top app bar: *"TrackMyParcel"*, Search icon, Settings icon. Subtle thin progress bar during background/app-open refresh.
   - 3 tabs with counts: **In Transit (4)** · **Delivered (12)** · **Cancelled (1)**.
   - Pull-to-refresh on *In Transit*.
   - Floating Action Button (`+`): opens **Add Parcel Sheet**.
   - **Parcel Card** (scannable in 1 second):
     - Title (or detected courier + short tracking ID) & courier chip.
     - Status badge: *Arriving Today* (accent), *Likely Early*, *On Track*, *Likely Late*, *Delayed*, *Out for Delivery*.
     - Expected date **bold** + secondary window line (e.g., `Est. Dec 29  (Dec 28 – Dec 31)`).
     - **Route Flow Bar (`ParcelRouteFlowBar`):** horizontal source → current location → destination progress line (solid completed track, dashed remaining track, halo marker at live position, filled endpoint dot on delivery, `origin` / `current · ~km left` / `destination` labels, TalkBack semantics). Reads precomputed `parcel.eta.routeProgress` directly (no progress math in UI).
     - Latest scan line: `Updated 3h ago`.
     - Sync health chip only when actionable (e.g., *Manual tracking*, *Login required — open link*, *Offline*).
   - Empty states explain Share Sheet shortcut (*"Share any tracking link straight to TrackMyParcel"*).
2. **Add / Edit Parcel Sheet**
   - Link / Tracking ID input (with smart "Paste" button & live auto-detection chip showing detected courier + extracted ID).
   - Optional fields collapsed under "Details": Title, Destination (city/pincode/country autocomplete from offline `GeoCatalog`), Expected Date override, Notes.
   - Clear capability banner if courier is `MANUAL_ONLY` (*"We'll keep this link handy and track your expected dates locally"*).
3. **Parcel Detail Screen**
   - Hero ETA summary card: `Expected Date`, `Early/Late range bar` (visual horizontal range from earliest → expected → latest), confidence pill (`High / Medium / Low`), the shared **`ParcelRouteFlowBar`** (source → current → destination), and expandable **"Why this estimate?"** list generated from `EtaReason`.
   - Primary actions: **Refresh**, **Open Tracking Link**, **Mark Delivered**, **Cancel / Return** (or Restore if mistakenly moved).
   - Vertical tracking event timeline (newest first) with relative + absolute timestamps and locations.
   - Footer metadata: last fetched timestamp, canonical link (copyable), delete action.
4. **Settings Screen**
   - Background sync interval (`Off` / `1h` / `6h` / `12h` / `24h` default).
   - Notifications: *Delivering today* toggle + preferred morning time picker, *Status updates* toggle, live permission status banner (if denied on Android 13+).
   - Providers & API Keys: list of supported couriers + optional BYOK API keys section.
   - Data & Privacy: Export JSON, Import JSON, Clear All Data.
   - About: MIT license, version, GitHub repo link, "No telemetry / local-only" statement.

### Design Token, Dark Mode, Version Adaptation & Motion Direction
- **Android 14+ (`minSdk = 34`) Material 3 Expressive-inspired UI:** native Material You dynamic color (default ON, toggleable in Settings), curated bold fallback Light/Dark palettes (`Theme.kt`), `ExpressiveShapes` (12–28dp rounded tokens), `ExpressiveTypography`, night splash theme (`res/values-night/themes.xml`), and `ThemeMode` (`System` / `Light` / `Dark`) dynamically updating `enableEdgeToEdge` bar contrast.
- **Lively Shared Components (`CourierBadge.kt`, `ParcelRouteFlowBar.kt`):**
  - `CourierAvatar` (per-courier vibrant gradient monogram squircles), `ExpressiveStatusPill` (leading semantic icon + tinted pill).
  - `PillSegmentedTabs` (sliding elevated pill indicator with count badges synced with swipeable `HorizontalPager`), `SummaryPulsePill` live strip (`today`, `active`, `delayed/done`).
  - `ParcelRouteFlowBar` (thicker gradient track, **infinite pulsing radar halo** around live position marker, pill-badged checkpoint, TalkBack semantics).
  - Floating icon blob empty state with inline CTA, gradient hero status card on `ParcelDetailScreen`, grouped tonal `SettingsCard` sections with tinted circular icons and BYOK status dots.
- **Expressive Motion (`AppMotion` single owner):** spring press-bounce on cards (`DampingRatioMediumBouncy`), slide+fade+scale `NavHost` transitions, `animateItem()` list gliding, spring-animated route marker glide, `AnimatedVisibility` on search/forms/API tokens, `animateContentSize()`, and native Android 14+ predictive back (`android:enableOnBackInvokedCallback="true"`).

#### Material UI Capabilities Across Android Versions (Complexity Reference)

| Capability | Supported Android Versions | How It Works | Complexity |
|---|---|---|---|
| **Material 3 UI, Dark Mode, Typography, Shapes & Smooth Motion** | **All** (Android 10 through 16+) | Ships inside `androidx.compose.material3` — **not** tied to the OS version. | **Low** (implemented) |
| **Material You Dynamic Color** (matches user's wallpaper) | **Android 12+ (API 31+)** | Uses OS `dynamicLightColorScheme()` / `dynamicDarkColorScheme()`. Android 10–11 has no wallpaper palette API, so it falls back cleanly to our curated M3 Light/Dark palette. | **Low** (implemented) |
| **Predictive Back Gesture Animations** | **Android 13+/14+** | Opt-in manifest flag (`android:enableOnBackInvokedCallback="true"`). Older versions fall back to standard back transitions. | **Trivial** (implemented) |
| **Material 3 Expressive** (bouncier spring physics / expressive shapes) | **All** (via library update) | Ships in newer `material3` library versions rather than OS versions. Worth adopting once stable if bolder aesthetics are desired. | **Low–Medium** (future) |
| *Mimicking older Material 2 styling on Android 10/11* | Android 10–11 | Not recommended — doubles UI maintenance for an older look. Modern M3 + fallback palette is cleaner everywhere. | High (intentionally avoided) |

---

## 10. Error Handling, Edge Cases & Testing Plan

### Critical Edge Cases
- **Duplicate links**: pasting the same link with different UTM params resolves to the same `canonicalUrl` and highlights the existing parcel instead of creating a duplicate.
- **Timezone shifts**: events carry `Instant` (UTC); `expectedDate` is `LocalDate` in the user's current `TimeZone` (for "today" comparison).
- **Clock changes / DST / reboot**: `WorkManager` handles reboot; `DailyDeliveryCheckWorker` re-computes delay using `Clock.System.now().toLocalDateTime(tz)`.
- **Broken/changed public API HTML**: isolated inside the specific `TrackingProvider`; never crashes app or corrupts existing cached events (existing data stays visible with stale-age badge).
- **Offline first launch / airplane mode**: parcels can be added, edited, viewed, and trigger morning notifications with zero connectivity.
- **Corrupted JSON import**: validate schema version before transaction; atomic all-or-nothing import with summary dialog.

### Testing Strategy
- **Unit tests (JVM — fast, in `:core:*`)**:
  - `:core:parser` — golden URL corpus (valid, UTM-polluted, share-sheet prose, bare tracking IDs, malformed/non-HTTPS).
  - `:core:eta` — table-driven tests for early/late/on-track/today/customs/stale/exception/weekend/override/terminal scenarios using fixed `Clock`.
  - `:core:provider` — Ktor `MockEngine` tests using recorded fixture JSON/HTML responses (success, 304, 404, 429 with `Retry-After`, 403/CAPTCHA page, malformed JSON).
  - `:core:data` — SQLDelight in-memory JDBC driver tests for deduplication, section mapping, atomic sync commit, notification dedup, backup round-trip, and schema migrations.
- **Android instrumented / Compose tests (`:androidApp`)**:
  - Tab switching across the 3 sections, Share Intent handling, WorkManager `TestListenableWorkerBuilder` for `DailyDeliveryCheckWorker`, Android 13+ notification permission flow.

---

## 11. V1.0 Implementation Milestones

1. **Milestone 1 — Core Skeleton:** Gradle setup (`libs.versions.toml`), `:core:model`, `:core:parser` with initial courier rules + unit tests.
2. **Milestone 2 — Local Storage & ETA Engine:** `:core:eta` with bundled offline `GeoCatalog` + `:core:data` SQLDelight schema, `ParcelRepository`, backup codec + unit tests.
3. **Milestone 3 — Provider Layer & Sync Engine:** `:core:provider` (Ktor, `StructuredPageProvider`, first 2–3 public courier adapters, `ManualOnlyProvider`) + `SyncEngine` with TTL/backoff.
4. **Milestone 4 — Android Shell & Core UI:** `:androidApp` Material 3 theme, 3-tab Home screen, Add/Edit sheet, Share Sheet receiver, Detail screen with ETA range visual.
5. **Milestone 5 — Background Sync, Notifications & Polish:** `ParcelSyncWorker`, `DailyDeliveryCheckWorker`, notification channels + permission rationale, Settings screen, accessibility pass, signed release APK/AAB & F-Droid metadata.

---

## 12. Future Scope — Multi-Platform Roadmap

Because Shape B isolates **100% of business logic** (`model`, `parser`, `provider`, `eta`, `data`) in pure Kotlin, expanding to every target device preserves a single source of truth:

```mermaid
flowchart LR
    CORE["Shared KMP Core (model, parser, provider, eta, data)"]
    CORE --> AND["Android Phone (V1.0)"]
    CORE --> TAB["Android Tablet & Foldables (V1.1)"]
    CORE --> IOS["iOS & iPadOS (V1.2)"]
    CORE --> MAC["macOS Desktop (V1.3)"]
    CORE --> WEB["Web App / PWA (V1.4)"]
```

| Target | Planned Version | UI Layer | Storage / HTTP Drivers | Platform-Specific Features |
|---|---|---|---|---|
| **Android Tablet & Foldables** | V1.1 | Jetpack Compose **Adaptive Layouts** (`ListDetailPaneScaffold` — parcels list left, timeline + ETA right) + `NavigationRail` | Same as V1.0 | Multi-window drag-and-drop links, home screen Glance widget showing "Arriving Today". |
| **iOS (iPhone)** | V1.2 | Compose Multiplatform UI *or* native SwiftUI consuming KMP XCFramework | SQLDelight `NativeSqliteDriver` + Ktor `Darwin` engine | Share Extension, `BGAppRefreshTask`, `UNUserNotificationCenter`, **Live Activities / Dynamic Island** for *Out for Delivery*. |
| **iPadOS** | V1.2 | Same as iOS with `NavigationSplitView` / adaptive two-pane layout | Same as iOS | Split View / Stage Manager drag-and-drop URLs, keyboard shortcuts (`⌘N`, `⌘R`, `⌘F`). |
| **macOS** | V1.3 | Compose Desktop (JVM) *or* native SwiftUI Mac app | SQLDelight `JdbcSqliteDriver` + Ktor `CIO`/`Darwin` | Menu bar extra showing today's deliveries, global quick-paste shortcut, system notifications. |
| **Web App (PWA)** | V1.4 | Kotlin/Wasm Compose Web *or* lightweight TS/React shell | SQLDelight Web Worker (OPFS/IndexedDB) + Ktor `JS`/`Wasm` | **Important constraint:** browsers enforce **CORS**, so Web App will need either an optional self-hosted lightweight stateless CORS proxy or browser extension to fetch courier pages directly. |

### Future Cross-Device Enhancements (Post-V1.0)
- **Optional E2EE Sync** (zero-knowledge user-controlled: WebDAV / Nextcloud / Syncthing-friendly JSON file sync or Git-friendly encrypted vault) — preserves open-source, no-vendor-lock-in ethos.
- **Barcode / QR Scanner** (optional Camera permission on-demand) to add shipments from printed labels.
- **Carrier Rule Auto-Updates** (opt-in fetch of signed `courier_rules.json` from GitHub Releases so broken regexes fix without app updates).
- **Holiday Calendar Integration** (country-specific public holidays in `EtaEstimator`).
- **Home Screen Widgets** *(implemented for Android in `v1.1.0` via `ParcelWidgetProvider` with `RemoteViews.RemoteCollectionItems` — scrollable active parcels list with quick `+` add shortcut)*.
- **CSV / Archive Analytics** (average carrier speed, % early vs late per courier).

---

## 13. Approved Decisions (Locked)

1. **`minSdk`:** `34` (Android 14+ — guarantees native Material You Dynamic Color, Predictive Back, modern edge-to-edge, and runtime notification permissions on every device).
2. **Renamed "being delivered" tab:** **In Transit**.
3. **Courier adapters for V1.0:**
   - **Shiprocket** (`ShiprocketProvider`, BYOK Bearer token via `GET https://apiv2.shiprocket.in/v1/external/courier/track/awb/{awb}`)
   - **Delhivery** (`DelhiveryProvider`, BYOK `Token` via `GET https://track.delhivery.com/api/v1/packages/json/?waybill={awb}`)
   - **UPS** (`UpsProvider`, BYOK OAuth Bearer via `GET https://onlinetools.ups.com/api/track/v1/details/{number}`)
   - **USPS** (`UspsProvider`, BYOK OAuth Bearer via `GET https://apis.usps.com/tracking/v3/tracking/{number}?expand=DETAIL`)
   - **Blue Dart** (`BlueDartProvider`, BYOK `jwt|loginId|licenceKey` via `GET https://apigateway.bluedart.com/in/transportation/tracking/v1/shipment`)
   - **India Post:** official CEPT REST APIs require corporate HDMS onboarding (no public self-service API); cleanly handled via URL/ID auto-detection + `StructuredPageProvider` / `ManualOnlyProvider` fallback.
4. **Package ID & Application Name:** `dev.trackmyparcel.android` (**TrackMyParcel**).
5. **Repo docs:** Saved in `docs/ARCHITECTURE.md`.
6. **Parcel Card route flow:** Added `RouteProgress` (owned by `EtaEstimator`, distance-based when origin/current/destination resolve, stage-based fallback otherwise) rendered via reusable `ParcelRouteFlowBar` on both `ParcelCard` and `ParcelDetailScreen`.

---

## 14. Open Items (Android App — Post-V1.1.0 Status)

### Completed (v1.1.0 on `main`)
1. **Smooth navigation to Home on parcel removal (`Fixed`):** Removed the double-pop `DisposableEffect` bug in `ParcelDetailScreen`; tapping *Remove parcel* pops cleanly to `HomeScreen` once (caching the parcel snapshot during the exit transition) and shows a Snackbar **Undo** backed by `ParcelRepository.restore(...)`.
2. **Amazon, Tata 1mg & closed-ecosystem / self-delivery merchants (`Implemented`):**
   - Added 23 self-delivery / private-API merchants in `courier_rules.json` with `isClosedEcosystem = true` and keyword matching (Amazon India/Global, Tata 1mg, Flipkart, Myntra, Ajio, Nykaa, Meesho, PharmEasy, JioMart, FirstCry, Apple, Croma, Reliance Digital, BigBasket, Blinkit, Zepto, IKEA, Decathlon, Purplle, Lenskart, Zara, H&M, Shopify Shop).
   - Extended `DefaultTrackingLinkParser` to extract order/tracking IDs (e.g., `404-1234567-7654321`, `1MG...`, `order ID ...`), expected delivery dates (`30 Dec 2026`, `arriving today/tomorrow`, ISO dates), and inferred shipment stages directly from messy share-sheet text — even when no URL is included (zero `READ_SMS` permission, zero auth/CAPTCHA bypasses).
   - `ProviderRegistry` short-circuits closed-ecosystem merchants to `ManualOnlyProvider` so they never show false `Couldn't auto-fetch` errors.
   - `AddParcelSheet` shows an honest info note, auto-expands optional details, and pre-fills extracted dates; `HomeScreen` shows `In {Merchant} app`; `ParcelDetailScreen` and `FixTrackingScreen` show an indigo *Tracked in {Merchant} app* card with **Open page**, manual status update, and optional AWB switch (for upgrading to live tracking when handed off to a 3rd-party courier).
3. **Search coverage & deduplication (`Implemented`):** Consolidated search into `matchesParcelSearch(...)` covering `title`, `storeName`, `trackingNumber`, `courierId`, courier display name, `origin`, `currentLocation`, `destination`, and `notes`.
4. **Long Home card titles (`Implemented`):** Switched Home card headlines to `maxLines = 2` with `heightIn(min = 176.dp)`.
5. **Launcher label wrap (`Implemented`):** Changed `app_name` in `strings.xml` to `Track My Parcel` so it wraps cleanly on word boundaries.
6. **Code cleanup (`Implemented`):** Removed unused `CurvedHeroRouteCanvas` helper from `VisualComponents.kt`.
7. **Opt-in WebView browser sync (`Implemented`):** Added sandboxed HTTPS-only `BrowserSyncDialog` with persistent `CookieManager` cookies, Back/Reload controls, and automatic page probing (`Read page` → `Apply`) for login-gated stores.
8. **On-device screenshot OCR (`Implemented`):** Added zero-permission Photo Picker + unbundled Play Services ML Kit Text Recognition (`ScreenshotTextExtractor`) in both Add and Edit sheets.
9. **Scrollable Home-Screen Widget (`Implemented`):** Added `ParcelWidgetProvider` displaying active parcels with tap-to-open and quick `+` add shortcut, refreshed across all parcel mutations in `MainViewModel` and `ParcelSyncWorker`.
10. **Redirect preservation & Add live-sync fix (`Fixed`):** Preserved `extractedOrderedDate` / `extractedStoreName` across HTTP redirects in `MainViewModel.resolveTrackingInput`, and ensured `addParcel` still triggers live sync when `orderedDate` is provided without a prefetched snapshot.
11. **Notification controls & action button (`Implemented`):** Added centralized offline-safe `NotificationDispatcher` wiring `notifyDelaysAndErrors` and `notifyDelivered` to the `DELIVERY_UPDATES` channel (deduplicated via `last_notified_stage`), added a **Daily check time** `TimePicker` bottom sheet in `SettingsScreen`, and added an inline **Mark delivered** action button backed by `NotificationActionReceiver` (`goAsync()`).
12. **Widget modernization & `goAsync()` threading (`Implemented`):** Replaced `runBlocking` + deprecated `RemoteViewsService` / `setRemoteAdapter(Int, Intent)` / `notifyAppWidgetViewDataChanged` with `goAsync()` + `Dispatchers.IO` and API 31+ `RemoteViews.RemoteCollectionItems` (capped at 25 items).
13. **Android JVM unit tests (`Implemented`):** Added JUnit 4 tests under `androidApp/src/test/` covering `Formatters`, `formatTimeLabel`, and `matchesParcelSearch`.

### Remaining (Requires User Input / Later Milestone)
- **Production release signing keystore:** Configure gitignored `keystore.properties` (or GitHub Actions secrets once quota resets) before distributing publicly.
- **Android instrumented / Compose tests:** Add `androidTest` coverage for UI flows, `WorkManager`, and notifications.
- **FOSS / de-Googled build option:** Gate `play-services-mlkit-text-recognition` into a separate flavor or document it if pursuing F-Droid distribution.
- **Optional future extraction path:** Manual `.eml` order-confirmation import.
