# Duesy Smart Collections

**Offline-first collections, dues reconciliation and WhatsApp reminder manager for Android.**

- **Application ID:** `in.likith007.duereminders`
- **Version:** `2.8.0` (versionCode `44`) — CI verified: 89/89 tests, lint, detekt, ktlint, debug build, coverage
- **Min SDK:** 26 (Android 8.0) · **Target SDK:** 36
- **Stack:** Kotlin, Jetpack Compose + Material 3, Room, Coroutines/StateFlow, Apache POI
- **Package namespace:** `com.example.duewhatsapp` (historical namespace; production application ID is unchanged)

Duesy is designed for small-business collections. Reports are imported on-device, stored in a local Room database, and used to track outstanding dues, payments, promises and reminder activity. No customer data is uploaded anywhere.

## What's new in 2.8.0

### Financial correctness
- Payments now allocate only against the **remaining active balance** of the latest report snapshot (billed minus active allocations), not the raw billed amount.
- Overpayments are preserved as an auditable unallocated credit (`unallocatedPaise`) and never make the balance negative.
- Duplicate payment records and duplicate active allocations are blocked; payment allocation and persistence run in one Room transaction.
- Reversals are idempotent and audit-preserving: reversed payments/allocations stay in history but are excluded from active balances and totals.
- A startup repair (`repairOverAllocations()`) trims legacy v2.7 over-allocations LIFO (newest first) and moves the excess to unallocated credit.
- Room schema migrated v3 → v4 (`report_rows.dueUnagedPaise`, collapsed duplicate allocations, unique index on `payment_allocations.paymentId`).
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

Room schemas are exported under `app/schemas/` (v4 added with this release).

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
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Release APK (requires signing secrets/properties for a production-signed build)
./gradlew assembleRelease
```

### Continuous integration

`.github/workflows/ci.yml` runs on pushes to `main` / `release/**`, pull requests and manual dispatch:

- Unit tests including the Room/Robolectric repository and migration tests (verified on Ubuntu CI: 89 tests pass, 0 skipped; Robolectric's native SQLite cannot load on Termux/Android bionic hosts, where those 14 tests skip locally)
- `lintDebug`, `detekt`, `ktlintCheck`
- `assembleDebug` and `jacocoTestReport`
- Uploads reports and the debug APK as workflow artifacts

`ktlint` runs without a baseline. `detekt` uses `app/detekt.yml` (line length aligned to 140 with `.editorconfig`) and a checked-in baseline for pre-existing structural/complexity findings.

## Release signing

Production updates **must** be signed with the original Duesy release keystore. The signing certificate SHA-256 fingerprint of the last production release (v2.7.0) is:

```
da7af47145deb0090716adbab0a8d83075988cad808cbb05a64ca9742024ffbc
```

The keystore and passwords are **not** in this repository. Local `assembleRelease` without a configured keystore produces `app-release-unsigned.apk`; do **not** publish that as a production update.

`.github/workflows/release.yml` builds, verifies and publishes a signed APK for `v*` tags (or manual dispatch) only when all four repository secrets are configured:

| Secret | Contents |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded production `.jks` keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Release key alias |
| `ANDROID_KEY_PASSWORD` | Key password |

The workflow fails clearly if any secret is missing, never falls back to debug signing, verifies with `apksigner` that the APK is signed by the fingerprint above, checks package/version (`in.likith007.duereminders`, versionCode 44, versionName 2.8.0), writes SHA-256 checksums, uploads the signed APK and creates a GitHub Release for tag pushes.

## Privacy and data safety

- Report and customer data stay on-device in the Room database and app-private files.
- `android:allowBackup="false"` and backup/data-extraction rules exclude app data.
- JSON exports/backups are local files and are not encrypted; store them securely.
- No network access is used except optional GitHub release update checks/downloads.

## Known limitations

- The production keystore is not available in this workspace, so no production-signed 2.8.0 APK/GitHub Release was published in this pass; the gated release workflow is ready for the signing secrets.
- `MainActivity.kt` remains large; theme, cards and quick-action sheet were extracted, with further screen/dialog extraction recommended.
- Instrumented Compose UI tests and manual multi-device visual QA are not part of this pass; pure-JVM and Room/Robolectric tests cover the financial/domain/backup paths.
- R8/minification remains disabled for release packaging because Apache POI optional schema classes break under the current shrinker configuration; APK size is ~22 MB.
- Overall line coverage of all classes is modest (~11%) because the large Compose UI layer is not unit-tested; financial/domain rules, parsing, backup validation and repository flows are covered by dedicated tests.

## Changelog

See [CHANGELOG.md](CHANGELOG.md). Audit and test details are in `DUESY_AUDIT_REPORT.md`, `DUESY_TEST_REPORT.md`, `DUESY_RELEASE_NOTES.md`, `DUESY_UI_AUDIT.md`, `DUESY_UI_CHANGELOG.md` and `DUESY_BRAND_GUIDELINES.md`.
