---
trigger: model_decision
description: Android lifecycle, monotonic clock, permissions, sensor fallback, and Android 14+ foreground service safety rules.
---

# Android Lifecycle & Hardware Safety Rules

1. **Monotonic clocks for durations**: Always use `SystemClock.elapsedRealtime()` (or `SystemClock.elapsedRealtimeNanos()`) for stopwatches, countdown/HIIT timers, lap splits, and workout elapsed time. Never compute durations by subtracting `System.currentTimeMillis()`, which jumps on NTP/timezone/DST updates. Use `System.currentTimeMillis()` strictly for wall-clock timestamps (`startedAtEpochMs`, `loggedAtEpochMs`).
2. **Graceful permission denials**:
   - Never assume location, activity recognition, or notification permissions are granted.
   - Handle one-time grants, "Don't ask again" permanent denials, and background location denials gracefully by degrading cleanly (e.g., manual entry, step-only tracking, or clear rationale UI with a Settings deep link).
3. **Missing hardware & API fallbacks**:
   - Check `SensorManager.getDefaultSensor(...) != null` before registering listeners.
   - **No barometer (`TYPE_PRESSURE`)**: Fall back smoothly to GPS altitude smoothing for elevation gain/loss.
   - **No hardware step counter (`TYPE_STEP_COUNTER`)**: Fall back to accelerometer-based estimation or GPS stride estimation, or show unavailable state cleanly.
   - **Health Connect unavailable / unsupported**: Check `HealthConnectClient.getSdkStatus(context)` before creating a client; never crash on devices without Health Connect installed.
4. **Android 14+ (API 34+) Foreground Service Types**:
   - Every foreground service MUST declare explicit `android:foregroundServiceType` in `AndroidManifest.xml` (e.g., `location|health` for workout tracking, `specialUse` or `shortService` where applicable) along with matching `FOREGROUND_SERVICE_*` permissions.
   - Call `ServiceCompat.startForeground(service, id, notification, foregroundServiceType)` ONLY after verifying the required runtime permissions (e.g., `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` for `FOREGROUND_SERVICE_TYPE_LOCATION`) are granted; otherwise abort startup cleanly without crashing with `SecurityException`.
5. **Process death & configuration survival**: Persist active stopwatch/timer anchor timestamps and active workout sessions to Room/DataStore so recovery after process death is deterministic.
