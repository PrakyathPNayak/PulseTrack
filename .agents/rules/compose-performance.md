---
trigger: model_decision
description: Jetpack Compose performance, stability, state collection, and numeric typography rules for PulseTrack.
---

# Compose Performance Rules

1. **Annotate UI models with `@Immutable`**: Every state class, domain model passed to Composables, and UI event model must be `@Immutable` (or `@Stable` when backed by `State` holders). Never pass mutable collections (`MutableList`, `ArrayList`, `HashMap`) into Composables.
2. **Use `kotlinx.collections.immutable`**: Expose `ImmutableList<T>` / `PersistentList<T>` in UI state models so the Compose compiler infers strong stability and skips recomposition.
3. **Always provide `key` and `contentType` in Lazy layouts**:
   ```kotlin
   items(
       items = sessions,
       key = { it.id },
       contentType = { "tracking_session" },
   ) { session -> ... }
   ```
4. **Lifecycle-aware state collection**: Always collect `StateFlow` in Compose with `collectAsStateWithLifecycle()` from `androidx.lifecycle:lifecycle-runtime-compose`. Never use bare `collectAsState()` for repository or ViewModel flows.
5. **Tabular numerals for live telemetry**: All dynamic numbers (timers, pace, heart rate, steps, calories, hydration ml, counters) MUST use typography styles with `fontFeatureSettings = "tnum"` (`PulseTypography` metric styles) to eliminate horizontal jitter during tick updates.
6. **Defer state reads**: For rapidly changing values (animated progress, live stopwatch ticks, scroll offsets), read state inside `Modifier.drawBehind`, `Modifier.graphicsLayer`, or lambda-based modifiers rather than top-level composition scopes.
7. **Remember derived calculations & callbacks**: Use `remember` / `derivedStateOf` for list filtering/sorting or scroll-threshold checks, and pass method references or remembered lambdas to child Composables.
