---
name: sensor-foreground-service
description: Implement resilient Android 14+ foreground tracking services, location/barometer/step sensors, and Health Connect sync.
---

# Sensor & Foreground Service Skill

## Guidelines
1. **Foreground Service Contract**:
   - Declare `android:foregroundServiceType="location|health"` on the tracking service in `:core:sensors` manifest.
   - Declare `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_HEALTH`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACTIVITY_RECOGNITION`, and `POST_NOTIFICATIONS`.
   - Verify runtime permissions before calling `ServiceCompat.startForeground(...)`. If location is denied, start only permitted types or degrade to in-process sensor tracking.
2. **Sensor Fusion & Fallbacks**:
   - Prefer `Sensor.TYPE_PRESSURE` (barometer) with a low-pass filter and 1.5m hysteresis for elevation; fall back to smoothed GPS altitude when absent.
   - Compute step deltas from `Sensor.TYPE_STEP_COUNTER` relative to the session baseline (handle reboot reset where new value < baseline).
   - Filter GPS points with poor accuracy (`accuracyMeters > 35f`) or impossible speed spikes.
3. **Privacy Zones**:
   - Mask/trim start and end `LocationPoint`s falling within active `PrivacyZone` circles before sharing or exporting tracks, while keeping internal distance accurate.
4. **Monotonic Timing**:
   - Track active vs paused time with `SystemClock.elapsedRealtime()` so wall-clock jumps never corrupt workout duration or pace.
5. **Health Connect**:
   - Guard all calls with `HealthConnectClient.getSdkStatus(context) == SDK_AVAILABLE`.
   - Treat Health Connect sync as best-effort with clear permission status reporting.
