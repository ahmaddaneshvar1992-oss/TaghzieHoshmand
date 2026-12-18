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

function validBackupMeta(userId, created, updated) {
  return {
    userId,
    email: "alice@example.com",
    displayName: "سارا احمدی",
    appVersion: "1.10.5",
    deviceTimeMs: Date.now(),
    mealsCount: 12,
    watersCount: 6,
    exercisesCount: 2,
    weightsCount: 3,
    stepsCount: 7,
    customFoodsCount: 1,
    planItemsCount: 14,
    remindersCount: 3,
    hasProfile: true,
    profileName: "سارا",
    profileGender: "FEMALE",
    profileAge: 29,
    profileHeightCm: 165.0,
    profileWeightKg: 62.5,
    profileGoalWeightKg: 58.0,
    profileActivity: "MODERATE",
    profileGoal: "LOSE",
    profileTargetKcal: 1650.0,
    profileProteinG: 110.0,
    profileCarbG: 180.0,
    profileFatG: 50.0,
    profileWaterGoalMl: 2500,
    profileStepGoal: 10000,
    profileCreatedAt: 1700000000000,
    darkMode: "DARK",
    ramadanMode: false,
    suhoorMinute: 270,
    iftarMinute: 1095,
    dynamicColor: false,
    biometricUnlock: false,
    periodicReminder: false,
    smartMealReminder: true,
    aiConsent: "online",
    aiMemory: "ترجیح غذای کم‌نمک",
    autoCloudBackup: true,
    createdAt: created,
    updatedAt: updated,
  };
}

function validMealEntry(userId, created, updated) {
  return {
    userId,
    kind: "meal",
    dayId: 20433,
    intA: 1,
    intB: 0,
    intC: 0,
    intD: 0,
    numA: 250.0,
    numB: 420.0,
    numC: 28.0,
    numD: 45.0,
    numE: 14.0,
    flag: false,
    textA: "چلو خورشت قورمه‌سبزی",
    textB: "",
    textC: "",
    textD: "",
    createdAt: created,
    updatedAt: updated,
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

test("Unauthenticated user: cannot read or write cloud backups or entries", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("backups").doc("latest").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("backup_entries").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("backups")
      .doc("latest")
      .set(validBackupMeta(ALICE_UID, now, now))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("backup_entries")
      .doc("meal_0")
      .set(validMealEntry(ALICE_UID, now, now))
  );
});

test("Authenticated owner: valid backup metadata and entry create, update, list, delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const metaRef = aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("latest");
  await assertSucceeds(metaRef.set(validBackupMeta(ALICE_UID, created, created)));
  await assertSucceeds(
    metaRef.update({
      mealsCount: 15,
      autoCloudBackup: false,
      updatedAt: updated,
    })
  );

  const entryRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("backup_entries")
    .doc("meal_0");
  await assertSucceeds(entryRef.set(validMealEntry(ALICE_UID, created, created)));
  await assertSucceeds(
    entryRef.update({
      numA: 300.0,
      numB: 504.0,
      updatedAt: updated,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("backups").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("backup_entries").get()
  );

  await assertSucceeds(entryRef.delete());
  await assertSucceeds(metaRef.delete());
});

test("Security invariants: reject cross-user access, ghost fields, immutable createdAt change, and future timestamps", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("backups")
      .doc("latest")
      .set(validBackupMeta(ALICE_UID, created, created));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("backup_entries")
      .doc("meal_0")
      .set(validMealEntry(ALICE_UID, created, created));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("backups").doc("latest").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("backup_entries").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("backups").doc("latest").delete()
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const metaRef = aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("latest");

  // Immutable createdAt cannot be modified
  await assertFails(
    metaRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow update / ghost field rejected
  await assertFails(
    metaRef.update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("backup_entries")
      .doc("meal_future")
      .set(validMealEntry(ALICE_UID, new Date(Date.now() + 60000), new Date(Date.now() + 60000)))
  );

  // Invalid @DocumentId-style id field rejected
  const invalidWithId = validMealEntry(ALICE_UID, created, created);
  invalidWithId.id = "meal_1";
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("backup_entries")
      .doc("meal_1")
      .set(invalidWithId)
  );
});
