# TrackMyParcel

Open-source, local-first parcel tracking app for Android 14+ (`minSdk = 34`) with Material You dynamic color, dark mode, and expressive motion. No account, no tracking telemetry, no backend server required.

## Features (V1.0)
- **Paste or share** tracking links directly via the Android Share Sheet (`ACTION_SEND`).
- **Auto-detect courier & tracking ID** with declarative `courier_rules.json`.
- **3 clean sections:** **In Transit**, **Delivered**, and **Cancelled** (with *Returned to Sender* badge).
- **Explainable ETA window:** carrier expected date + earliest/latest possible arrival window based on current scan location, destination, distance, customs, staleness, and weekend buffer — powered by an offline gazetteer (zero location permission required).
- **Delivering today notifications:** offline-capable morning local check + immediate alert when a parcel flips to *Out for Delivery*.
- **Honest public-data architecture:** supports `PUBLIC_API` (starting with **Shiprocket**), `STRUCTURED_PAGE` (schema.org JSON-LD / OpenGraph), optional user-supplied `BYOK_API` keys, and `MANUAL_ONLY` fallback. Never bypasses CAPTCHAs or login walls.
- **Backup & Restore:** export/import JSON via Android Storage Access Framework (zero storage permissions).

## Architecture
See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the full HLD, LLD, two-shape trade-off analysis, permission matrix, and multi-platform roadmap (Android Tablet, iOS, iPadOS, macOS, Web PWA).

```text
:core:model     # Pure Kotlin domain models & state machine
:core:parser    # Pure Kotlin URL normalizer & declarative courier matcher
:core:eta       # Pure Kotlin deterministic ETA estimator & offline GeoCatalog
:core:provider  # Engine-agnostic Ktor provider SPI (JSON-LD, Manual, BYOK hooks)
:core:data      # SQLDelight repository, SyncEngine (TTL/backoff), JSON backup codec
:androidApp     # Thin Jetpack Compose + Material 3 + WorkManager shell
```

## Build & Test
```bash
# Run pure-Kotlin unit tests (model, parser, eta, provider, data)
./gradlew :core:model:test :core:parser:test :core:eta:test :core:provider:test :core:data:test

# Build debug APK
./gradlew :androidApp:assembleDebug
```

## Permissions
Only 3 install-time normal permissions (`INTERNET`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED` via WorkManager) and 1 optional runtime permission on Android 13+ (`POST_NOTIFICATIONS`). No SMS, location, exact alarm, contacts, camera, or storage permissions.

## License
MIT — see [LICENSE](LICENSE).
