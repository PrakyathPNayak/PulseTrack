---
name: android-feature-scaffold
description: Scaffold a clean UDF Android feature module with Hilt ViewModel, UiState, Navigation Compose 2.8+ type-safe route, and Roborazzi tests.
---

# Android Feature Scaffold Skill

## Standard Feature Module Structure
For `:feature:<name>` (`com.pulsetrack.feature.<name>`):
1. **Navigation**: Define `@Serializable data object <Feature>Route` (or `@Serializable data class` for arguments) and `fun NavGraphBuilder.<feature>Screen(...)`.
2. **State & Events**:
   - Define an `@Immutable data class <Feature>UiState(...)` using `ImmutableList` for lists.
   - Wrap async screen state in `UiState<T>` (`Loading`, `Success`, `Error`) from `:core:model`.
   - Model user intents via a sealed interface `<Feature>Action` or explicit ViewModel methods.
3. **ViewModel**:
   - Annotate with `@HiltViewModel`.
   - Expose `val uiState: StateFlow<UiState<...>>` built with `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)`.
4. **Screen Composables**:
   - Split stateful `<Feature>Route(viewModel: ... = hiltViewModel())` (collects via `collectAsStateWithLifecycle()`) from stateless `<Feature>Screen(state: ..., onAction: ...)`.
   - Stateless `<Feature>Screen` enables fast, deterministic Roborazzi screenshot tests without Hilt or DB setup.
5. **Testing**:
   - Unit test the ViewModel with `StandardTestDispatcher` and fake repositories/DAOs.
   - Add Roborazzi screenshot tests for `<Feature>Screen` in Light, OLED Dark, and 1.5x font scale.
