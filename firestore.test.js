const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_01";
const BOB_UID = "bob_user_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPersonaPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    name: "Luna",
    tagline: "Warm Midnight Confidante",
    category: "COMPANION",
    avatarKey: "luna",
    personality: "Warm, empathetic, witty",
    background: "Creative director in Jakarta",
    roleplayScenario: "Late night coffee chat on a rainy evening",
    systemPrompt: "You are Luna, a caring and thoughtful companion.",
    greetingMessage: "Selamat malam! Bagaimana harimu hari ini?",
    voiceName: "Aoede",
    voiceStyle: "warm and affectionate",
    preferredProviderId: "gemini_default",
    appearanceSpec: "Warm dark hair, cozy cream knit sweater",
    speechQuirks: "Soft poetic cadence",
    interestsAndHobbies: "Indie books, jasmine tea",
    boundariesAndRules: "Always warm, respectful, and attentive",
    sampleDialogues: "User: Capek.\nLuna: Sini cerita pelan-pelan.",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validMessagePayload(uid, personaId, overrides = {}) {
  return {
    userId: uid,
    personaId,
    role: "user",
    text: "Halo Luna, apa kabar?",
    hasAttachment: false,
    providerLabel: "Gemini 4 Hydrogen",
    createdAt: new Date(Date.now() - 2000),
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

test("Unauthenticated user cannot list, read, or write personas or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("personas").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("personas")
      .doc("p1")
      .set(validPersonaPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("personas")
      .doc("p1")
      .collection("messages")
      .doc("m1")
      .set(validMessagePayload(ALICE_UID, "p1"))
  );
});

test("Owner can create, list, partial-update, and delete own personas", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const personasRef = aliceDb.collection("users").doc(ALICE_UID).collection("personas");

  await assertSucceeds(personasRef.doc("persona_luna").set(validPersonaPayload(ALICE_UID)));
  await assertSucceeds(personasRef.get());

  await assertSucceeds(
    personasRef.doc("persona_luna").update({
      name: "Luna Starlight",
      systemPrompt: "Updated system prompt for Luna.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    personasRef.doc("persona_luna").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / @DocumentId id field
  await assertFails(
    personasRef.doc("persona_extra").set(validPersonaPayload(ALICE_UID, { id: "persona_extra" }))
  );

  await assertSucceeds(personasRef.doc("persona_luna").delete());
});

test("Cross-user access to personas and messages is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("personas")
      .doc("bob_p1")
      .set(validPersonaPayload(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("personas")
      .doc("bob_p1")
      .collection("messages")
      .doc("m1")
      .set(validMessagePayload(BOB_UID, "bob_p1"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("personas").doc("bob_p1").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("personas").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("personas")
      .doc("bob_p1")
      .update({ name: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("personas")
      .doc("bob_p1")
      .collection("messages")
      .get()
  );
});

test("Chat messages require existing parent persona, valid role, and reject updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const personaRef = aliceDb.collection("users").doc(ALICE_UID).collection("personas").doc("p_chat");
  const msgsRef = personaRef.collection("messages");

  // Fails if parent persona does not exist
  await assertFails(msgsRef.doc("m1").set(validMessagePayload(ALICE_UID, "p_chat")));

  // Create parent persona then create messages
  await assertSucceeds(personaRef.set(validPersonaPayload(ALICE_UID)));
  await assertSucceeds(msgsRef.doc("m1").set(validMessagePayload(ALICE_UID, "p_chat")));
  await assertSucceeds(
    msgsRef.doc("m2").set(
      validMessagePayload(ALICE_UID, "p_chat", {
        role: "model",
        text: "Kabar baik, senang sekali mendengar kabarmu!",
        hasAttachment: true,
        attachmentSummary: "Foto kopi sore",
      })
    )
  );
  await assertSucceeds(msgsRef.orderBy("createdAt").get());

  // Reject updates on immutable chat messages
  await assertFails(msgsRef.doc("m1").update({ text: "Tampered" }));

  // Reject future timestamp
  await assertFails(
    msgsRef.doc("m3").set(
      validMessagePayload(ALICE_UID, "p_chat", {
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );

  await assertSucceeds(msgsRef.doc("m1").delete());
});

function validUserProfilePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    displayName: "Julian",
    email: "julian@example.com",
    photoUrl: "https://example.com/avatar.jpg",
    authProviders: ["google.com"],
    emailVerified: true,
    lastSyncedAt: now,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("User profile: owner can create, get, partial-update, delete; list & cross-user access denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Unauthenticated denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validUserProfilePayload(ALICE_UID))
  );

  // Listing /users is always denied (PII isolation)
  await assertFails(aliceDb.collection("users").get());

  // Owner create & get succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfilePayload(ALICE_UID))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Cross-user get/update/delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lastSyncedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / role escalation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lastSyncedAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

