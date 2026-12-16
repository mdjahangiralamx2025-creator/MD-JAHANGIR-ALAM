const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "mdjahangiralamx2025@gmail.com";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

test("Unauthenticated user cannot read or write licenses or users", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("licenses").doc("JZ-TEST1234").get());
  await assertFails(unauthDb.collection("licenses").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("Email spoofing with unverified admin email is rejected", async () => {
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();

  const now = new Date(Date.now() - 1000);
  await assertFails(
    spoofDb.collection("licenses").doc("JZ-SPOOF01").set({
      keyCode: "JZ-SPOOF01",
      mode: "PHONE",
      status: "UNUSED",
      boundUid: "",
      boundDeviceId: "",
      createdByUid: "spoof_uid",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Admin can create, list, reset, and block keys; regular users cannot create or list keys", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("licenses").doc("JZ-94K7M2P8").set({
      keyCode: "JZ-94K7M2P8",
      mode: "PHONE",
      status: "UNUSED",
      boundUid: "",
      boundDeviceId: "",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(adminDb.collection("licenses").get());

  // Regular user cannot list all licenses or create their own key
  await assertFails(aliceDb.collection("licenses").get());
  await assertFails(
    aliceDb.collection("licenses").doc("JZ-HACK999").set({
      keyCode: "JZ-HACK999",
      mode: "PHONE",
      status: "UNUSED",
      boundUid: "",
      boundDeviceId: "",
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("One-time key claim binds to Alice; Bob cannot read or overwrite Alice's claimed key", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const created = new Date(Date.now() - 10000);
  await assertSucceeds(
    adminDb.collection("licenses").doc("JZ-PHONE01").set({
      keyCode: "JZ-PHONE01",
      mode: "PHONE",
      status: "UNUSED",
      boundUid: "",
      boundDeviceId: "",
      createdByUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alice reads UNUSED key and claims it once
  await assertSucceeds(aliceDb.collection("licenses").doc("JZ-PHONE01").get());
  const claimTime = new Date(Date.now() - 1000);
  await assertSucceeds(
    aliceDb.collection("licenses").doc("JZ-PHONE01").update({
      status: "ACTIVE",
      boundUid: ALICE_UID,
      boundDeviceId: "dev_android_001",
      deviceLabel: "Galaxy S24",
      activatedAt: claimTime,
      updatedAt: claimTime,
    })
  );

  // Alice can re-verify her own active license
  await assertSucceeds(aliceDb.collection("licenses").doc("JZ-PHONE01").get());

  // Bob cannot read or overwrite Alice's already-claimed key
  await assertFails(bobDb.collection("licenses").doc("JZ-PHONE01").get());
  await assertFails(
    bobDb.collection("licenses").doc("JZ-PHONE01").update({
      status: "ACTIVE",
      boundUid: BOB_UID,
      boundDeviceId: "dev_android_002",
      activatedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow update with extra ghost field must fail
  await assertFails(
    aliceDb.collection("licenses").doc("JZ-PHONE01").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("User profile record enforces owner isolation and immutable createdAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      activeLicenseKey: "JZ-PHONE01",
      deviceId: "dev_android_001",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeLicenseKey: "JZ-PHONE02",
      deviceId: "dev_android_001",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot mutate createdAt or cross-read Bob's profile
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());
});
