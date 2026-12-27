# Changelog

## 2.8.0 (2026-12-27) - Financial correctness, import safety, reminders, accessibility & CI

### Financial correctness
- Payments allocate against the remaining active balance of the latest snapshot (billed − active allocations), not the raw billed amount; overpayment is kept as unallocated credit.
- Transactional payment recording with duplicate protection; unique DB index on allocations; idempotent, audited payment reversals.
- Startup repair trims legacy over-allocations LIFO and moves excess to credit.
- Room v3 → v4 migration: `report_rows.dueUnagedPaise`, duplicate allocation cleanup, unique allocation index.
- Ledger and CSV exports report net balances after active allocations.

### Imports
- CSV/TSV parsing and `.csv`/`.tsv` picker, share and open-with support.
- Total-only reports are stored as unaged balances with a warning — never fabricated as overdue or 90+.
- Aged and unaged balances separated; payments settle oldest aged buckets then unaged.
- 32 MB / 200,000-row import limits; malformed CSV rejected; duplicate customer rows merged.

### Filters, phones and reminders
- Canonical `CustomerFilters` sentinels (`All Cities`, `All ASMs`), legacy `"All"` compatibility, complete filter clear.
- Phone normalization rejects overlong/invalid numbers (no silent truncation).
- `wa.me` links are digits-only; message spaces encoded as `%20`; WhatsApp → WhatsApp Business → generic handler launch fallback.
- Reminder lifecycle states and return-to-app confirmation; only user confirmation records sent, using local calendar day for "sent today".
- Unaged reminder messages never claim overdue/90+; `{{unaged}}` supported.

### Backup, restore and updates
- Backup format v4 with SHA-256 checksum, 64 MB limit and strict structural/financial validation; atomic restore; saved-only backups supported.
- Backup inspection dialog shows version/integrity/counts before full replace or numbers merge confirmation.
- Updater restricts downloads to canonical GitHub release hosts, caps redirects/size, verifies SHA-256/size, package, newer versionCode and signing certificate (API 26–27 fallback).
- Fixed API 26–27 signing compatibility lint errors and restored 48 dp touch targets on aging rows/preset delete.

### UI and design system
- Central `DuesyTheme` modes (`auto`, `green`, `blue`, `dark`, `contrast`) and semantic colour tokens.
- `DuesyDimens` spacing/radius/48 dp touch target tokens.
- Material 3 `ModalBottomSheet` quick actions; themed customer cards extracted into components; removed hardcoded colours.

### Engineering
- 89 unit tests across 12 suites (75 run on Android/Termux; 14 Room/Robolectric integration/migration tests run on CI Ubuntu): payments, unaged rules, filters/phone/WhatsApp, Excel/CSV, backup validation, updater validation, reminder confirmation, ledger, migration.
- GitHub Actions CI (tests, lint, detekt, ktlint, debug APK, JaCoCo) verified green on Ubuntu: 89/89 tests including 14 Room/migration tests; gated signed-release workflow with certificate fingerprint verification.
- Aligned detekt line length with `.editorconfig`, removed ktlint baseline, documented architecture/release process.
- Removed unused legacy colour resources and icon drawable; release build signed and published by the GitHub release workflow as the stable [`v2.8.0`](https://github.com/likith007/duesy-smart-collections/releases/tag/v2.8.0) release with the new RSA 4096 release key (certificate SHA-256 `936a3be5a26d60b61ebc8a4d7b59a45afbea2fd961d8594ae32080cde8c3988a`; published APK SHA-256 `6f9ac3dd1bd1ab364175deec8af24f4c1f6fc8cdb59b22091512f0ad42b446f1`). Since this differs from the pre-2.8.0 production key (`da7af471…ffbc`), existing v2.7.0 installs must export a backup, uninstall, and install v2.8.0; future updates use the v2.8.0 key.

## 2.7.0 (2026-12-21) - LedgerSummary stats, WhatsApp sanitization & UI theme polish
- Fixed dark/light mode contrast issues: ensured all colors use MaterialTheme.colorScheme instead of hardcoded values
- Resolved status bar/navigation bar edge-to-edge theming glitches for consistent theming
- Fixed dynamic color fallback issues for proper theming across theme modes
- Fixed typography/spacing inconsistencies across all Compose screens
- **Dashboard Collection Summary**: Added total due, collected, overdue count, and collection progress indicator
- **Search, Filter & Sort**: Comprehensive filter options (All / Pending / Overdue / Paid) and sort by highest due or due date
- **One-Tap Export / Local Backup**: Enhanced export capabilities to CSV/Excel and JSON local backup
- **WhatsApp Reminder Safety**: Added `ActivityNotFoundException` fallback when WhatsApp/WhatsApp Business not installed; international/country-code phone sanitization for Wa.me links
- **Ledger Analytics**: Overall summary statistics (total billed, outstanding, collected, due) across all customers
- Updated README.md feature documentation

## 2.5.0 (2026-12-10) - Premium UI pass
- Premium emerald gradient top bar and dashboard hero card.
- Intelligent auto-hide top/bottom navigation on scroll (shows at top, on upward scroll, on tab change, and when keyboard is visible).
- Animated floating quick-actions FAB (Import Excel, Add customer, Reminders).
- UI/brand polish while preserving all data and financial logic.
## 2.4.0 (2026-12-10) - Brand refresh & search polish
- Introduced "Duesy — The Intelligent Ledger" brand identity: custom geometric D monogram (vector/SVG) with emerald/mint palette.
- Added adaptive Android launcher icons (round-safe), monochrome icon, and Android 12+ splash branding.
- Updated app theme/colors to official brand palette (Emerald/Mint, light/dark/contrast support).
- Improved dashboard branding/header and normalized status colors to semantic brand colors.
- Fixed customer search to be case-insensitive and partial/multi-word across Customers, Reminders, and Select-contacts picker.
- Added brand/audit/test/release documentation.

## 2.3.2
- Smarter case-insensitive partial/multi-word customer search.

## 2.3.1
- Promise follow-up card on Dashboard (overdue/today) for current scope.
- Payment method picker (Cash/UPI/Bank transfer/Cheque/Card/Other).
- Saved filter views for Dashboard and Reminders.

## 2.3.0
- Advanced Excel import (sheet/header detection, auto/manual mapping, validation preview).
- Integer-paise money handling across UI and reporting.
- Payment allocation ledger, reconciliation (Billed/Collected/Balance), auditable reversals.
- Promise-to-pay tracking with status updates.
- Dashboard scope/due filters; reminders sort/cooldown.
- Full versioned backup/restore and privacy hardening.
- Safer updater (canonical repo + APK package/signature verification).
