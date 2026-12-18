---
name: biometric-math-tdd
description: Write pure-Kotlin, TDD-verified biometric, metabolic, hydration, and telemetry math in :core:biometrics.
---

# Biometric Math TDD Skill

## Principles
1. **Pure Kotlin, zero Android framework dependencies**: All formulas in `:core:biometrics` take immutable primitives or `:core:model` types and return deterministic outputs.
2. **Write unit tests first**: Cover nominal values, boundary conditions (zero weight, zero duration, negative elevation deltas, extreme temperatures), and metric/imperial unit conversions.
3. **Document physiological formulas**:
   - **BMR**: Mifflin-St Jeor equation (Male: `10*kg + 6.25*cm - 5*age + 5`; Female: `- 161`; Non-binary/Unspecified: midpoint `- 78`).
   - **Active Calories**: MET-based calculation (`MET * 3.5 * weightKg / 200 * durationMinutes`) adjusted for activity type, speed/pace, and grade/elevation gain.
   - **Hydration Target**: Base `35 ml/kg` (clamped reasonably) + sweat/exercise bonus (active calories or exercise minutes) + climate/altitude adjustments, returning a structured `HydrationGoalBreakdown`.
   - **Effective Hydration**: Multiply logged `amountMl` by `DrinkType.hydrationFactor` (`WATER` 1.0, `ELECTROLYTES` 1.1, `TEA_COFFEE` 0.8, `SUGARY_ALCOHOLIC` 0.5).
   - **Elevation & Distance**: Haversine distance filtering GPS jitter, barometric pressure-to-altitude formula with hysteresis deadband (`>= 1.5m`) to avoid sensor noise inflation.
4. **Avoid floating-point flakiness**: Assert with explicit tolerances (`assertEquals(expected, actual, 1e-3)`).
