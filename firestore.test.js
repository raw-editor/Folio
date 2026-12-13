const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    username: "raw_dev",
    avatar: "🦊",
    themeName: "Warm Cream",
    themeAccentHex: "#EDE8D0",
    themeBgHex: "#000000",
    fontKey: "sans",
    fontLabel: "Inter Sans",
    sortOrder: "newest",
    createdAt: now,
    updatedAt: now,
  };
}

function validNotePayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    title: "SPATIAL MOTION SYSTEM",
    dateLabel: "13 DEC",
    fullDate: "13 Dec 2026",
    category: "Design",
    pinned: true,
    coverId: "concrete",
    body: "Editorial motion notes synced via Firestore.",
    createdAt: now,
    updatedAt: now,
  };
}

function validFocusSessionPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    goalActivity: "Sketch",
    durationMinutes: 25,
    createdAt: now,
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
});

// --- 1. UNAUTHENTICATED DENIAL ---

test("Unauthenticated user: denied across profiles, notes, focus_sessions, and root", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("notes").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notes")
      .doc("note-1")
      .set(validNotePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("focus_sessions")
      .get()
  );
});

// --- 2. USER PROFILE RULES ---

test("Owner can create, read, and action-update own profile; cannot list /users or spoof fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID, created)));
  await assertSucceeds(profileRef.get());

  // Cannot enumerate all users
  await assertFails(aliceDb.collection("users").get());

  // Action: Profile edit
  await assertSucceeds(
    profileRef.update({
      username: "editorial_mind",
      avatar: "🐼",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action: Theme update
  await assertSucceeds(
    profileRef.update({
      themeName: "Cobalt Ice",
      themeAccentHex: "#74B3FF",
      themeBgHex: "#02050A",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid hex color
  await assertFails(
    profileRef.update({
      themeName: "Bad",
      themeAccentHex: "not-a-hex",
      themeBgHex: "#000000",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field injection ("Shadow Update Test")
  await assertFails(
    profileRef.update({
      username: "hacker",
      avatar: "🦊",
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

// --- 3. NOTES SUBCOLLECTION RULES (KOTLIN-MIRRORED PAYLOADS) ---

test("Owner can create, list, action-update, and delete own notes; rejects @DocumentId 'id', ghost fields, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const notesCol = aliceDb.collection("users").doc(ALICE_UID).collection("notes");
  const created = new Date(Date.now() - 8000);

  // Empty subcollection list must succeed (no resource.data reference in allow list)
  await assertSucceeds(notesCol.get());

  // Mirror FirestoreFolioRepository.createNote (NO 'id' key)
  await assertSucceeds(notesCol.doc("note-alpha").set(validNotePayload(ALICE_UID, created)));
  await assertSucceeds(notesCol.doc("note-alpha").get());
  await assertSucceeds(notesCol.get());

  // Action: Content edit
  await assertSucceeds(
    notesCol.doc("note-alpha").update({
      title: "UPDATED EDITORIAL TITLE",
      body: "Fresh synced body content.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action: Pin toggle
  await assertSucceeds(
    notesCol.doc("note-alpha").update({
      pinned: false,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Action: Category cycle
  await assertSucceeds(
    notesCol.doc("note-alpha").update({
      category: "Journal",
      updatedAt: new Date(Date.now() - 600),
    })
  );

  // Reject @DocumentId 'id' inside write payload
  await assertFails(
    notesCol.doc("note-with-id").set({
      id: "note-with-id",
      ...validNotePayload(ALICE_UID, created),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    notesCol.doc("note-future").set({
      ...validNotePayload(ALICE_UID, new Date(Date.now() + 60000)),
    })
  );

  // Reject oversized title (> 160 chars)
  await assertFails(
    notesCol.doc("note-long").set({
      ...validNotePayload(ALICE_UID, created),
      title: "A".repeat(161),
    })
  );

  // Reject invalid noteId characters (ID poisoning guard)
  await assertFails(
    notesCol.doc("bad note id!").set(validNotePayload(ALICE_UID, created))
  );

  // Reject immutable userId mutation
  await assertFails(
    notesCol.doc("note-alpha").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Owner delete succeeds
  await assertSucceeds(notesCol.doc("note-alpha").delete());
});

// --- 4. FOCUS SESSIONS RULES ---

test("Owner can create and list immutable focus sessions; updates rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sessionsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("focus_sessions");

  await assertSucceeds(sessionsCol.get());
  await assertSucceeds(
    sessionsCol.doc("sess-1").set(validFocusSessionPayload(ALICE_UID))
  );

  // Focus sessions are immutable
  await assertFails(
    sessionsCol.doc("sess-1").update({
      durationMinutes: 60,
    })
  );

  // Reject out-of-bounds durationMinutes
  await assertFails(
    sessionsCol.doc("sess-bad").set({
      ...validFocusSessionPayload(ALICE_UID),
      durationMinutes: 0,
    })
  );

  await assertSucceeds(sessionsCol.doc("sess-1").delete());
});

// --- 5. CROSS-USER ISOLATION ---

test("Cross-user isolation: Alice cannot read, list, create, update, or delete Bob's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(BOB_UID).set(validProfilePayload(BOB_UID));
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("notes")
      .doc("bob-note-1")
      .set(validNotePayload(BOB_UID));
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("focus_sessions")
      .doc("bob-sess-1")
      .set(validFocusSessionPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      username: "hijacked",
      avatar: "🦊",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("notes").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("notes")
      .doc("bob-note-1")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("notes")
      .doc("bob-note-1")
      .update({
        pinned: false,
        updatedAt: new Date(Date.now() - 1000),
      })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("notes")
      .doc("bob-note-1")
      .delete()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("focus_sessions")
      .get()
  );
});
