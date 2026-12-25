const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_pius_1";
const USER_UID = "user_bob_2";
const OTHER_UID = "user_charlie_3";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function sampleSlip(createdBy, ts) {
  return {
    visibility: "public",
    horizonId: "24h",
    targetOdds: "~3.00",
    estimatedTotalOdds: "3.04 [EST]",
    oddsStatusTag: "[ESTIMATED ODDS — VERIFY ON BOOKMAKER]",
    apiNotes: "Grounded note",
    outcome: "PENDING",
    legs: [
      {
        match: "Arsenal vs Everton",
        league: "Premier League",
        market: "Over 1.5 Goals",
        estOdds: "1.28",
        estProbability: "78%",
        apiSource: "MISSING_API_FIELD",
        rationale: "High home tempo.",
        status: "PENDING",
        matchStatus: "PENDING",
        inConfidenceBand: false,
        kickoffWindow: "20:45 EAT",
        finalScore: "",
        postMortemNote: "",
      },
    ],
    createdBy,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated visitors can read public slips and sync_status only, cannot write or read private data", async () => {
  const ts = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("slips").doc("slip_pub_guest").set(sampleSlip(ADMIN_UID, ts));
    await ctx.firestore().collection("sync_status").doc("daily").set({
      status: "READ_ONLY",
      lastSyncAt: ts,
      matchesProcessed: 0,
      passedCount: 0,
      skippedCount: 100,
      triggerSource: "SCHEDULED_0600_EAT",
      scheduleLabel: "06:00 EAT (Africa/Dar_es_Salaam)",
      summaryNote: "Read-only standby.",
      updatedAt: ts,
    });
  });
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauth.collection("slips").where("visibility", "==", "public").get());
  await assertSucceeds(unauth.collection("sync_status").doc("daily").get());
  await assertFails(unauth.collection("slips").get());
  await assertFails(unauth.collection("slips").doc("slip_1").set(sampleSlip(ADMIN_UID, ts)));
  await assertFails(unauth.collection("sync_status").doc("daily").set({ status: "SUCCESS", updatedAt: ts }));
  await assertFails(unauth.collection("admin_audit").get());
  await assertFails(unauth.collection("admins").doc(ADMIN_UID).get());
  await assertFails(unauth.collection("users").doc(USER_UID).get());
  await assertFails(unauth.collection("api_cache").doc("af_today").get());
});

test("Non-admin cannot create/update shared slips, read audit logs, or write /admins", async () => {
  const bobDb = testEnv.authenticatedContext(USER_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(bobDb.collection("slips").doc("slip_1").set(sampleSlip(USER_UID, ts)));
  await assertFails(bobDb.collection("admins").doc(USER_UID).set({ role: "admin" }));
  await assertFails(bobDb.collection("admin_audit").get());
  await assertFails(
    bobDb.collection("admin_audit").doc("audit_1").set({
      actorUid: USER_UID,
      commandText: "Fake command",
      parsedAction: "ADD_LEG",
      status: "EXECUTED",
      reason: "Spoof",
      createdAt: ts,
    })
  );
});

test("Verified admin email can publish/update slips and append immutable audit logs", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "kaphizimethodi@gmail.com",
    email_verified: true,
  }).firestore();
  const ts = new Date(Date.now() - 10000);

  await assertSucceeds(adminDb.collection("slips").doc("slip_24h").set(sampleSlip(ADMIN_UID, ts)));
  await assertSucceeds(
    adminDb.collection("slips").doc("slip_24h").update({
      outcome: "LOST",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Shadow field rejected
  await assertFails(
    adminDb.collection("slips").doc("slip_24h").update({
      extraField: "hack",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Immutable audit entry allowed to create, forbidden to update/delete
  await assertSucceeds(
    adminDb.collection("admin_audit").doc("audit_1").set({
      actorUid: ADMIN_UID,
      commandText: "Add Arsenal vs Everton Over 1.5 to 24h slip",
      parsedAction: "ADD_LEG",
      targetHorizon: "24h",
      targetMatch: "Arsenal vs Everton",
      status: "EXECUTED",
      reason: "Passed strict market lock",
      createdAt: ts,
    })
  );
  await assertFails(
    adminDb.collection("admin_audit").doc("audit_1").update({ reason: "Tampered" })
  );
  await assertFails(adminDb.collection("admin_audit").doc("audit_1").delete());
});

test("Email spoofing with email_verified=false is denied admin access", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: "kaphizimethodi@gmail.com",
    email_verified: false,
  }).firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(spoofDb.collection("slips").doc("slip_x").set(sampleSlip("spoof_uid", ts)));
  await assertFails(spoofDb.collection("admin_audit").get());
});

test("Authenticated non-admin can list public slips only with visibility filter", async () => {
  const ts = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("slips").doc("slip_pub").set(sampleSlip(ADMIN_UID, ts));
  });
  const bobDb = testEnv.authenticatedContext(USER_UID).firestore();
  await assertSucceeds(bobDb.collection("slips").where("visibility", "==", "public").get());
  await assertFails(bobDb.collection("slips").get());
});

test("User-scoped saved_slips and chat_messages enforce strict ownership", async () => {
  const ts = new Date(Date.now() - 1000);
  const bobDb = testEnv.authenticatedContext(USER_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  await assertSucceeds(
    bobDb.collection("users").doc(USER_UID).collection("chat_messages").doc("msg_1").set({
      userId: USER_UID,
      role: "user",
      text: "Habari Pius Tz AI",
      unverifiedAiTag: false,
      createdAt: ts,
    })
  );
  await assertFails(
    charlieDb.collection("users").doc(USER_UID).collection("chat_messages").get()
  );
  await assertSucceeds(
    bobDb.collection("users").doc(USER_UID).collection("saved_slips").doc("saved_1").set({
      userId: USER_UID,
      horizonId: "48h",
      targetOdds: "~6.00",
      estimatedTotalOdds: "6.10 [EST]",
      oddsStatusTag: "[ESTIMATED ODDS — VERIFY ON BOOKMAKER]",
      apiNotes: "Note",
      outcome: "PENDING",
      legs: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    charlieDb.collection("users").doc(USER_UID).collection("saved_slips").doc("saved_1").get()
  );
});

test("User profile metadata allows owner create with role=user and blocks self-promotion", async () => {
  const ts = new Date(Date.now() - 1000);
  const bobDb = testEnv.authenticatedContext(USER_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const charlieDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  // Non-admin cannot self-assign role: admin
  await assertFails(
    bobDb.collection("users").doc(USER_UID).set({
      userId: USER_UID,
      email: "bob@example.com",
      displayName: "Bob",
      role: "admin",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid create with role: user
  await assertSucceeds(
    bobDb.collection("users").doc(USER_UID).set({
      userId: USER_UID,
      email: "bob@example.com",
      displayName: "Bob",
      role: "user",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cannot escalate role on update
  await assertFails(
    bobDb.collection("users").doc(USER_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Can update displayName
  await assertSucceeds(
    bobDb.collection("users").doc(USER_UID).update({
      displayName: "Bob TZ",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Cross-user read denied
  await assertFails(charlieDb.collection("users").doc(USER_UID).get());
});

test("Sync status metadata allows authenticated read, admin write, and keeps /api_cache locked", async () => {
  const ts = new Date(Date.now() - 1000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "kaphizimethodi@gmail.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(USER_UID, { email: "bob@example.com", email_verified: true }).firestore();

  const payload = {
    status: "SUCCESS",
    lastSyncAt: ts,
    matchesProcessed: 100,
    passedCount: 18,
    skippedCount: 82,
    triggerSource: "ADMIN_RUN_SYNC_NOW",
    scheduleLabel: "06:00 Africa/Dar_es_Salaam (Daily)",
    summaryNote: "Daily sync complete.",
    updatedAt: ts,
  };

  // Non-admin cannot write sync_status
  await assertFails(bobDb.collection("sync_status").doc("daily").set(payload));
  // Admin can write sync_status with SUCCESS, READ_ONLY, and STANDBY
  await assertSucceeds(adminDb.collection("sync_status").doc("daily").set(payload));
  await assertSucceeds(adminDb.collection("sync_status").doc("daily").set({ ...payload, status: "READ_ONLY" }));
  await assertSucceeds(adminDb.collection("sync_status").doc("daily").set({ ...payload, status: "STANDBY" }));
  await assertFails(adminDb.collection("sync_status").doc("daily").set({ ...payload, status: "INVALID_STATUS" }));
  // Authenticated user can read sync_status
  await assertSucceeds(bobDb.collection("sync_status").doc("daily").get());
  // Nobody (even admin client) can read/write raw server api_cache
  await assertFails(adminDb.collection("api_cache").doc("af_today").get());
  await assertFails(adminDb.collection("api_cache").doc("af_today").set({ payload: {} }));
});


