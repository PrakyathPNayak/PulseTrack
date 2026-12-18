---
name: compose-ui-audit
description: Audit Compose screens and design system components visually with Roborazzi across Light, OLED Dark, and 1.5x font scale.
---

# Compose UI Audit Skill

## Workflow
1. Write Robolectric + Roborazzi tests (`@RunWith(RobolectricTestRunner::class)`, `@GraphicsMode(GraphicsMode.Mode.NATIVE)`) against stateless Composables.
2. Capture three mandatory variants per screen/component under `artifacts/screenshots/`:
   - `*_light.png` (`darkTheme = false`)
   - `*_oled_dark.png` (`darkTheme = true, oledDark = true`)
   - `*_font_1_5x.png` (`@Config(qualifiers = "w411dp-h891dp-xxhdpi-fontscale150")` or `CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.5f))`)
3. Run:
   ```bash
   JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew recordRoborazziDebug
   ```
4. Inspect generated PNGs for:
   - Text truncation, clipping, or overlapping elements at `1.5x` font scale.
   - True `#000000` OLED background and visible `#1F2429` 1dp card borders in dark mode.
   - Sufficient contrast (WCAG AA >= 4.5:1 for body text, >= 3:1 for large metrics/icons).
   - Aligned tabular numerals (`tnum`) and consistent 8dp grid spacing.
5. Re-run `verifyRoborazziDebug` after any layout adjustment.
