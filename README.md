# Aurora

**A calm, lightweight home screen for Fire TV and Android TV.**

[![Release](https://img.shields.io/github/v/release/murphieslaw23/aurora?style=flat-square)](https://github.com/murphieslaw23/aurora/releases/latest)
[![Build status](https://github.com/murphieslaw23/aurora/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/murphieslaw23/aurora/actions/workflows/build.yml)
![Platform](https://img.shields.io/badge/platform-Fire%20TV%20%7C%20Android%20TV-00A8E1?style=flat-square)
![Android](https://img.shields.io/badge/Android-6.0%2B%20(API%2023)-3DDC84?style=flat-square&logo=android&logoColor=white)
![Permission](https://img.shields.io/badge/permission-INTERNET%20only-2EA44F?style=flat-square)
![APK size](https://img.shields.io/badge/APK-~67%20KB%20signed-8957E5?style=flat-square)
![Tests](https://img.shields.io/badge/tests-60%20passing-brightgreen?style=flat-square)

![Aurora home screen: Ocean slideshow photo, clock and weather, and a row of the five most-used apps](docs/screenshots/home.jpg)

Aurora is a from-scratch launcher for the Amazon Fire TV Stick (3rd Gen, Fire OS 7) and other
Android TV devices. It replaces the stock tile screen with a faded Unsplash slideshow, current
weather, time and date, and your five most-used apps. A **More** screen holds the full app grid,
search, hidden apps, and links such as Fire TV Settings.

It uses **no libraries and no AndroidX** — only Android framework views in Java — ships as a
**56 KB release APK (about 67 KB signed)**, and requests **one permission** (`INTERNET`), used only for photos and weather.

## Features

- **Slideshow home screen.** 18 curated Unsplash photos in five categories (Mountains, Forest,
  Ocean, Space, City) fill the screen, fading under a dark scrim so the text stays readable.
  Photos are requested as 1600×900 JPEG crops, rotate every 14 seconds with a 1.2 second
  crossfade, and keep the current photo while the home screen is in the background. Offline or
  before the first photo arrives, a static aurora sky is the fallback. A small credit line
  names the current category.
- **Time, date, weather.** A large light clock and the full date follow the device locale and
  12/24-hour setting. At the top right: a drawn weather icon (sun, moon, partly cloudy, cloud,
  fog, rain, snow, thunderstorm), temperature, condition, and city.
- **No location permission.** The city comes from your IP address (`ipwho.is`), then current
  conditions come from Open-Meteo. US locations use Fahrenheit, elsewhere Celsius. The result
  is cached locally for 30 minutes; while Home is visible, the cache is checked every 5 minutes
  and re-fetched once stale. If a fetch fails, the last cached value stays.
- **Five most-used apps.** Every launch from Home, More, or Search is counted locally. Apps
  pinned with **Pin to top** fill the first slots in pin order; the rest are sorted by launch
  count, then name. **More** and **Search** tiles sit on the same row.
- **More screen.** Link chips for Search, Screensaver, Fire TV Settings, and Hidden apps (N)
  sit above a 5-column, D-pad driven app grid with explicit directional movement and row
  scrolling (15 apps visible at once on 1080p). MENU or hold OK opens pin, hide, and app-info
  options. The hidden-apps view restores an app with OK and returns with focus on it.
- **Search.** Press SEARCH or type a letter or digit on Home. Filters installed apps as you type
  across label, package name, and activity class name. Also handles `ACTION_SEARCH`.
- **Screensaver.** `AuroraDreamService` is a standard `DreamService` ("Aurora Screensaver") with
  clock, date, aurora sky, and subtle burn-in drift. The Screensaver chip opens a full-screen
  preview; any key or touch returns.
- **Small and private.** Built for 1 GB RAM: icons load on one background thread, photos decode
  on one background thread in RGB_565 at up to 1600×900 (about 2.9 MB each), and drawing uses
  cached paint objects. 32-bit ARMv7 compatible. No analytics, accounts, or ads. Pins, hidden
  apps, launch counts, and the weather cache stay in local `SharedPreferences`.

## Screenshots

Taken on an Android TV 11 (API 30) emulator at 1920×1080, 320 dpi, with the debug build.
Click an image to open it full size.

| **Home** | **App menu (`MENU`)** |
| :---: | :---: |
| [![Home screen with Ocean slideshow photo and top-5 app row](docs/screenshots/home.jpg)](docs/screenshots/home.jpg) | [![App menu over the home screen with options Pin to top, Hide this app, App info](docs/screenshots/app-menu.jpg)](docs/screenshots/app-menu.jpg) |
| Ocean slideshow, live weather, top-5 row | Pin, hide, or inspect an app |
| **All apps** | **Search** |
| [![All apps screen with Search, Screensaver, Fire TV Settings chips and a 5-column app grid](docs/screenshots/all-apps.jpg)](docs/screenshots/all-apps.jpg) | [![Search screen with the query stream and two matching apps](docs/screenshots/search.jpg)](docs/screenshots/search.jpg) |
| Link chips above the 5-column app grid | Live filtering while typing |
| **Screensaver** | **Another slideshow category** |
| [![Aurora Screensaver with clock, date, and aurora sky](docs/screenshots/screensaver.jpg)](docs/screenshots/screensaver.jpg) | [![Home screen with City slideshow photo](docs/screenshots/home-city.jpg)](docs/screenshots/home-city.jpg) |
| Clock, date, aurora sky, burn-in drift | Categories rotate: here City instead of Ocean |

## Controls

| Remote key | Action |
| --- | --- |
| D-pad | Move focus |
| OK | Open the focused app or tile |
| MENU, or hold OK on an app | App menu: Pin to top / Remove pin, Hide this app, App info |
| SEARCH, or a letter/digit on Home | Open Search and start typing |
| BACK | Go back or close |

MENU on More or Search opens the home menu (Screensaver settings, Restore all hidden apps when
any are hidden, About Aurora).

## Build

Requirements: JDK 17, Android SDK Platform 34, Build-Tools 35.0.0. Gradle 8.13 is included
through the wrapper.

```bash
./gradlew assembleDebug        # app-debug.apk, application id dev.murph.aurora.debug
./gradlew testDebugUnitTest    # 60 pure-Java tests
./gradlew assembleRelease      # app-release-unsigned.apk, application id dev.murph.aurora
```

`local.properties` is not committed. Set `ANDROID_HOME`/`ANDROID_SDK_ROOT` or create
`local.properties` with `sdk.dir=/path/to/android-sdk`.

Outputs:

- `app/build/outputs/apk/debug/app-debug.apk` — debug-signed, ready to install (id `dev.murph.aurora.debug`)
- `app/build/outputs/apk/release/app-release-unsigned.apk` — unsigned (id `dev.murph.aurora`)

The [Aurora 2.0 release](https://github.com/murphieslaw23/aurora/releases/tag/v2.0) provides the
signed `aurora-2.0.apk` (66,571 bytes). To sign a local build, use `apksigner` from Build-Tools,
for example: `apksigner sign --ks release.jks app-release-unsigned.apk`.

The debug build uses the `.debug` suffix so it can sit next to a release install for testing.

## Install on a Fire TV Stick

Download the signed APK [`aurora-2.0.apk`](https://github.com/murphieslaw23/aurora/releases/download/v2.0/aurora-2.0.apk)
from the [Aurora 2.0 release](https://github.com/murphieslaw23/aurora/releases/tag/v2.0), enable
ADB debugging on the Fire TV, then install it:

```bash
adb connect <fire-tv-ip>:5555
adb install -r aurora-2.0.apk
```

If another Aurora build with a different signing key is installed (for example v1), uninstall it
first with `adb uninstall dev.murph.aurora`; this clears its pins and hidden apps.

Aurora registers as a HOME app. Press HOME and choose Aurora, or set it as the default home:

```bash
adb shell cmd package set-home-activity dev.murph.aurora/.HomeActivity
```

To go back to the stock launcher, uninstall Aurora with `adb uninstall dev.murph.aurora` and press
HOME. If you did not set Aurora as default, choose the stock launcher in the HOME chooser instead.
To test beside another install, build the debug APK with `./gradlew assembleDebug` and install
`app/build/outputs/apk/debug/app-debug.apk`; its HOME component is
`dev.murph.aurora.debug/dev.murph.aurora.HomeActivity`.

## Permissions and privacy

Aurora requests only `android.permission.INTERNET` (a normal permission with no prompt). It is
used for three hosts:

- `images.unsplash.com` — slideshow photos
- `ipwho.is` — city and approximate coordinates for the weather
- `api.open-meteo.com` — current weather

Aurora requests no location, storage, usage-access, account, or audio permissions (and no
`RECORD_AUDIO`; Alexa keeps the microphone). There are no trackers, ads, or accounts.

## Compatibility and design notes

- **Target device:** Fire TV Stick 3rd Gen (2020, `AFTSSS` / `sheldonp`), Fire OS 7.7.1.7
  (Android 9, API 28). minSdk 23 (Android 6.0+), targetSdk 28, Java 17, 32-bit compatible.
- Photos are loaded from Unsplash's CDN; each screen shows the category as a credit line.
- "App info" is shown only when the system resolves `APPLICATION_DETAILS_SETTINGS`. On the
  tested Fire TV Stick 3rd Gen (Fire OS 7.7.1.7) it opens
  `com.amazon.tv.settings.v2/.tv.applications.ApplicationsActivity`.
- Fire TV Settings opens `com.amazon.tv.settings.v2/.tv.device.DeviceActivity` on Fire OS, with
  `android.settings.SETTINGS` as fallback.
- On standard Android TV, Screensaver settings opens the dream picker. On Fire OS the dream
  settings intent is handled by Amazon's settings helper, so Aurora opens display settings.

## Verified

- `./gradlew assembleDebug testDebugUnitTest assembleRelease` passes.
- 26 JVM unit tests pass: AppSearch 10, GridNavigator 5, TopApps 5, WeatherCodes 4, PhotoSource 2.
- `aapt2` on both APKs: exactly one permission (`android.permission.INTERNET`), minSdk 23,
  targetSdk 28, HOME / LAUNCHER / LEANBACK_LAUNCHER filters, SEARCH filter, and the restricted
  `DreamService`. The release APK is not debuggable. Sizes: debug 99,732 bytes; unsigned
  release 55,784 bytes; signed release 66,571 bytes (v1, v2, and v3 signatures).
- All 18 photo URLs checked with `curl`: HTTP 200, `image/jpeg`, 1600×900.
- Emulator runs (Android TV AVDs on API 28 and API 30, 1920×1080 at 320 dpi, debug APK):
  - Home shows the fallback sky, then a faded fullscreen Unsplash photo. The credit rotates
    across categories (Mountains → Forest → Ocean → Space → City); the screenshots show Ocean
    and City.
  - Home shows the clock and locale date ("4:11 AM", "Thursday, December 24") and live weather
    from the network ("7°C", "Rain", "Dresden" with a rain icon). The screensaver shows the
    clock and the same locale date.
  - Top-5 row: after launching Streamflix, Streampunk, Play Store, Settings, and YouTube through
    Aurora, Home listed them in that order. Pins and hidden apps were also checked.
  - D-pad flow: More opens the 5-column grid with Search / Screensaver / Fire TV Settings chips
    (focus starts on the first app); UP + RIGHT reaches the chips; Screensaver preview opens and
    BACK returns.
  - MENU on an app shows its name with Pin to top, Hide this app, and App info. Hiding an app
    adds the "Hidden apps (1)" chip; restoring it closes the hidden view, returns focus to the
    restored app, and removes the chip.
  - SEARCH or typing opens Search; `stream` showed "2 results" (Streamflix, Streampunk).
  - No Aurora crashes or exceptions in logcat.
- **Physical Fire TV Stick 3rd Gen** (Fire OS 7.7.1.7, 1920×1080, signed release APK 2.0 set as
  the default HOME):
  - Verified: slideshow photos and category rotation (Forest, Ocean, City, Mountains, with
    crossfades); clock, German locale date, and live weather ("8°C", "Rain", "Dresden");
    top-5 row (pinned apps first; launching VLC from Search moved it into slot 4); Home,
    grid, and chip D-pad focus with scrolling across 34 apps; app menu and App info; Search
    filtering ("vlc" → 1 result) and opening the result; Screensaver preview (clock, date,
    aurora sky) with return-to-grid focus. One `meminfo` reading was about 57,700 KB PSS; no
    Aurora crashes or restarts in logcat.
  - Found on the device: Fire OS's keyboard (`com.amazon.tv.ime/.FireTVIME`) did not appear
    over the Search field, even after OK on the field and with `show_ime_with_hard_keyboard=1`
    (restored to 0). The field accepted adb-injected keys and filtered live, but typing with a
    remote was not possible in this test. Also, `cmd dreams` is not available on Fire OS and
    the system screensaver stays Amazon's, so the `DreamService` itself was not triggered there.
  - Not exercised on the device: Fire TV Settings chip, hidden apps, long-press OK, the
    5-minute weather refresh timer, offline fallback, and stale-weather display.

## Project layout

```
app/src/main/AndroidManifest.xml   only INTERNET; HOME, search, and DreamService entries
app/src/main/java/dev/murph/aurora/
  HomeActivity.java          default home: slideshow, weather, clock, top-5 apps
  AppGridActivity.java       all-apps grid with link chips; hidden-apps grid
  SearchActivity.java        app search + ACTION_SEARCH
  ScreensaverActivity.java   full-screen screensaver preview
  AuroraDreamService.java    DreamService screensaver
  DreamView.java             clock/date/aurora drawing for the screensaver
  SlideshowView.java         crossfading photo view
  SlideshowController.java   background photo loading and rotation timer
  PhotoSource.java           curated Unsplash URLs for five categories (pure Java)
  WeatherService.java        IP geolocation + Open-Meteo fetch + cache
  WeatherInfo.java           weather model and formatting
  WeatherCodes.java          WMO weather code to text/icon (pure Java)
  WeatherPanel.java          weather widget on the home screen
  WeatherIconView.java       drawn weather icons
  TopApps.java               top-5 ranking (pure Java)
  ChipView.java              pill-shaped link chip
  AuroraBackgroundView.java  static fallback aurora background
  AuroraPainter.java         sky, gradient, ribbon, and star drawing
  AppGridView.java           5-column D-pad grid with scrolling
  TileView.java              focusable icon + label tile
  AppMenu.java               shared pin/hide/app-info dialog
  AppRepository.java         background app and icon loading
  AppSearch.java             search normalization and ranking (pure Java)
  GridNavigator.java         grid movement math (pure Java)
  AppPrefs.java              pins, hidden apps, launch counts, weather cache
  PrefsCodec.java            strict JSON codec for stored prefs (pure Java)
  LoadCoordinator.java       single-flight loader coordination (pure Java)
  AppEntry.java              app model and component key format
  Ui.java                    system UI, app launch (records launch count), settings intents
app/src/test/java/dev/murph/aurora/
  AppSearchTest.java  GridNavigatorTest.java  TopAppsTest.java
  WeatherCodesTest.java  PhotoSourceTest.java  AppPrefsCodecTest.java
  WeatherValidationTest.java  AppEntryKeyTest.java  LoadCoordinatorTest.java
docs/screenshots/             README screenshots (1280×720 JPEG from the 1080p emulator)
```

## Credits

- Photos from [Unsplash](https://unsplash.com) (Unsplash License), loaded from the Unsplash CDN.
- IP geolocation by [ipwho.is](https://ipwho.is).
- Weather data by [Open-Meteo.com](https://open-meteo.com) (CC BY 4.0).

Aurora is not affiliated with Amazon, Google, or Unsplash.
