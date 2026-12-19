# PulseTrack

**Offline-first telemetry, fitness & utility studio for Android.**

PulseTrack brings biometric calorie/hydration modeling, Strava-style GPS route tracking with interactive OpenStreetMap layers, heatmaps, interval timers, and Glance home widgets together in a privacy-first, true-OLED dark Android app — with **no accounts, no cloud uploads, and zero tracking SDKs**.

---

## Key Features

- **Adaptive Brand, 5-Tab Shell & True-OLED Dark UI**
  - Clean 5-tab bottom navigation: **Home**, **Track**, **Water**, **Food**, and **Studio**.
  - Custom adaptive launcher icon (circle, squircle, teardrop, and Android 13+ Material You monochrome) with consistent semantic metric colors:
    - **Coral (`#FF6B4A`)** — Calories, active burn & nutrition intake
    - **Electric Lime (`#A3E635`)** — Steps, pace & distance
    - **Emerald (`#10B981`)** — Elevation & barometric climb
    - **Hydration Cyan (`#06B6D4`)** — Water & dynamic fluid targets
    - **Violet (`#8B5CF6`)** — Utility Studio timers & counters
  - Tabular numerals (`tnum`), `>= 48dp` touch targets, and full Light / OLED Dark / System theme support tested at 1.0x and 1.5x font scale.

- **In-App Tutorial & Skippable Permissions Hub**
  - 5-page interactive walkthrough covering privacy, biometrics, maps, hydration/studio, and runtime permissions.
  - Every permission (**Location**, **Activity Recognition**, **Notifications**, and optional **Health Connect**) is clearly explained and individually grantable or skippable anytime.
  - Re-openable anytime from **Profile & Settings → App Tutorial & Permissions**.

- **Dashboard & Scientific Biometric Engine**
  - Customizable telemetry cards, 7-day cross-metric insights, personal records, and streaks.
  - Live **Mifflin-St Jeor** BMR/TDEE, **ACSM** active calorie calculations, and GPS-calibrated adaptive stride length (exponential moving average).
  - Automatic weight-history recalibration and circular **Privacy Zones** that trim home/office coordinates on GPX export.

- **Interactive Maps, Tracking & Location History**
  - Switchable road & topographic map layers (**OpenStreetMap Roads**, **OLED Dark Roads**, **OpenTopoMap Trails**, and **Offline Vector Grid**) powered by OSMDroid.
  - Multi-path **Explore Map** with corridor density heatmaps, smart **Auto-Pause** (Moving vs Elapsed time), **2.5m barometric hysteresis**, and Strava-style save review (title, activity type, RPE 1–10, notes).

- **Nutrition & Calorie Tracker (FatSecret v5 + Offline Catalog)**
  - Daily energy balance ring driven by live **TDEE + active workout calories**, goal modes (**Lose / Maintain / Gain**), customizable macro splits, and custom daily calorie targets.
  - Powered by **FatSecret OAuth 2.0 + Food Detail API v5** (with v4 fallback) and **Food Search v3** (with v1 fallback), plus direct `food_id` lookup.
  - Built-in **61-food offline catalog**, custom food creator, quick add, favorites/recents, extended micronutrient facts, allergen/preference tags, and a 7-day calorie trend chart — fully usable offline even without API keys.
  - Live **Nutrition & Calories** summary card and protein/fueling insights integrated directly on the **Home** dashboard.

- **Hydration, Utility Studio & Home Widgets**
  - Dynamic daily hydration target adjusted for exertion calories and elevation gain, with beverage hydration multipliers and smart reminders.
  - Monotonic stopwatches with laps, HIIT & chained timer queues with TTS voice cues/haptics, daily habit counters, and Glance home-screen widgets.

---

## Architecture

Multi-module Kotlin + Jetpack Compose + Material 3 + Hilt + Room (SQLite) + DataStore project:

```text
fitnessTracker/
├── app/                     # App shell, navigation, WorkManager startup, adaptive icon
├── core/
│   ├── model/               # Pure immutable domain models & enums
│   ├── designsystem/        # PulseTrackTheme, semantic tokens, PulseCard, brand mark
│   ├── database/            # Room schema (with migrations), DAOs, DataStore preferences
│   ├── biometrics/          # BMR/TDEE, ACSM kcal, hydration, stride, barometric math
│   └── sensors/             # Foreground GPS/step/barometer tracking & Health Connect
├── feature/
│   ├── dashboard/           # Onboarding, tutorial/permissions hub, dashboard, profile & export
│   ├── tracking/            # Live recording, OSM maps, history explorer, session detail
│   ├── hydration/           # Dynamic ring, drink logging, reminders & trends
│   ├── nutrition/           # FatSecret v5/v3 client, 61-food offline catalog, calorie & macro UI
│   ├── utility/             # Stopwatches, HIIT/chained timers, daily counters
│   └── widgets/             # Glance home widgets & periodic refresh worker
└── .github/workflows/
    └── android-release.yml  # Automated unit tests, debug APK builds & GitHub Releases
```

---

## Local Build & Verification

### Prerequisites
- **JDK 17** (Temurin / OpenJDK 17)
- **Android SDK** (compileSdk 35, minSdk 26)
- `local.properties` pointing to your local Android SDK (`sdk.dir=/path/to/Android/Sdk`)

### Common Commands
```bash
# Assemble debug APK
./gradlew assembleDebug

# Run unit tests across all modules
./gradlew testDebugUnitTest --no-parallel

# Record / update Roborazzi screenshots
./gradlew recordRoborazziDebug --no-parallel
```

The installable debug APK is generated at:
`app/build/outputs/apk/debug/app-debug.apk`

### FatSecret API Setup (Optional)
PulseTrack works fully offline using its built-in 61-food catalog and custom foods. To enable live FatSecret cloud search and Food Detail v5 lookups:

1. Create OAuth 2.0 credentials on the [FatSecret Platform Portal](https://platform.fatsecret.com/).
2. **Local builds**: Add the keys to your gitignored `local.properties`:
   ```properties
   fatsecret.clientId=YOUR_CLIENT_ID
   fatsecret.clientSecret=YOUR_CLIENT_SECRET
   ```
3. **GitHub Actions / CI**: Configure repository secrets `FATSECRET_CLIENT_ID` and `FATSECRET_CLIENT_SECRET` (forks build safely with empty strings when unset).
4. **In-app override**: You can also enter credentials or an optional proxy base URL inside **Food → Settings**.
5. **IP Allowlist note (error code `21`)**: FatSecret enforces IP allowlisting for direct OAuth requests (`Invalid IP address detected`). If your mobile carrier or Wi-Fi IP is blocked, PulseTrack surfaces the detected IP with a one-tap **Copy IP** button so you can add it in the FatSecret dashboard, or you can route requests through your own proxy URL — offline catalog and custom foods remain usable immediately.

---

## Permissions & Privacy

PulseTrack is **100% offline-first**. All workouts, biometric profiles, hydration logs, weight history, and timers remain on-device in local SQLite & DataStore:

| Permission | Purpose | Optional? |
| --- | --- | --- |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | GPS route tracking, pace/distance & Explore Map history | Yes (skippable) |
| `ACTIVITY_RECOGNITION` (API 29+) | Background hardware step counting & activity detection | Yes (skippable) |
| `POST_NOTIFICATIONS` (API 33+) | Live workout notification, hydration nudges & timer alerts | Yes (skippable) |
| **Health Connect** | Two-way sync for steps, calories, hydration & weight | Yes (optional) |

You can deny or skip every permission during onboarding and still use biometrics, hydration logging, utility timers, and manual logs offline.

---

## Automated GitHub Releases

Every push and pull request runs [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml):

1. Runs `./gradlew testDebugUnitTest assembleDebug --no-parallel` on Ubuntu with Temurin JDK 17.
2. Uploads a sideload-ready APK (`PulseTrack-<tag-or-sha>-debug.apk`) and unit test reports as workflow artifacts.
3. **Rolling builds on `main`**: Updates the **`latest`** pre-release on GitHub Releases so the newest APK is always one click away.
4. **Tagged releases (`v*`)**: Push a tag such as `git tag v1.0.0 && git push origin v1.0.0` to publish a full GitHub Release with auto-generated release notes and the attached APK.
