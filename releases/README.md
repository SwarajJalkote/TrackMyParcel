# Releases

Temporary in-repo release archive organized by version tag until GitHub Actions quota resets.

## Versions

| Tag | APK | Size | Min Android | Date |
|---|---|---|---|---|
| `v1.1.0` | [TrackMyParcel-v1.1.0.apk](v1.1.0/TrackMyParcel-v1.1.0.apk) | 3.7 MB | Android 14 (API 34+) | 2026-12-27 |
| `v1.0.0` | [TrackMyParcel-v1.0.0.apk](v1.0.0/TrackMyParcel-v1.0.0.apk) | 3.3 MB | Android 14 (API 34+) | 2026-12-26 |

Verify integrity with:

```bash
cd releases/v1.1.0 && shasum -a 256 -c SHA256SUMS.txt
```

## Notes

- **v1.1.0**: Live fetch-on-paste in the Create flow, opt-in sandboxed WebView **Fetch via browser** sync (with manual `Read page`), server-side HTTP redirect resolution (SparkPost `mmtrkr.com`, SendGrid, `amzn.in`, `fkrt.it`, etc.), Amazon `/gp/r.html` unwrapping, 22+ closed-ecosystem/self-delivery merchants (Amazon India, Tata 1mg, Flipkart, Myntra, Ajio, Nykaa, Meesho, etc.), floating Edit FAB with dark Material 3 `DatePickerDialog`, expanded Search (`store_name`, route, notes), 2-line Home card titles, and fixed smooth parcel removal with Snackbar **Undo**.
- **v1.0.0**: Initial release with live Shiprocket public tracking (zero API key), optional BYOK adapters (Delhivery, Shiprocket, Blue Dart, UPS, USPS), route progress bar, `Ordered` date tracking, persistent Link/ID storage with link-first Share, bundled courier logos, dark Material UI, and daily delivery notifications.
- **Signing**: Built with R8 minification and resource shrinking. If no gitignored `keystore.properties` file is present, `assembleRelease` falls back to the local debug signing key so the APK is immediately installable for sideloading/testing. Once a release keystore is configured in `keystore.properties` (or CI secrets), rebuild before public distribution (switching signing keys requires uninstalling the previous build once).
