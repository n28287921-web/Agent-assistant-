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
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

function validUserProfile(uid, nowMs = Date.now() - 1000) {
  const ts = new Date(nowMs);
  return {
    userId: uid,
    displayName: "Nasim Khan",
    email: `${uid}@example.com`,
    preferredLanguage: "AUTO",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validTask(uid, nowMs = Date.now() - 1000) {
  const ts = new Date(nowMs);
  return {
    userId: uid,
    title: "Hourly Netlify Sync",
    actionType: "NETLIFY_SYNC",
    payload: "Sync tasks and notifications",
    scheduleType: "PERIODIC_15M",
    status: "SCHEDULED",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validMessage(uid, nowMs = Date.now() - 1000) {
  const ts = new Date(nowMs);
  return {
    userId: uid,
    role: "USER",
    text: "Namaste, open WhatsApp",
    languageCode: "AUTO",
    actionTag: "VOICE",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validLog(uid, nowMs = Date.now() - 1000) {
  return {
    userId: uid,
    category: "WHATSAPP",
    summary: "Opened WhatsApp after safety confirmation",
    status: "CONFIRMED",
    createdAt: new Date(nowMs),
  };
}

test("unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("t1")
      .set(validTask(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("m1")
      .set(validMessage(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("logs")
      .doc("l1")
      .set(validLog(ALICE_UID))
  );
});

test("owner can create, read, and partially update UserProfile while createdAt and root list are locked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(validUserProfile(ALICE_UID)));
  const snap = await assertSucceeds(profileRef.get());
  assert.equal(snap.exists, true);

  await assertSucceeds(
    profileRef.update({
      displayName: "Nasim Updated",
      preferredLanguage: "HI",
      photoUrl: "https://example.com/avatar.png",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject root /users collection list (PII protection)
  await assertFails(aliceDb.collection("users").get());
});

test("cross-user access is strictly denied across profiles, tasks, messages, and logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("t1")
      .set(validTask(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("m1")
      .set(validMessage(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("logs")
      .doc("l1")
      .set(validLog(ALICE_UID))
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).set(validUserProfile(BOB_UID))
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("t2")
      .set(validTask(BOB_UID))
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("t1")
      .update({ status: "CANCELLED", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("t1")
      .delete()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("messages").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("logs").get()
  );
});

test("tasks support create, ordered list query, status update, and delete while rejecting invalid payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tasksCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("tasks");
  const taskRef = tasksCol.doc("t1");

  await assertSucceeds(taskRef.set(validTask(ALICE_UID)));

  // Mirror Kotlin snapshots() query
  await assertSucceeds(tasksCol.orderBy("createdAt", "desc").get());

  // Mirror Kotlin partial updateTaskStatus
  await assertSucceeds(
    taskRef.update({
      status: "COMPLETED",
      resultSummary: "Synced 4 items cleanly",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId 'id' field leakage
  await assertFails(
    tasksCol.doc("t_bad_id").set({
      ...validTask(ALICE_UID),
      id: "t_bad_id",
    })
  );

  // Reject ghost fields
  await assertFails(
    tasksCol.doc("t_ghost").set({
      ...validTask(ALICE_UID),
      extraHack: true,
    })
  );

  // Reject future client-supplied timestamps
  await assertFails(
    tasksCol.doc("t_future").set({
      ...validTask(ALICE_UID),
      createdAt: new Date(Date.now() + 60000),
    })
  );

  // Reject lowercase/invalid enum status
  await assertFails(
    tasksCol.doc("t_enum").set({
      ...validTask(ALICE_UID),
      status: "scheduled",
    })
  );

  await assertSucceeds(taskRef.delete());
});

test("messages and logs enforce schema, immutability, and queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const msgsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("messages");
  const logsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("logs");

  const msgRef = msgsCol.doc("m1");
  await assertSucceeds(msgRef.set(validMessage(ALICE_UID)));
  await assertSucceeds(msgsCol.orderBy("createdAt", "asc").get());
  await assertSucceeds(
    msgRef.update({
      text: "Namaste, open WhatsApp updated",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    msgsCol.doc("m_bad").set({
      ...validMessage(ALICE_UID),
      role: "SYSTEM",
    })
  );

  const logRef = logsCol.doc("l1");
  await assertSucceeds(logRef.set(validLog(ALICE_UID)));
  await assertSucceeds(logsCol.orderBy("createdAt", "desc").get());
  // Logs are append-only
  await assertFails(logRef.update({ summary: "Tampered" }));
});
