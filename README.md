# Orbitly for Android

A native Android app (Kotlin + Jetpack Compose, Material 3) ported from the
[MoonPhase](https://github.com/jamieharwood/MoonPhase) Spring Boot dashboard and its
[Ubuntu desktop port](https://github.com/jamieharwood/MoonPhase-uBuntu).
It shows the same astronomy data, computed on the device, and includes a **Wear OS watch app**
(Samsung Galaxy Watch 4 or newer, or any Wear OS 3+ watch) with a Tile and astronomy complications,
and the **Orbitly Mission watch face**.

## Features

| Card | Contents |
|---|---|
| 🌙 **Moon Phase** | Illumination %, phase name, an animated moon with a live terminator and twinkling stars (or the original ASCII art), progress through the lunar cycle with a phase strip, the exact dates of the next new and full moon, Earth–Moon distance, next moonrise and moonset (local time), and supermoon / perigee / apogee badges |
| 🌠 **Radiant sky** | Active and upcoming meteor showers, peak rate, radiant sketch with guide stars, and moonlight rating |
| 🌊 **Earth–Moon Tides** | Equilibrium tide for the lunar month, play and scrubber, spring and neap dates, and local high/low estimates for the saved location |
| 🌙 **Tonight** | Planets and the Moon for the night ahead, with altitude and compass direction |
| ☀️ **Solar System in Motion** | Orrery plus Mercury → Pluto distance from the Sun with light travel time |
| 🌍 **Earth** | Orbital speed, daylight hours, sunrise/sunset (UTC), axial tilt |
| **Aurora & space weather** | Kp, G-scale, observed and forecast bars, solar-wind Bz, speed and density |
| **Solar activity** | GOES X-ray flare class, 24-hour peak, sparkline and sunspot number |
| 🛰️ **Near Earth** | ISS / Tiangong / Hubble altitudes from live TLEs, Starlink and Kuiper counts, total objects in orbit, people on each spacecraft (★ = aboard the ISS), next crewed flight |
| 🛰️ **Overhead** | Ground tracks of ISS, Tiangong and Hubble, and passes above 10° in the next 48 hours |
| 🚀 **Deep Space** | James Webb (live from JPL Horizons), Voyager 1 & 2 and New Horizons, as distances from Earth |
| 📅 **Upcoming Events** | Solstices, perihelion and aphelion, sorted by days remaining |
| 🌠 **Meteor Showers & Eclipses** | Next meteor shower peaks (with Moon interference, radiant and viewing hint) and solar/lunar eclipses to 2030 |
| 🚀 **Upcoming launches** | Launch Library 2 list from The Space Devs |
| 🪨 **Close approaches** | NASA/JPL CNEOS approaches still ahead, in lunar distances |
| ☄ **Bright comets** | Upcoming COBS comets at magnitude 10 or brighter |
| 📊 **Historical Data** | Chart of stored metrics including tidal index, CSV export, *Populate past* backfill, reset |

Other features:

- **Banner menu**: the web dashboard's hamburger opens theme chips, night mode, units, dashboard layout (reorder, hide, reset), notifications and support links.
- **Units**: AU, km or miles for Solar System and Deep Space distances.
  Near-Earth values (the Moon, orbit altitudes, James Webb) are always in km or miles, never AU.
- **Themes**: Material You, or one of the web dashboard's ten palettes (Classic,
  Light, Monochrome, Mission Blue, Sky, Neon, Daylight, Indigo, Copper, Gold). Night mode overrides them.
- **Card order**: long-press a card to drag it, or use the layout list in the menu. Saved on this device.
- **Refresh**: pull down on the dashboard or tap ⟳. Calculated values update every minute.
  Live feeds are cached (Kp for 15 minutes, James Webb for 1 hour, LEO and crew for 6 hours).
- **Background refresh**: a WorkManager job runs about every 6 hours when online.
  It saves history (at most one snapshot per 12-hour UTC window, as in the original),
  sends notifications for aurora storms (Kp ≥ 5) and the full moon tonight or tomorrow, and pushes to Awtrix if enabled.
- **Settings**: location, dark red night mode (also in the menu), history on/off and retention, notifications, Awtrix clock push.
- **Languages**: English, Spanish, German, French and Portuguese, following the system language (Android 13+ per-app language setting too).
- **Home-screen widgets**: long-press the home screen → *Widgets* → *Orbitly*:
  - **Moon phase** (2×2): tonight's Moon, phase name, illumination and days to full moon.
  - **Sky tonight** (4×2): the Moon with its phase, % lit and age, the next full moon,
    sunrise–sunset in local time, aurora Kp (red during a storm) and, when taller, the ISS
    altitude, people in space and the Moon's distance.

  - **Sky calendar**: the next meteor showers and eclipses with a day countdown.

  All are resizable, open the app when tapped, redraw every hour, and update straight away
  when the app or the background job refreshes.

  ![Moon phase and Sky tonight widgets](docs/widgets.png)
- Phones, tablets and foldables: cards reflow into columns on wide screens, including cover and inner Fold sizes. Uses Material You colours on Android 12 and later.
- Footer links the Snap desktop app and the Home Assistant HACS integration.

Requires Android 8.0 (API 26) or later.

### Accuracy

The calculations in `core/Astro.kt` are the same as the MoonPhase web app's and are checked against
[JPL Horizons](https://ssd.jpl.nasa.gov/horizons/) by `EphemerisAccuracyTest`, using the same
reference values:

| Quantity | Method | Typical error vs Horizons |
|---|---|---|
| Planet distances (Sun and Earth) | JPL Keplerian element tables, full 3-D Kepler solution | ≤ 0.2 % |
| Moon distance | Lunar orbit plus principal perturbations | ≤ ~600 km |
| Moon illumination / phase | True Sun–Moon elongation | < 0.1 %; new/full moon within minutes |
| Voyager 1 & 2, New Horizons | Two-body motion from Horizons state vectors (2026) | ≤ 0.02 AU, 2020–2035 |
| James Webb | Fetched live from Horizons (its L2 halo orbit can't be modelled offline) | exact; "—" when offline |
| Sunrise, sunset, day length | NOAA solar position with standard refraction | ≈ 1–2 min |

The Mission watch face can't run the full ephemeris, so it uses the mean lunar elongation plus
its six largest periodic terms (Meeus, *Astronomical Algorithms*, ch. 48): within 0.4° of the app,
so its moon and phase name match the app except within about an hour of a phase boundary.

### Orbitly Pro

The app is free; a one-time £2.99 in-app purchase (`orbitly_pro`) unlocks the home-screen widgets,
the meteor and eclipse calendar, the watch complications and Tile, night mode and the history
charts with CSV export. See [PUBLISHING.md](PUBLISHING.md#orbitly-pro-in-app-product) for the Play
Console setup and [`data/Pro.kt`](app/src/play/java/io/github/jamieharwood/moonphase/data/Pro.kt) <!-- pragma: allowlist secret -->
for the billing code. Debug builds have a switch in the Pro dialog to unlock it without Play.
The Amazon Fire (`amazon`) flavor ships with every Pro feature unlocked and does not include
Google Play Billing or Play services.

## Build and install

You need the Android SDK (platform 36, build-tools 36), from Android Studio or the
command-line tools. The build compiles with a **JDK 21** Gradle toolchain. Gradle finds
any installed JDK 21, including IntelliJ's `~/.jdks`, and downloads one automatically
if none is found. Your default `java` can be just a runtime (for example Ubuntu's
`openjdk-21-jre`).

```bash
git clone https://github.com/jamieharwood/MoonPhase-android.git
cd MoonPhase-android
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # or set ANDROID_HOME

./gradlew test                         # JVM unit tests for the calculations and parsers
./gradlew :app:assemblePlayRelease     # Play phone → app/build/outputs/apk/play/release/app-play-release.apk (minified)
./gradlew :app:assembleAmazonRelease   # Amazon Fire → app/build/outputs/apk/amazon/release/app-amazon-release.apk
./gradlew :wear:assembleRelease        # watch → wear/build/outputs/apk/release/wear-release.apk
```

Install on a phone with USB debugging enabled:

```bash
adb install -r app/build/outputs/apk/play/release/app-play-release.apk
```

Or copy the APK to the phone and open it (allow *Install unknown apps* for your file manager when prompted).

> Without a `keystore.properties` file the release build is signed with the local **debug** key
> so it installs straight away. To publish on Google Play, see [PUBLISHING.md](PUBLISHING.md)
> (upload key, app bundles, store listing, privacy policy and testing requirements).

## Project layout

```
core/src/main/java/io/github/jamieharwood/moonphase/      shared by phone and watch
  Astro.kt              deterministic calculations (ported from MoonPhaseModule/*.java)
  data/LiveFetcher.kt   NOAA Kp, JPL Horizons (JWST), TLE API, people-in-space feeds (cached; TLE requests one at a time)
app/src/main/java/io/github/jamieharwood/moonphase/       phone app
  MainActivity.kt       Compose activity, toolbar, dialogs, theme
  MainViewModel.kt      state, refresh, history, CSV export
  data/WearSync.kt      sends location/units to the watch (play flavor; amazon is a no-op)
  data/History.kt       SQLite history store (original SnapshotDocument field names), CSV, backfill
  data/Background.kt    notifications and the periodic WorkManager refresh
  data/Awtrix.kt        optional Awtrix clock push
  data/Settings.kt      SharedPreferences settings
  ui/Dashboard.kt       the cards
  ui/Graphics.kt        Canvas-drawn moon and history chart
  ui/SettingsScreen.kt  settings
  widget/Widgets.kt     home-screen widgets (Jetpack Glance)
  widget/WidgetData.kt  widget data, moon bitmap, update-all
wear/src/main/java/io/github/jamieharwood/moonphase/wear/  watch app
  WearActivity.kt       Compose for Wear OS screen
  MoonTileService.kt    Tile
  MoonComplicationService.kt  moon phase complication
  AstroComplications.kt the other 12 astronomy complications
  WearSettings.kt       settings received from the phone
watchface/                                                 Orbitly Mission watch face (Watch Face Format, no code)
  tools/generate.py     writes res/raw/watchface.xml, the 29 moon images, the dial and the preview
  src/main/res/font/    Barlow Condensed (SIL Open Font License, see FONT-LICENSE-OFL.txt)
core/src/test/…/AstroTest.kt, app/src/test/…/HistoryTest.kt  unit tests
```

## ⌚ Wear OS watch app

The `wear` module is a standalone watch app, installed separately from the phone app.

- **App**: moon disc, phase, illumination and age, then scrollable cards for the next full moon,
  sunrise/sunset and daylight, aurora Kp (red during a storm), ISS altitude and crew, people in
  space by spacecraft, Moon distance, upcoming solstices and apsides, Voyager 1, and Earth's speed.
  Tap **Refresh** at the bottom to reload the live data.
- **Tile**: swipe left from the watch face and add *Moon phase*. It shows the phase, an
  illumination ring and the days to full moon. Tap it to open the app.
- **Complications**: long-press your watch face → *Customise* → choose a complication slot →
  *Orbitly*, then pick one of:

  | Complication | Shows | Ring |
  |---|---|---|
  | Moon phase | illumination and days to full moon, or the phase name | illumination |
  | Moon illumination | `93%` LIT | 0–100 % |
  | Days to full moon | `3D` FULL | through the cycle |
  | Moon age | `12D` AGE | 0–29.5 days |
  | Moon distance | `384k` MOON KM | perigee → apogee |
  | Next sunrise / sunset | `07:38` SUNRISE (local time) | |
  | Daylight hours | `8.3H` DAYLIGHT | 0–24 h |
  | Days to solstice | `30D` SOLSTICE | |
  | Earth orbital speed | `30.28` KM/S | aphelion → perihelion |
  | Voyager 1 distance | `169` VGR1 AU | |
  | Aurora Kp index* | `2.7` KP | 0–9 |
  | ISS altitude* | `418` ISS KM | |
  | People in space* | `10` IN SPACE | |

  \* needs the internet; shows "—" when the watch is offline. Distances follow the units set
  on the phone.
- **Settings from the phone**: when the phone app is installed, its location and units are sent
  to the watch over the Wear OS Data Layer. Open the phone app once to sync them. Without it,
  the watch uses Greenwich and AU.

The watch fetches live data over its own Wi-Fi/LTE, or through the phone over Bluetooth.

### Install on a Galaxy Watch

1. On the watch, open **Settings → About watch → Software information** and tap **Software version**
   five times to enable Developer options.
2. Open **Settings → Developer options**, turn on **ADB debugging** and **Wireless debugging**
   (the watch and this computer must be on the same Wi-Fi network).
3. In **Wireless debugging**, tap **Pair new device**, then on the computer run:

   ```bash
   adb pair <ip>:<pairing-port>      # enter the 6-digit code shown on the watch
   adb connect <ip>:<port>           # the address shown on the Wireless debugging screen
   ```

4. Build and install the watch app (use `-s <ip>:<port>` if the phone is also connected):

   ```bash
   ./gradlew :wear:assembleRelease
   adb -s <ip>:<port> install -r wear/build/outputs/apk/release/wear-release.apk
   ```

5. Turn **Wireless debugging** off again when you're done, because it drains the battery.

The phone and watch APKs share the package name `io.github.jamieharwood.moonphase` and must be
signed with the same key for settings sync to work. Building both on one machine takes care of this.

## 🚀 Orbitly Mission watch face

![Watch face, active and always-on](watchface/store/screenshot-active.png)

A black-and-white, mission-control style digital watch face, in the `watchface` module:

- Large condensed digital time (12/24 h follows the watch), a seconds arc around the minute ring,
  the date, and a UTC readout.
- The Moon as it looks tonight (29 images, one per day of the cycle) and the phase name.
- Five complication slots. By default they show Moon illumination, days to full moon, aurora Kp,
  ISS altitude and the next sunrise/sunset from the Orbitly watch app. When that app isn't
  installed they fall back to battery, date, steps and sunrise/sunset. Tap and hold the watch face
  → *Customise* to change any of them.
- Free and Pro: the face itself is free, and shows the time, date and Moon for everyone. The
  Orbitly complications are part of Orbitly Pro: until Pro is unlocked in the phone app they send
  `PRO` and the face hides those slots (other watch faces show them as *PRO / LOCKED*). System
  complications chosen in *Customise* always show.
- Always-on mode dims everything and hides the seconds arc.

It uses Google's **Watch Face Format** (required for new watch faces on Play since January 2026),
so it has no code and needs Wear OS 5 or later (format version 2). It is a separate app
(`io.github.jamieharwood.moonphase.watchface`), as Play requires. To change the design, edit
`watchface/tools/generate.py` and run `python3 watchface/tools/generate.py` (needs Pillow).

Install it on the watch (after pairing as above), then set it from the watch face picker, or:

```bash
./gradlew :watchface:assembleRelease
adb -s <ip>:<port> install -r watchface/build/outputs/apk/release/watchface-release.apk
adb -s <ip>:<port> shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE \
  --es operation set-watchface --es watchFaceId io.github.jamieharwood.moonphase.watchface
```

## Differences from the web app

- No server, REST API or MongoDB connection. History is kept on the device in SQLite,
  using the same metric names, and can be exported as CSV.
- The Claude moon-phase cross-check is not included. The calculated phase was always the one displayed anyway.
- Cleartext HTTP is allowed only so a plain-HTTP Awtrix clock on the local network can be reached.
  Every data feed uses HTTPS.
