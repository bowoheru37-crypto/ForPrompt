const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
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
});

test("All five families enforce update allowlists, immutable fields, and valid IDs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);
  const base = aliceDb.collection("users").doc(ALICE_UID);

  // Invalid doc ID rejected by isValidId regex (^[a-zA-Z0-9_\-]+$)
  await assertFails(
    base.collection("projects").doc("bad.doc id").set({
      userId: ALICE_UID,
      title: "Bad ID",
      kind: "WEB_APP",
      prompt: "p",
      code: "c",
      language: "html",
      starred: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Immutable userId mutation rejected on projects
  await assertSucceeds(
    base.collection("projects").doc("p_imm").set({
      userId: ALICE_UID,
      title: "Owned",
      kind: "CODE",
      prompt: "p",
      code: "x",
      language: "kotlin",
      starred: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    base.collection("projects").doc("p_imm").update({
      userId: BOB_UID,
      updatedAt: updated,
    })
  );

  // Messages: allowlisted update succeeds; role/sessionId/modelName mutation fails
  await assertSucceeds(
    base.collection("messages").doc("m_upd").set({
      userId: ALICE_UID,
      sessionId: "default",
      role: "user",
      text: "Initial",
      modelName: "gemini-4-hydrogen",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    base.collection("messages").doc("m_upd").update({
      text: "Edited",
      attachmentLabel: "notes.txt",
      updatedAt: updated,
    })
  );
  await assertFails(
    base.collection("messages").doc("m_upd").update({
      role: "model",
      updatedAt: updated,
    })
  );
  await assertFails(
    base.collection("messages").doc("m_upd").update({
      sessionId: "other",
      updatedAt: updated,
    })
  );
  await assertFails(
    base.collection("messages").doc("m_upd").update({
      modelName: "other-model",
      updatedAt: updated,
    })
  );

  // BrainItems: allowlisted update succeeds; immutable userId mutation fails
  await assertSucceeds(
    base.collection("brainItems").doc("b_upd").set({
      userId: ALICE_UID,
      category: "KNOWLEDGE",
      title: "Spec v1",
      content: "Details",
      enabled: true,
      tags: ["spec"],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    base.collection("brainItems").doc("b_upd").update({
      category: "MEMORY",
      title: "Spec v2",
      content: "Updated details",
      enabled: false,
      tags: ["spec", "v2"],
      updatedAt: updated,
    })
  );
  await assertFails(
    base.collection("brainItems").doc("b_upd").update({
      userId: BOB_UID,
      updatedAt: updated,
    })
  );

  // Connectors: allowlisted update succeeds; immutable kind mutation fails
  await assertSucceeds(
    base.collection("connectors").doc("c_upd").set({
      userId: ALICE_UID,
      kind: "PROVIDER",
      name: "OpenRouter",
      endpointOrRepo: "https://openrouter.ai/api/v1",
      modelId: "meta-llama/llama-3.3-70b-instruct:free",
      description: "Free router",
      enabled: true,
      hasKey: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    base.collection("connectors").doc("c_upd").update({
      name: "OpenRouter v2",
      endpointOrRepo: "https://openrouter.ai/api/v1",
      modelId: "qwen/qwen-2.5-coder-32b-instruct",
      description: "Updated",
      enabled: false,
      hasKey: true,
      updatedAt: updated,
    })
  );
  await assertFails(
    base.collection("connectors").doc("c_upd").update({
      kind: "PLUGIN",
      updatedAt: updated,
    })
  );

  // DeployRecords: allowlisted update succeeds; invalid status enum fails
  await assertSucceeds(
    base.collection("deployRecords").doc("d_upd").set({
      userId: ALICE_UID,
      projectTitle: "Runner",
      target: "HTML_SINGLE",
      configText: "<html></html>",
      status: "READY",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    base.collection("deployRecords").doc("d_upd").update({
      projectTitle: "Runner v2",
      target: "DOCKER",
      configText: "FROM nginx:alpine",
      status: "EXPORTED",
      updatedAt: updated,
    })
  );
  await assertFails(
    base.collection("deployRecords").doc("d_upd").update({
      status: "INVALID_STATUS",
      updatedAt: updated,
    })
  );

  // Tags validation checks every element 0..9, not just tags[0]
  await assertFails(
    base.collection("projects").doc("p_bad_tag_type").set({
      userId: ALICE_UID,
      title: "Bad Tag Type",
      kind: "WEB_APP",
      prompt: "test",
      code: "<html></html>",
      language: "html",
      tags: ["valid", 123],
      starred: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    base.collection("projects").doc("p_bad_tag_len").set({
      userId: ALICE_UID,
      title: "Bad Tag Len",
      kind: "WEB_APP",
      prompt: "test",
      code: "<html></html>",
      language: "html",
      tags: ["ok", "x".repeat(25)],
      starred: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  // Timestamp ordering: updatedAt must be >= createdAt
  await assertFails(
    base.collection("brainItems").doc("b_bad_ts").set({
      userId: ALICE_UID,
      category: "KNOWLEDGE",
      title: "Inverted Timestamps",
      content: "test",
      enabled: true,
      createdAt: updated,
      updatedAt: created,
    })
  );
});
