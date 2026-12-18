# PulseTrack — Agent & Engineering Guidelines

PulseTrack is a modular Android fitness, hydration, and training utility application built with modern Jetpack libraries and strict offline-first reliability.

## Technology Stack

- **Language & Compiler**: Kotlin 2.0.21, KSP 2.0.21-1.0.28, JVM Target 17 (JDK 17 toolchain via `org.gradle.java.home=/usr/lib/jvm/java-17-openjdk-amd64`)
- **Build**: AGP 8.7.3, Gradle 8.11.1, Version Catalog (`gradle/libs.versions.toml`), `compileSdk = 35`, `minSdk = 26`, `targetSdk = 35`
- **UI**: Jetpack Compose (BOM 2024.10.01), Material 3, Material Icons Extended, `kotlinx.collections.immutable`
- **Navigation**: Navigation Compose 2.8+ with Kotlinx Serialization type-safe routes
- **DI**: Dagger Hilt 2.52 (`hilt-work` 1.2.0 for workers)
- **Persistence**: Room 2.6.1 (SQLite + Coroutines Flow) & Jetpack DataStore Preferences 1.1.1
- **Sensors & Health**: Fused Location Provider (`play-services-location`), Android SensorManager (step counter, barometer), Health Connect (`androidx.health.connect:connect-client`)
- **Background & Widgets**: WorkManager 2.10.0, Jetpack Glance 1.1.1 (`glance-appwidget` + `glance-material3`)
- **Testing & Visual Verification**: JUnit 4, Coroutines Test, Robolectric 4.13, Roborazzi 1.32.2

## 11-Module Architecture Invariants

| Module | Namespace | Responsibility | Allowed Dependencies |
| :--- | :--- | :--- | :--- |
| `:core:model` | `com.pulsetrack.core.model` | Pure domain models, enums, `UiState`, `@Immutable` types | None (Compose runtime annotation & immutable collections only) |
| `:core:designsystem` | `com.pulsetrack.core.designsystem` | `PulseTrackTheme`, `PulseColors`, `PulseSpacing`, `PulseTypography`, reusable M3 components | `:core:model` |
| `:core:database` | `com.pulsetrack.core.database` | Room DB, entities, DAOs, mappers, seeder, `UserPreferencesDataStore`, Hilt DB module | `:core:model` |
| `:core:biometrics` | `com.pulsetrack.core.biometrics` | Pure Kotlin biometric math (BMR, TDEE, MET calories, hydration targets, elevation/pace math) | `:core:model` |
| `:core:sensors` | `com.pulsetrack.core.sensors` | GPS, barometer, step counter, foreground tracking service, Health Connect wrapper | `:core:model`, `:core:biometrics`, `:core:database` |
| `:feature:dashboard` | `com.pulsetrack.feature.dashboard` | Daily overview, customizable cards, PRs, cross-metric insights, profile/settings | `:core:*` |
| `:feature:tracking` | `com.pulsetrack.feature.tracking` | Live workout tracking, map/telemetry readouts, session history, privacy zones | `:core:*` |
| `:feature:hydration` | `com.pulsetrack.feature.hydration` | Dynamic hydration goals, quick-log vessels, drink factors, reminders | `:core:*` |
| `:feature:utility` | `com.pulsetrack.feature.utility` | Profiles ("Gym", "HIIT", "Daily Habits"), stopwatch, countdown/HIIT/chained timers, counters | `:core:*` |
| `:feature:widgets` | `com.pulsetrack.feature.widgets` | Jetpack Glance home-screen widgets and WorkManager widget updaters | `:core:model`, `:core:database`, `:core:biometrics` |
| `:app` | `com.pulsetrack.app` | Application class, Hilt root, `MainActivity`, top-level Navigation Compose graph | All `:core:*` and `:feature:*` |

**Hard Rules**:
1. Feature modules MUST NEVER depend on other feature modules.
2. `:core:model` and `:core:biometrics` MUST NOT depend on Room, Android Context, or UI toolkits (except stability annotations).
3. All cross-module data contracts live in `:core:model`.

## Documentation Lookup Rule

When verifying Android APIs, Compose APIs, or Jetpack library behavior, prefer fetching the `.md` version of official Android docs by appending `.md` to `developer.android.com` URLs (e.g., `https://developer.android.com/develop/ui/compose/performance.md`) before guessing API signatures.

## Visual Verification Rule (Roborazzi)

Every UI component library and feature screen MUST have Roborazzi screenshot tests capturing PNGs under `artifacts/screenshots/` covering:
1. **Light Mode** (`darkTheme = false`)
2. **OLED Dark Mode** (`darkTheme = true, oledDark = true`)
3. **Accessibility Font Scale 1.5x** (`fontScale = 1.5f`)

Run `./gradlew recordRoborazziDebug` to generate/update screenshots and inspect output PNGs for clipped text, overlapping badges, or poor contrast before committing.

## Strict Git Hygiene

- Use **single-line Conventional Commits only**: `type(scope): short imperative summary` (maximum 72 characters).
- Allowed types: `feat`, `fix`, `refactor`, `test`, `docs`, `chore`, `perf`, `style`, `build`, `ci`.
- **STRICTLY FORBIDDEN**: multi-line commit bodies, bulleted changelogs, or any `Co-Authored-By:` / AI attribution trailers.
- Always run `./gradlew assembleDebug testDebugUnitTest` (and `recordRoborazziDebug` for UI changes) using Java 17 (`JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64`) before committing.
