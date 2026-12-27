# Duesy Release Notes — v2.8.0 (Stable)

**Release date:** 2026-12-27  
**Application ID:** `in.likith007.duereminders`  
**Version:** `2.8.0` (versionCode `44`)  
**Tag / GitHub Release:** [`v2.8.0`](https://github.com/likith007/duesy-smart-collections/releases/tag/v2.8.0)  
**APK:** `Duesy-Smart-Collections-v2.8.0-signed.apk`  
**Size / SHA-256:** 22,266,225 bytes · `6f9ac3dd1bd1ab364175deec8af24f4c1f6fc8cdb59b22091512f0ad42b446f1`
**Built and published by:** GitHub Actions release workflow [run 52086065734](https://github.com/likith007/duesy-smart-collections/actions/runs/52086065734) (tests, lint, detekt, ktlint, signed release build, `apksigner` verification, package/version check)

## Highlights

### Accurate money and aging
- Payments allocate only against the **remaining balance** (billed minus active allocations), never over-allocating against raw billed totals; excess is kept as unallocated credit.
- Transactional payment recording with duplicate protection and unique allocation constraints; idempotent, audited reversals.
- Legacy over-allocations repaired LIFO on startup and moved to credit.
- Total-only reports are stored as **unaged balances** with a warning — never fabricated as overdue or 90+.
- Room v4 migration adds `dueUnagedPaise` (matching `DEFAULT 0` schema default), collapses duplicate allocations and adds the unique allocation index. Ledger and CSV exports report net balances and include `unaged_paise`.

### Imports, filters and reminders
- CSV/TSV import support with delimiter detection, share/open-with intent filters, 32 MB / 200k-row limits, malformed-CSV rejection and duplicate-row merging.
- Canonical filter state (`All Cities`, `All ASMs`), legacy `"All"` presets supported, clear-filters resets everything.
- Phone normalization rejects invalid/overlong numbers instead of truncating; wa.me links are digits-only with `%20`-encoded spaces; launch falls back WhatsApp → WhatsApp Business → generic handler.
- Reminder lifecycle tracks prepared, launched, user-confirmed and not-sent; "sent today" is calendar-day based and only user confirmation records a send. Unaged messages never claim overdue/90+.

### Backup, restore and updates
- Backup format v4 with SHA-256 checksum, 64 MB limit, strict validation and atomic restore; backup inspection dialog shows version/integrity/counts before destructive replacement; saved-customers-only backups are supported.
- Updater verifies download host/redirects/size, SHA-256/size, package name, higher versionCode, versionName and signing-certificate compatibility (API 26–27 fallback included) before install.

### UI, accessibility and cleanup
- Central theme palette and modes (`auto`, `green`, `blue`, `dark`, `contrast`), semantic colour tokens, no hardcoded screen colours.
- 48 dp minimum touch targets (including aging rows and preset delete), `DuesyDimens` tokens.
- Material 3 quick-actions bottom sheet replaces the floating FAB stack; themed cards extracted into reusable components; locale reads made observable.
- Removed unused legacy colour resources and icon drawable; lint warnings reduced from 44 to 35 (0 errors).

### Engineering
- 89 unit tests in 12 suites; CI run [52082015210](https://github.com/likith007/duesy-smart-collections/actions/runs/52082015210) passed **89/89 tests (0 skipped)**, lint (0 errors), detekt, ktlint, debug build and JaCoCo coverage (11.4% line / 15.9% branch).
- GitHub Actions CI and gated signed-release workflow; release workflow updated for the v2.8.0 signing certificate and dynamic version check from Gradle.

## Signing and upgrade notice

- **Signed:** yes — `apksigner` reports `Verifies` (APK Signature Scheme v2).
- **Signer certificate SHA-256:** `936a3be5a26d60b61ebc8a4d7b59a45afbea2fd961d8594ae32080cde8c3988a`
- **Signer DN:** `CN=Duesy Smart Collections, OU=Release, O=likith007, L=Bengaluru, ST=Karnataka, C=IN`
- **Key location:** `/data/data/com.termux/files/home/POCO-DEV/duesy-signing/duesy-release.jks` (outside the repository); gitignored `keystore.properties` at the repo root configures local `assembleRelease`.

The original pre-2.8.0 production keystore (certificate `da7af47145deb0090716adbab0a8d83075988cad808cbb05a64ca9742024ffbc`) was not available, so v2.8.0 uses a new RSA 4096 release key.

**Upgrading from v2.7.0 or earlier:** export a backup first, uninstall the old app, then install this APK. Android cannot install it in place over a build signed with the old certificate, and Duesy's updater rejects cross-certificate updates by design. Future updates must be signed with the v2.8.0 key to install in place. This release is published as the latest stable GitHub Release.

## Verification commands

```bash
/data/data/com.termux/files/home/android-sdk/build-tools/36.0.0/apksigner verify --verbose --print-certs \
  app/build/outputs/apk/release/app-release.apk
sha256sum app/build/outputs/apk/release/app-release.apk
/data/data/com.termux/files/home/android-tools/aapt2 dump badging app/build/outputs/apk/release/app-release.apk | head -n 1
```

Local build artifacts after final cleanup:

| Artifact | Size | SHA-256 |
|---|---|---|
| `app/build/outputs/apk/release/app-release.apk` (signed locally) | 22,266,225 bytes | `2c6684117d054cd5f5a796a30e6c960260a8db29df04cac878028866625e82cd` |
| `app/build/outputs/apk/debug/app-debug.apk` (debug-signed) | 31,209,030 bytes | `7214e508a5d53ee38589e5d7f94f9809739be712fc579bf6c3e31f8ae4be85c6` |

Signed APK hashes can differ slightly between build environments; the canonical published release asset is the workflow-built `Duesy-Smart-Collections-v2.8.0-signed.apk` with SHA-256 `6f9ac3dd1bd1ab364175deec8af24f4c1f6fc8cdb59b22091512f0ad42b446f1`.
