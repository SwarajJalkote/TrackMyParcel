# Changelog

All notable changes to **TrackMyParcel** are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.1.0] - 2026-12-27

Major UX and merchant-compatibility update (`versionCode = 2`).

### Added
- **Notification controls & inline `Mark delivered` action:** Added centralized offline-safe `NotificationDispatcher` wiring `notifyDelaysAndErrors` and `notifyDelivered` to the `DELIVERY_UPDATES` channel (deduplicated via `last_notified_stage`), added a **Daily check time** `TimePicker` bottom sheet in Settings (respecting 12/24h format), and added an inline **Mark delivered** action button on single-parcel delivering-today notifications backed by `NotificationActionReceiver` (`70cdce3`).
- **Android JVM unit tests:** Added JUnit 4 unit tests under `androidApp/src/test/` covering `Formatters`, `formatTimeLabel`, and `matchesParcelSearch` (`3113014`).
- **On-device screenshot OCR (`Scan screenshot`):** Added zero-permission Android Photo Picker (`PickVisualMedia`) + unbundled Google Play Services ML Kit Text Recognition (`19.0.1`) in both **Add parcel** and **Edit parcel** sheets. Extracts courier, tracking/order ID, link, stage, expected date, and ordered date locally on-device by reusing `DefaultTrackingLinkParser.parse(...)` with no cloud upload or storage permissions (`d2f56a4`).
- **Scrollable Home-Screen Widget:** Added a compact, scrollable Android app widget (`ParcelWidgetProvider` / `ParcelWidgetService`) matching the obsidian-indigo card design, displaying active parcels with tap-to-open and quick `+` add shortcut, refreshed automatically on sync (`f7528b0`).
- **Full delivery-company & status pickers (Create & Edit):** Added shared `DeliveryCompanySelector` (searchable list of all configured couriers/stores plus **"Other"** custom company input), `StagePillSelector` (`Ordered`, `In transit`, `Out for delivery`, `Delivered`, `Cancelled`), and Material 3 `DatePickerDialog` tiles for Expected & Ordered dates in both **Add parcel** and **Edit parcel** (`f7528b0`).
- **Editable tracking URL & ID + reactive route progress:** Extended `EditParcelBottomSheet` and `updateUserFields` to edit tracking URL, tracking/order ID, courier, status, and dates; updated `EtaEstimator.estimate(..., orderedDate)` so date-elapsed route progress reflects updated ordered dates and status changes immediately (`f7528b0`).
- **Live fetch on paste (Create flow):** `AddParcelSheet` now resolves redirects and runs provider fetch automatically after pasting or sharing a link/ID — auto-populating Name, Destination, Expected date, and Ordered date before tapping `Track` (reusing the snapshot on save with no duplicate request) (`c7ca842`).
- **Opt-in WebView browser sync (`Fetch via browser`):** Added sandboxed HTTPS-only `BrowserSyncDialog` for login-gated stores (Amazon, Tata 1mg, Flipkart, etc.) and failed auto-fetches. User signs in locally if needed and taps **`Read page`** to extract expected date, ordered date, and stage from visible text. Accessible from both `AddParcelSheet` and `ParcelDetailScreen` (`c7ca842`).
- **Server-side HTTP redirect resolution (`RedirectResolver`):** Follows up to 5 HTTP `301/302/303/307/308` `Location` headers (`HEAD` with `GET` fallback) to unwrap opaque email click-trackers (e.g., SparkPost `sp-t1.mmtrkr.com` → `1mg.com/trackOrder?orderId=PO...`) and shorteners (`amzn.in`, `amzn.to`, `fkrt.it`, `myntr.it`, `bit.ly`, etc.) (`797c9cb`).
- **Amazon, Tata 1mg & 20+ self-delivery / closed-ecosystem merchants:** Added `isClosedEcosystem` rules and keyword detection in `courier_rules.json` (Amazon India/Global, Tata 1mg, Flipkart, Myntra, Ajio, Nykaa, Meesho, PharmEasy, JioMart, FirstCry, Apple, Croma, Reliance Digital, BigBasket, Blinkit, Zepto, IKEA, Decathlon, Purplle, Lenskart, Zara, H&M, Shopify Shop). Extracts order IDs (`404-...`, `PO\d{12,18}`, `1MG...`), dates, and stages directly from noisy share-sheet text (`01706e0`, `797c9cb`).
- **Floating Edit FAB & `Edit parcel` sheet:** Added a bottom-right glowing Edit FAB on `ParcelDetailScreen` opening a dark `EditParcelBottomSheet` with Product name, Company/store, dark Material 3 `DatePickerDialog` tiles for Expected & Ordered dates, Destination autocomplete, and Notes (`0fd88eb`, `a1225b6`).
- **Expanded search:** Consolidated filtering into `matchesParcelSearch(...)` covering `title`, `store_name`, `tracking_number`, `courier_id`, courier display name, `origin`, `current_location`, `destination`, and `notes` (`01706e0`).

### Changed
- **Modernized Home-Screen Widget & WebView cleanup:** Replaced `runBlocking` + deprecated `RemoteViewsService` / `setRemoteAdapter(Int, Intent)` / `notifyAppWidgetViewDataChanged` with `goAsync()` + `Dispatchers.IO` and API 31+ `RemoteViews.RemoteCollectionItems` (capped at 25 items), removed deprecated `WebSettings.databaseEnabled`, and refreshed the widget across all parcel mutations (`70cdce3`, `b75dd69`).
- **Faster WebView browser sync:** Enabled persistent `CookieManager` flush, `LOAD_DEFAULT` caching, Back/Reload controls, and automatic page probing that highlights the emerald **`Apply`** action once order details are detected (`f7528b0`).
- **Default auto-refresh interval:** Changed default background sync interval from shorter polling to **24 hours** (`f7528b0`).
- **Themed Settings sheets & grouped `DATA & BACKUP`:** Replaced default Android dialogs for **Theme** (`System`/`Light`/`Dark` + Material You toggle) and **Check every** with obsidian-indigo `ModalBottomSheet`s, grouped `Export JSON backup` / `Import JSON backup` / `Clear all local data` into a formatted card, and switched About version text to read `versionName` dynamically (`f7528b0`).
- **2-line Home card titles:** Allowed `maxLines = 2` with `heightIn(min = 176.dp)` so long `Product - Company` names display completely (`01706e0`).
- **Launcher label wrapping:** Updated `app_name` to `Track My Parcel` so it wraps cleanly on word boundaries (`01706e0`).
- **Closed-ecosystem status UI:** Routed closed-ecosystem merchants directly to `ManualOnlyProvider` with calm *In {Merchant} app* / *Tracked in {Merchant} app* cards instead of false `Couldn't auto-fetch` errors (`01706e0`).
- **Removed unused helper:** Deleted unused `CurvedHeroRouteCanvas` from `VisualComponents.kt` (`01706e0`).

### Fixed
- **Redirect metadata preservation & Add live-sync fix:** Preserved `extractedOrderedDate` and `extractedStoreName` across HTTP redirects in `MainViewModel.resolveTrackingInput`, and fixed `addParcel` so live sync still runs when `orderedDate` is provided without a prefetched snapshot (`70cdce3`).
- **Black screen on parcel removal:** Fixed double `popBackStack()` bug caused by `DisposableEffect` on `ParcelDetailScreen`; removing now smoothly returns to Home once with a real Snackbar **Undo** backed by `ParcelRepository.restore(...)` (`01706e0`).
- **Amazon `/gp/r.html` email redirect unwrapping:** Added `unwrapRedirectUrl(...)` (decoding `u`/`url`/`target`/`redirect` params) and stripped `vt` tokens so `/gp/r.html?...&U=...` resolves cleanly to `https://amazon.in/progress-tracker/package?orderId=...` (`f216149`).
- **Amazon `/d/` shortlink false order ID:** Stopped matching `/d/<shortcode>` as a tracking ID so embedded `404-xxxxxxx-xxxxxxx` order IDs win (`01706e0`).
- **Stale Add sheet state:** Keyed form state on `initialInput` so dates from previous shared links never leak into a new share (`f216149`).
- **Detection banner checkmark on empty browser read:** Switched to `browserFoundData` so pages without an ETA stay on the info icon (`c7ca842`).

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

[1.1.0]: https://github.com/SwarajJalkote/TrackMyParcel/releases/tag/v1.1.0
[1.0.0]: https://github.com/SwarajJalkote/TrackMyParcel/releases/tag/v1.0.0
