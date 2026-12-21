<div align="center">

  <h1>Duesy Smart Collections</h1>
  <p><strong>Offline-First Collections & Reminder Manager</strong></p>
</div>

<div align="center">

  <!-- Tech Stack Badges -->
  <a href="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white">
    <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white">
  </a>
  <a href="https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white">
    <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white">
  </a>
  <a href="https://img.shields.io/badge/Room_DB-00897B?style=flat-square">
    <img alt="Room DB" src="https://img.shields.io/badge/Room_DB-00897B?style=flat-square">
  </a>
  <a href="https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=black">
    <img alt="Android" src="https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=black">
  </a>

</div>

<!-- Overview -->
## Overview

**Duesy Smart Collections** is a modern, offline-first collections manager designed for small-business dues, reminders, and payment automation. The app imports Excel ledger files, tracks customer balances locally using Room database, and automates personalized WhatsApp payment reminders.

### Key Features

- **Excel Ledger Import**: Parse and import existing Excel/CSV business ledgers
- **Offline-First Architecture**: All data stored locally on the device with Room database
- **Customer Balance Tracking**: Monitor outstanding dues and payment statuses
- **WhatsApp Reminder Automation**: Automated personalized payment reminder messages
- **Payment History**: Full transaction history and balance evolution over time
- **Material Design 3 UI**: Modern, responsive interface built with Jetpack Compose



### v2.7.0 - LedgerSummary stats, WhatsApp sanitization & UI theme polish

- **LedgerSummary Integration**: Added total due, collected, overdue count, and collection progress indicator dashboard widget
- **Smart Filters & Sort**: Comprehensive filter options (All / Pending / Overdue / Paid) with sort by highest due or due date implementation
- **One-Tap Export / Local Backup**: Enhanced export capabilities to CSV/Excel format and JSON local backup with automatic timestamping
- **WhatsApp Reminder Safety**: Added `ActivityNotFoundException` fallback when WhatsApp/WhatsApp Business not installed; international/country-code phone sanitization for Wa.me links using regex digit extraction
- **LedgerAnalytics v2.7**: Overall summary statistics (total billed, outstanding, collected, due) across all customers with new UI progress indicator

### v2.5.0 - Premium UI Pass
- Premium emerald gradient top bar and dashboard hero card
- Intelligent auto-hide top/bottom navigation on scroll
- Animated floating quick-actions FAB (Import Excel, Add customer, Reminders)
- UI/brand polish while preserving all data and financial logic

### v2.4.0 - Brand refresh & search polish
- Introduced "Duesy Purple" color palette with emerald accent
- Enhanced search and filter functionality on customer dues
- Improved bottom navigation persistence across screens

### v2.3.0 - Collections Intelligence
- Excel import with column mapping preview and validation
- Customer promise tracking with due dates
- Reminder event system with timestamps
- Advanced filtering by city and ASM

## Tech Stack & Architecture

- **Language**: Kotlin
- **UI**: Jetpack Compose for all modern UI components
- **Database**: Room SQLite for persistent offline storage
- **Network**: WhatsApp Business API integration for reminders (optional)
- **Build System**: Gradle with Android Gradle Plugin
- **Architecture**: MVVM pattern with Repository and ViewModel

## Build & Installation

```bash
# Clone the repository
git clone https://github.com/likith007/duesy-smart-collections.git

# Build the debug APK
cd duesy-smart-collections
./gradlew assembleDebug

# Install on device
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Portfolio & Author Footer

<div align="center">

  <a href="https://github.com/likith007">
    <img src="https://img.shields.io/badge/Portfolio-likith007-0D1117?style=for-the-badge&logo=github&logoColor=white" alt="Portfolio"/>
  </a>
  <a href="https://likith007.github.io/duesy-smart-collections">
    <img src="https://img.shields.io/Website-https://likith007.github.io/duesy-smart-collections-087F5B?style=for-the-badge&logo=google-chrome&logoColor=58A6FF" alt="Website"/>
  </a>

</div>

