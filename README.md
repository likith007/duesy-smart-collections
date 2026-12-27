# Duesy Smart Collections

**Offline-first collections, dues reconciliation and WhatsApp reminder manager for Android.**

- **Application ID:** `in.likith007.duereminders`
- **Version:** `2.8.0` (versionCode `44`)
- **Status:** ✅ CI verified — 89/89 tests, lint (0 errors), detekt, ktlint, debug build, coverage
- **Stable release:** [Duesy Smart Collections v2.8.0](https://github.com/likith007/duesy-smart-collections/releases/tag/v2.8.0) — signed APK
- **Min SDK:** 26 (Android 8.0) · **Target SDK:** 36
- **Stack:** Kotlin, Jetpack Compose + Material 3, Room, Coroutines/StateFlow, Apache POI
- **Package namespace:** `com.example.duewhatsapp` (historical namespace; production application ID is unchanged)

Duesy is designed for small-business collections. Reports are imported on-device, stored in a local Room database, and used to track outstanding dues, payments, promises and reminder activity. No customer data is uploaded anywhere.

## What's new in 2.8.0

### Financial correctness
- Payments allocate only against the **remaining active balance** of the latest report snapshot (billed minus active allocations), not the raw billed amount.
- Overpayments are preserved as auditable unallocated credit (`unallocatedPaise`) and never make the balance negative.
- Duplicate payment records and duplicate active allocations are blocked; payment allocation and persistence run in one Room transaction.
- Reversals are idempotent and audit-preserving: reversed payments/allocations stay in history but are excluded from active balances and totals.
- A startup repair (`repairOverAllocations()`) trims legacy v2.7 over-allocations LIFO (newest first) and moves the excess to unallocated credit.
- Room schema migrated v3 → v4 (`report_rows.dueUnagedPaise` with matching `DEFAULT 0`, collapsed duplicate allocations, unique index on `payment_allocations.paymentId`).
- Customer ledger and CSV exports use net balances after active allocations; `unaged_paise` is included in exports.

### Imports: Excel, CSV and unaged balances
- `.xlsx`, `.xls`, `.csv` and tab/semicolon-delimited text imports are supported (including CSV files shared to Duesy).
- Total-only reports (no aging buckets) are mapped to **unaged balance** (`dueUnagedPaise`) with an explicit warning. They are never fabricated as 90+ overdue or overdue 31+.
- Aged buckets and unaged balances are tracked separately; payments consume oldest aged buckets first, then unaged balance.
- Import limits: 32 MB file size and 200,000 spreadsheet rows. Malformed CSV (unterminated quotes) is rejected.
- CSV/TSV share and "Open with" intent filters added to the manifest.

### Filters, search and reminders
- Canonical filter state (`All Cities` / `All ASMs`) replaces mixed sentinel strings; legacy saved presets using `"All"` still work; clear filters resets all filters.
- Phone normalization rejects invalid/overlong numbers instead of silently truncating, handles Indian country-code forms, and returns digits only.
- WhatsApp links are built as `https://wa.me/<digits>?text=<url-encoded message>` (no leading `+`, spaces encoded as `%20`).
- WhatsApp launch tries WhatsApp → WhatsApp Business → generic wa.me handler; a successful launch is never reported as delivered.
- Reminder state machine records `PREPARED`, `WHATSAPP_LAUNCHED`, `USER_CONFIRMED_SENT` and `NOT_SENT`; returning from WhatsApp asks the user to confirm, and only confirmation stamps the customer's "last sent" time and calendar-day "sent today" state.
- Reminder templates/messages for unaged balances never say "overdue" or "90+"; `{{unaged}}` placeholder supported.

### Backup, restore and security
- Full backup format **v4** with SHA-256 checksum over the payload. Backup files are capped at 64 MB and validated before any data is changed.
- v4 validation checks bucket integrity, unaged/aged exclusivity, payment/allocation limits, duplicate payment IDs and promise statuses.
- Backup inspection shows version, checksum integrity and record counts before restore; full backup replacement requires confirmation, while number-list merge preserves local sent timestamps.
- Restore is atomic (failure leaves existing data untouched), including valid full backups that contain only saved customers.
- Updater accepts only HTTPS release assets from the canonical GitHub repository (or GitHub release CDN), caps redirects, streams to a `.part` file with a 150 MB limit, verifies SHA-256/size when present, and verifies package name, higher versionCode, versionName and signing-certificate intersection against the installed app (API 26–27 legacy signature fallback included) before install.
- No contacts permission (`ACTION_PICK` only); Android backup/data extraction disabled; no secrets committed.

### UI and design system
- Central `DuesyTheme` semantic colour tokens and mode selection: `auto`, `green`, `blue`, `dark`, `contrast`; Material 3 colour schemes.
- Spacing/radius/touch-target tokens in `DuesyDimens`; interactive controls meet a 48 dp minimum touch target.
- Material 3 `ModalBottomSheet` quick actions replace the floating quick-action FAB stack.
- Themed customer cards and aging rows extracted into reusable components; hardcoded colours removed from screen code.
- Removed unused legacy colour resources and icon drawable; lint is clean of resource warnings.

## Architecture

```
app/src/main/java/com/example/duewhatsapp/
├── DueApp.kt, MainActivity.kt, MainViewModel.kt   # app entry, Compose UI, state/event handling
├── data/
│   ├── db/          # Room entities, DAOs, AppDatabase + migrations (schema v4)
│   ├── money/       # Paise value class and INR formatting
│   ├── model/       # CustomerRow / domain models (unaged + aged balances, payment allocation)
│   └── repo/        # CustomerRepository, BackupManager, PaymentAllocator, ReportCache
├── ui/
│   ├── components/  # QuickActionsSheet, CustomerCards
│   └── theme/       # Theme.kt (colour schemes/semantic tokens), DuesyDimens.kt
└── util/            # ExcelParser, CsvSupport, Formatters, WhatsApp, CustomerFilters,
                     # ReminderTemplates, MessageBuilder, UpdateChecker, AppPrefs
```

Room schemas are exported under `app/schemas/` (v2, v3, v4).

## Build and test

```bash
# Unit tests (pure JVM + Room/Robolectric database tests)
./gradlew testDebugUnitTest

# Static analysis and Android lint
./gradlew detekt ktlintCheck lintDebug

# Coverage report (HTML/XML in app/build/reports/jacoco/jacocoTestReport/)
./gradlew jacocoTestReport

# Debug APK
./gradlew assembleDebug

# Signed release APK (uses the configured keystore; see Release signing)
./gradlew assembleRelease
```

### Continuous integration

`.github/workflows/ci.yml` runs on pushes to `main` / `release/**`, pull requests to `main` and manual dispatch:

- Unit tests including the Room/Robolectric repository and migration tests (Ubuntu CI: **89 tests pass, 0 skipped**; Robolectric's native SQLite cannot load on Termux/Android bionic hosts, where those 14 tests skip locally)
- `lintDebug`, `detekt`, `ktlintCheck`
- `assembleDebug` and `jacocoTestReport`
- Uploads reports and the debug APK as workflow artifacts

`ktlint` runs without a baseline. `detekt` uses `app/detekt.yml` (line length aligned to 140 with `.editorconfig`) and a checked-in baseline for pre-existing structural/complexity findings.

## Release signing

### v2.8.0 stable release (current signing key)

**Download:** [Duesy-Smart-Collections-v2.8.0-signed.apk](https://github.com/likith007/duesy-smart-collections/releases/download/v2.8.0/Duesy-Smart-Collections-v2.8.0-signed.apk)

| Field | Value |
|---|---|
| Version | `2.8.0` (versionCode `44`) |
| Size | 22,266,225 bytes |
| SHA-256 | `6f9ac3dd1bd1ab364175deec8af24f4c1f6fc8cdb59b22091512f0ad42b446f1` |
| APK signature | Verified with `apksigner` (APK Signature Scheme v2) |
| Signer certificate SHA-256 | `936a3be5a26d60b61ebc8a4d7b59a45afbea2fd961d8594ae32080cde8c3988a` |
| Signer DN | `CN=Duesy Smart Collections, OU=Release, O=likith007, L=Bengaluru, ST=Karnataka, C=IN` |

The current release key is an RSA 4096 key generated for v2.8.0. It and its password are stored **outside this repository** (`/data/data/com.termux/files/home/POCO-DEV/duesy-signing/`), and the gitignored `keystore.properties` at the repo root points to it so local `assembleRelease` produces a signed APK. Never commit the keystore or passwords.

The original pre-2.8.0 production keystore is unavailable; v2.7.0 and earlier releases were signed with certificate SHA-256 `da7af47145deb0090716adbab0a8d83075988cad808cbb05a64ca9742024ffbc`.

**Upgrade compatibility:** because v2.8.0 uses the new key, Android cannot install it in place over a v2.7.0 production install and the in-app updater rejects the certificate mismatch by design. Export a backup first, uninstall the old app, then install v2.8.0. Subsequent updates must be signed with the v2.8.0 key (`936a…3988a`) to install in place.

### Automated release workflow

`.github/workflows/release.yml` builds, verifies and publishes a signed APK for `v*` tags (or manual dispatch) using these repository secrets (configured for the current key; the workflow fails clearly if any are missing and never falls back to debug signing):

| Secret | Contents |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded release `.jks` keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Release key alias (`duewhatsapp`) |
| `ANDROID_KEY_PASSWORD` | Key password |

The workflow verifies with `apksigner` that the APK is signed by certificate `936a3be5a26d60b61ebc8a4d7b59a45afbea2fd961d8594ae32080cde8c3988a`, checks package `in.likith007.duereminders` and the version from `app/build.gradle.kts`, writes SHA-256 checksums, uploads the signed APK and creates a GitHub Release for tag pushes. The `v2.8.0` release was built and published by this workflow ([run 52086065734](https://github.com/likith007/duesy-smart-collections/actions/runs/52086065734)); local builds with the same key produce `app-release.apk` with SHA-256 `2c6684117d054cd5f5a796a30e6c960260a8db29df04cac878028866625e82cd`.

## Privacy and data safety

- Report and customer data stay on-device in the Room database and app-private files.
- `android:allowBackup="false"` and backup/data-extraction rules exclude app data.
- JSON exports/backups are local files and are not encrypted; store them securely.
- No network access is used except optional GitHub release update checks/downloads.

## Known limitations

- v2.8.0 is signed with a new release key; existing v2.7.0 production installs cannot update in place (export backup, uninstall the old app, install v2.8.0). Installations that must update in place from v2.7.0 require the original keystore, which is not available.
- `MainActivity.kt` remains large; theme, cards and quick-action sheet were extracted, with further screen/dialog extraction recommended.
- Instrumented Compose UI tests and manual multi-device visual QA are not part of this pass; pure-JVM and Room/Robolectric tests cover the financial/domain/backup paths.
- R8/minification remains disabled for release packaging because Apache POI optional schema classes break under the current shrinker configuration; APK size is ~22 MB.
- Overall line coverage of all classes is modest (~11%) because the large Compose UI layer is not unit-tested; financial/domain rules, parsing, backup validation and repository flows are covered by dedicated tests.
- Lint reports 35 warnings / 3 hints (0 errors): legacy `UseKtx` SharedPreferences calls, dependency update notices, `ObsoleteSdkInt` checks, Compose `FrequentlyChangingValue` advisories, and Apache POI's bundled trust-manager code.

## Changelog

See [CHANGELOG.md](CHANGELOG.md). Audit and test details are in `DUESY_AUDIT_REPORT.md`, `DUESY_TEST_REPORT.md`, `DUESY_RELEASE_NOTES.md`, `DUESY_UI_AUDIT.md`, `DUESY_UI_CHANGELOG.md` and `DUESY_BRAND_GUIDELINES.md`.
