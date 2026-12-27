# Duesy UI Audit — v2.8.0

## Scope
- Stack: Kotlin + Jetpack Compose (Material 3), single activity UI, Room v4, StateFlow ViewModel.
- Screens: Dashboard, Reminders, Customers, History, Settings; dialogs/sheets for payment, promise, import preview, reminder preview/confirmation, backup inspection/import, reverse payment, filters/presets, update and about.
- Branch: `release/duesy-stable-production` (based on v2.7.0 / `3e87765`).

## Findings addressed in 2.8.0
- **Hardcoded colours:** `MainActivity.kt` contained literal `Color(...)` values, breaking theme variants and contrast. Replaced with `DuesyTheme.colors` semantic tokens (`LocalDuesyColors`) across gradients, stat tiles, aging buckets, history badges and sheet surfaces; grep confirms no remaining literal Color construction in the screen.
- **Theme modes:** Centralised `AppThemeMode` (`auto`, `green`, `blue`, `dark`, `contrast`) with Material 3 colour schemes in `ui/theme/Theme.kt`.
- **Touch targets:** Aging bucket rows and preset delete buttons were below 48 dp. Raised to 48 dp minimum (`DuesyDimens.MinTouchTarget`), with spacing/radius tokens in `DuesyDimens.kt`.
- **Quick actions:** Replaced the floating stacked quick-action FABs with a Material 3 `ModalBottomSheet` (`QuickActionsSheet.kt`) offering 56 dp+ action rows and safe insets.
- **Component reuse:** Extracted `DueCustomerCard`, `AllCustomerCard`, `CodeBadge`, `SmallPill` and `AmountMini` into `ui/components/CustomerCards.kt`; unaged balances display explicit "Unaged" labels rather than overdue wording.
- **Backup UX:** Added `inspectBackup` summary (version, checksum, counts) and a confirmation dialog warning that full-backup restore replaces local data; valid saved-only backups are restorable.
- **Reminder UX:** Launch now records launch only; returning to the app shows confirm/not-sent actions and only confirmation marks the customer as sent.
- **Observable locale reads:** Replaced `Locale.getDefault()` where used for dynamic formatting with `LocalConfiguration.current.locales[0]` in composables.
- **FAB/navigation:** Kept scroll-aware auto-hide top/bottom chrome and emerald hero from 2.5.0 with tokenized colours; bottom sheet respects navigation bar insets.

## Verification
- `lintDebug` reports 0 errors and 35 warnings / 3 hints; Compose-related errors fixed (`NonObservableLocale`), no missing touch-target errors. Removing unused legacy color resources and icon drawable eliminated the `UnusedResources` warnings; remaining warnings are legacy `UseKtx`, `FrequentlyChangingValue` advisories on scroll state usage, `ObsoleteSdkInt` checks, POI trust-manager and dependency notices.
- Formatter/lint passes (`ktlintCheck`, `detekt`) succeed; debug and release builds succeed.
- No instrumented Compose/UI tests or emulator visual QA in this environment; recommended next step.

## Remaining debt
- `MainActivity.kt` remains large (~4k formatted lines) despite theme/components/sheet extraction; split remaining screens/dialogs incrementally.
- Legacy unused XML color resources and the legacy `drawable/ic_launcher.xml` were removed; `mipmap-anydpi-v26` remains (moving it out of `-v26` broke resource resolution with the current ARM64 aapt2).
- R8/minify remains disabled for release due to POI packaging constraints.
