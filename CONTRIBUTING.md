# Contributing to LedgeKit

Contributions, bug reports, and focused PRs are welcome.

## Development Setup
- **JDK:** 17 (Temurin recommended)
- **Android SDK:** `compileSdk = 36`, `minSdk = 26`
- **Build & Unit Tests:**
  ```bash
  ./gradlew :app:testDebugUnitTest :app:lintRelease
  ```
- **Instrumented Tests (Room migrations & FK safety):**
  ```bash
  ./gradlew :app:connectedDebugAndroidTest
  ```

## Guidelines
1. **Keep Room schemas in sync:** Any `@Entity` or `@Database` schema change requires a deterministic `Migration`, updated `app/schemas/.../<version>.json`, and a `MigrationTestHelper` instrumented test.
2. **Use `@Upsert` on parent entities:** Never use `OnConflictStrategy.REPLACE` on tables referenced by foreign keys (`DELETE` + `INSERT` triggers `RESTRICT` failures or silent `CASCADE` deletes).
3. **Exact money math:** Store and compute monetary values using `Long` minor units (`*_paise` / `MoneyPaise`) rather than `Float` or unrounded `Double`.
4. **Local-first privacy:** Never add analytics SDKs, background telemetry, or unconsented network uploads.
5. **Keep files modular:** Prefer focused files and unit tests for any new parser, store, or repository logic.
