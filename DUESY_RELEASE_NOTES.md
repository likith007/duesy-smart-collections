# Duesy Release Notes — v2.8.0

**Release date:** 2026-12-27  
**Application ID:** `in.likith007.duereminders`  
**Version:** `2.8.0` (versionCode `44`)  
**Branch:** `release/duesy-stable-production`

## Highlights

### Accurate money and aging
- Payments allocate only against the **remaining balance** (billed minus active allocations), never over-allocating against raw billed totals; excess is kept as unallocated credit.
- Transactional payment recording with duplicate protection and unique allocation constraints; idempotent, audited reversals.
- Legacy over-allocations repaired LIFO on startup and moved to credit.
- Total-only reports are stored as **unaged balances** with a warning — never fabricated as overdue or 90+.
- Room v4 migration adds `dueUnagedPaise`, collapses duplicate allocations and adds the unique allocation index. Ledger and CSV exports report net balances and include `unaged_paise`.

### Imports, filters and reminders
- CSV/TSV import support with delimiter detection, share/open-with intent filters, 32 MB / 200k-row limits, malformed-CSV rejection and duplicate-row merging.
- Canonical filter state (`All Cities`, `All ASMs`), legacy `"All"` presets supported, clear-filters resets everything.
- Phone normalization rejects invalid/overlong numbers instead of truncating; wa.me links are digits-only with `%20`-encoded spaces; launch falls back WhatsApp → WhatsApp Business → generic handler.
- Reminder lifecycle tracks prepared, launched, user-confirmed and not-sent; "sent today" is calendar-day based and only user confirmation records a send. Unaged messages never claim overdue/90+.

### Backup, restore and updates
- Backup format v4 with SHA-256 checksum, 64 MB limit, strict validation and atomic restore; backup inspection dialog shows version/integrity/counts before destructive replacement; saved-customers-only backups are supported.
- Updater verifies download host/redirects/size, SHA-256/size, package name, higher versionCode, versionName and signing-certificate compatibility (API 26–27 fallback included).

### UI and accessibility
- Central theme palette and modes (`auto`, `green`, `blue`, `dark`, `contrast`), semantic colour tokens, no hardcoded screen colours.
- 48 dp minimum touch targets (including aging rows and preset delete), `DuesyDimens` tokens.
- Material 3 quick-actions bottom sheet replaces the floating FAB stack; themed cards extracted into reusable components; locale reads made observable.

### Engineering
- 89 unit tests in 12 suites; 75 execute on Termux, 14 Room/Robolectric tests execute on Ubuntu CI.
- GitHub Actions CI for tests, lint, detekt, ktlint, debug build and JaCoCo; gated signed-release workflow.
- Detekt line length aligned to 140 with `.editorconfig`; ktlint baseline removed.

## Signing and artifact status

Production signing is **blocked** in this workspace: the original Duesy release keystore (`release/duewhatsapp-release.jks` referenced by `keystore.properties`) is not available, and `gh secret list` has no signing secrets configured.

- Required production certificate SHA-256: `da7af47145deb0090716adbab0a8d83075988cad808cbb05a64ca9742024ffbc`.
- Local `assembleRelease` produced an **unsigned** APK (`app/build/outputs/apk/release/app-release-unsigned.apk`, application ID `in.likith007.duereminders`, versionCode 44, versionName 2.8.0).
- Local `assembleDebug` produced a debug-signed APK for testing only (debug certificate SHA-256 `d8124c32ab984bc0b9c8f94ac1aeeca41f0283fd241f9408caa0e3fa7deca567` — **not** a production update).
- GitHub Actions CI run `52081124244` passed all checks on Ubuntu: 89/89 unit tests (including 14 Room/migration tests), lint (0 errors), detekt, ktlint, debug build and JaCoCo coverage.
- No production-signed APK, tag or GitHub Release was published; do not publish the unsigned release APK as an update.
- To publish: configure `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` with the original release keystore, push a `v2.8.0` tag, and let `.github/workflows/release.yml` verify the certificate/version and create the release.

Verified local artifact hashes (2026-12-27, after final build):

| Artifact | Size | SHA-256 |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` (debug-signed) | 31,280,065 bytes | `14ed34041d8763d9d657c246275587303b778a5d96726c8d19772bb7313557ad` |
| `app/build/outputs/apk/release/app-release-unsigned.apk` (unsigned) | 22,255,297 bytes | `4d81ae6816792c02ab02f58d4a84d3c646769695c7fc37ce23d45b3d6181b2e8` |

Both report application ID `in.likith007.duereminders`, versionCode `44`, versionName `2.8.0`. Re-run the checksum command after any rebuild.
