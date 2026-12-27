<p align="center">
  <img src="docs/assets/logo.svg" alt="TrackMyParcel icon" width="96" height="96" />
</p>

# TrackMyParcel

Open-source, local-first parcel tracking app for **Android 14+ (`minSdk = 34`)** built with Jetpack Compose, Material 3, dark mode, optional Material You dynamic color, and smooth reduced-motion-aware animations. No account, no telemetry, no backend server required.

## Screenshots

| Home | Live tracking | Add parcel | Settings | Share link |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/assets/home.png" alt="Home screen" width="180" /> | <img src="docs/assets/detail.png" alt="Live tracking screen" width="180" /> | <img src="docs/assets/add-parcel.png" alt="Add parcel sheet" width="180" /> | <img src="docs/assets/settings.png" alt="Settings screen" width="180" /> | <img src="docs/assets/share.png" alt="Share tracking link" width="180" /> |

## Download (v1.1.0)
Grab the latest APK directly from [`releases/`](releases/README.md):
- **[TrackMyParcel-v1.1.0.apk](releases/v1.1.0/TrackMyParcel-v1.1.0.apk)** (`4.9 MB`, Android 14 / API 34+, `dev.trackmyparcel.android`)
- Checksum: [`releases/v1.1.0/SHA256SUMS.txt`](releases/v1.1.0/SHA256SUMS.txt)
- Full history: [`CHANGELOG.md`](CHANGELOG.md)

```bash
cd releases/v1.1.0 && shasum -a 256 -c SHA256SUMS.txt
```

> Release APKs are temporarily stored under `releases/<tag>/` until GitHub Actions quota resets. See [`releases/README.md`](releases/README.md) for signing details (rebuilds without `keystore.properties` use the local debug key for sideloading/testing).

## Features (v1.1.0)
- **Link & bare ID tracking:** Paste a tracking link or bare tracking ID (or share directly via Android Share Sheet `ACTION_SEND`). Stores both the tracking ID and HTTPS link, strips tracking parameters (`utm_*`, `fbclid`, `gclid`, etc.), resolves server-side HTTP redirect wrappers (`sp-t1.mmtrkr.com`, `amzn.in`, `fkrt.it`, etc.) and Amazon `/gp/r.html` links, auto-promotes verified provider URLs for bare IDs, and **Share** always sends the tracking link.
- **On-device screenshot OCR (`Scan screenshot`):** Zero-permission Android Photo Picker + unbundled Google Play Services ML Kit Text Recognition in both Add and Edit sheets extracts courier, order/tracking ID, link, stage, and dates locally on-device.
- **Live public tracking + opt-in browser sync + BYOK providers:**
  - **Live unauthenticated:** `ShiprocketPublicPageProvider` reads server-rendered Shiprocket pages (covering Shiprocket links and bare Delhivery AWBs shipped via Shiprocket) — extracts seller/company name, ordered date, route, ETA, stage, and scan history. `AddParcelSheet` live-fetches details on paste/share before saving.
  - **Structured web pages:** `StructuredPageProvider` parses schema.org `ParcelDelivery` JSON-LD on HTTPS pages.
  - **Opt-in WebView browser sync (`Fetch via browser`):** Sandboxed HTTPS-only browser with persistent local cookies and auto-probe (`Apply`) for login-gated stores (Amazon, Tata 1mg, Flipkart, etc.).
  - **Optional BYOK API keys** (encrypted locally with Android Keystore AES-GCM in Settings): **Delhivery**, **Shiprocket**, **Blue Dart**, **UPS**, and **USPS**.
  - **Manual fallback:** `Fix tracking` flow lets you edit the ID, retry, open the courier page, or update status manually. Never bypasses CAPTCHAs or login walls.
- **33 recognized couriers & marketplaces:** 10 shipping couriers (Delhivery, Shiprocket, India Post, Blue Dart, Ekart, DTDC, USPS, UPS, FedEx, DHL) plus 23 closed-ecosystem stores/marketplaces (Amazon, Tata 1mg, Flipkart, Myntra, Ajio, Nykaa, Meesho, PharmEasy, JioMart, FirstCry, Apple, Croma, Reliance Digital, BigBasket, Blinkit, Zepto, IKEA, Decathlon, Purplle, Lenskart, Zara, H&M, Shopify Shop) — with **12 bundled local courier logos** and a fetch-once local cache.
- **Scrollable Home-Screen Widget:** Compact obsidian-indigo widget showing active parcels with tap-to-open and quick `+` add shortcut, refreshed automatically on edits and syncs.
- **Full Create & Edit pickers:** Searchable delivery-company selector (with **Other** custom company), stage pills, Material 3 date pickers for Expected & Ordered dates, and editable tracking URL/ID with reactive route progress.
- **3 swipeable sections:** **In Transit**, **Delivered**, and **Cancelled** (including *Returned to Sender*), with live counts and expanded search (title, store, tracking ID, courier, origin, current hub, destination, and notes).
- **Rich tracking cards & Live Tracking screen:**
  - Displays `Product Name - Company Name` headline, `Today` / `Tomorrow` / `28 Dec` ETA, and `Ordered 25 Dec` date on both Home and Detail hero cards.
  - Flowing dashed route progress bar with the truck anchored truthfully to real progress from origin → current hub → destination.
  - Vertical `Journey` milestone stepper: `Order placed` → carrier scans → `Out for delivery` → `Expected 28 Dec (27 Dec – 29 Dec)`.
  - One-tap `Copy` tracking ID, conditional amber `Resolve` banner only when a fetch fails, and `Remove` confirmation bottom sheet with `Undo`.
- **Explainable ETA window:** Carrier expected date + earliest/latest arrival window using an offline city gazetteer (distance, customs, staleness, weekend buffer — zero location permission required).
- **Notifications:** Offline-capable daily check for parcels arriving today (customizable time in Settings + inline **Mark delivered** action), optional alerts for delays/errors and deliveries, and background sync (default: every **24 hours**, configurable 1h/6h/12h/24h/Off).
- **Backup & Restore:** Export/import JSON via Android Storage Access Framework (zero storage permissions).

> **Note on Product Name:** Public tracking payloads (such as Shiprocket's) expose the seller/company name (`company.name`), ordered date (`order.order_date`), courier, route, ETA, and scans, but not line-item product names. Enter the product name in the optional **Name** field when adding a parcel; otherwise the card falls back to the fetched company name.

## Architecture
See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the full HLD, LLD, trade-off analysis, Material UI cross-version capability matrix, permission model, and multi-platform roadmap (Android Tablet, iOS, iPadOS, macOS, Web PWA).

```text
:core:model     # Pure Kotlin domain models & state machine
:core:parser    # Pure Kotlin URL normalizer, template URLs & courier_rules.json matcher
:core:eta       # Pure Kotlin deterministic ETA estimator, RouteProgress & offline GeoCatalog
:core:provider  # Engine-agnostic Ktor provider SPI (Shiprocket public page, JSON-LD, 5 BYOK, manual)
:core:data      # SQLDelight schema/migrations (v3), SyncEngine (TTL/backoff), JSON backup codec
:androidApp     # Thin Jetpack Compose + Material 3 + WorkManager + Keystore shell
```

## Build & Test
Requires JDK 17+ and Android SDK 35.

```bash
# Run pure-Kotlin unit tests (model, parser, eta, provider, data)
./gradlew :core:model:test :core:parser:test :core:eta:test :core:provider:test :core:data:test

# Build debug APK
./gradlew :androidApp:assembleDebug

# Build minified release APK (auto-signs with keystore.properties if present, else debug key)
./gradlew :androidApp:assembleRelease
```

To sign release builds with your own keystore, create a gitignored `keystore.properties` in the project root:

```properties
storeFile=path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## Permissions
- **Install-time (normal):** `INTERNET`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED` (via WorkManager).
- **Runtime (optional):** `POST_NOTIFICATIONS` (for arriving-today and status notifications).
- **Not requested:** No SMS, location, exact alarms, contacts, camera, or storage permissions.

## Privacy & Security
- All parcel data lives locally in SQLite (`trackmyparcel.db`); cleartext HTTP is disabled (`network_security_config.xml`).
- Screenshot OCR runs locally on-device using unbundled Google Play Services ML Kit Text Recognition (`19.0.1`) via the Android Photo Picker — no screenshots are uploaded and no storage permissions are requested.
- Optional BYOK courier API keys are encrypted locally using Android Keystore AES-GCM and are never included in JSON backups.

## License
MIT — see [LICENSE](LICENSE).
