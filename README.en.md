# Atom-Watch

[Italiano](README.md) · **English**

Watchface for WearOS

<img src="docs/preview.png" width="300" alt="Atom Watch">

LCD-style digital watch face for **Wear OS 4 (API 33)**, written in Kotlin. All artwork is vector-drawn and
adapts to the resolution of the watch. The app is available in English and Italian and follows the language
of the watch.

## Features

| Element | What it shows | Tap |
|---|---|---|
| MOON PHASE | Moon phase, computed on the watch | – |
| 25° and icon | Current temperature and conditions (Open-Meteo) | Updates the weather |
| LO / HI | Today's low and high | – |
| Sunrise / sunset | Computed from your location, also offline | – |
| Battery | Watch battery level | Battery settings |
| Time, seconds | System, 24-hour or 12-hour format | Clock app (can be changed) |
| Date | Day, weekday, month | – |
| AM PM 24H | Lit according to the active format | – |
| City, in the centre | Current city, found with GPS | Updates city and weather |
| Bell | Next alarm set on the watch | Alarms app |
| KCAL, KM, STEPS | Today's totals (Health Services) | STEPS: refreshes the data |
| BPM | Latest heart rate from the last hour | Measures now |
| PHONE / MUSIC | Phone and music | Opens the app (can be changed) |
| Dotted buttons | Two shortcuts of your choice | Opens the app; asks you to pick one the first time |

### Background colour

Open **Atom Watch** on the watch (or long-press the face and tap edit) and choose **Background colour**.
There are 12 muted tints: LCD Green (default), Olive, Mint, Grey, Silver, Blue, Ice, Yellow, Amber, Sand,
Rose and Violet. Always-on mode uses the chosen tint too.

<img src="docs/colors.png" width="600" alt="The 12 LCD tints">

### Time format

In **Atom Watch → Time format** each tap goes from *System* to *24-hour* to *12-hour (AM/PM)*. It applies to the time,
alarm, sunrise and sunset.

### Tap on the time

It opens the clock app. On many Wear OS watches this is not one app but separate Alarm, Timer and Stopwatch apps: by
default the first one opens, and in **Atom Watch → Tap on the time** you can choose another.

### City

Your position is updated every 30 minutes and each time you tap the name. It needs the **precise** location
permission and, to update by itself, "all the time". Long names take two lines, without accents.

Dashes (`--`) mean that a value is not available yet or not permitted. The scales on the bezel (E‑50‑F, L‑N‑H,
S‑50‑F) are decorative, as in the original design. In always-on mode the characters are coloured on black,
without seconds, and shift slightly from time to time to prevent burn-in.

## Installation

Turn on *Developer options → Wireless debugging* on the watch, then on your computer:

```bash
adb pair WATCH_IP:PAIRING_PORT
```

```bash
adb connect WATCH_IP:PORT
```

```bash
adb install release/AtomWatch-1.3.apk
```

On the watch, open **Atom Watch** from the app list and grant the permissions, then pick the face by
long-pressing the current one.

## Building

You need JDK 17+ and Android SDK 34.

```bash
./gradlew assembleRelease
```

To sign, create `keystore.properties` in the root folder (it is excluded from git):

```properties
storeFile=atom-watch-release.jks
storePassword=...
keyAlias=atomwatch
keyPassword=...
```

The tests draw the face with Android's graphics engine and save the images in `app/build/renders`:

```bash
./gradlew testDebugUnitTest
```

## Notes

- The face uses the Jetpack Watch Face library because on Wear OS 4 the Watch Face Format offers no weather,
  alarm, calories or distance. Google Play only accepts Watch Face Format faces, so this APK has to be
  installed with adb.
- Your location is rounded to about 1 km and sent to Open-Meteo for the weather. The city name comes from Android's
  geocoding service (Google), which receives the unrounded position; if it does not answer, from BigDataCloud, with
  the rounded position.

Weather data by [Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0). Fallback city names by [BigDataCloud](https://www.bigdatacloud.com/).
