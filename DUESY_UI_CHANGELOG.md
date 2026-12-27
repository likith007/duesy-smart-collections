# Duesy UI Changelog

## v2.8.0 - Financial-correctness & accessibility pass (2026-12-27)

### Design system
- Expanded `DuesyTheme` with `AppThemeMode` selections: Auto, Green, Blue, Dark, Contrast (Material 3 light/dark schemes + semantic `DuesyColors` tokens: success, warning, danger, info, hero gradient stops, surface variants).
- Added `DuesyDimens` tokens for spacing, radii and a 48 dp minimum touch target.
- Removed hardcoded `Color(...)` values from `MainActivity.kt`; all status/aging/history colors now come from the theme, ensuring readable contrast in dark and contrast modes.

### Components & interaction
- Added Material 3 `ModalBottomSheet` quick-actions sheet (`QuickActionsSheet.kt`) with 56 dp+ action rows, replacing the floating quick-action FAB stack.
- Extracted themed customer cards (`CustomerCards.kt`): due/reminder cards with 48 dp actions, explicit "Unaged" chips for unaged balances, calendar-day "Sent today" indicator.
- Aging breakdown rows and saved-preset delete buttons now meet 48 dp touch targets.
- Backup restore flow inspects the file first and shows version/checksum/counts in a confirmation dialog; destructive full restore is clearly distinguished from number-list merge.

### Reminders
- Reminder preview uses a bottom sheet; launching WhatsApp records "launched", and returning prompts the user to confirm sent or mark not sent. Unaged reminders are worded truthfully (no overdue/90+ claims).
- WhatsApp links use `https://wa.me/<digits>?text=...` with `%20` spaces and fall back to WhatsApp Business or generic handler.

### Preserved
- Scroll-aware auto-hide top bar/bottom navigation and emerald hero from v2.5.0, now tokenized.
- Package ID `in.likith007.duereminders` and production signing identity unchanged.

## v2.5.0 - Premium UI/UX pass (2026-12-10)
- Emerald gradient top bar/hero; auto-hide chrome; animated quick-action FAB; light polish.

## v2.7.0 - Theme contrast & WhatsApp sanitization (2026-12-21)
- Dark/light contrast fixes, edge-to-edge status/navigation bar theming, dynamic color fallbacks, WhatsApp sanitization.
