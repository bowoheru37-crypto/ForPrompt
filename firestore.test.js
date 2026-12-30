const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || process.env.GCLOUD_PROJECT || "demo-no-project";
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

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(db.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("projects").doc("p1").set({
      userId: ALICE_UID,
      title: "Nope",
      kind: "WEB_APP",
      prompt: "hi",
      code: "<html></html>",
      language: "html",
      starred: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(db.collection("users").doc(ALICE_UID).collection("brainItems").get());
});

test("Owner can create, list, update, and delete projects with Kotlin parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("projects");

  await assertSucceeds(
    col.doc("proj_1").set({
      userId: ALICE_UID,
      title: "Neon Runner",
      kind: "GAME",
      prompt: "Build a neon endless runner game",
      code: "<!doctype html><html><body>Canvas</body></html>",
      language: "html",
      aspectRatio: "16:9",
      modelName: "gemini-4-hydrogen",
      tags: ["game", "canvas"],
      starred: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(col.get());

  await assertSucceeds(
    col.doc("proj_1").update({
      title: "Neon Runner v2",
      starred: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / @DocumentId 'id'
  await assertFails(
    col.doc("proj_2").set({
      id: "proj_2",
      userId: ALICE_UID,
      title: "Bad",
      kind: "WEB_APP",
      prompt: "p",
      code: "c",
      language: "html",
      starred: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    col.doc("proj_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    col.doc("proj_3").set({
      userId: ALICE_UID,
      title: "Future",
      kind: "WEB_APP",
      prompt: "p",
      code: "c",
      language: "html",
      starred: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(col.doc("proj_1").delete());
});

test("Cross-user isolation blocks Bob from reading or writing Alice data", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("brainItems")
      .doc("b1")
      .set({
        userId: ALICE_UID,
        category: "MEMORY",
        title: "Style preference",
        content: "Prefers dark cyan theme",
        enabled: true,
        createdAt: past,
        updatedAt: past,
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = bobDb.collection("users").doc(ALICE_UID).collection("brainItems");
  await assertFails(aliceCol.get());
  await assertFails(aliceCol.doc("b1").get());
  await assertFails(aliceCol.doc("b1").update({ title: "Hijacked" }));
  await assertFails(aliceCol.doc("b1").delete());
});

test("Messages, BrainItems, Connectors, and DeployRecords validate schemas", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 3000);
  const base = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(
    base.collection("messages").doc("m1").set({
      userId: ALICE_UID,
      sessionId: "default",
      role: "user",
      text: "Hello Forge Studio",
      modelName: "gemini-4-hydrogen",
      createdAt: past,
      updatedAt: past,
    })
  );


  await assertSucceeds(
    base.collection("messages").doc("m1").update({
      text: "updated message",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    base.collection("messages").doc("m1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  await assertSucceeds(
    base.collection("brainItems").doc("k1").set({
      userId: ALICE_UID,
      category: "SKILL",
      title: "React Game Loop",
      content: "Use requestAnimationFrame with delta time clamping.",
      enabled: true,
      tags: ["skill"],
      createdAt: past,
      updatedAt: past,
    })
  );


  await assertSucceeds(
    base.collection("brainItems").doc("k1").update({
      title: "Updated skill",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    base.collection("brainItems").doc("k1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  await assertSucceeds(
    base.collection("connectors").doc("c1").set({
      userId: ALICE_UID,
      kind: "GITHUB_REPO",
      name: "awesome-compose",
      endpointOrRepo: "android/compose-samples",
      modelId: "",
      description: "Official Compose samples",
      enabled: true,
      hasKey: false,
      createdAt: past,
      updatedAt: past,
    })
  );


  await assertSucceeds(
    base.collection("connectors").doc("c1").update({
      name: "Updated plugin",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    base.collection("connectors").doc("c1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject raw apiKey ghost field in connectors
  await assertFails(
    base.collection("connectors").doc("c_bad").set({
      userId: ALICE_UID,
      kind: "PROVIDER",
      name: "Groq",
      endpointOrRepo: "https://api.groq.com/openai/v1",
      modelId: "llama-3.3-70b-versatile",
      description: "Fast inference",
      enabled: true,
      hasKey: true,
      apiKey: "secret-should-be-blocked",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("deployRecords").doc("d1").set({
      userId: ALICE_UID,
      projectTitle: "Neon Runner",
      target: "FIREBASE_HOSTING",
      configText: "{ \"hosting\": { \"public\": \"dist\" } }",
      status: "READY",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("deployRecords").doc("d1").update({
      status: "EXPORTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    base.collection("deployRecords").doc("d1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 400),
    })
  );
});


test("Tags are bounded strings and entity timestamps are monotonic", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const base = aliceDb.collection("users").doc(ALICE_UID);
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  const validProject = {
    userId: ALICE_UID,
    title: "Valid tags",
    kind: "WEB_APP",
    prompt: "p",
    code: "c",
    language: "html",
    starred: false,
    createdAt: created,
    updatedAt: updated,
  };
  await assertSucceeds(
    base.collection("projects").doc("valid_tags").set({
      ...validProject,
      tags: ["game", "mobile"],
    })
  );
  await assertFails(
    base.collection("projects").doc("object_tag").set({
      ...validProject,
      tags: ["valid", { unexpected: true }],
    })
  );
  await assertFails(
    base.collection("brainItems").doc("long_tag").set({
      userId: ALICE_UID,
      category: "SKILL",
      title: "Long tag",
      content: "Must be rejected",
      enabled: true,
      tags: ["x".repeat(25)],
      createdAt: created,
      updatedAt: updated,
    })
  );

  const reversedCreated = new Date(Date.now() - 1000);
  const reversedUpdated = new Date(Date.now() - 3000);
  await assertFails(
    base.collection("projects").doc("reversed_project").set({
      ...validProject,
      createdAt: reversedCreated,
      updatedAt: reversedUpdated,
    })
  );
  await assertFails(
    base.collection("messages").doc("reversed_message").set({
      userId: ALICE_UID,
      sessionId: "default",
      role: "user",
      text: "Invalid time order",
      modelName: "test-model",
      createdAt: reversedCreated,
      updatedAt: reversedUpdated,
    })
  );
  await assertFails(
    base.collection("brainItems").doc("reversed_brain").set({
      userId: ALICE_UID,
      category: "MEMORY",
      title: "Invalid time order",
      content: "Must be rejected",
      enabled: true,
      createdAt: reversedCreated,
      updatedAt: reversedUpdated,
    })
  );
  await assertFails(
    base.collection("connectors").doc("reversed_connector").set({
      userId: ALICE_UID,
      kind: "PLUGIN",
      name: "Invalid time order",
      endpointOrRepo: "webhook://local",
      modelId: "",
      description: "",
      enabled: true,
      hasKey: false,
      createdAt: reversedCreated,
      updatedAt: reversedUpdated,
    })
  );
  await assertFails(
    base.collection("deployRecords").doc("reversed_deploy").set({
      userId: ALICE_UID,
      projectTitle: "Invalid time order",
      target: "WEB_ZIP",
      configText: "{}",
      status: "READY",
      createdAt: reversedCreated,
      updatedAt: reversedUpdated,
    })
  );
});
