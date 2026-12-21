# Changelog

## 2.5.0 (2026-12-10) - Premium UI pass
- Premium emerald gradient top bar and dashboard hero card.
- Intelligent auto-hide top/bottom navigation on scroll (shows at top, on upward scroll, on tab change, and when keyboard is visible).
- Animated floating quick-actions FAB (Import Excel, Add customer, Reminders).
- UI/brand polish while preserving all data and financial logic.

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
- Consolidated audit documentation into clean changelog
- Updated README.md with comprehensive v2.6.0 feature list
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
