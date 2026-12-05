# AA Bridge+

AA Bridge+ is a fork of [AA Bridge](https://github.com/alimorgaan/AA-Bridge) that adds a **car Hub**: home, speedometer, trips, fuel, maintenance and prayer screens drawn by the phone on the car's CarbitLink screen, next to Android Auto. It installs beside the original app (package `io.github.amrsamy.aabridgeplus`), so AA Bridge stays as the fallback.

- Turn the Hub off in Settings → Car Hub and the app behaves exactly like AA Bridge v1.3.0.
- On the phone, long-press the app icon → **Hub preview** to try the car screens without a car.
- Downloads: [releases](https://github.com/amrsamy2021-tech/AA-Bridge/releases). Changes: [CHANGELOG.md](CHANGELOG.md).

### Credits and license

- [CarAALink](https://github.com/JObersi10/CarAALink) by JObersi10: the original CarbitLink protocol work and Android Auto receiver.
- [AA Bridge](https://github.com/alimorgaan/AA-Bridge) by Ali Morgaan: wireless, QDLink, the app this fork builds on. Everything below this section is AA Bridge's own README.
- [Cairo](https://fonts.google.com/specimen/Cairo) font, SIL Open Font License 1.1 (see [docs/third-party/Cairo-OFL.txt](docs/third-party/Cairo-OFL.txt)).
- [Adhan](https://github.com/batoulapps/adhan-java) prayer times library, MIT.

Like the projects it comes from, AA Bridge+ is licensed under the GNU GPL v3.0 (see [LICENSE](LICENSE)).

---

<p align="center">
  <a href="#download"><img src="docs/social-preview.jpg" alt="AA Bridge: Android Auto on CarbitLink and QDLink car screens. Reported working on Geely, Chery, Changan, BAIC and Livan." width="100%" /></a>
</p>

<p align="center">
  <a href="https://github.com/alimorgaan/AA-Bridge/releases/latest"><img src="https://img.shields.io/github/downloads/alimorgaan/AA-Bridge/total?label=downloads&color=0F766E" alt="Downloads" /></a>
  <a href="https://github.com/alimorgaan/AA-Bridge/stargazers"><img src="https://img.shields.io/github/stars/alimorgaan/AA-Bridge?style=flat&color=0F766E" alt="Stars" /></a>
</p>

AA Bridge brings Android Auto to cars whose screen only supports CarbitLink (also called EasyConnection) or QDLink phone mirroring.

The app runs on your phone. It starts a local Android Auto session and sends it to the car, over a USB cable or wirelessly over Wi-Fi Direct. Touches on the car screen go back to Android Auto.

## Download

Download [AA-Bridge.apk](https://github.com/alimorgaan/AA-Bridge/releases/latest/download/AA-Bridge.apk), the latest release. Android asks once to allow installs from your browser or chat app. The app checks for updates by itself.

If AA Bridge works in your car, star this repo. It helps other owners find it.

## Screenshots

<p align="center">
  <img src="docs/screenshots/android-auto-starting.webp" alt="Android Auto starting on the screen of a 2026 Geely Emgrand" width="480" />
</p>
<p align="center"><sub>2026 Geely Emgrand (head unit EC-KY-4350).</sub></p>
<p align="center">
  <img src="docs/screenshots/home-searching.png" alt="AA Bridge looking for the car" height="280" />
  <img src="docs/screenshots/home-connected.jpg" alt="AA Bridge connected, with Android Auto on the car screen" height="280" />
</p>

## Will it work in my car?

- **Tested:** 2026 Geely Emgrand (Egypt, head unit EC-KY-4350), over cable and wireless. One other CarbitLink head unit over cable. A 2026 Geely Emgrand with QDLink over cable.
- **Reported working by owners:** Geely Atlas Pro 2023 (CarbitLink, cable), Livan X3 Pro (CarbitLink), Chery Tiggo 8 (QDLink), BAIC BJ30 and Changan CS35 Plus.
- **Likely to work:** cars from Geely, Chery, Jetour, BAIC, JAC, GAC and Proton whose screen has CarbitLink, EasyConnection or a "phone link" app. This list comes from adapter listings and owner guides, not from our own tests.
- **Tried it in your car?** Open an [issue](../../issues) with the car model and year, the name of the phone-link app on the car screen, cable or wireless, and whether it worked.

## What you need

- An Android 10 or newer phone with Android Auto
- A car whose screen has CarbitLink, EasyConnection or QDLink
- A USB data cable, or Wi-Fi turned on for wireless

## Setup

Video guide in Egyptian Arabic: [Facebook](https://www.facebook.com/AliM.morgaan/videos/opensource-carbitlink-androidauto/1194070902984423/) or [Instagram](https://www.instagram.com/reel/DfsoA1Px5fV/).

The app walks you through this the first time:

1. Allow notifications, location and the microphone.
2. Turn on Android Auto developer mode: open Android Auto settings and tap Version 10 times.
3. Start Android Auto's server: tap ⋮, then Start head unit server.
4. Connect to your car:
   - **Cable:** plug the phone into the car's USB port, then choose AA Bridge and Always.
   - **Wireless:** tap Connect without a cable, then tap your car. Keep the car screen on the phone-link page.

## Every drive

- **Cable:** plug in. Android Auto opens on the car screen by itself.
- **Wireless:** open AA Bridge. It finds your car and connects. You can close the app after that.

Plugging in the cable while connected wirelessly switches over without restarting Android Auto. Music, navigation voice and calls play through the phone's Bluetooth to the car, so keep the phone paired with the car.

## If something goes wrong

- **"Android Auto needs a tap":** Android Auto's server stops when the phone restarts. Tap the notification, then ⋮ and Start head unit server.
- **Stuck on "Starting…":** go to Settings → Apps → Android Auto → Force stop, then start the server again.
- **The QDLink app opens instead:** go to Settings → Apps → QDLink → Open by default, clear it, then plug in again and choose AA Bridge.
- **Can't find your car:** make sure the car screen is on and showing the phone-link page, Wi-Fi is on, and the phone is close by.

## Known limits

- Android Auto's developer mode is not an official feature, so an Android Auto update can break it.
- QDLink cars work over cable only.

## Building

Needs JDK 17 and the Android SDK.

```bash
./gradlew assembleDebug
```

Release builds are signed only when `keystore.properties` (storeFile, storePassword, keyAlias, keyPassword) is in the project root. It is gitignored.

## Credits

Based on [CarAALink](https://github.com/JObersi10/CarAALink) by JObersi10. The Android Auto head unit certificate comes from aasdk, see [PROVENANCE.md](app/src/main/assets/aa/PROVENANCE.md).

## License

GPL-3.0, see [LICENSE](LICENSE).

Android Auto is a trademark of Google LLC. AA Bridge is not affiliated with Google or the makers of CarbitLink or QDLink.
