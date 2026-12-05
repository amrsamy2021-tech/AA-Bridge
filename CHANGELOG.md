# Changelog

## 2.0.0-alpha1 (unreleased)

### WS2 — Home, Welcome, Waiting, Prayer
- Home laid out like the prototype: speed gauge with speed-alert chip, big clock, Gregorian and Hijri dates, next prayer with time left, trip strip (km, minutes, average, fuel cost), weather, qibla (next turn while navigating), dock of six tiles.
- Welcome: logo circle with its intro animation (neutral steering-wheel mark unless you pick an image on the phone, `hub_welcome_logo`), good morning / good evening with your name, and the travel dua spoken through the phone's media audio with each word lighting up (`hub_dua_voice`, `hub_dua_source`). Stays until the dua ends or you tap.
- Waiting: photo picked on the phone (`hub_waiting_photo`) or the theme background, big clock, dates, next prayer, now-playing mini player.
- Prayer: today's five times (next one highlighted), adhan switch, qibla compass.
- Live data: prayer times offline with the Adhan library (Egyptian authority method, checked against the official Cairo table), Hijri date with your day offset, qibla bearing, weather from Open-Meteo every 30 minutes (last forecast and its age shown when offline). Adhan plays at prayer time only when turned on, lowering other audio.

### WS0 — Foundation
- New app id `io.github.amrsamy.aabridgeplus` and name "AA Bridge+", so it installs beside AA Bridge. Updates come from `amrsamy2021-tech/AA-Bridge`.
- Car Hub on the car screen: shown when the phone connects (Settings → Car Hub), car HOME opens Hub Home, car BACK goes back, the Android Auto tile opens AA. Android Auto keeps running behind the Hub.
- Hub contracts, sample data and module factories for the other workstreams; Hub theme (3 colour sets, Cairo font) and shared widgets.
- Hub preview on the phone (long-press the app icon), with sample or live data.
- CI: screenshot tests (Roborazzi), lint, emulator device tests, debug APK on every PR, release APK on `v*` tags.
- With the Hub turned off the app behaves exactly like AA Bridge v1.3.0.
