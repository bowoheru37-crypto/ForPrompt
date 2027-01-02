"use strict";

const assert = require("node:assert/strict");
const fs = require("node:fs");
const { after, beforeEach, test } = require("node:test");

const { initializeApp, deleteApp } = require("firebase/app");
const {
  collection,
  connectFirestoreEmulator,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  getFirestore,
  setDoc,
  updateDoc,
} = require("firebase/firestore");
const { assertFails, assertSucceeds } = require("@firebase/rules-unit-testing");

const PROJECT_ID = process.env.GCP_PROJECT || process.env.GCLOUD_PROJECT || "demo-forprompt";
const [EMULATOR_HOST, EMULATOR_PORT_TEXT] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const EMULATOR_PORT = Number.parseInt(EMULATOR_PORT_TEXT, 10);
const firebaseConfig = JSON.parse(fs.readFileSync("firebase.json", "utf8"));
const firestoreConfigs = Array.isArray(firebaseConfig.firestore)
  ? firebaseConfig.firestore
  : [firebaseConfig.firestore];
const appResources = fs.readFileSync(
  "app/src/main/res/values/firebase_applet_config.xml",
  "utf8"
);
const appDatabaseIdMatch = appResources.match(
  /<string name="firestore_database_id"[^>]*>([^<]+)<\/string>/
);

if (!appDatabaseIdMatch) {
  throw new Error("Android firestore_database_id resource was not found.");
}

const DATABASE_ID = appDatabaseIdMatch[1].trim();
if (!firestoreConfigs.some((entry) => entry && entry.database === DATABASE_ID && entry.rules === "firestore.rules")) {
  throw new Error(
    "firebase.json must configure firestore.rules for the exact Android firestore_database_id."
  );
}
if (!Number.isInteger(EMULATOR_PORT) || EMULATOR_PORT <= 0) {
  throw new Error("FIRESTORE_EMULATOR_HOST must contain a valid host:port pair.");
}

const apps = new Set();
let appSequence = 0;

function createNamedDatabaseContext(uid) {
  const app = initializeApp(
    { projectId: PROJECT_ID },
    `forprompt-named-firestore-${process.pid}-${++appSequence}`
  );
  apps.add(app);

  const firestore = getFirestore(app, DATABASE_ID);
  const mockUserToken = uid
    ? {
        sub: uid,
        user_id: uid,
        firebase: { sign_in_provider: "custom" },
      }
    : undefined;

  connectFirestoreEmulator(firestore, EMULATOR_HOST, EMULATOR_PORT, {
    mockUserToken,
  });

  return firestore;
}

async function clearNamedDatabase() {
  const url =
    `http://${EMULATOR_HOST}:${EMULATOR_PORT}` +
    `/emulator/v1/projects/${encodeURIComponent(PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DATABASE_ID)}/documents`;
  const response = await fetch(url, { method: "DELETE" });
  if (!response.ok) {
    throw new Error(
      `Unable to clear named Firestore emulator database (${response.status}): ${await response.text()}`
    );
  }
}

beforeEach(clearNamedDatabase);

after(async () => {
  await Promise.all([...apps].map((app) => deleteApp(app)));
});

test("Android named Firestore database enforces owner isolation and document rules", async () => {
  const anonymousDb = createNamedDatabaseContext(null);
  const aliceDb = createNamedDatabaseContext("alice_123");
  const bobDb = createNamedDatabaseContext("bob_456");
  const projectId = `named_rules_${process.pid}_${Date.now()}`;
  const path = `users/alice_123/projects/${projectId}`;
  const aliceRef = doc(aliceDb, path);
  const anonymousCollection = collection(anonymousDb, "users/alice_123/projects");
  const bobRef = doc(bobDb, path);
  const createdAt = new Date(Date.now() - 5_000);

  await assertFails(getDocs(anonymousCollection));

  await assertSucceeds(
    setDoc(aliceRef, {
      userId: "alice_123",
      title: "Named database rules probe",
      kind: "GAME",
      prompt: "Verify the named database used by the Android app.",
      code: "<html></html>",
      language: "html",
      starred: false,
      createdAt,
      updatedAt: createdAt,
    })
  );
  await assertSucceeds(getDoc(aliceRef));
  await assertFails(getDoc(bobRef));
  await assertFails(
    updateDoc(bobRef, {
      title: "Unauthorized change",
      updatedAt: new Date(Date.now() - 1_000),
    })
  );

  await assertSucceeds(
    updateDoc(aliceRef, {
      title: "Owner update verified",
      updatedAt: new Date(Date.now() - 1_000),
    })
  );
  await assertSucceeds(deleteDoc(aliceRef));
});
