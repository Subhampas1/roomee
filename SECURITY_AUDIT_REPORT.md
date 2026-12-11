# Roomee Security Audit Report

**Target Application:** Roomee (`com.aistudio.stayfinder.xqzptj`)  
**Firebase Project / Database:** `roomee2026` / named Firestore database `"roomee"` (`app/google-services.json`)  
**Audit Scope:** Full-stack Android client, authentication, RBAC, Firestore Security Rules, booking/chat/image pipelines, FCM/notifications, local storage, network security, logging, and release build hardening.

---

## 1. Executive Summary

| Domain | Status Before Audit | Status After Remediation | Residual / Server-Side Actions |
| :--- | :---: | :---: | :--- |
| **Authentication & Legacy Bypass** | CRITICAL | **PASS (Verified in Emulator & JVM)** | Deploy `firestore.rules` to `roomee2026` (`roomee` DB) & migrate Admin to Firebase Custom Claims. |
| **RBAC & Admin Console** | CRITICAL | **PASS (Verified in Emulator & JVM)** | Avoid relying on client-only UI; ensure production `users` docs do not grant `Admin` to unintended accounts. |
| **Firestore Security Rules** | CRITICAL | **PASS (8/8 Emulator Tests)** | Deploy updated `/firestore.rules` to production `roomee2026` (`roomee` database). |
| **Booking & Inventory Integrity** | HIGH | **PARTIAL (Client + Rules Hardened)** | Add server-side Cloud Function/transactional booking lock & date check for multi-device race concurrency. |
| **Chat & Communication Privacy** | CRITICAL | **PASS (Verified in Emulator & JVM)** | Legacy chat docs without a valid parent listing rely on `ownerEmail` fallback during `read`. |
| **Host & Property PII (`ownerPhone`)** | HIGH | **PARTIAL (Client Redacts New Listings)** | Clean `ownerPhone` from pre-existing `listings` documents in production `roomee` DB. |
| **Image Upload (Catbox)** | HIGH | **PASS (Verified via Local HTTP Server)** | No server-side malware scan on Catbox; consider migrating to authenticated Cloud Storage if needed. |
| **FCM, Notifications & Deep Links** | HIGH | **PASS (Verified in Robolectric)** | Verify server FCM sender restricts sensitive message/booking bodies or uses data payloads. |
| **Local Storage, Network & Logging** | MEDIUM | **PASS (Verified in Robolectric & Lint)** | Upgrade `okhttp`/`logging-interceptor` (`4.10.0` -> `5.x`) and enable Firebase App Check in `MainApplication`. |
| **Automated Vulnerability Scanner** | N/A | **NOT TESTED** | `osv-scanner` / SCA CLI not present in build environment; run CI SCA scan before Play release. |

---

## 2. Detailed Vulnerability Findings & Remediation

### 2.1 [CRITICAL] Hardcoded Email Verification & Admin Privilege Bypass (`subham@roomee.com`)
- **Affected Files:** `firestore.rules`, `AuthSessionProvider.kt`, `RoomeeViewModel.kt`, `RoomeeFirebaseMessagingService.kt`, `RoomeeUpdatesWorker.kt`
- **Finding:** Any unverified session authenticating with `subham@roomee.com` bypassed `email_verified` verification gates across Firestore rules, `AuthSessionProvider`, `RoomeeViewModel`, FCM sync, and background WorkManager. Furthermore, `firestore.rules` and `RoomeeViewModel` granted super-admin privileges based purely on that email string.
- **Proof (Baseline Emulator Run):** `firestore.test.js` confirmed an unverified JWT for `subham@roomee.com` could write `users`, verify listings, and publish announcements before remediation.
- **Remediation:** Removed every hardcoded email bypass from `firestore.rules`, `AuthSessionProvider.kt`, `RoomeeViewModel.kt`, `RoomeeFirebaseMessagingService.kt`, and `RoomeeUpdatesWorker.kt`. `isAdmin()` in `firestore.rules` now checks Firebase Custom Claims (`admin == true` or `role == 'Admin'`) with fallback to verified `users/{authEmail()}.role == 'Admin'` (protected because non-admins cannot create/update `role == 'Admin'`).
- **Verification:** **PASS** — Verified in `firestore.test.js` (Tests 2 & 8) and `RoomeeAuthenticationSecurityTest` / `RoomeeRoleAuthorizationTest`.

### 2.2 [CRITICAL] Cross-Thread Chat Injection & Spoofing via Unvalidated `ownerEmail`
- **Affected Files:** `firestore.rules` (`messages/{messageId}`), `PropertyDetailsScreen.kt`
- **Finding:** Prior `firestore.rules` trusted client-supplied `ownerEmail` on `messages` creation (`incoming().ownerEmail == authEmail()`), allowing any authenticated attacker to send phishing messages into another user's conversation thread for any `propertyId` simply by setting `ownerEmail` to their own address.
- **Proof (Baseline Emulator Run):** `firestore.test.js` baseline Test 5 and named-DB Test 7 returned `200 OK` for spoofed `ownerEmail` injection into `finder@roomee.com`'s thread on `prop_1`.
- **Remediation:** `firestore.rules` now enforces `listingExists(incoming().propertyId)` and pins `ownerEmail` to `listingOwnerEmail(incoming().propertyId)`, restricting senders to verified `Admin`, `finderEmail`, or the true listing owner. `PropertyDetailsScreen.kt` also verifies chat participant authorization before auto-opening `initialChatFinderEmail`.
- **Verification:** **PASS** — Verified in `firestore.test.js` (Tests 6 & 7) and `RoomeeChatPrivacySecurityTest`.

### 2.3 [HIGH] Missing Schema Allowlists, Unvalidated `visit_requests`, and Reopenable Bookings
- **Affected Files:** `firestore.rules`, `ListingRepository.kt`, `RoomeeViewModel.kt`
- **Finding:**
  1. `users`, `listings`, `visit_requests`, `announcements`, and `messages` lacked `keys().hasOnly(...)` schema allowlists and coordinate/URL checks, permitting arbitrary extra key injection, `javascript:` URLs, and out-of-range coordinates.
  2. `visit_requests` allowed bookings against nonexistent `propertyId`s, self-bookings by property hosts, over-capacity bookings (`roomsRequested > roomsAvailable`), past dates, and reopening `Cancelled`/`Rejected` requests back to `Accepted`.
  3. `Book Room` acceptance incremented/decremented `roomsAvailable` in two separate non-atomic Firestore calls.
- **Remediation:** Added strict `keys().hasOnly(...)` and `diff(existing()).affectedKeys().hasOnly(...)` rules across all 5 collections, HTTPS-only URL checks, coordinate bounds (`[-90, 90]`, `[-180, 180]`), `listingExists` + non-self-booking + capacity checks, strict state-machine transitions (`Pending -> Accepted/Rejected`, `Pending/Accepted -> Cancelled`), and `ListingRepository.acceptBookRoomTransaction` using Firestore `runTransaction`.
- **Verification:** **PASS** in Emulator (`firestore.test.js` Tests 3, 4, 5, 8) and JVM (`RoomeeBookingSecurityTest`). **PARTIAL** for multi-client concurrent race enforcement in production because rules cannot perform atomic cross-collection decrement on `Book Room` submission without a Cloud Function.

### 2.4 [HIGH] Public PII Exposure (`ownerPhone` on `listings`) & Auth Logout Race
- **Affected Files:** `RoomeeViewModel.kt`, `UserPreferencesStore.kt`
- **Finding:**
  1. `listings/{listingId}` is publicly readable (`allow read: if true`), yet `addListing` previously persisted `ownerPhone` onto public listing documents.
  2. `RoomeeViewModel.logout()` called `authProvider.signOut()` asynchronously after `CredentialManager.clearCredentialState()`, creating a window where `currentVerifiedUser()` stayed valid, and did not purge `fcmToken` from Firestore/DataStore or stored chat/booking notification history.
- **Remediation:** `addListing` now redacts `ownerPhone = ""` from public `listings` documents (`ownerPhone` stays isolated inside private `users` and `visit_requests` callback records). `logout()` now calls `authProvider.signOut()` synchronously, clears Firestore `fcmToken`, clears `UserPreferencesStore` account session data, and clears in-memory notifications.
- **Verification:** **PASS** (`RoomeeAuthenticationSecurityTest`, `RoomeeImageUploadSecurityTest`, `RoomeeNotificationSecurityTest`). **Residual:** Legacy `listings` docs already in production `roomee` DB containing `ownerPhone` require a one-time server cleanup script.

### 2.5 [HIGH] Unvalidated Launch Intent / Deep-Link Extras & Cold-Start NavGraph Crash
- **Affected Files:** `MainActivity.kt`, `RoomeeNotificationHelper.kt`, `FcmPushManager.kt`
- **Finding:** Exported `MainActivity` accepted notification extras (`roomee_nav_target`, `roomee_property_id`, `roomee_open_chat`, `roomee_finder_email`) without checking auth state or path traversal (`..`, `/`), and navigated before `NavHost` attached its `NavGraph` (discovered via Robolectric Compose crash `Navigation graph has not been set`). `AndroidSystemNotifier` also used `NotificationCompat.VISIBILITY_PUBLIC`, exposing booking codes and messages on locked screens.
- **Remediation:** Gated `LaunchedEffect` on `currentRoute != null`, blocked unauthenticated navigation to `"bookings"` and `openChat`, sanitized `propertyId`/`finderEmail`/`notificationId`, guarded `"admin"` route composition behind verified `Admin` role, bounded FCM payloads in `FcmPushManager`, and switched notifications to `NotificationCompat.VISIBILITY_PRIVATE`.
- **Verification:** **PASS** (`RoomeeDeepLinkSecurityTest`, `RoomeeNotificationSecurityTest`, `RoomeeAdminSecurityTest`).

### 2.6 [HIGH] Unvalidated Image Upload Payloads & Redirect Handling
- **Affected Files:** `ImageUploadService.kt`, `RoomeeViewModel.kt`
- **Finding:** `CatboxImageUploader` allowed HTTP redirects, lacked a max payload guard, and accepted any `https://` string response. `readCompressedImageBytes` previously fell back to uploading raw `uri` file bytes when `BitmapFactory` failed.
- **Remediation:** Disabled redirects (`followRedirects(false)`, `followSslRedirects(false)`), capped upload bytes at 10 MB, sanitized multipart filenames, enforced an allowlist (`catbox.moe`, `files.catbox.moe`), and validated MIME type + image magic bytes (`JPEG`, `PNG`, `GIF`, `BMP`, `WebP`, `HEIF/AVIF`) before `BitmapFactory` decoding — removing the raw byte fallback completely.
- **Verification:** **PASS** (`RoomeeImageUploadSecurityTest`, `ImageUploadApiTest`).

### 2.7 [MEDIUM] Release Logging PII, Backup Exclusions, Network Config, & Lint `[NewApi]` Error
- **Affected Files:** `FirestoreErrorHandler.kt`, `proguard-rules.pro`, `network_security_config.xml`, `backup_rules.xml`, `data_extraction_rules.xml`, `themes.xml`, `values-v29/themes.xml`
- **Finding:** `FirestoreErrorHandler` logged raw UID, email, `tenantId`, and provider emails in all build variants. `backup_rules.xml` / `data_extraction_rules.xml` contained stub comments without excluding DataStore (`roomee_user_prefs.preferences_pb`). `network_security_config.xml` omitted explicit `<trust-anchors>`. `values/themes.xml` triggered a `NewApi` Lint error on `minSdk 24`.
- **Remediation:** Gated detailed `authInfo` logging behind `BuildConfig.DEBUG` with masked fallback in release, stripped `Log.v/d/i` via R8 in `proguard-rules.pro`, excluded DataStore/sharedprefs/DBs in backup and extraction rules, pinned `<certificates src="system" />`, and moved `android:forceDarkAllowed` to `values-v29/themes.xml`.
- **Verification:** **PASS** (`RoomeeLocalStorageSecurityTest`, `./gradlew :app:lintDebug` -> 0 errors, `compile_applet` succeeded).

---

## 3. Infrastructure & Configuration Observations (Informational / Recommendations)
1. **Firebase App Check:** `libs.firebase.appcheck.recaptcha` is declared in `app/build.gradle.kts`, and `FIREBASE_APPCHECK_DEBUG_TOKEN` is configured in `secrets`, but `FirebaseAppCheck` is not yet initialized in `MainApplication.kt`. Enable Play Integrity / App Check enforcement in Firebase Console (`roomee2026`) before production scaling.
2. **Configuration File Consistency:** `app/src/main/res/values/firebase_applet_config.xml` holds an unused string (`ai-studio-android-roomee-d3c4c5dc-e1e3-4c52-8213-1746f03b3eb3`), while `app/google-services.json` targets `roomee2026` and `"roomee"`. Keep `roomee2026` aligned across CI/CD deploy targets.
3. **Dependency Hygiene (`gradle/libs.versions.toml`):** `okhttp` / `logging-interceptor` are at `4.10.0` (Lint reports `5.5.1` available); upgrade and run an automated SCA tool (`osv-scanner` / Dependency Check) in CI (**NOT TESTED** locally due to missing binary).
4. **Live Production Deployment:** Because automated audit rules strictly prohibit destructive testing against production `roomee2026`, `/firestore.rules` has been verified against the local Firestore Emulator (`roomee` named DB) and must be explicitly deployed to `roomee2026` (`roomee` database) via `firebase deploy --only firestore:rules`.
