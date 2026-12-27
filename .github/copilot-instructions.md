# GitHub Copilot Instructions for LedgeKit Android

Follow all rules in [`AGENTS.md`](../AGENTS.md) at the repository root.

## Non-Negotiable Quick Checklist

1. **Always use the LedgeKit Design System** — never introduce stock Material 3 defaults:
   - Dialogs: `LedgeKitModalDialog` (never `AlertDialog`)
   - Inputs: `OutlinedTextField` with `shape = LedgeKitInputShape` and `colors = ledgeKitOutlinedTextFieldColors()`
   - Buttons: `LedgeKitButton` or `LedgeKitButtonShape` + `ledgeKit*ButtonColors()`
   - Containers & Progress: `LedgeKitCard`, `LedgeKitNestedTile`, `LedgeKitProgressBar`, `LedgeKitEmptyState`
   - Toggles: Explicitly style `Switch` and `Checkbox` with `LedgeKitDesign.colors.actionPrimary` and `CoreColors.Grayscale00` (no default M3 purple/lavender)
   - Tokens: `LedgeKitDesign.colors`, `LedgeKitTextStyles`, `LedgeKitRadius`, `LedgeKitSpacing` — no raw `Color(0x...)`, no `.sp` literals, max `FontWeight.SemiBold`
2. **Notifications**: Always use `R.drawable.ic_stat_ledgekit` + `.setColor(0xFF2563EB.toInt())` — never `android.R.drawable.ic_dialog_info`.
3. **Privacy**: Never hardcode personal user data into default app state; keep fresh installs empty with optional JSON import/export.
4. **Versioning & Checks**: Bump `versionCode` and `versionName` in `app/build.gradle.kts` on every app code/resource commit, and pass `./gradlew :app:detekt :app:jacocoTestDebugUnitTestReport` and `./gradlew :app:lintDirectDebug` before pushing.
