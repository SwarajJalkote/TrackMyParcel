# Releases

Temporary in-repo release archive organized by version tag until GitHub Actions quota resets.

## Versions

| Tag | APK | Size | Min Android | Date |
|---|---|---|---|---|
| `v1.0.0` | [TrackMyParcel-v1.0.0.apk](v1.0.0/TrackMyParcel-v1.0.0.apk) | 3.3 MB | Android 14 (API 34+) | 2026-12-26 |

Verify integrity with:

```bash
cd releases/v1.0.0 && shasum -a 256 -c SHA256SUMS.txt
```

## Notes

- **v1.0.0**: Initial release with live Shiprocket public tracking (zero API key), optional BYOK adapters (Delhivery, Shiprocket, Blue Dart, UPS, USPS), route progress bar, `Ordered` date tracking, persistent Link/ID storage with link-first Share, bundled courier logos, dark Material UI, and daily delivery notifications.
- **Signing**: Built with R8 minification and resource shrinking. If no gitignored `keystore.properties` file is present, `assembleRelease` falls back to the local debug signing key so the APK is immediately installable for sideloading/testing. Once a release keystore is configured in `keystore.properties` (or CI secrets), rebuild before public distribution (switching signing keys requires uninstalling the previous build once).
