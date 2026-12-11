# Roomee Security Test Plan

**Application:** `com.aistudio.stayfinder.xqzptj`  
**Execution Date:** 2026-12-11  
**Environments Tested:**
- Local Firebase Firestore Emulator (`127.0.0.1:8085`, named database `"roomee"` + default database, via `/firebase.json` & `/firestore.test.js`)
- Local Android JVM + Robolectric 4.16.1 (SDK 36 offline runtime) + Compose UI Test (`./gradlew :app:testDebugUnitTest`)
- Local JDK `HttpServer` network mock (`ImageUploadApiTest`, `RoomeeImageUploadSecurityTest`)
- Android Static Lint (`./gradlew :app:lintDebug`) & Applet Compilation (`compile_applet`)
- **Explicitly Excluded:** Live production Firebase (`roomee2026`), ADB/physical emulator instrumentation (`androidTest/`), and SCA (`osv-scanner` unavailable -> `NOT TESTED`).

---

## 1. Automated Security Test Matrix

### A. Firestore Security Rules Suite (`/firestore.test.js`)
Executed via `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js` (`8/8 PASS`):

| Test Case | Security Area | Target DB | Result |
| :--- | :--- | :--- | :--- |
| Unauthenticated read/write rejection (`users`, `visit_requests`, `messages`, `listings` write, `announcements` write) vs public catalog reads | AuthN / Default Deny | Emulator `(default)` | **PASS** |
| Unverified email & legacy `subham@roomee.com` rejection across `users`, `listings`, `announcements` | AuthN / Bypass Prevention | Emulator `(default)` | **PASS** |
| `users/{email}` ownership, email verification, key allowlist, cross-user read denial, Admin self-escalation denial, Admin list/manage | RBAC / Schema Validation | Emulator `(default)` | **PASS** |
| `listings/{id}` owner scoping, `isVerified` lock, `javascript:`/`http://` URL blocking, coordinate bounds, unknown key rejection | Host Isolation / Input Validation | Emulator `(default)` | **PASS** |
| `visit_requests/{id}` parent listing existence, owner mismatch lock, self-booking block, price tampering block, state machine (`Cancelled -> Accepted` blocked, `Pending -> Accepted` allowed) | Booking Integrity | Emulator `(default)` | **PASS** |
| `messages/{id}` cross-thread spoofing via `ownerEmail`, `senderEmail` spoofing, participant read isolation, post-create immutability | Chat Privacy | Emulator `(default)` | **PASS** |
| Named database `"roomee"` REST enforcement (`announcements` admin-only `403`/`200`, `messages` spoofed `ownerEmail` `403`) | Named DB Rules Sync | Emulator `"roomee"` | **PASS** |
| Verified non-Admin `subham@roomee.com` zero privilege verification & `Book Room` capacity cap (`roomsRequested > roomsAvailable` rejected) | Privilege Separation / Inventory | Emulator `(default)` | **PASS** |

---

### B. Android JVM & Robolectric Security Test Suites (`/app/src/test/java/com/example/`)
Executed via `./gradlew :app:testDebugUnitTest --console=plain` (`68/68 PASS`, spanning 21 classes including 9 dedicated security suites + 12 regression suites):

| Test Suite | Tests | Scope Covered | Result |
| :--- | :---: | :--- | :--- |
| `RoomeeAuthenticationSecurityTest` | 3 | Unverified email & `subham@roomee.com` login denial, unverified Google Sign-In rejection, logout/account-switch token & notification purge | **PASS** |
| `RoomeeRoleAuthorizationTest` | 2 | Non-admin `subham@roomee.com` restriction, cross-host edit/delete denial, Finder/Lister Admin self-elevation block, guest listing creation block | **PASS** |
| `RoomeeBookingSecurityTest` | 2 | Self-booking block, past-date rejection, nonexistent listing rejection, over-capacity rejection, duplicate check, `Cancelled -> Accepted` block, single inventory decrement | **PASS** |
| `RoomeeChatPrivacySecurityTest` | 1 | Non-participant chat read/send rejection, signed-out isolation, normalized case-insensitive thread access | **PASS** |
| `RoomeeImageUploadSecurityTest` | 2 | >10 MB payload block before network, unallowlisted host & `javascript:` rejection, HTTP 302 redirect blocking, non-image `Uri` magic-byte rejection, `ownerPhone` redaction | **PASS** |
| `RoomeeNotificationSecurityTest` | 3 | FCM payload length caps & path-traversal stripping, `VISIBILITY_PRIVATE`, launch intent sanitization, logout notification & token cleanup | **PASS** |
| `RoomeeDeepLinkSecurityTest` | 3 | Unauthenticated `bookings` intent rejection, cross-user `openChat` thread hijacking block, `../` property ID traversal rejection | **PASS** |
| `RoomeeLocalStorageSecurityTest` | 2 | `allowBackup=false`, `cleartextTrafficPermitted=false` + system trust-anchors, DataStore exclusion in backup/extraction XML, `FirestoreErrorHandler` output | **PASS** |
| `RoomeeAdminSecurityTest` | 2 | Non-admin denial across verify/role/user/booking/seed/announcement calls; Admin tab hidden in `RoomeeApp` for non-admin `subham@roomee.com` | **PASS** |
| Existing Functional & Regression Suites (12 classes) | 48 | `RoomeeAccessControlTest`, `RoomeeDataFlowAndBookingTest`, `RoomeeNotificationsAndUpdatesTest`, `ImageUploadApiTest`, `RoomeeFilterChatPrivacyTest`, `GoogleSignInFlowTest`, `RoomeeConnectivityTest`, `RoomeeUiCujTest`, `RoomeeSmoothInteractiveTest`, `SplashScreenTest`, `ExampleRobolectricTest`, `ExampleUnitTest` | **PASS** |

---

## 2. Static Analysis & Build Verification

- **Android Lint (`./gradlew :app:lintDebug --console=plain`):** **PASS** (`0 errors, 58 warnings`). Fixed baseline `[NewApi]` error (`android:forceDarkAllowed` on API 24).
- **Project Compilation (`compile_applet`):** **PASS** (`Build succeeded`).
- **Software Composition Analysis (`osv-scanner`):** **NOT TESTED** (CLI not installed in environment; recommended for CI).
