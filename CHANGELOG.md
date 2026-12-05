# Changelog

## 2.0.0-alpha1 (unreleased)

### WS0 — Foundation
- New app id `io.github.amrsamy.aabridgeplus` and name "AA Bridge+", so it installs beside AA Bridge. Updates come from `amrsamy2021-tech/AA-Bridge`.
- Car Hub on the car screen: shown when the phone connects (Settings → Car Hub), car HOME opens Hub Home, car BACK goes back, the Android Auto tile opens AA. Android Auto keeps running behind the Hub.
- Hub contracts, sample data and module factories for the other workstreams; Hub theme (3 colour sets, Cairo font) and shared widgets.
- Hub preview on the phone (long-press the app icon), with sample or live data.
- CI: screenshot tests (Roborazzi), lint, emulator device tests, debug APK on every PR, release APK on `v*` tags.
- With the Hub turned off the app behaves exactly like AA Bridge v1.3.0.
