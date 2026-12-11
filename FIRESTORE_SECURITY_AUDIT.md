# Roomee Firestore Security Audit (`firestore.rules`)

**Database Target:** Named Firestore database `"roomee"` in project `roomee2026`  
**Rules File Audited:** `/firestore.rules` (341 lines)  
**Test Suite:** `/firestore.test.js` (8 suites using `@firebase/rules-unit-testing` + REST calls against `/databases/roomee`)

---

## 1. Identity & Authorization Architecture

- **Baseline Vulnerability:**
  - `isVerifiedEmail()` previously returned `true` for `request.auth.token.email.lower() == 'subham@roomee.com'` even when `email_verified == false`.
  - `isAdmin()` previously granted Admin privileges strictly from the hardcoded email `subham@roomee.com`.
- **Hardened Implementation (`firestore.rules`):**
  - `isSignedIn()` requires `request.auth != null`, string `email` length `>= 3`.
  - `isVerifiedEmail()` strictly requires `request.auth.token.email_verified == true` with zero email exemptions.
  - `authEmail()` normalizes `request.auth.token.email.lower()`.
  - `isAdmin()` checks `request.auth.token.get('admin', false) == true || request.auth.token.get('role', '') == 'Admin'`, with controlled fallback to `users/{authEmail()}.role == 'Admin'` (protected because non-admins are prevented from setting `role == 'Admin'` on create or update).
- **UID vs Email Document Keys Migration Note:** Existing production data keys `users` by lowercase email and references `ownerEmail`/`requesterEmail`/`finderEmail`. To preserve backward compatibility while protecting identity, rules bind every email field to `request.auth.token.email.lower()` (`email_verified == true`) and verify `requesterUid` against `request.auth.uid` on new `visit_requests`. A future migration can transition user profile keys to `request.auth.uid` with a UID-indexed lookup collection.

---

## 2. Collection-by-Collection Rules Audit

### A. `users/{userEmail}` (`L178-200`)
- **Read:** `get` allowed only for verified self (`authEmail() == userEmail.lower()`) or `isAdmin()`. `list` restricted to `isAdmin()`.
- **Create:** Enforces lowercase document ID (`userEmail == userEmail.lower()`), self-ownership (`authEmail() == userEmail`), `isValidUserProfile` (`keys().hasOnly(...)` on 8 model fields, bounded sizes), and `role in ['Room Finder', 'Room Lister']` unless `isAdmin()`.
- **Update:** Non-admins may only update self, cannot change `email`, cannot set `role` outside `['Room Finder', 'Room Lister']`, and are locked via `diff(existing()).affectedKeys().hasOnly(['name', 'phone', 'role', 'bio', 'gender', 'universityOrWorkplace', 'fcmToken'])`.
- **Delete:** `isAdmin()` only.

### B. `listings/{listingId}` (`L205-228`)
- **Read:** Public (`allow read: if true`) for room discovery. *(Note: client `addListing` now omits `ownerPhone` on new writes; legacy `ownerPhone` values on existing production docs should be cleared server-side).*
- **Create:** Verified authenticated user; `isValidListing` enforces 17-key allowlist, rent/deposit/rooms bounds, HTTPS-only `imageUrl`/`imageUrls`, and lat/lng bounds; non-admins must set `ownerEmail.lower() == authEmail()` and cannot set `isVerified: true`.
- **Update:** `isAdmin()` or verified owner (`existing().ownerEmail.lower() == authEmail()`); non-admins cannot alter `ownerEmail` or `isVerified` and `affectedKeys().hasOnly(...)` restricts editable fields.
- **Delete:** `isAdmin()` or verified listing owner.

### C. `visit_requests/{requestId}` (`L233-291`)
- **Read:** Verified `Admin`, `requesterEmail`, or `ownerEmail`.
- **Create:** Verified user (`requesterEmail.lower() == authEmail()`, `status == 'Pending'`, `requesterUid` empty or matching `request.auth.uid`), verifies parent `listings/{propertyId}` exists, blocks self-booking (`listingOwnerEmail != authEmail()`), locks `ownerEmail` to real listing owner, and rejects `Book Room` if `listing.roomsAvailable < incoming().roomsRequested`.
- **Update:**
  - `isAdmin()`: full validated updates.
  - Listing Owner (verified against `existing().ownerEmail` or live `listingOwnerEmail(existing().propertyId)`): `Pending -> Accepted/Rejected` (only `status`, `hostResponseNote`, `updatedAt`) OR `Accepted -> Accepted` note edits (`hostResponseNote`, `updatedAt`). Reopening `Cancelled`/`Rejected` back to `Accepted` is denied.
  - Requester: `Pending/Accepted -> Cancelled` (`status`, `updatedAt` only).
- **Delete:** `isAdmin()` only.

### D. `announcements/{announcementId}` (`L296-300`)
- **Read:** Public (`allow read: if true`) so guest/browse announcement banners work without `PERMISSION_DENIED` noise.
- **Create / Update / Delete:** Strictly `isAdmin()` with `isValidAnnouncement` (6-key allowlist + bounded `title`/`message`).

### E. `messages/{messageId}` (`L305-338`)
- **Read:** Verified `Admin`, `finderEmail`, live `listingOwnerEmail(resource.data.propertyId)`, or fallback `resource.data.ownerEmail` only if the parent listing no longer exists.
- **Create:** Verified user (`senderEmail.lower() == authEmail()`), `isValidChatMessage` (6-key allowlist, non-empty `text <= 2000`, `timestamp > 0`), **requires parent listing existence**, locks `ownerEmail` to `listingOwnerEmail(incoming().propertyId)` (eliminating cross-thread injection), and restricts participation to `isAdmin()`, `finderEmail`, or true listing owner.
- **Update / Delete:** `isAdmin()` only (immutable audit trail for Finder and Host).

---

## 3. Emulator Verification Note (`(default)` vs `"roomee"`)

During verification, `@firebase/rules-unit-testing`'s `initializeTestEnvironment` loaded rules onto `(default)`, whereas Roomee's production `FirebaseFirestore.getInstance(FirebaseApp.getInstance(), "roomee")` targets the named database `"roomee"`. `firestore.test.js` now pushes `/firestore.rules` explicitly via `PUT /emulator/v1/projects/${PROJECT_ID}/databases/roomee:securityRules` in `before()` and verifies both `(default)` SDK contexts and `"roomee"` named-DB REST requests (`8/8 PASS`).
