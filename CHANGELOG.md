# Changelog

## 2.0.0-alpha1 (unreleased)

### Car test 4 fixes (lag, road alerts, 📍, over-speed answers)
- Over-speed card: three new answers next to «تمام». «التزم بحدّي» keeps the warning on your own limit instead of the road's (`hub_speed_limit_road`, switch it back on the phone under road safety); «سكوت ٣٠ ث» silences it for 30 s with a countdown pill, then it rings again if you are still over; «طوارئ» turns every alert off (over-speed, cameras, bumps, rest, their voice) until you tap the red strip at the top or the car link ends.
- Over-speed tone: same sound as before, but repeated on its own audio thread instead of by the screen, so a busy screen can no longer stretch or bunch the beeps. The road's limit must hold 5 s before a lower one applies (a higher one applies at once), so junctions and side streets no longer make the warning ring, stop and ring again. Road alerts chime a little higher on their own stream and never cut the over-speed tone.
- Lag: the drive-report motion sensor (about 50 Hz) moved off the main thread that takes the car's touches; missing map tiles download only while the car stands; a watchdog logs how late the main thread answers (`HubPerf` in the log) so a laggy drive shows up with numbers.
- Road data: the weekly refresh runs on any network while the battery is not low (it waited for Wi-Fi *and* a charger before, which a phone that lives in the car never sees). Speed bumps mapped in OpenStreetMap warn from the first drive («من الخريطة»); learned bumps still need two drives. Cached tiles from before this are fetched again once.
- 📍: bigger (72 dp on the sidebar, 96x66 dp on the bar), lights up the moment it is touched, shows «مفيش GPS» on the pin when there is no fix, and a repeat tap within 50 m (same direction) no longer saves a second camera.

### Light day theme
- A true light look by day: cool off-white screen, frosted white glass with airy shadows and soft glows, deep slate text and each theme's accents deepened to hold contrast in the sun. Sunrise to Maghrib in Auto, always in Day mode; night stays the dark cockpit. Ramadan gets a gold light look. Speed and qibla dials, the over-speed card and the Waiting screen stay dark like instruments. The bar and split widgets around Android Auto follow the same look.
- Phone: «شاشة فاتحة بالنهار» under the theme group (`hub_day_light`, default on); off keeps the dark look all day.
- Under the hood: the Hub's hard-coded dark colours are now theme tokens (`ink`, `glass`, `numeral`, `map`, `control`, `OnDarkSurface`).

### WS5 — Smart day (FEATURES-v3 wave 1)
- Day / night look: after Maghrib the cockpit goes darker with softer light pools, plus an optional whole-screen dim at night (`hub_night_dim_percent`, default 15 %). `hub_theme_mode` = auto (sunrise to Maghrib from the prayer times) / day / night. The day look is exactly the approved theme.
- Ramadan theme: gold lantern colours all month by themselves (`hub_ramadan_theme`), from the Hijri calendar with your day offset (Ramadan starts at the Maghrib before day 1); Welcome shows «الفطار بعد …» before Maghrib and «السحور لحد الفجر …» after it.
- Adhkar: new car screen with the morning adhkar (Fajr to Dhuhr) and evening adhkar (Asr to Isha) from Hisn al-Muslim, one at a time on a big card; tap to count, it moves on by itself, progress saved for the day. Quran parts are named, not quoted. Friday reminder for Surat al-Kahf. Opened from the Prayer screen and from Welcome (`hub_adhkar_on`).
- Smart Welcome (`hub_welcome_smart`): small cards in the top corners: weather, next prayer (or iftar / suhoor), your usual trip at this hour learned from your saved trips (home / work / usual, typical minutes; no live traffic), and the adhkar of the hour.
- Parking meter: on the Parked screen (+30 / +60 / +120 min, stop) and on the phone's «عربيتك هنا» notification; a countdown notification on the phone warns before the end (`hub_park_meter_warn_min`, default 10) and again when time is up.
- Phone settings: new «الثيم والأذكار والركنة» group for all of the above.
### WS7 — Road safety (v3 Wave 3)
- Speed cameras and speed limits from OpenStreetMap, offline: road tiles for your usual area are cached on the phone (files, not the database), refreshed weekly on Wi-Fi while charging (`hub_road_auto_refresh`), or at once with «حدّث دلوقتي» (last update shown). No own map: a small card over Android Auto or the Hub shows the camera, its distance and limit, with a chime and an Arabic voice line (`hub_cameras_on`, `hub_camera_warn_m` 300/500/800, `hub_road_voice`).
- The road's limit sign sits on the bar; the over-speed warning follows the road's limit (OSM `maxspeed`, else a default per road class you can tune, `hub_road_limit_<class>`).
- Add a camera while driving with 📍 on the bar or sidebar (5 s «تراجع»); your cameras are never overwritten by a refresh. Edit the limit or delete on the phone; optional GPX import.
- Bumps learned from the phone's motion sensors: a bump hit on two different trips becomes a warning («مطب بعد 120 م»), «مش مطب» removes it (`hub_bumps_on`).
- Rest reminder, rule based: after 2 h of driving (45 min between midnight and 5 AM) a card suggests the nearest rest area, café or fuel ahead, with «ودّيني» to Google Maps, snooze 30 min or «وقفت» (`hub_fatigue_on`).

### WS2 — Home, Welcome, Waiting, Prayer
- Fixes from the on-device test: the Hijri date keeps its order in an English line (Unicode isolate, `bidiIsolate()`), and the Video tile has no lock badge.
- All numbers on the car screens use Western digits (0-9), Arabic UI included: `localDigits` now returns 0-9 and turns any system-localised digits back; `hubLocale()` / `Digits.latnLocale` give formatters Latin numbering.
- Home laid out like the prototype: speed gauge with speed-alert chip, big clock, Gregorian and Hijri dates, next prayer with time left, trip strip (km, minutes, top speed, fuel cost), weather, qibla (next turn while navigating), dock of six tiles.
- Welcome: logo circle with its intro animation (neutral steering-wheel mark unless you pick an image on the phone, `hub_welcome_logo`), good morning / good evening with your name, and the full travel dua (seven lines, shown one at a time) said through the phone's media audio (`hub_dua_voice`, `hub_dua_source`, optional trim `hub_dua_trim_start` / `hub_dua_trim_end` in ms). With a car clip picked on the phone (`hub_welcome_car`, an MP4) the logo moves up and your car turns on a turntable (forward loop); drag to turn it. Stays until you touch the screen, and goes to Home on its own once you drive faster than 10 km/h.
- Welcome changes from the car test (PLAN §8 rows 20-21): the brown X35 turntable clip now ships in the app (`res/raw/hub_welcome_car.mp4`), so the car turns on Welcome out of the box; a clip picked on the phone (`hub_welcome_car`) still replaces it. The travel dua no longer starts by itself: a big «دعاء السفر ▶» button under the greeting plays it with its lines, a second tap stops it, and leaving Welcome stops it.
- Welcome car, full 360 (PLAN §8 row 27): the shipped clip is now a true 360° turntable of the brown X35 (854x480, 24 fps, ~6 s per turn, seamless forward loop) instead of a partial turn that jumped back. A still poster shows at once and the decoded clip fades in over it; the loop is decoded all at once off the main thread (consecutive-frame batches, short key-frame interval) and cross-blended at the display's rate, so opening Welcome no longer stutters. Drag to spin it. Any seamless MP4 can replace it as is.
- The Saudia travel-dua recording ships in the app and plays by default (`hub_dua_source` = `bundled`); text-to-speech or your own recording still override it.
- Dua lines follow the recording: the Saudia clip's line marks are built in; a picked file can set its own (`hub_dua_line_ms`, 7 CSV ms).
- Waiting: photo picked on the phone (`hub_waiting_photo`) or the theme background, big clock, dates, next prayer, now-playing mini player.
- Prayer: today's five times (next one highlighted), qibla compass, and an adhan card: a voice per prayer (Refaat / Menshawy / tone / none, `hub_adhan_<prayer>`) with ▶ preview, and Sheikh al-Sha'rawi's dua after the adhan (`hub_adhan_dua_after`). Both adhans and the dua ship in the app; a picked file overrides each (`hub_adhan_file_refaat`, `hub_adhan_file_menshawy`, `hub_adhan_dua_file`). Music pauses while it plays. The card's top switch is still the master adhan switch (`adhan_enabled`).
- Live data: prayer times offline with the Adhan library (Egyptian authority method, checked against the official Cairo table), Hijri date with your day offset, qibla bearing, weather from Open-Meteo every 30 minutes (last forecast and its age shown when offline). Adhan plays at prayer time only when turned on, lowering other audio.

### Hub theme — "Night cockpit" (PLAN §9)
- Clay icons (PLAN §8 row 15): Amr's matte clay 3D set in brown shades for the dock and every icon shown at 28 dp or larger (weather, bell, stats, pins, music…), drawn automatically by `HubIcon` / `HubChip` when `hub_ic_<name>.png` exists; small controls keep the line icons. New app launcher icon (clay car on #12141C).
- Layered background (light pools, faint dot grid), glass panels with gradient rim and deep shadow, active "hot" panels with a coloured glow.
- Cairo Light / ExtraLight numerals with a gradient fill; one line-icon set (no emoji); glossy icon chips whose glyphs can be swapped for PNGs (`hub_ic_<name>`).
- Instrument speed gauge (ticks, labels, glowing arc, limit tick, startup sweep once per link-up), compass dial, glossy primary button with a slow sheen, breathing live dot. Reduced-motion setting respected.

### WS0 — Foundation
- New app id `io.github.amrsamy.aabridgeplus` and name "AA Bridge+", so it installs beside AA Bridge. Updates come from `amrsamy2021-tech/AA-Bridge`.
- Car Hub on the car screen: shown when the phone connects (Settings → Car Hub), car HOME opens Hub Home, car BACK goes back, the Android Auto tile opens AA. Android Auto keeps running behind the Hub.
- Hub contracts, sample data and module factories for the other workstreams; Hub theme (3 colour sets, Cairo font) and shared widgets.
- Hub preview on the phone (long-press the app icon), with sample or live data.
- CI: screenshot tests (Roborazzi), lint, emulator device tests, debug APK on every PR, release APK on `v*` tags.
- With the Hub turned off the app behaves exactly like AA Bridge v1.3.0.

### WS1 — Drive engine and storage
- Live speed from the phone's GPS at 1 Hz (fused provider on Android 12+, else GPS), with bad fixes dropped (accuracy over 30 m, jumps over 200 km/h).
- Moving/parked detection that ignores red lights; speed-limit alert that beeps once and re-arms 5 km/h under the limit; 0–100 km/h timer with best time kept.
- Trips recorded from link up or first movement to unplug or 10 minutes parked, with route, max/average speed and fuel cost; parking spot saved on unplug.
- Hub database (Room): trips, fuel fills (L/100 km between full fills), maintenance items, parking.

### WS4 — Secondary screens and phone settings
- Car equalizer (PLAN §8 row 28): a full-screen sheet opened from the «الإكوالايزر» pill on Home (and the same panel on the phone under Car Hub). 10 bands from 31 Hz to 16 kHz (±12 dB, drag any point), 8 presets (default «مظبوط للعربية»), bass boost, loudness and surround knobs, volume that rises with speed (+1 dB per 20 km/h from 60, up to +5 at 140, gliding), left/right balance, on/off. Runs while the car link is up (`HubEq`): on the Android Auto audio we decode ourselves, otherwise on the phone's whole output, otherwise on each music app that announces its session; a limiter keeps boosted curves from clipping. Keys `hub_eq_on`, `hub_eq_preset`, `hub_eq_bands` (10 CSV dB), `hub_eq_bass`, `hub_eq_loud`, `hub_eq_surr` (0-100), `hub_eq_speed_vol`, `hub_eq_balance` (-100..100). Pure model and math in `hub/audio/eq` with unit tests.
- Trips: list with the current trip on top and the route drawn from the saved path.
- Fuel: monthly spend bars, L/100 km, last fill and a "فوّلت دلوقتي" quick add (litres and price).
- Maintenance: progress bars with due colours and a "done" button per item.
- Speedometer: big gauge, max speed, speed-limit −/+ and best 0–100 km/h time.
- Parked: "عربيتك هنا" card with the spot, plus a phone notification that opens the map at the spot.
- Phone Settings → Car Hub: on/off, colours with live preview, name, speed limit, alert sound, AA layout, adhan, Hijri adjustment, fuel price, welcome logo, waiting photo, travel dua voice, notification access.
- Phone Settings → Car Hub: travel dua defaults to the built-in Saudia recording; adhan voice per prayer (Refaat, Menshawy, beep or off) with a play button, Sharawi dua after the adhan, and own-file overrides under "Advanced".
- Fuel: "فوّلت دلوقتي" opens a refuel sheet: 92 or 95 with its price per liter, amount by money or liters (−/+ and quick chips, the other unit worked out live), "فوّلت فل", odometer from GPS, one tap "سجّل" and a 2 s confirmation. Tap the last fill to edit it. Phone Settings has the 92/95 prices and a fuel log to add or edit fills with the same sheet.
- Speedometer: four big-gauge styles, Cockpit (default), Race, Luxury and HUD. The last three are photoreal dial faces with the live speed, needle or arc and the limit marker drawn on top. Tap the gauge on the car to cycle; pick one with a live preview in phone Settings (`hub_speedo_style`). The faces dim from Maghrib to Fajr (`hub_gauge_night_dim`, default 75 %, set on the phone).
- Trips, Maintenance, Parked and the refuel sheet in the clay style (PLAN §8 rows 17-19): clay tiles in the trip list (gauge for the current drive, route for past ones), clay home and pin markers on the route ends, and a new 30-day summary card (trips, driving hours, fuel EGP, average km/h). Maintenance cards use clay oil / filter / car / calendar tiles tinted by status. Parked shows a big clay pin with a drop shadow and a clay car tile. The refuel sheet header and "saved" state use the clay fuel pump. Western digits in the last few Arabic strings.
- Quicker speed pick-up (PLAN §8 row 24): raw GPS first (fused only when GPS is off) with every fix the chip gives (minTime 0), a fresh last-known fix shown at once, and the fix rate logged every 10 s. Gauges glide between fixes (~250 ms, no overshoot) with up to 0.5 s look-ahead from the last two Doppler speeds.
- Over-speed warning (PLAN §8 row 22) over every Hub screen: past the speed limit, a pulsing red glow around the screen edge and a big "تخطيت السرعة" card with the speed and the limit; a warning tone every 2 s with music ducked, until "تمام" is tapped. After "تمام" only a thin red edge stays while still over; it re-arms 5 km/h under the limit. The phone's "Alert sound" switch turns the tone off. `OverSpeedWarning` (ui/speedo/OverSpeed.kt) is a BoxScope composable that the Android Auto chrome can host too.
- Over-speed sound now reaches the car speakers: a bundled loud two-tone alert (res/raw/hub_overspeed_beep.wav, 0.5 s) played with SoundPool as navigation guidance with may-duck focus, or as media when focus is refused (Android Auto holds it). Every attempt is logged under `HubOverSpeed`.
- Faster Speedo open from the Home gauge (PLAN §8 row 23): screen swap is a 90 ms fade instead of the default, the dial faces are decoded once at Hub start instead of on every open, and the first-show needle sweep is 0.6 s instead of 1.8 s (still once per link-up).
- Video (#16): YouTube's mobile site, any time: no parked-only lock and no pause when the car moves. YouTube plays freely on the car screen while driving (Amr's choice, for the kids in the back).

### WS3 — Android Auto integration
- Fixes from car test 3 (PLAN §8 row 29):
  - Keyboard: driving status is now sent as soon as Android Auto opens the sensor channel, not only when it asks for sensor 13, and every step is logged (`driving_status:` lines). By default it always says UNRESTRICTED, so the keyboard is allowed while driving too; the phone setting «كيبورد أندرويد أوتو» can go back to "only when stopped" (`hub_aa_keyboard` = `always` | `parked`). Android Auto may still block it from the phone's own GPS.
  - Split: ⇄ in the sidebar's clock card (and a phone setting, `hub_aa_split_side` = `aa_left` | `aa_right`) puts the sidebar on the left and Android Auto on the right, at once and without restarting Android Auto (AA keeps its width; the overscanned right strip moves to AA's side).
  - Full: the floating bar is dragged anywhere over Android Auto by its grip (the folded chip too), kept on screen and clear of the overscan, and the place is remembered (`hub_aa_bar_pos` = "x,y" fractions). ⇄ snaps it to the other side at the same height; the phone's left/right setting does the same.
- Equalizer over Android Auto (PLAN §8 row 28): an EQ button in the sidebar's bottom row and on the floating bar opens the equalizer sheet over the car screen.
- Fixes from the car test (PLAN §8 row 26):
  - Bar: a ⇄ button on the car moves it between the top-left and top-right corners (`hub_aa_bar_side`), and ‹/› folds it into one round Hub chip in its corner (`hub_aa_bar_collapsed`); both apply at once, without restarting Android Auto. Everything outside the bar still goes to Android Auto.
  - Keyboard search: the app now answers Android Auto's driving-status sensor request and sends DrivingStatus (0 = unrestricted while parked or with no GPS fix, 2 = no keyboard while moving at 5 km/h or more, held 3 s before a change is sent), so Maps' search keyboard works when parked.
  - The sidebar and a right-side bar keep a 28 dp margin from the right edge, which the car's panel overscans.
  - Bar <-> split switch: taps are ignored for 4 s and while a switch runs; a «جاري التبديل…» card with a spinner covers the car screen until the new session's first frame (15 s at most) instead of a frozen picture or the Starting screen; the restart stops the old session, waits for its teardown, then opens the new one, and restarts once more if no video comes within 8 s.
  - Crash fix: the video decoder could fail to start on a restart (no free codec, or the surface already gone) and threw on the main thread; it is now caught and logged. Each AA picture owns its decoder, so a late surface-loss report no longer stops the new picture's decoder and an old decoder is never left running.
- Bar over Android Auto (layout "full_bar", the default): speed, time, next prayer and a Home button; touches outside the bar go to Android Auto.
- Split layout: Android Auto draws in the left 880/1280 of the screen, the Hub sidebar (clock and Hijri date, speed gauge, now playing, Home) fills the rest. Changing the layout reconnects Android Auto by itself.
- Now playing from the phone's media apps and Google Maps' next turn, after the user allows notification access (one phone notification asks).
- Hub Home button and car HOME keep the Android Auto session alive; the AA tile brings it straight back.
- Home's next-turn card is the lit green turn card used on the AA screens.
- AA bar after the design review: bold 40 sp speed leads, 600-weight clock, prayer chip reads name + time ("المغرب 4:57"), Home is neutral glass with a 58 dp minimum touch height.
- Split sidebar (approved design): speedometer in the style picked on the phone (cockpit, race, lux or HUD, night-dimmed like the big one), clay music art when a track has no cover, a next-prayer card with minutes left, and a neutral glass Home pinned to the bottom. The AA bar's prayer chip uses the clay prayer icon.
- One tap on the car switches between the bar and split (layout button next to Home on both; Android Auto restarts briefly). Phone setting "مكان الشريط" puts the bar in the top-left (default) or top-right corner, applied at once (`hub_aa_bar_side`).
- Split sidebar: smaller clock, bigger speedometer. The over-speed warning (red edge, card, tone until "تمام") also shows over Android Auto, in both bar and split.
