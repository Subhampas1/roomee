<div align="center">
  <img src="public/assets/aistudio/roomee_android_app_logo_3f46bfb6.jpeg" alt="Roomee Logo" width="120" style="border-radius: 24px;" />
  <h1>Roomee</h1>
  <p><strong>Curated Student Stays, Hostels &amp; Room Rentals for Hazaribagh</strong></p>

  <p>
    <img src="https://img.shields.io/badge/Platform-Android%20(minSdk%2024%20%7C%20targetSdk%2036)-3DDC84?logo=android&logoColor=white" alt="Android" />
    <img src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
    <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/Backend-Firebase%20Auth%20%2B%20Firestore%20%2B%20FCM-FFCA28?logo=firebase&logoColor=black" alt="Firebase" />
    <img src="https://img.shields.io/badge/Tests-68%20JVM%2FRobolectric%20%2B%208%20Firestore%20Rules-147451" alt="Tests Passing" />
  </p>
</div>

---

**Roomee** (`com.aistudio.stayfinder.xqzptj`) is a native Android room-hosting and student accommodation marketplace built with **Kotlin**, **Jetpack Compose**, and **Firebase**. Designed specifically for students and hosts in **Hazaribagh** (VBU Road, Korrah Chowk, Matwari, Babu Gaon, and nearby landmarks), it streamlines room discovery, verified stays, visit scheduling, atomic room booking, private in-app host messaging, and administrative moderation.

---

## Table of Contents

- [Key Features](#key-features)
- [Tech Stack & Design System](#tech-stack--design-system)
- [Architecture](#architecture)
- [Project Structure](#project-structure)
- [Firestore Schema & Security Model](#firestore-schema--security-model)
- [Getting Started](#getting-started)
- [Running Automated Tests](#running-automated-tests)
- [Documentation & Security Reports](#documentation--security-reports)
- [Production Deployment Checklist](#production-deployment-checklist)

---

## Key Features

### For Room Finders (Students & Seekers)
- **Smart Discovery & Filtering:** Search and filter stays by accommodation type (`Single Bed`, `Double Bed`, `1BHK`, `2BHK`), gender preference (`Boys`, `Girls`), monthly rent range, locality, and distance from local landmarks (`LocationUtils` Haversine calculation).
- **Shortlist & Details:** Save favorite stays, browse multi-photo room galleries (`Coil` + `RoomeeAsyncImage`), inspect amenities, deposit terms, and live room availability.
- **Visit, Booking & Callback Flows:** Submit **Schedule Visit**, **Book Room**, or **Request Callback** requests (`BookingBottomSheet`) with server-tracked status transitions (`Pending` → `Accepted` / `Rejected` / `Cancelled`) and booking reference codes.
- **Privacy-First In-App Chat:** Message hosts directly per listing (`ChatSheet`) without exposing host phone numbers on public listing documents.

### For Room Listers (Hosts)
- **Property Publishing:** Create and edit room listings (`AddPropertyScreen`) with multi-image upload backed by client-side JPEG compression and magic-byte validation (`ImageUploadService`).
- **Reservation & Inventory Management:** Review incoming visit, booking, and callback requests in `BookingsScreen`. Accepting a `Book Room` request atomically decrements `roomsAvailable` via Firestore transactions.
- **Direct Applicant Communication:** Chat with prospective tenants or follow up on callback requests.

### For Administrators
- **Moderation & Verification:** Access the role-gated `AdminDashboardScreen` to verify or unverify property listings (`isVerified`) and moderate platform activity.
- **Platform Broadcasts:** Publish announcements (`announcements` collection) synced with notifications and FCM topic alerts (`roomee_updates`).

### Platform UX & Reliability
- **Animated Brand Splash & Adaptive Theme:** Custom `RoomeeSplashScreen` paired with Material 3 Light, Dark, and System theme switching (`DataStoreUserPreferences`).
- **Notifications & Background Sync:** Notification channels for bookings, messages, and stay digests (`RoomeeNotificationHelper`), Firebase Cloud Messaging (`RoomeeFirebaseMessagingService`), and periodic `WorkManager` digests (`RoomeeUpdatesWorker`).
- **Offline Awareness:** Live connectivity monitoring (`NetworkMonitor`) with non-intrusive offline status banners and dialogs.

---

## Tech Stack & Design System

| Layer | Technology | Version / Notes |
| :--- | :--- | :--- |
| **Language & Build** | Kotlin, Gradle Kotlin DSL, AGP | Kotlin `2.2.10`, AGP `9.1.1`, Java `11`, `minSdk 24` / `targetSdk 36` |
| **UI & Navigation** | Jetpack Compose, Material 3, Navigation Compose | Compose BOM `2024.09.00`, Navigation `2.8.9` |
| **State & Concurrency** | AndroidX Lifecycle `ViewModel`, `StateFlow`, Coroutines | Lifecycle `2.8.7`, Coroutines `1.10.2` |
| **Authentication** | Firebase Auth + Jetpack Credential Manager | Email/Password + Google Sign-In (`credentials 1.5.0`, `googleid 1.1.1`) |
| **Database & Messaging** | Cloud Firestore (named DB `roomee`), FCM | Firebase BOM `34.17.0` |
| **Media & Networking** | Coil Compose, OkHttp, Retrofit, Moshi | Coil `2.7.0`, OkHttp `4.10.0`, Retrofit `2.12.0` |
| **Local Storage & Background** | Jetpack DataStore Preferences, WorkManager | DataStore `1.1.7`, WorkManager `2.12.0` |
| **Testing** | JUnit 4, Robolectric, Compose UI Test, Firebase Rules SDK | Robolectric `4.16.1`, Coroutines Test `1.10.2`, `node --test` |

### Visual Identity (`ui/theme/`)
- **Palette:** Editorial **Midnight Navy** (`#0F2942`) primary paired with **Warm Terracotta** (`#C64D26`) accents, **Verified Emerald** (`#147451`) trust badges, warm parchment surfaces (`#F7F6F2`), and high-contrast obsidian dark mode (`#0A0E14`).
- **Typography:** Local bundled `.ttf` triad combining **Outfit** (display/headlines), **Plus Jakarta Sans** (UI titles/labels), and **Inter** (body copy).

---

## Architecture

Roomee follows **MVVM + Repository** architecture with unidirectional state flow from repositories and system providers into `RoomeeViewModel`, consumed lifecycle-safely in Jetpack Compose screens.

```
┌─────────────────────────────────────────────────────────────────────────┐
│                        Jetpack Compose UI Layer                         │
│  RoomeeSplashScreen · HomeScreen · PropertyDetailsScreen · Bookings     │
│  AddPropertyScreen · NotificationsScreen · ProfileScreen · Admin        │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │ StateFlow / UI Events
                                    ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                            RoomeeViewModel                              │
│  Auth state · Role enforcement · Filters · Booking state machine        │
│  Image validation · Notification dispatch · Logout & cache cleanup      │
└───┬───────────────────────┬───────────────────────┬─────────────────────┘
    │                       │                       │
    ▼                       ▼                       ▼
┌────────────────┐  ┌──────────────────┐  ┌──────────────────────────────┐
│ListingRepository│  │AuthSessionProvider│  │ Platform & Storage Helpers   │
│& RoomeeDataSrc │  │Firebase Auth +   │  │ DataStoreUserPreferences     │
│                │  │Google CredMgr    │  │ CatboxImageUploader (OkHttp) │
│                │  │                  │  │ FcmPushManager / WorkManager │
└───────┬────────┘  └────────┬─────────┘  └──────────────┬───────────────┘
        │                    │                           │
        ▼                    ▼                           ▼
  Cloud Firestore       Firebase Auth              FCM (`roomee_updates`)
  (DB: `roomee`)      (Project: `roomee2026`)      & `files.catbox.moe`
```

---

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts                     # Module config, signing, Secrets plugin, dependencies
│   ├── google-services.json                 # Firebase configuration (`roomee2026`)
│   ├── proguard-rules.pro                   # Release obfuscation & debug log stripping
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml          # Permissions, MainActivity, FCM service
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt          # Edge-to-edge host, NavHost, deep-link validation
│       │   │   ├── MainApplication.kt       # Firebase init, notification channels, Coil ImageLoader
│       │   │   ├── data/                    # Models, ListingRepository, RoomeeDataSource, Auth & Upload
│       │   │   ├── notifications/           # FCM service, push manager, helper, WorkManager worker
│       │   │   ├── ui/
│       │   │   │   ├── components/          # AuthBottomSheet, BookingBottomSheet, ChatSheet, StatusBadge
│       │   │   │   ├── screens/             # Home, Details, Bookings, AddProperty, Profile, Admin, Splash
│       │   │   │   └── theme/               # Material 3 Color, Typography, Shapes & Theme
│       │   │   ├── utils/                   # DataStoreUserPreferences, NetworkMonitor, LocationUtils, Logging
│       │   │   └── viewmodel/
│       │   │       └── RoomeeViewModel.kt   # Central state & business logic coordinator
│       │   └── res/
│       │       ├── font/                    # Bundled Outfit, Plus Jakarta Sans, Inter .ttf fonts
│       │       ├── values/ & values-v29/    # Strings, themes, API-scoped forceDarkAllowed
│       │       └── xml/                     # Network security config, backup & data extraction rules
│       └── test/java/com/example/           # 21 JVM & Robolectric unit/UI/security test suites
├── gradle/libs.versions.toml                # Centralized version catalog
├── firebase.json                            # Named DB `roomee` rules mapping & emulator port (8085)
├── firestore.rules                          # Zero-trust Firestore security rules
├── firestore.test.js                        # Automated Firestore Emulator rules test suite
├── .env.example                             # Environment placeholder template for Secrets Gradle Plugin
├── SECURITY_AUDIT_REPORT.md                 # Full security audit summary & remediation status
├── FIRESTORE_SECURITY_AUDIT.md              # Collection-by-collection Firestore rules analysis
├── SECURITY_TEST_PLAN.md                    # Threat model & security test matrix
├── SECURITY_REMEDIATION_LOG.md              # Patch history & verification evidence
└── walkthrough.md                           # Security summary & verification walkthrough
```

---

## Firestore Schema & Security Model

Roomee uses Firebase project **`roomee2026`** and named Firestore database **`roomee`**.

### Collections
| Collection | Access Pattern | Key Protections |
| :--- | :--- | :--- |
| `users/{email}` | Owner / Admin read; verified owner create/update | Key allowlists (`keys().hasOnly(...)`); non-admins cannot set or escalate `role` to `Admin`; verified session required. |
| `listings/{id}` | Public catalog read; verified host/admin write | Only owners or admins can mutate; `isVerified` locked to `Admin`; `ownerPhone` redacted on public creation; HTTPS URL & coordinate bounds enforced. |
| `visit_requests/{id}` | Requester, listing owner, or Admin read | Validates `listingExists(propertyId)`, blocks self-booking, bounds `roomsRequested <= roomsAvailable`, pins pricing/owner fields, and enforces status state-machine transitions. |
| `messages/{id}` | Conversation participants or Admin | Pins `ownerEmail` to the true parent listing owner (`listingOwnerEmail`) to prevent cross-thread spoofing; messages are immutable after creation. |
| `announcements/{id}` | Public read; Admin-only write | Strictly gated behind verified `Admin` authorization with schema validation. |

### Client & Device Hardening
- **No Unverified or Email-Based Bypasses:** Authentication checks rely on verified Firebase Auth sessions and server-enforced Firestore rules.
- **Safe Deep Links & Intent Handling:** Exported `MainActivity` waits for `NavGraph` readiness before navigating, rejects path-traversal property IDs, blocks unauthenticated access to protected routes (`bookings`, `openChat`), and locks `admin` navigation to verified admins.
- **Upload & Network Guardrails:** `CatboxImageUploader` disables HTTP/SSL redirects, caps uploads at `10 MB`, enforces `catbox.moe` / `files.catbox.moe` hosts, and validates MIME types + image magic bytes prior to bitmap decoding. `network_security_config.xml` pins system CAs with cleartext traffic disabled.
- **Privacy & Storage Hygiene:** Notifications use `NotificationCompat.VISIBILITY_PRIVATE`, `DataStore` files are excluded from cloud backups and device-to-device extraction, and release builds strip verbose/debug/info logs via R8 while masking PII in `FirestoreErrorHandler`.

---

## Getting Started

### Prerequisites
- **Android Studio** (Meerkat / Ladybug or newer) or Android SDK with **Platform 36**
- **JDK 11+**
- **Node.js 20+** and **Firebase CLI** *(optional, for local Firestore Security Rules testing)*

### 1. Clone & Configure Secrets
```bash
git clone <your-repo-url>
cd roomee
```

Create a `.env` file in the root directory if you need local Maps/App Check overrides (see `.env.example` — **never commit `.env`**):
```properties
MAPS_API_KEY=your_key_or_null
```
Ensure `app/google-services.json` is configured for your Firebase project (`roomee2026` / Firestore database `roomee`).

### 2. Build & Inspect with Gradle
```bash
# Assemble debug APK
./gradlew assembleDebug

# Run Android Lint checks
./gradlew :app:lintDebug
```

### 3. Deploy Firestore Rules (Firebase CLI)
Deploy `/firestore.rules` explicitly to the named `roomee` database:
```bash
firebase deploy --only firestore:rules
```

---

## Running Automated Tests

### Android JVM & Robolectric Suite (68 Tests / 21 Suites)
Covers booking flows, role-based access control, authentication & logout state, deep-link validation, chat privacy, image upload validation, notification sanitization, local storage exclusions, and UI user journeys:
```bash
./gradlew :app:testDebugUnitTest --console=plain
```

### Firestore Security Rules Suite (8 Tests via Emulator)
Verifies unauthenticated blocks, role escalation prevention, schema allowlists, booking state transitions, cross-thread chat anti-spoofing, and enforcement on the named `roomee` database:
```bash
# Run automatically inside Firebase Firestore Emulator (port 8085 per firebase.json)
firebase emulators:exec --only firestore "node --test firestore.test.js"
```
Or, if the Firestore Emulator is already running on `127.0.0.1:8085`:
```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

---

## Documentation & Security Reports

- [`SECURITY_AUDIT_REPORT.md`](SECURITY_AUDIT_REPORT.md) — Executive findings, remediation status, and infrastructure recommendations.
- [`FIRESTORE_SECURITY_AUDIT.md`](FIRESTORE_SECURITY_AUDIT.md) — Detailed rules audit across all 5 Firestore collections on the `roomee` database.
- [`SECURITY_TEST_PLAN.md`](SECURITY_TEST_PLAN.md) — Test strategy covering Android client, Firebase Auth, Emulator rules, and edge cases.
- [`SECURITY_REMEDIATION_LOG.md`](SECURITY_REMEDIATION_LOG.md) — Chronological fix log and verified test outputs.
- [`walkthrough.md`](walkthrough.md) — End-to-end verification walkthrough.

---

## Production Deployment Checklist

Before shipping to Google Play production, complete these server/release actions:
1. **Deploy Rules:** Run `firebase deploy --only firestore:rules` against project `roomee2026` (targeting database `roomee`).
2. **Enable Firebase App Check:** Initialize `FirebaseAppCheck` with Play Integrity in `MainApplication.kt` and enforce App Check in Firebase Console.
3. **Migrate Admin Authorization:** Assign Firebase Custom Claims (`admin: true`) for admin accounts and remove any legacy `ownerPhone` attributes from pre-existing `listings` documents in Firestore.
4. **Server-Side Booking Locking & SCA:** Consider adding a Cloud Function trigger/callable for multi-device booking concurrency locking, upgrade `okhttp` (`4.10.0` → `5.x`), and integrate an automated dependency vulnerability scanner (`osv-scanner`) into CI.
