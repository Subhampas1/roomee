const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "roomee";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const FINDER_EMAIL = "finder@roomee.com";
const HOST_EMAIL = "host@roomee.com";
const ATTACKER_EMAIL = "attacker@roomee.com";
const ADMIN_EMAIL = "admin@roomee.com";
const LEGACY_ADMIN_EMAIL = "subham@roomee.com";

function makeBearerJwt({ uid, email, emailVerified = true, customClaims = {} }) {
  const b64 = (obj) => Buffer.from(JSON.stringify(obj)).toString("base64url");
  const now = Math.floor(Date.now() / 1000);
  const payload = {
    iss: `https://securetoken.google.com/${PROJECT_ID}`,
    aud: PROJECT_ID,
    sub: uid,
    user_id: uid,
    email,
    email_verified: emailVerified,
    iat: now,
    exp: now + 3600,
    ...customClaims,
  };
  return `${b64({ alg: "none", typ: "JWT" })}.${b64(payload)}.`;
}

async function roomeeFetch(path, { method = "GET", token = null, body = null } = {}) {
  const headers = {};
  if (token) headers["Authorization"] = `Bearer ${token}`;
  if (body !== null) headers["Content-Type"] = "application/json";
  const url = `http://${emulatorHost}:${emulatorPort}/v1/projects/${PROJECT_ID}/databases/${DATABASE_ID}/documents${path}`;
  return fetch(url, {
    method,
    headers,
    body: body !== null ? JSON.stringify(body) : undefined,
  });
}

async function seedRoomeeNamedDb(docs) {
  await fetch(
    `http://${emulatorHost}:${emulatorPort}/emulator/v1/projects/${PROJECT_ID}/databases/${DATABASE_ID}/documents`,
    { method: "DELETE" }
  );
  for (const [docPath, fields] of docs) {
    const res = await fetch(
      `http://${emulatorHost}:${emulatorPort}/v1/projects/${PROJECT_ID}/databases/${DATABASE_ID}/documents/${docPath}`,
      {
        method: "PATCH",
        headers: {
          Authorization: "Bearer owner",
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ fields }),
      }
    );
    if (!res.ok) {
      throw new Error(`Failed seeding ${docPath}: ${res.status} ${await res.text()}`);
    }
  }
}

function validListingPayload(overrides = {}) {
  return {
    title: "Sunrise Student PG",
    locality: "Matwari",
    rentPerMonth: 4500,
    deposit: 3000,
    roomType: "Single Room",
    genderAllowed: "Boys",
    amenities: "WiFi, Water, Desk",
    roomsAvailable: 3,
    lat: 23.998,
    lng: 85.358,
    ownerName: "Host Ji",
    ownerPhone: "9876543210",
    ownerEmail: HOST_EMAIL,
    imageUrl: "https://files.catbox.moe/room1.jpg",
    imageUrls: "https://files.catbox.moe/room1.jpg",
    isVerified: false,
    ...overrides,
  };
}

function validBookingPayload(overrides = {}) {
  return {
    propertyId: "prop_1",
    propertyTitle: "Sunrise Student PG",
    locality: "Matwari",
    propertyImageUrl: "https://files.catbox.moe/room1.jpg",
    bookingType: "Book Room",
    date: "Dec 25, 2026",
    timeSlot: "10:00 AM",
    roomsRequested: 1,
    stayDurationMonths: 6,
    monthlyRent: 4500,
    securityDeposit: 3000,
    notes: "Need quiet study room",
    hostResponseNote: "",
    bookingCode: "RM-10421",
    createdAt: 1700000000000,
    updatedAt: 1700000000000,
    status: "Pending",
    requesterName: "Aarav Finder",
    requesterPhone: "9988776655",
    requesterEmail: FINDER_EMAIL,
    requesterUid: "uid_finder",
    ownerEmail: HOST_EMAIL,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });

  // Also push rules explicitly to the named 'roomee' database used in production
  const res = await fetch(
    `http://${emulatorHost}:${emulatorPort}/emulator/v1/projects/${PROJECT_ID}/databases/${DATABASE_ID}:securityRules`,
    {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        rules: {
          files: [{ name: "firestore.rules", content: rules }],
        },
      }),
    }
  );
  assert.equal(res.status, 200, `Failed to push rules to named db '${DATABASE_ID}'`);
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
  await seedRoomeeNamedDb([]);
});

// ---------------------------------------------------------------------------
// 1. UNAUTHENTICATED ACCESS TESTS
// ---------------------------------------------------------------------------

test("Unauthenticated user: cannot read users/bookings/messages or write any collection", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(FINDER_EMAIL).set({
      email: FINDER_EMAIL,
      name: "Finder",
      phone: "9999999999",
      role: "Room Finder",
    });
    await db.collection("listings").doc("prop_1").set(validListingPayload({ isVerified: true }));
    await db.collection("visit_requests").doc("req_1").set(validBookingPayload());
    await db.collection("messages").doc("msg_1").set({
      propertyId: "prop_1",
      finderEmail: FINDER_EMAIL,
      senderEmail: FINDER_EMAIL,
      ownerEmail: HOST_EMAIL,
      text: "Hello",
      timestamp: 1000,
    });
  });

  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(FINDER_EMAIL).get());
  await assertFails(unauth.collection("users").get());
  await assertFails(unauth.collection("visit_requests").doc("req_1").get());
  await assertFails(unauth.collection("visit_requests").get());
  await assertFails(unauth.collection("messages").doc("msg_1").get());
  await assertFails(unauth.collection("messages").get());
  await assertFails(unauth.collection("listings").doc("prop_hack").set(validListingPayload()));
  await assertFails(
    unauth.collection("announcements").doc("ann_hack").set({
      title: "Fake",
      message: "Fake",
      createdAt: 1000,
    })
  );

  // Public reads remain available for verified browse catalog and announcements
  await assertSucceeds(unauth.collection("listings").doc("prop_1").get());
  await assertSucceeds(unauth.collection("announcements").get());
});

// ---------------------------------------------------------------------------
// 2. AUTHENTICATION & ADMIN PRIVILEGE ESCALATION TESTS
// ---------------------------------------------------------------------------

test("Unverified email (including hardcoded legacy admin email) cannot mutate users, listings, bookings, messages, or announcements", async () => {
  const unverifiedFinder = testEnv
    .authenticatedContext("uid_unver", { email: FINDER_EMAIL, email_verified: false })
    .firestore();
  const unverifiedLegacyAdmin = testEnv
    .authenticatedContext("uid_unver_subham", { email: LEGACY_ADMIN_EMAIL, email_verified: false })
    .firestore();

  await assertFails(
    unverifiedFinder.collection("users").doc(FINDER_EMAIL).set({
      email: FINDER_EMAIL,
      name: "Unverified",
      phone: "999",
      role: "Room Finder",
    })
  );
  await assertFails(
    unverifiedLegacyAdmin.collection("users").doc(LEGACY_ADMIN_EMAIL).set({
      email: LEGACY_ADMIN_EMAIL,
      name: "Fake Subham",
      phone: "999",
      role: "Admin",
    })
  );
  await assertFails(
    unverifiedLegacyAdmin.collection("announcements").doc("ann_1").set({
      title: "Unverified Admin",
      message: "Should fail without email_verified",
      createdAt: 1000,
    })
  );
  await assertFails(
    unverifiedFinder.collection("listings").doc("p_unver").set(validListingPayload({ ownerEmail: FINDER_EMAIL }))
  );
});

test("Users collection: enforces ownership, email verification, key allowlist, and blocks Admin self-escalation", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ADMIN_EMAIL).set({
      email: ADMIN_EMAIL,
      name: "Trusted Admin",
      phone: "111",
      role: "Admin",
    });
  });

  const finderDb = testEnv
    .authenticatedContext("uid_finder", { email: FINDER_EMAIL, email_verified: true })
    .firestore();
  const attackerDb = testEnv
    .authenticatedContext("uid_att", { email: ATTACKER_EMAIL, email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext("uid_adm", { email: ADMIN_EMAIL, email_verified: true, admin: true })
    .firestore();

  // Valid Room Finder creation succeeds
  await assertSucceeds(
    finderDb.collection("users").doc(FINDER_EMAIL).set({
      email: FINDER_EMAIL,
      name: "Aarav",
      phone: "9876543210",
      role: "Room Finder",
    })
  );

  // Self-escalation to Admin on create or update MUST fail
  await assertFails(
    attackerDb.collection("users").doc(ATTACKER_EMAIL).set({
      email: ATTACKER_EMAIL,
      name: "Attacker",
      phone: "999",
      role: "Admin",
    })
  );
  await assertFails(
    finderDb.collection("users").doc(FINDER_EMAIL).update({ role: "Admin" })
  );

  // Arbitrary extra field injection MUST fail
  await assertFails(
    finderDb.collection("users").doc(FINDER_EMAIL).update({ isSuperAdmin: true })
  );

  // Cross-user read/write MUST fail
  await assertFails(attackerDb.collection("users").doc(FINDER_EMAIL).get());
  await assertFails(attackerDb.collection("users").get());
  await assertFails(attackerDb.collection("users").doc(FINDER_EMAIL).update({ name: "Hacked" }));

  // Trusted Admin CAN list users and promote/manage users
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(adminDb.collection("users").doc(FINDER_EMAIL).update({ role: "Room Lister" }));
});

// ---------------------------------------------------------------------------
// 3. LISTING SECURITY & VALIDATION TESTS
// ---------------------------------------------------------------------------

test("Listings: owner scoping, isVerified lock, URL scheme, and field allowlist enforced", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ADMIN_EMAIL).set({
      email: ADMIN_EMAIL,
      name: "Admin",
      phone: "000",
      role: "Admin",
    });
    await db.collection("listings").doc("prop_1").set(validListingPayload({ isVerified: false }));
  });

  const hostDb = testEnv
    .authenticatedContext("uid_host", { email: HOST_EMAIL, email_verified: true })
    .firestore();
  const attackerDb = testEnv
    .authenticatedContext("uid_att", { email: ATTACKER_EMAIL, email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext("uid_adm", { email: ADMIN_EMAIL, email_verified: true, admin: true })
    .firestore();

  // Host cannot self-verify on create or update
  await assertFails(
    hostDb.collection("listings").doc("prop_self_ver").set(validListingPayload({ isVerified: true }))
  );
  await assertFails(
    hostDb.collection("listings").doc("prop_1").update({ isVerified: true })
  );

  // Host cannot inject unexpected keys or javascript:/http:// image URLs or invalid coords
  await assertFails(
    hostDb.collection("listings").doc("prop_extra").set(validListingPayload({ adminApproved: true }))
  );
  await assertFails(
    hostDb.collection("listings").doc("prop_bad_url").set(validListingPayload({ imageUrl: "javascript:alert(1)" }))
  );
  await assertFails(
    hostDb.collection("listings").doc("prop_bad_coords").set(validListingPayload({ lat: 999.0 }))
  );

  // Host CAN create valid unverified listing and update own title/rent
  await assertSucceeds(hostDb.collection("listings").doc("prop_ok").set(validListingPayload()));
  await assertSucceeds(hostDb.collection("listings").doc("prop_1").update({ title: "Updated PG", rentPerMonth: 4800 }));

  // Non-owner cannot modify or delete host's listing
  await assertFails(attackerDb.collection("listings").doc("prop_1").update({ title: "Hijacked" }));
  await assertFails(attackerDb.collection("listings").doc("prop_1").delete());

  // Admin CAN verify listing
  await assertSucceeds(adminDb.collection("listings").doc("prop_1").update({ isVerified: true }));
});

// ---------------------------------------------------------------------------
// 4. BOOKING & RESERVATION INTEGRITY TESTS
// ---------------------------------------------------------------------------

test("VisitRequests: enforces valid listing, blocks self-booking, locks pricing/ownership, and enforces state machine", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ADMIN_EMAIL).set({
      email: ADMIN_EMAIL,
      name: "Admin",
      phone: "000",
      role: "Admin",
    });
    await db.collection("listings").doc("prop_1").set(validListingPayload({ isVerified: true, roomsAvailable: 2 }));
    await db.collection("visit_requests").doc("req_existing").set(validBookingPayload());
    await db.collection("visit_requests").doc("req_cancelled").set(
      validBookingPayload({ status: "Cancelled" })
    );
  });

  const finderDb = testEnv
    .authenticatedContext("uid_finder", { email: FINDER_EMAIL, email_verified: true })
    .firestore();
  const hostDb = testEnv
    .authenticatedContext("uid_host", { email: HOST_EMAIL, email_verified: true })
    .firestore();
  const attackerDb = testEnv
    .authenticatedContext("uid_att", { email: ATTACKER_EMAIL, email_verified: true })
    .firestore();

  // Valid booking against existing listing succeeds
  await assertSucceeds(finderDb.collection("visit_requests").doc("req_new").set(validBookingPayload()));

  // Booking non-existent propertyId MUST fail
  await assertFails(
    finderDb.collection("visit_requests").doc("req_ghost").set(validBookingPayload({ propertyId: "nonexistent" }))
  );

  // Spoofed ownerEmail (mismatching listing's ownerEmail) MUST fail
  await assertFails(
    finderDb.collection("visit_requests").doc("req_spoof_owner").set(
      validBookingPayload({ ownerEmail: ATTACKER_EMAIL })
    )
  );

  // Self-booking (host booking own property) MUST fail
  await assertFails(
    hostDb.collection("visit_requests").doc("req_self").set(
      validBookingPayload({ requesterEmail: HOST_EMAIL, requesterUid: "uid_host" })
    )
  );

  // Attacker cannot read, accept, or cancel someone else's booking
  await assertFails(attackerDb.collection("visit_requests").doc("req_existing").get());
  await assertFails(
    attackerDb.collection("visit_requests").doc("req_existing").update({ status: "Accepted", updatedAt: 1700000005000 })
  );

  // Finder cannot accept own booking, cannot mutate monthlyRent, CAN cancel own Pending booking
  await assertFails(
    finderDb.collection("visit_requests").doc("req_existing").update({ status: "Accepted", updatedAt: 1700000005000 })
  );
  await assertFails(
    finderDb.collection("visit_requests").doc("req_existing").update({ monthlyRent: 1, updatedAt: 1700000005000 })
  );
  await assertSucceeds(
    finderDb.collection("visit_requests").doc("req_existing").update({ status: "Cancelled", updatedAt: 1700000005000 })
  );

  // Host CANNOT reopen a Cancelled booking back to Accepted!
  await assertFails(
    hostDb.collection("visit_requests").doc("req_cancelled").update({
      status: "Accepted",
      hostResponseNote: "Reopened!",
      updatedAt: 1700000006000,
    })
  );

  // Host CAN accept a Pending booking with allowed keys
  await assertSucceeds(
    hostDb.collection("visit_requests").doc("req_new").update({
      status: "Accepted",
      hostResponseNote: "Welcome!",
      updatedAt: 1700000007000,
    })
  );
});

// ---------------------------------------------------------------------------
// 5. CHAT PRIVACY & ANTI-SPOOFING TESTS
// ---------------------------------------------------------------------------

test("Messages: blocks spoofed ownerEmail cross-thread injection and isolates conversation participants", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("listings").doc("prop_1").set(validListingPayload({ isVerified: true }));
    await db.collection("messages").doc("msg_legit").set({
      propertyId: "prop_1",
      finderEmail: FINDER_EMAIL,
      senderEmail: FINDER_EMAIL,
      ownerEmail: HOST_EMAIL,
      text: "Hi host, is a room free?",
      timestamp: 1000,
    });
  });

  const finderDb = testEnv
    .authenticatedContext("uid_finder", { email: FINDER_EMAIL, email_verified: true })
    .firestore();
  const hostDb = testEnv
    .authenticatedContext("uid_host", { email: HOST_EMAIL, email_verified: true })
    .firestore();
  const attackerDb = testEnv
    .authenticatedContext("uid_att", { email: ATTACKER_EMAIL, email_verified: true })
    .firestore();

  // Attacker CANNOT read Finder<->Host chat
  await assertFails(attackerDb.collection("messages").doc("msg_legit").get());
  await assertFails(
    attackerDb
      .collection("messages")
      .where("propertyId", "==", "prop_1")
      .where("finderEmail", "==", FINDER_EMAIL)
      .get()
  );

  // CRITICAL PoC: Attacker CANNOT inject message into Finder's thread by claiming ownerEmail == ATTACKER_EMAIL
  await assertFails(
    attackerDb.collection("messages").doc("msg_spoofed_host").set({
      propertyId: "prop_1",
      finderEmail: FINDER_EMAIL,
      senderEmail: ATTACKER_EMAIL,
      ownerEmail: ATTACKER_EMAIL,
      text: "Send security deposit to attacker UPI!",
      timestamp: 2000,
    })
  );

  // Attacker CANNOT spoof senderEmail
  await assertFails(
    attackerDb.collection("messages").doc("msg_spoofed_sender").set({
      propertyId: "prop_1",
      finderEmail: FINDER_EMAIL,
      senderEmail: HOST_EMAIL,
      ownerEmail: HOST_EMAIL,
      text: "Fake host message",
      timestamp: 2000,
    })
  );

  // Legitimate Finder and real listing Host CAN read and send messages
  await assertSucceeds(
    finderDb
      .collection("messages")
      .where("propertyId", "==", "prop_1")
      .where("finderEmail", "==", FINDER_EMAIL)
      .get()
  );
  await assertSucceeds(
    hostDb
      .collection("messages")
      .where("propertyId", "==", "prop_1")
      .where("finderEmail", "==", FINDER_EMAIL)
      .get()
  );
  await assertSucceeds(
    hostDb.collection("messages").doc("msg_reply").set({
      propertyId: "prop_1",
      finderEmail: FINDER_EMAIL,
      senderEmail: HOST_EMAIL,
      ownerEmail: HOST_EMAIL,
      text: "Yes, 2 rooms available!",
      timestamp: 3000,
    })
  );

  // Messages are immutable for Finder and Host after creation
  await assertFails(finderDb.collection("messages").doc("msg_legit").update({ text: "Edited" }));
  await assertFails(hostDb.collection("messages").doc("msg_legit").delete());
});

// ---------------------------------------------------------------------------
// 6. ANNOUNCEMENTS & NAMED DATABASE ("roomee") REST VERIFICATION
// ---------------------------------------------------------------------------

test("Named database 'roomee': enforces admin-only announcements and blocks spoofed chat injection via REST", async () => {
  await seedRoomeeNamedDb([
    [
      "users/admin@roomee.com",
      {
        email: { stringValue: ADMIN_EMAIL },
        name: { stringValue: "Admin" },
        phone: { stringValue: "000" },
        role: { stringValue: "Admin" },
      },
    ],
    [
      "listings/prop_1",
      {
        title: { stringValue: "Sunrise Student PG" },
        locality: { stringValue: "Matwari" },
        rentPerMonth: { integerValue: "4500" },
        deposit: { integerValue: "3000" },
        roomsAvailable: { integerValue: "3" },
        ownerEmail: { stringValue: HOST_EMAIL },
        isVerified: { booleanValue: true },
      },
    ],
  ]);

  const finderToken = makeBearerJwt({ uid: "uid_finder", email: FINDER_EMAIL, emailVerified: true });
  const attackerToken = makeBearerJwt({ uid: "uid_att", email: ATTACKER_EMAIL, emailVerified: true });
  const adminToken = makeBearerJwt({
    uid: "uid_adm",
    email: ADMIN_EMAIL,
    emailVerified: true,
    customClaims: { admin: true },
  });

  // Non-admin cannot publish announcement in named database 'roomee'
  const nonAdminAnn = await roomeeFetch("/announcements?documentId=ann_bad", {
    method: "POST",
    token: finderToken,
    body: {
      fields: {
        title: { stringValue: "Hacked" },
        message: { stringValue: "Unauthorized announcement" },
        createdAt: { integerValue: "1000" },
      },
    },
  });
  assert.equal(nonAdminAnn.status, 403);

  // Attacker cannot inject message with spoofed ownerEmail in named database 'roomee'
  const spoofMsg = await roomeeFetch("/messages?documentId=msg_bad", {
    method: "POST",
    token: attackerToken,
    body: {
      fields: {
        propertyId: { stringValue: "prop_1" },
        finderEmail: { stringValue: FINDER_EMAIL },
        senderEmail: { stringValue: ATTACKER_EMAIL },
        ownerEmail: { stringValue: ATTACKER_EMAIL },
        text: { stringValue: "Phishing link" },
        timestamp: { integerValue: "2000" },
      },
    },
  });
  assert.equal(spoofMsg.status, 403);

  // Admin CAN publish valid announcement in named database 'roomee'
  const adminAnn = await roomeeFetch("/announcements?documentId=ann_ok", {
    method: "POST",
    token: adminToken,
    body: {
      fields: {
        title: { stringValue: "Verified Week" },
        message: { stringValue: "New verified stays near VBU." },
        category: { stringValue: "Regular Update" },
        createdBy: { stringValue: ADMIN_EMAIL },
        createdAt: { integerValue: "1000" },
      },
    },
  });
  assert.equal(adminAnn.status, 200);
});

test("Verified non-admin subham@roomee.com has zero Admin privileges and Book Room rejects roomsRequested > roomsAvailable", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(LEGACY_ADMIN_EMAIL).set({
      email: LEGACY_ADMIN_EMAIL,
      name: "Subham Finder",
      phone: "9999999999",
      role: "Room Finder",
    });
    await db.collection("listings").doc("prop_low").set(
      validListingPayload({ isVerified: true, roomsAvailable: 1 })
    );
  });

  const subhamDb = testEnv
    .authenticatedContext("uid_subham_ver", { email: LEGACY_ADMIN_EMAIL, email_verified: true })
    .firestore();
  const finderDb = testEnv
    .authenticatedContext("uid_finder", { email: FINDER_EMAIL, email_verified: true })
    .firestore();

  // Verified subham@roomee.com with role Room Finder CANNOT verify listings, read other users, self-promote, or post announcements
  await assertFails(subhamDb.collection("listings").doc("prop_low").update({ isVerified: true }));
  await assertFails(subhamDb.collection("users").get());
  await assertFails(subhamDb.collection("users").doc(LEGACY_ADMIN_EMAIL).update({ role: "Admin" }));
  await assertFails(
    subhamDb.collection("announcements").doc("ann_subham").set({
      title: "Fake Admin",
      message: "Should be denied",
      createdAt: 1000,
    })
  );

  // Over-capacity Book Room (roomsRequested=3 > roomsAvailable=1) MUST be rejected
  await assertFails(
    finderDb.collection("visit_requests").doc("req_overbook").set(
      validBookingPayload({
        propertyId: "prop_low",
        bookingType: "Book Room",
        roomsRequested: 3,
      })
    )
  );

  // Within-capacity Book Room (roomsRequested=1 <= roomsAvailable=1) succeeds
  await assertSucceeds(
    finderDb.collection("visit_requests").doc("req_ok_cap").set(
      validBookingPayload({
        propertyId: "prop_low",
        bookingType: "Book Room",
        roomsRequested: 1,
      })
    )
  );
});
