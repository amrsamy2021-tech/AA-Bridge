# Changelog

## 2.0.0-alpha1 (unreleased)

### WS0 — Foundation
- New app id `io.github.amrsamy.aabridgeplus` and name "AA Bridge+", so it installs beside AA Bridge. Updates come from `amrsamy2021-tech/AA-Bridge`.
- Car Hub on the car screen: shown when the phone connects (Settings → Car Hub), car HOME opens Hub Home, car BACK goes back, the Android Auto tile opens AA. Android Auto keeps running behind the Hub.
- Hub contracts, sample data and module factories for the other workstreams; Hub theme (3 colour sets, Cairo font) and shared widgets.
- Hub preview on the phone (long-press the app icon), with sample or live data.
- CI: screenshot tests (Roborazzi), lint, emulator device tests, debug APK on every PR, release APK on `v*` tags.
- With the Hub turned off the app behaves exactly like AA Bridge v1.3.0.

### WS4 — Secondary screens and phone settings
- Trips: list with the current trip on top and the route drawn from the saved path.
- Fuel: monthly spend bars, L/100 km, last fill and a "فوّلت دلوقتي" quick add (litres and price).
- Maintenance: progress bars with due colours and a "done" button per item.
- Speedometer: big gauge, max speed, speed-limit −/+ and best 0–100 km/h time.
- Parked: "عربيتك هنا" card with the spot, plus a phone notification that opens the map at the spot.
- Video (parked only): YouTube's mobile site; locked while moving, paused at once if the car starts moving, never plays by itself.
- Phone Settings → Car Hub: on/off, colours with live preview, name, speed limit, alert sound, AA layout, adhan, Hijri adjustment, fuel price, welcome logo, waiting photo, travel dua voice, notification access.
