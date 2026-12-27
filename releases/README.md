# Releases

Temporary in-repo release archive organized by version tag until GitHub Actions quota resets.

## Versions

| Tag | APK | Size | Min Android | Date |
|---|---|---|---|---|
| `v1.1.0` | [TrackMyParcel-v1.1.0.apk](v1.1.0/TrackMyParcel-v1.1.0.apk) | 4.9 MB | Android 14 (API 34+) | 2026-12-27 |
| `v1.0.0` | [TrackMyParcel-v1.0.0.apk](v1.0.0/TrackMyParcel-v1.0.0.apk) | 3.3 MB | Android 14 (API 34+) | 2026-12-26 |

Verify integrity with:

```bash
cd releases/v1.1.0 && shasum -a 256 -c SHA256SUMS.txt
```

## Notes

- **v1.1.0**: On-device screenshot OCR (**Scan screenshot** via Photo Picker + Play Services ML Kit in Add & Edit sheets), scrollable Home-Screen Widget (API 31+ `RemoteViews.RemoteCollectionItems` + `goAsync()`), wired **Delays & errors** / **Delivered** notifications + **Daily check time** picker + inline **Mark delivered** action, searchable delivery-company picker + **"Other"** custom company, status pills, full editable URL/ID/dates with reactive route progress, faster persistent-cookie WebView **Fetch via browser** sync (auto-probe + emerald `Apply`), 24h default auto-refresh, themed Settings bottom sheets & grouped `DATA & BACKUP` card, live fetch-on-paste, server-side HTTP redirect resolution (SparkPost `mmtrkr.com`, SendGrid, `amzn.in`, `fkrt.it`, etc.) preserving extracted dates/store names, Amazon `/gp/r.html` unwrapping, 23 closed-ecosystem/self-delivery merchants, floating Edit FAB, expanded Search, 2-line Home card titles, `:androidApp` JVM unit tests, and fixed smooth parcel removal with Snackbar **Undo**.
- **v1.0.0**: Initial release with live Shiprocket public tracking (zero API key), optional BYOK adapters (Delhivery, Shiprocket, Blue Dart, UPS, USPS), route progress bar, `Ordered` date tracking, persistent Link/ID storage with link-first Share, bundled courier logos, dark Material UI, and daily delivery notifications.
- **Signing**: Built with R8 minification and resource shrinking. If no gitignored `keystore.properties` file is present, `assembleRelease` falls back to the local debug signing key so the APK is immediately installable for sideloading/testing. Once a release keystore is configured in `keystore.properties` (or CI secrets), rebuild before public distribution (switching signing keys requires uninstalling the previous build once).
