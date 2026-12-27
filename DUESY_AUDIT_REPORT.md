# Duesy Audit Report — v2.8.0

Date: 2026-12-27  
Branch: `release/duesy-stable-production`  
Auditor: automated coding agent (OpenCode)

## 1. Scope and baseline

- **App:** Duesy Smart Collections, offline-first Android collections manager.
- **Identity:** namespace `com.example.duewhatsapp`, application ID `in.likith007.duereminders`, version `2.7.0` (43) → `2.8.0` (44).
- **Stack:** Kotlin, Jetpack Compose + Material 3, Room (v3 → v4), Coroutines/StateFlow, Apache POI.
- **Baseline audited:** `main` @ `3e87765` (v2.7.0), including its published signed APK and signing certificate.
- **Signing identities:** v2.8.0 release key SHA-256 `936a3be5a26d60b61ebc8a4d7b59a45afbea2fd961d8594ae32080cde8c3988a` (new RSA 4096 key); historical v2.7.0 production key SHA-256 `da7af47145deb0090716adbab0a8d83075988cad808cbb05a64ca9742024ffbc` / SHA-1 `0295672303492fbc563f4bde10be8f9883d41c0a` (unavailable).

## 2. Findings corrected in 2.8.0

### Financial correctness (highest priority)
- **Over-allocation against raw billed:** v2.7.0 capped a new payment only against the latest report's billed total, ignoring earlier active allocations. A second payment could over-allocate and distort collected/outstanding balances.
  - **Fix:** `PaymentAllocator` computes capacity from `billed − active allocations`; excess is recorded as unallocated credit. Database enforcement lives in `CustomerRepository.recordPayment` (single Room transaction) with duplicate-payment ID checks. `repairOverAllocations()` trims legacy over-allocations LIFO and records the excess as credit.
- **Unaged / total-only reports misclassified:** Reports with only a total column were mapped into a 90+ bucket, fabricating severe overdue balances and triggering false urgent reminders.
  - **Fix:** `report_rows.dueUnagedPaise` (Room v4); `CustomerRow` separates unaged from aged buckets; unaged is excluded from overdue/90+ totals and `withCollected` consumes payments oldest-bucket-first then unaged. CSV exports include `unaged_paise`.
- **Duplicate allocations / reversals:** Added unique index on `payment_allocations.paymentId` (after collapsing duplicates in `MIGRATION_3_4`); allocations are excluded from active balance when the parent payment or allocation is reversed; reversal is idempotent.
- **Schema migration default:** Added `@ColumnInfo(defaultValue = "0")` to `ReportRowEntity.dueUnagedPaise` so Room's runtime schema validation matches the `ALTER TABLE ... DEFAULT 0` migration.

### Filters, phones, WhatsApp and reminders
- **Filters:** Dashboard/reminders used mixed sentinel values (`""`, `"All"`, etc.) causing selected filters to not match or clear reliably. Replaced with canonical `CustomerFilters` (`All Cities`, `All ASMs`) with legacy `"All"` preset compatibility and full clear.
- **Phone numbers:** `normalizePhone` silently truncated long numbers and mishandled country prefixes. Now validates length/digits, rejects invalid/overlong input with feedback, handles Indian prefix forms, and returns digits only.
- **WhatsApp:** wa.me URLs contained `+` and unencoded spaces. Links are now `https://wa.me/<digits>?text=<encoded>` (`%20` spaces), and launch tries WhatsApp → WhatsApp Business → generic handler.
- **Reminder truthfulness:** Sending was inferred from timestamps/local device behavior. Added lifecycle states `PREPARED`, `WHATSAPP_LAUNCHED`, `USER_CONFIRMED_SENT`, `NOT_SENT`, `FAILED`; launch is not delivery, and only returning-user confirmation updates "last sent"/"sent today" (calendar-day comparison, not 24h window). Unaged reminder templates never claim "overdue"/"90+" and support `{{unaged}}`.

### Imports, backup/restore and update security
- **CSV/TSV:** Added delimiter detection/parser, picker and manifest intent filters for CSV/TSV; malformed quoted CSV rejected; 32 MB file / 200k row import limits.
- **Backup v4:** `CURRENT_BACKUP_VERSION = 4` with SHA-256 checksum over payload; 64 MB cap; validates bucket sums, aged/unaged exclusivity, payment/allocation bounds, duplicate IDs and promise statuses; rejects truncated/partial files. Restore is atomic and handles valid full backups containing only saved customers. Numeric-list restore preserves local sent timestamps. UI inspects backups (version, checksum integrity, counts) and requires confirmation before full replacement.
- **Updater:** Restricted downloads to canonical GitHub release hosts (HTTPS, redirect cap, 150 MB streaming limit) and `.part` files; verifies release SHA-256/size when present, APK package name, higher versionCode, versionName, and signing certificate intersection with the installed app (API 26–27 legacy signature path included). This pass also fixed API 26–27 `signingInfo` lint failures via guarded `signingFlags()` / `signerDigests()` and added a `RequiresApi` helper.

### UI/design/accessibility
- Removed hardcoded colours from screen code; added semantic `DuesyColors` tokens with light/dark/green/blue/contrast modes (`auto`, `green`, `blue`, `dark`, `contrast`).
- Added `DuesyDimens` tokens with 48 dp minimum touch targets; increased aging rows and preset delete controls to 48 dp.
- Replaced the floating stacked quick-action FABs with a Material 3 `ModalBottomSheet` quick-actions surface; extracted themed customer cards and quick-actions sheet into `ui/components`.
- Fixed Compose non-observable locale lint warnings by reading `LocalConfiguration.current.locales[0]`.

## 3. Verification status

- **Executed locally (Termux, Android/ARM64):** `testDebugUnitTest` (75 pass, 14 Room/Robolectric tests skipped because Robolectric native SQLite cannot load on Android bionic), `lintDebug` (0 errors; 35 warnings / 3 hints after removing unused legacy resources), `detekt` (pass with checked-in baseline), `ktlintCheck` (pass; no baseline), `assembleDebug`, `assembleRelease` (signed with the v2.8.0 key and verified with `apksigner`), `jacocoTestReport` (11.4% line / 15.9% branch).
- **CI:** `.github/workflows/ci.yml` runs the same checks on Ubuntu and executes the 14 Room/Robolectric tests. Runs 52081124244 and 52082015210 passed with **89/89 tests (0 skipped), lint (0 errors), detekt, ktlint, assembleDebug, coverage**; see `DUESY_TEST_REPORT.md`.
- **Release:** Stable GitHub Release [`v2.8.0`](https://github.com/likith007/duesy-smart-collections/releases/tag/v2.8.0) published by release workflow run 52086065734 with `Duesy-Smart-Collections-v2.8.0-signed.apk` (22,266,225 bytes, SHA-256 `6f9ac3dd1bd1ab364175deec8af24f4c1f6fc8cdb59b22091512f0ad42b446f1`), signed and verified with `apksigner` (v2 scheme). Release workflow updated to the v2.8.0 certificate and dynamic Gradle version check; repository signing secrets configured. See README "Release signing".
- **Signing compatibility:** v2.8.0 uses a new key; v2.7.0 installs require backup → uninstall → install v2.8.0 (cross-certificate in-place updates are rejected by Android and the in-app updater by design).

## 4. Remaining limitations / recommended next steps

- `MainActivity.kt` remains large (~4k formatted lines); extract screens/dialogs incrementally. Detekt baseline suppresses pre-existing structural findings.
- No instrumented Compose UI tests or multi-device visual QA in this pass; add screenshot/Compose UI coverage when an emulator is available.
- Backup files remain unencrypted local JSON (documented); consider encrypted backups if devices are shared.
- R8/minify remains disabled for release due to Apache POI optional schema packaging risk; requires dedicated keep-rule validation.
- Lint warnings remain (mostly `UseKtx` on legacy SharedPreferences code, unused legacy color resources, dependency update notices, and Apache POI's bundled trust manager flagged inside the dependency jar). None are errors.
- The pre-2.8.0 production keystore remains unavailable; in-place updates for existing v2.7.0 production installs are not possible without it. Current releases use the v2.8.0 key (`936a…3988a`), stored outside the repository and configured in GitHub signing secrets.
