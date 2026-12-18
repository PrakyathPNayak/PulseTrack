---
name: material3-design-system
description: Build and extend PulseTrack's Material 3 OLED-dark and light design system tokens and reusable components.
---

# Material 3 Design System Skill

## Core Tokens (`:core:designsystem`)
- **Theme entry point**: `PulseTrackTheme(darkTheme: Boolean, oledDark: Boolean = true, dynamicColor: Boolean = false)`
- **OLED Dark Palette**:
  - Background: `#000000` (true black)
  - Surface / Card: `#111315`
  - Surface Variant / Elevated: `#191D21`
  - Hairline Border (1dp): `#1F2429`
- **Light Palette**: Crisp neutral light canvas (`#F7F8FA` background, `#FFFFFF` cards, `#E2E6EC` hairline borders).
- **Semantic Telemetry Palette (`PulseColors`)**:
  - Calories / Exertion: `#FF6B4A` (Coral Orange)
  - Steps / Movement: `#A3E635` (Electric Lime)
  - Elevation / Terrain: `#10B981` (Emerald Teal)
  - Hydration: `#06B6D4` (Cyan Blue)
  - Utility Accent Violet: `#8B5CF6`
  - Utility Accent Amber: `#F59E0B`
- **Spacing**: Strictly adhere to the 8dp grid via `PulseSpacing` (`xs = 4.dp`, `sm = 8.dp`, `md = 16.dp`, `lg = 24.dp`, `xl = 32.dp`).
- **Typography**: All numeric telemetry must use `PulseTypography` metric styles with `fontFeatureSettings = "tnum"`.

## Reusable Components
Reuse `:core:designsystem` primitives before creating new ones:
- `PulseCard` (surface card with 1dp hairline border in OLED dark mode)
- `MetricReadout` (label + tabular-numeral value + optional unit + semantic accent)
- `TelemetryRing` (circular progress ring with animated sweep and centered readout)
- `SectionHeader` (title + optional trailing action)
- `PulseLoadingState`, `PulseErrorState`, `PulseEmptyState`

## Checklist
1. Every new component accepts `modifier: Modifier = Modifier` as its first optional parameter.
2. Never hardcode colors (`Color.Black`, `Color.White`); read from `MaterialTheme.colorScheme` or `LocalPulseColors.current`.
3. Add Roborazzi screenshot tests covering Light, OLED Dark, and 1.5x font scale.
