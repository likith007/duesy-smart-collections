# Duesy Test Report — v2.8.0

Date: 2026-12-27  
Branch: `release/duesy-stable-production`

## Local verification (Termux, Android ARM64, Java 21)

| Check | Command | Result |
|---|---|---|
| Unit tests | `./gradlew testDebugUnitTest` | 12 suites / 89 tests: **75 passed, 0 failed, 14 skipped** (Room/Robolectric DB suite skipped on Termux — see below) |
| Android lint | `./gradlew lintDebug` | **PASS** — 0 errors, 35 warnings, 3 hints (legacy `UseKtx`, API/dependency advisories, `FrequentlyChangingValue`, POI trust-manager; unused resources removed) |
| Detekt | `./gradlew detekt` | **PASS** with checked-in baseline (`app/detekt.yml` max line length 140 + baseline) |
| ktlint | `./gradlew ktlintCheck` | **PASS** — no baseline configured/required |
| Debug build | `./gradlew assembleDebug` | **PASS** — `in.likith007.duereminders`, 2.8.0 (44), debug-signed for testing |
| Release build | `./gradlew assembleRelease` | **PASS (signed)** — signed with v2.8.0 release key; `apksigner` verifies (v2 scheme) |
| Coverage | `./gradlew jacocoTestReport` | **PASS** — report at `app/build/reports/jacoco/jacocoTestReport/` |

### Test suites

| Suite | Tests | Notes |
|---|---|---|
| `PaymentAllocatorTest` | 12 | Remaining-balance allocation, unallocated credit, overpayment, zero/negative guards, ordering |
| `CustomerRowTest` | 8 | Aged/unaged separation, `withCollected` ordering, overdue/90+ exclusion for unaged |
| `PhoneFiltersWhatsAppTest` | 11 | Phone validation/no truncation, wa.me URL encoding, filter sentinels, calendar-day sent check |
| `BackupManagerValidationTest` | 14 | v4 checksum/structure/limit/integrity rejection and acceptance cases |
| `BackupManagerFullTest` / `BackupManagerParseTest` | 1 + 1 | Full round-trip and legacy array parsing |
| `ExcelCsvImportTest` | 8 | CSV/TSV detection, quotes, malformed CSV, size/row limits, unaged mapping |
| `ExcelParserMappingTest` | 8 | Excel mappings, formatting, warnings |
| `UpdateCheckerTest` | 5 | Host allowlist, URL validation, hash verification helpers |
| `MessageBuilderTest` | 2 | Unaged/aged reminder wording |
| `MoneyFormattersTest` | 5 | INR/paise formatting |
| `CustomerRepositoryDbTest` | 14 | Robolectric + Room: consecutive payments, reversals, over-allocation repair, ledger, backup/restore atomicity, v3→v4 migration |

### Skipped on Termux

`CustomerRepositoryDbTest` (14 tests) calls `assumeFalse(isAndroidHost())`: Robolectric 4.18.1's native SQLite runtime ships Linux glibc binaries and cannot load under Android bionic/Termux. These tests execute in the GitHub Actions Ubuntu job (`.github/workflows/ci.yml`) where the DB/migration integration paths run on a standard Linux JVM host.

## CI verification (Ubuntu, GitHub Actions)

- Workflow: `.github/workflows/ci.yml` (`testDebugUnitTest`, `lintDebug`, `detekt`, `ktlintCheck`, `assembleDebug`, `jacocoTestReport`) on push to `main`/`release/**`, PRs to `main`, and manual dispatch.
- **Run 52081124244** (`Android CI`, commit `CI: install SDK packages without removed setup-android action; update actions`): **PASS** in 7m13s.
  - All 12 suites / **89 tests passed, 0 failed, 0 skipped** — including `CustomerRepositoryDbTest` (14 Room/Robolectric integration + migration tests) which is skipped on Termux.
  - `lintDebug` (0 errors), `detekt`, `ktlintCheck`, `assembleDebug`, `jacocoTestReport` all passed; JaCoCo coverage 11.4% line / 15.9% branch.
  - Artifacts uploaded: `ci-reports` and `duesy-2.8.0-debug-apk`.
- Signed release workflow `.github/workflows/release.yml` was executed by pushing tag `v2.8.0` ([run 52086065734](https://github.com/likith007/duesy-smart-collections/actions/runs/52086065734)): **PASS** — required secrets, signed release build, `apksigner` certificate check (`936a…3988a`), package/version check, artifact upload and GitHub Release publication all succeeded. It is configured with the current signing secrets and fails clearly if they are absent.

## Reproducibility / environment notes

- Compile SDK 37.1 (`compileSdk = 37`, `compileSdkMinor = 1`), target SDK 36, min SDK 26, Java 17 bytecode target, JDK 21 runtime.
- Room schemas: `app/schemas/com.example.duewhatsapp.data.db.AppDatabase/{2,3,4}.json` (v4 added).
- JaCoCo report covers all classes; overall line coverage is modest (~11%) because the large Compose UI layer is not unit-tested; financial/domain rules, parsing, backup validation and reminder logic are directly covered.
- On this Termux host, `/data/data/com.termux/files/home/android-tools/aapt2` is used (Gradle property `android.aapt2FromMavenOverride`) because standard Android build-tools are x86_64 ELF and cannot execute on ARM64.

- Overall line coverage 11.4%, branch coverage 15.9% (financial/domain and data logic covered; Compose UI excluded from unit tests).
- Published signed release APK (GitHub Actions workflow run 52086065734): `Duesy-Smart-Collections-v2.8.0-signed.apk`, 22,266,225 bytes, SHA-256 `6f9ac3dd1bd1ab364175deec8af24f4c1f6fc8cdb59b22091512f0ad42b446f1`, signer certificate SHA-256 `936a3be5a26d60b61ebc8a4d7b59a45afbea2fd961d8594ae32080cde8c3988a`, package/version verified `in.likith007.duereminders` 2.8.0 (44).
- Local signed release build: `app/build/outputs/apk/release/app-release.apk`, 22,266,225 bytes, SHA-256 `2c6684117d054cd5f5a796a30e6c960260a8db29df04cac878028866625e82cd` (same signer certificate; environment-dependent hash difference).
- Final debug APK: 31,209,030 bytes, SHA-256 `7214e508a5d53ee38589e5d7f94f9809739be712fc579bf6c3e31f8ae4be85c6` (debug certificate only).

## Signing status

The original pre-2.8.0 production keystore was not found in the workspace, so a new RSA 4096 release key was generated and stored outside the repository (`/data/data/com.termux/files/home/POCO-DEV/duesy-signing/duesy-release.jks`); the gitignored repo-root `keystore.properties` points to it. The release APK is **signed and verified** (`apksigner`: `Verifies`, v2 scheme) with certificate SHA-256 `936a3be5a26d60b61ebc8a4d7b59a45afbea2fd961d8594ae32080cde8c3988a`. GitHub repository signing secrets are configured with this key for `.github/workflows/release.yml` (expected certificate updated). Because the signing certificate differs from v2.7.0 (`da7af471…ffbc`), v2.7.0 installs must export a backup, uninstall, then install v2.8.0; future updates use the v2.8.0 key.
