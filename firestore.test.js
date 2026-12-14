const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trust_01";
const BOB_UID = "bob_trust_02";
const SAMPLE_SHA256 = "a".repeat(64);

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

function makeGate(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Android Attestation Gate",
    description: "Enforces Play Integrity and App Check before release.",
    platformTrack: "ANDROID",
    status: "OPTIMAL_LOCKED",
    optimalityScore: 94,
    policyThreshold: 85,
    tamperSealed: true,
    linkedEndpointId: "ep_clover",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeFlag(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    key: "servo_sandbox_isolation",
    label: "Servo Sandbox Isolation",
    platformTrack: "SERVO",
    stage: "CANARY",
    enabled: true,
    killSwitchActive: false,
    linkedGateId: "gate_android_01",
    notes: "Staged for Servo canary.",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeEndpoint(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    name: "Light Clover Sandbox",
    url: "https://light-clover-delta-opal.grok.me/",
    platformTrack: "ANDROID",
    baselineSha256: SAMPLE_SHA256,
    lastObservedSha256: SAMPLE_SHA256,
    lastHttpStatus: 200,
    lastLatencyMs: 142,
    probeStatus: "VERIFIED",
    aiInitVerdict: "APPROVED",
    aiInitSummary: "Baseline integrity confirmed.",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeConcern(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Unsealed EdgeOS Bridge",
    summary: "Optimality fell below threshold.",
    severity: "HIGH",
    status: "OPEN",
    platformTrack: "EDGEOS",
    linkedEntityId: "gate_edge_01",
    playbookSteps: ["Inspect SHA-256 manifest", "Lock trustgate"],
    completedStepIndices: [0],
    aiGenerated: false,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeAudit(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    sequenceIndex: 0,
    actionType: "GENESIS",
    targetLabel: "Fairchild TrustAgent Workspace",
    platformTrack: "SYSTEM",
    summary: "Genesis block sealed.",
    previousHash: "GENESIS_ROOT",
    entryHash: SAMPLE_SHA256,
    createdAt: ts,
    ...overrides,
  };
}

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("trustgates").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("trustgates").doc("g1").set(makeGate(ALICE_UID)));
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("audit_ledger").doc("a0").set(makeAudit(ALICE_UID)));
});

test("Cross-user isolation blocks Bob from reading or modifying Alice workspace", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("trustgates").doc("g1").set(makeGate(ALICE_UID)));

  await assertFails(bob.collection("users").doc(ALICE_UID).collection("trustgates").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("trustgates").doc("g1").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("trustgates").doc("g1").update({
    tamperSealed: false,
    status: "UNLOCKED_REVIEW",
    updatedAt: new Date(Date.now() - 1000),
  }));
});

test("TrustGates: valid create/update succeed; shadow fields, @DocumentId id, and future timestamps fail", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = alice.collection("users").doc(ALICE_UID).collection("trustgates");

  await assertSucceeds(col.doc("gate_1").set(makeGate(ALICE_UID)));
  await assertSucceeds(col.get());

  // Partial update sealing/unlocking
  await assertSucceeds(col.doc("gate_1").update({
    status: "UNLOCKED_REVIEW",
    tamperSealed: false,
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Reject immutable createdAt mutation
  await assertFails(col.doc("gate_1").update({
    createdAt: new Date(Date.now() - 1000),
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Reject @DocumentId 'id' ghost field on create
  await assertFails(col.doc("gate_2").set(makeGate(ALICE_UID, { id: "gate_2" })));

  // Reject future timestamp
  await assertFails(col.doc("gate_3").set(makeGate(ALICE_UID, {
    createdAt: new Date(Date.now() + 60000),
    updatedAt: new Date(Date.now() + 60000),
  })));
});

test("FeatureFlagGates & ResearchEndpoints: valid creates, updates, and HTTPS enforcement", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const flags = alice.collection("users").doc(ALICE_UID).collection("feature_flags");
  const endpoints = alice.collection("users").doc(ALICE_UID).collection("endpoints");

  await assertSucceeds(flags.doc("flag_1").set(makeFlag(ALICE_UID)));
  await assertSucceeds(flags.doc("flag_1").update({
    stage: "KILLED",
    enabled: false,
    killSwitchActive: true,
    notes: "Emergency kill-switch pulled.",
    updatedAt: new Date(Date.now() - 1000),
  }));

  await assertSucceeds(endpoints.doc("ep_1").set(makeEndpoint(ALICE_UID)));
  await assertSucceeds(endpoints.doc("ep_1").update({
    aiInitVerdict: "FLAGGED",
    aiInitSummary: "Detected unpinned CSP header.",
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Reject non-HTTPS endpoint URL
  await assertFails(endpoints.doc("ep_insecure").set(makeEndpoint(ALICE_UID, {
    url: "http://insecure.example.com/",
  })));
});

test("RemediationConcerns: checklist updates succeed, CLOSED terminal state locks further edits", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const concerns = alice.collection("users").doc(ALICE_UID).collection("concerns");

  await assertSucceeds(concerns.doc("c_1").set(makeConcern(ALICE_UID)));
  await assertSucceeds(concerns.doc("c_1").update({
    completedStepIndices: [0, 1],
    status: "CLOSED",
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Terminal CLOSED state blocks subsequent modifications
  await assertFails(concerns.doc("c_1").update({
    status: "OPEN",
    updatedAt: new Date(Date.now() - 500),
  }));
});

test("AuditLedger: append-only create succeeds; update and delete are strictly denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ledger = alice.collection("users").doc(ALICE_UID).collection("audit_ledger");

  await assertSucceeds(ledger.doc("block_0").set(makeAudit(ALICE_UID)));
  await assertSucceeds(ledger.get());

  // Reject invalid hash length
  await assertFails(ledger.doc("block_bad").set(makeAudit(ALICE_UID, { entryHash: "short_hash" })));

  // Strictly immutable: cannot update or delete existing ledger entry
  await assertFails(ledger.doc("block_0").update({ summary: "Tampered history" }));
  await assertFails(ledger.doc("block_0").delete());
});
