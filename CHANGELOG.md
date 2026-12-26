# Changelog

All notable changes to **TrackMyParcel** from initial commit to `v1.0.0` are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-26

First complete open-source, local-first Android release (`dev.trackmyparcel.android`, Android 14+ / API 34+).

### Added

#### Core Architecture & Data Layer
- **Multi-module KMP-ready architecture:** pure-Kotlin `:core:model`, `:core:parser`, `:core:eta`, `:core:provider`, and `:core:data` modules with a thin `:androidApp` Compose shell (`8603164`, `de9b4a5`).
- **Domain model & state machine:** `Parcel`, `RouteProgress`, `DayRange`, `EtaAssessment`, `ShipmentStage` → 3 sections (**In Transit**, **Delivered**, **Cancelled**), and deterministic FNV-1a event IDs (`de9b4a5`).
- **SQLDelight local database (`trackmyparcel.db`, schema `v3`):**
  - `parcels`, `tracking_events`, and `host_rate_limits` tables with deduplication by canonical URL and `(courier_id, tracking_number)`.
  - `SyncEngine` with per-trigger TTLs, concurrency limit, exponential backoff, and per-host rate limiting.
  - JSON backup export & import via Android Storage Access Framework (no storage permissions).
  - Schema migration `1.sqm`: added `store_name` column (`5eed9cc`).
  - Schema migration `2.sqm`: added `ordered_date` column (`be1674f`).
- **Deterministic ETA & route progress:** `EtaEstimator` + offline `GeoCatalog` (`cities.json`) calculating earliest/latest arrival window, early/late/on-track/today/delayed status, weekend/customs/staleness buffers, and `RouteProgress` without location permissions (`de9b4a5`).

#### Tracking Parser & Providers
- **Declarative link & ID parser (`courier_rules.json`):** recognizes 13 couriers/marketplaces (Delhivery, Shiprocket, India Post, Blue Dart, Ekart, DTDC, USPS, UPS, FedEx, DHL, Amazon, Flipkart, Shopify Shop), strips tracking query params (`utm_*`, `fbclid`, `gclid`, etc.), and builds canonical URLs (`de9b4a5`).
- **Courier URL templates & link-first persistence:** bare IDs now generate `suggestedTrackingUrl` and promote verified HTTPS URLs into `tracking_url`/`canonical_url` on sync so both ID and link are always stored (`03b40dc`).
- **Provider SPI & live adapters (`e6f3520`, `a0b6734`, `f439313`):**
  - `ShiprocketPublicPageProvider` — unauthenticated live tracking via server-rendered `var apidata` (covers Shiprocket links and bare Delhivery AWBs shipped via Shiprocket), extracting `company.name`, `order.order_date`, route, ETA, stage, and scan events.
  - `StructuredPageProvider` — schema.org `ParcelDelivery` JSON-LD parser for HTTPS pages.
  - 5 optional **BYOK API** adapters (Keystore AES-GCM encrypted locally): **Shiprocket**, **Delhivery**, **Blue Dart**, **UPS**, and **USPS**, sharing a common HTTP error mapper.
  - `ManualOnlyProvider` fallback (never bypasses CAPTCHAs or login walls).

#### Android UI, Motion & Assets
- **Home screen:** dark obsidian-indigo palette, drifting ambient glow blob, bouncy white-pill segmented tabs (**In Transit**, **Delivered**, **Cancelled**), staggered entrance animations, fixed `176.dp` gradient cards, shortened hub pills (e.g., `In Nagpur`), flowing dashed route track with truck anchored truthfully at real progress, frosted empty-state card, floating Search pill, and glowing `+` FAB (`5cd46c8`, `c0aa5df`, `42d46a4`, `31f41d5`, `f439313`).
- **Product & Order info on cards:** shared `Formatters.parcelHeadline` displaying `Product Name - Company Name`, absolute ETA formatting (`Today` / `Tomorrow` / `28 Dec`), and `Ordered 25 Dec` caption on both Home and Detail hero cards (`5eed9cc`, `fbbdf32`, `9c3f6fc`).
- **Add parcel sheet:** glowing gradient-bordered input with `Paste` pill, live courier detection banner with logo badge, optional name/destination/ETA override, and city autocomplete (`5cd46c8`, `c0aa5df`).
- **Live tracking detail screen:** gradient hero card, `Tracking ID` card with `Copy`/`Copied` feedback, conditional amber `Resolve` banner (shown only on fetch failure), vertical `Journey` milestone stepper (`Order placed` → carrier scans → `Out for delivery` → `Expected 28 Dec (27 Dec – 29 Dec)`), and `Remove` confirmation bottom sheet with `Undo` (`138593a`, `9e550d4`, `1332aa5`, `be1674f`).
- **Fix tracking screen:** edit tracking ID/link & retry fetch, open courier page, or manually set shipment status (`c0aa5df`).
- **Settings screen:** grouped dark cards for auto-refresh interval, notifications, default destination, `ThemeMode` (System/Light/Dark), Material You dynamic color toggle, expandable BYOK API keys (5 couriers), clear delivered, backup/restore, and About (`dddf3fc`, `c0aa5df`).
- **Courier logos:** 12 bundled PNG logos in `assets/courier_logos/` with a local-first memory → disk → asset → fetch-once cache (`CourierLogoStore`) (`8db3960`).
- **Background work & notifications:** `ParcelSyncWorker` + offline-capable `DailyDeliveryCheckWorker` for arriving-today notifications and status transitions (`5cd46c8`).
- **Android Share Sheet integration:** receive `ACTION_SEND` `text/plain` links directly into Add parcel (`5cd46c8`).
- **Custom icons:** adaptive launcher icon, Android 13+ monochrome themed icon, and 24dp notification small icon (`af0fec1`), later unified to match the in-app `#3B5BFF → #8B5CF6` `Inventory2` box logo (`6b2f095`).

#### Release Packaging & Documentation
- **R8 release build & in-repo archive:** added `kotlinx.serialization` / `core.provider` ProGuard keep rules, optional `keystore.properties` release signing (falling back to debug key when absent), minified `3.3 MB` APK archived at `releases/v1.0.0/TrackMyParcel-v1.0.0.apk` with `SHA256SUMS.txt` (`92a86a2`, `687b15d`).
- **Architecture & README:** `docs/ARCHITECTURE.md` (HLD/LLD, `RouteProgress`, Material UI cross-version capability matrix, multi-platform roadmap), updated `README.md`, `docs/assets/logo.svg`, and 5 current app screenshots (`b1fbda7`, `dfd3288`, `f43d23e`, `b9e96d2`).

### Changed
- **Minimum Android version:** raised `minSdk` from Android 10 (API 29) to **Android 14 (API 34)** alongside the expressive Material 3 UI redesign (`eca6da7`).
- **Route truck animation:** changed from oscillating back-and-forth to staying anchored truthfully at the parcel's real `route.fraction` while the dashed track flows forward, respecting reduced-motion settings (`31f41d5`).
- **ETA & Journey date display:** formatted dates as `28 Dec` (or `Today`/`Tomorrow`) and showed unambiguous absolute window ranges (`Expected 28 Dec (27 Dec – 29 Dec)`) instead of mixed relative/absolute text (`5eed9cc`, `1332aa5`).
- **Share action:** changed from sharing extra text or bare IDs to sharing only the tracking link (`parcel.canonicalUrl ?: parcel.trackingUrl`) (`fa66040`, `03b40dc`).

### Fixed
- **Notification deduplication:** fixed marking parcels as notified before `POST_NOTIFICATIONS` permission was granted; now triggers today's check immediately upon permission grant (`781bd18`).
- **UI insets & contrast:** fixed `SettingsScreen` scroll padding overlap (`781bd18`) and dark-mode text contrast inside grouped cards.
- **Shiprocket status mapping:** fixed `sr-status = 6` (`SHIPPED`) mapping to `IN_TRANSIT` rather than `DELIVERED` (`f439313`).
- **Placeholder title auto-upgrade:** prevented accidentally pasted dates or generic placeholder titles from sticking when `company.name`/`meta.title` is available, while preserving custom product names (`8b677f4`).
- **Release serialization safety:** kept `dev.trackmyparcel.core.provider.**` and `kotlinx.serialization` serializers/companions in R8/ProGuard (`92a86a2`).
- **Missing ordered date:** started fetching and persisting `order.order_date` separately from app `created_at`, surfaced on Home cards, Detail hero, and `Journey` (`be1674f`, `9c3f6fc`).

### History Milestones (0 → v1.0.0)
| Commit | Milestone |
|---|---|
| `e2dbc20` | Initial repository (`LICENSE`) |
| `8603164` | Gradle scaffold, wrapper, initial `README.md` & `ARCHITECTURE.md` |
| `de9b4a5` – `5cd46c8` | Core modules, provider SPI, Android shell, Compose UI, workers & notifications |
| `dddf3fc` – `dfd3288` | Dark/Light/Dynamic color theming, motion, initial icons, 5 BYOK adapters, notification fix |
| `eca6da7` – `8db3960` | Android 14+ redesign, all 5 screens, truthful flowing route bar, bundled courier logos |
| `f439313` – `03b40dc` | Live Shiprocket public tracking, full `Journey` stepper, `Product - Company`, `ordered_date`, link-first Share |
| `92a86a2` – `687b15d` | Minified `v1.0.0` release APK archived under `releases/v1.0.0/` + unified app icons |
| `f43d23e` – `b9e96d2` | Complete `README.md`, SVG logo, and live screenshots |

[1.0.0]: https://github.com/SwarajJalkote/TrackMyParcel/releases/tag/v1.0.0
