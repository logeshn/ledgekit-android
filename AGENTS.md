# LedgeKit Android — AI & Contributor Engineering Guidelines

> **Read this file completely before writing or modifying any code in this repository.**
> Every rule below is mandatory for AI coding assistants (Gemini, Claude, GitHub Copilot, Cursor, Codex, etc.) and human contributors alike.

---

## 1. Mandatory LedgeKit Design System (Never Use Stock Material 3 Defaults)

Every new screen, sheet, dialog, card, input, button, toggle, and widget **must** use LedgeKit's custom design system rather than unstyled Material 3 defaults (which introduce off-brand lavender/purple containers, pill buttons, and mismatched corner radii).

### Component Replacement Table

| Never Use (Stock M3) | Always Use (LedgeKit Design System) | Source File |
| --- | --- | --- |
| `AlertDialog` | `LedgeKitModalDialog` | `app/src/main/java/com/ledgekit/app/ui/components/LedgeKitModalDialog.kt` |
| Unstyled `OutlinedTextField` | `OutlinedTextField` with `shape = LedgeKitInputShape` and `colors = ledgeKitOutlinedTextFieldColors()` | `app/src/main/java/com/ledgekit/app/ui/components/LedgeKitInputStyles.kt` |
| Unstyled `Button`, `OutlinedButton`, `TextButton` | `LedgeKitButton` (`LedgeKitButtonType.Primary`, `Secondary`, `Tertiary`, `Error`, `Warning`) or `LedgeKitButtonShape` + `ledgeKitPrimaryButtonColors()` / `ledgeKitOutlinedButtonColors()` / `ledgeKitTextButtonColors()` | `LedgeKitDesignComponents.kt`, `LedgeKitButtonStyles.kt` |
| Generic `Card` or unstyled `Surface` | `LedgeKitCard` (flat surface, 1dp `borderPrimary`, `LedgeKitRadius.R16`) and `LedgeKitNestedTile` (nested Tailwind radius) | `app/src/main/java/com/ledgekit/app/ui/components/LedgeKitDesignComponents.kt` |
| Stock `LinearProgressIndicator` | `LedgeKitProgressBar` | `app/src/main/java/com/ledgekit/app/ui/components/LedgeKitDesignComponents.kt` |
| Blank empty screens or plain 1-line text | `LedgeKitEmptyState` | `app/src/main/java/com/ledgekit/app/ui/components/LedgeKitDesignComponents.kt` |
| Stock M3 Date/Time pickers | LedgeKit pickers | `app/src/main/java/com/ledgekit/app/ui/components/LedgeKitDateTimePickers.kt` |
| Unstyled M3 `Switch` (default purple) | `Switch` with explicit `SwitchDefaults.colors(checkedThumbColor = CoreColors.Grayscale00, checkedTrackColor = cs.actionPrimary, uncheckedThumbColor = CoreColors.Grayscale00, uncheckedTrackColor = if (cs.isDark) cs.surfacePrimary else CoreColors.Grayscale300, uncheckedBorderColor = Color.Transparent)` | `DesignSystemTokens.kt` |
| Unstyled M3 `Checkbox` (default purple) | `Checkbox` with explicit `CheckboxDefaults.colors(checkedColor = cs.actionPrimary, uncheckedColor = cs.borderPrimary, checkmarkColor = CoreColors.Grayscale00)` | `DesignSystemTokens.kt` |

### Strict Token Rules (`ui/theme/DesignSystemTokens.kt`)

- **Colors**: Always read semantic tokens from `val cs = LedgeKitDesign.colors` (and `CoreColors` only when an explicit neutral/accent token is needed). **Never** hardcode raw `Color(0x...)` literals in UI screens or components.
- **Typography**: Always use `LedgeKitTextStyles.*` (`Heading4`, `Title2`, `Title3`, `Body4`, `Body6`, `Caption3`, `Caption4`, `Caption5`, `ButtonSm`, `ButtonXsm`, `Micro`, `MicroSm`, `MicroXs`). **Never** hardcode `.sp` font sizes in screens.
- **Font Weight**: Cap weights at `FontWeight.SemiBold` (never `FontWeight.Bold` or `FontWeight.ExtraBold`).
- **Spacing & Radii**: Use `LedgeKitRadius` (`R8`, `R12`, `R16`, `Full`, `LedgeKitRadius.nested(...)`) and `LedgeKitSpacing` (`S25`–`S600`) with full-around `1.dp` `cs.borderPrimary` strokes on cards and nested tiles.
- **Dark & Light Mode**: Never assume light mode. Verify every text, surface, border, and icon token adapts via `LedgeKitDesign.colors`.

---

## 2. Android Notifications & Brand Assets

- **Status-Bar Icon**: **Never** use `android.R.drawable.ic_dialog_info` or generic Android system icons for notifications. Always use `R.drawable.ic_stat_ledgekit` (LedgeKit's 24dp monochrome white vector) paired with `.setColor(0xFF2563EB.toInt())`.
- **Non-Sticky Defaults**: Unless explicitly requested otherwise, user reminders and alerts must be normal swipe-to-dismiss notifications (`setOngoing(false)`, `setAutoCancel(true)`), never persistent foreground/sticky notifications.

---

## 3. Privacy & Shared APK Hygiene

- **No Hardcoded Personal Data**: Never bake personal user data (personal resolutions, goals, UPI IDs, account numbers, names, phone numbers, or custom lists) into default app state or source files.
- **Clean Fresh Installs**: Fresh installs must start with clean, privacy-safe empty defaults and provide optional JSON import/export for personal configurations so the APK can be shared safely.

---

## 4. Data Integrity & Architecture

- **Paise-Only Monetary Storage**: Store ledger amounts in integer paise (`Long`) in Room. Avoid floating-point arithmetic for financial balances and totals.
- **No Uncommitted Local Artifacts**: Never commit `local.properties`, `.kotlin/`, build outputs, keystores, or credentials.

---

## 5. Versioning & Mandatory Pre-Push Verification

1. **Version Bump**: Every commit that changes Android app code or resources **must** increment `versionCode` by 1 and bump `versionName` in `app/build.gradle.kts` so CI produces a distinct release build.
2. **Code Quality (`config/detekt/detekt.yml`)**:
   - `maxIssues: 0` — zero Detekt warnings or smells allowed.
   - Zero unused imports, zero `!!` non-null assertions, zero swallowed exceptions, zero `printStackTrace()`, and keep classes under the `LargeClass` threshold (1,000 lines; split large screens into focused section files).
3. **Run All Checks Before Pushing**:
   ```bash
   ./gradlew :app:detekt --no-daemon
   ./gradlew :app:jacocoTestDebugUnitTestReport --no-daemon
   ./gradlew :app:lintDirectDebug --no-daemon
   ```
   All three must exit with code `0` before pushing to `main`.
