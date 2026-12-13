const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const STUDENT_A = "student_a_123";
const STUDENT_B = "student_b_456";
const OWNER_UID = "owner_mostafa_789";
const OWNER_EMAIL = "mostafa2006m10@gmail.com";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(STUDENT_A).get());
  await assertFails(unauth.collection("data_sources").where("published", "==", true).get());
  await assertFails(unauth.collection("custom_resources").where("published", "==", true).get());
});

test("Student can create & update own profile, cannot self-escalate role or read another student", async () => {
  const dbA = testEnv.authenticatedContext(STUDENT_A, { email: "a@med.edu", email_verified: true }).firestore();
  const dbB = testEnv.authenticatedContext(STUDENT_B, { email: "b@med.edu", email_verified: true }).firestore();
  const past = new Date(Date.now() - 2000);

  // Self-escalation to owner rejected
  await assertFails(
    dbA.collection("users").doc(STUDENT_A).set({
      userId: STUDENT_A,
      displayName: "Student A",
      email: "a@med.edu",
      role: "owner",
      preferredLanguage: "ar",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Valid student creation succeeds
  await assertSucceeds(
    dbA.collection("users").doc(STUDENT_A).set({
      userId: STUDENT_A,
      displayName: "Student A",
      email: "a@med.edu",
      role: "student",
      preferredLanguage: "ar",
      completedLessonsCount: 0,
      casesSolvedCount: 0,
      casesCorrectCount: 0,
      flashcardsReviewedCount: 0,
      streakDays: 1,
      achievements: [],
      recentLessons: [],
      recentCases: [],
      bookmarkedIds: [],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Student updates own progress
  await assertSucceeds(
    dbA.collection("users").doc(STUDENT_A).update({
      casesSolvedCount: 1,
      casesCorrectCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Student cannot escalate role on update
  await assertFails(
    dbA.collection("users").doc(STUDENT_A).update({
      role: "owner",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Student B cannot read or list users
  await assertFails(dbB.collection("users").doc(STUDENT_A).get());
  await assertFails(dbB.collection("users").get());
});

test("User-scoped subcollections (case_attempts & flashcard_progress) enforce strict isolation", async () => {
  const dbA = testEnv.authenticatedContext(STUDENT_A, { email: "a@med.edu", email_verified: true }).firestore();
  const dbB = testEnv.authenticatedContext(STUDENT_B, { email: "b@med.edu", email_verified: true }).firestore();
  const past = new Date(Date.now() - 1000);

  await assertSucceeds(
    dbA.collection("users").doc(STUDENT_A).collection("case_attempts").doc("att_1").set({
      userId: STUDENT_A,
      caseId: "case_lidc_01",
      selectedIndex: 2,
      correct: true,
      hintsUsed: 0,
      responseTimeSec: 18,
      createdAt: past,
    })
  );

  await assertSucceeds(
    dbA.collection("users").doc(STUDENT_A).collection("flashcard_progress").doc("fc_01").set({
      userId: STUDENT_A,
      cardId: "fc_01",
      confidence: "know",
      saved: true,
      reviewCount: 1,
      nextReviewEpochMs: Date.now() + 86400000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(dbA.collection("users").doc(STUDENT_A).collection("case_attempts").get());
  await assertFails(dbB.collection("users").doc(STUDENT_A).collection("case_attempts").get());
  await assertFails(dbB.collection("users").doc(STUDENT_A).collection("flashcard_progress").doc("fc_01").get());
});

test("Verified owner admin can manage data_sources, custom_resources, and subscriptions; unverified email spoofing fails", async () => {
  const spoofOwner = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: false }).firestore();
  const realOwner = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const studentDb = testEnv.authenticatedContext(STUDENT_A, { email: "a@med.edu", email_verified: true }).firestore();
  const past = new Date(Date.now() - 1000);

  const sourcePayload = {
    sourceTitle: "TCIA LIDC-IDRI",
    provider: "The Cancer Imaging Archive",
    originalUrl: "https://www.cancerimagingarchive.net/collection/lidc-idri/",
    datasetIdentifier: "LIDC-IDRI",
    license: "CC BY 3.0",
    attributionText: "Armato et al., LIDC-IDRI, TCIA",
    commercialUseAllowed: true,
    accessMethod: "NBIA REST API v1",
    lastVerifiedDate: "2026-12-13",
    published: true,
    createdAt: past,
    updatedAt: past,
  };

  // Spoofed unverified email rejected
  await assertFails(spoofOwner.collection("data_sources").doc("tcia_lidc").set(sourcePayload));
  // Student write rejected
  await assertFails(studentDb.collection("data_sources").doc("tcia_lidc").set(sourcePayload));
  // Verified owner succeeds
  await assertSucceeds(realOwner.collection("data_sources").doc("tcia_lidc").set(sourcePayload));

  // Student filtered published query succeeds; unfiltered query fails
  await assertSucceeds(studentDb.collection("data_sources").where("published", "==", true).get());
  await assertFails(studentDb.collection("data_sources").get());

  // Owner can list all data_sources & manage subscriptions
  await assertSucceeds(realOwner.collection("data_sources").get());
  await assertSucceeds(
    realOwner.collection("subscriptions").doc(STUDENT_A).set({
      userId: STUDENT_A,
      tier: "pro",
      status: "active",
      updatedBy: OWNER_UID,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    studentDb.collection("subscriptions").doc(STUDENT_A).set({
      userId: STUDENT_A,
      tier: "pro",
      status: "active",
      updatedBy: STUDENT_A,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(studentDb.collection("subscriptions").doc(STUDENT_A).get());
});

test("External anatomy source policies allow published student read while owner_integrations secrets remain strictly owner-only", async () => {
  const realOwner = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const studentDb = testEnv.authenticatedContext(STUDENT_A, { email: "a@med.edu", email_verified: true }).firestore();
  const past = new Date(Date.now() - 1000);

  const policyPayload = {
    sourceKey: "biodigital_human",
    sourceName: "BioDigital Human",
    provider: "BioDigital Inc.",
    originalUrl: "https://human.biodigital.com/",
    resourceCategory: "3D Interactive Human Anatomy",
    licenseStatus: "Commercial/School license required for embedding & Developer API",
    embeddingPermitted: false,
    commercialUsePermitted: false,
    embedUrl: "",
    accessTier: "pro",
    connectionStatus: "LICENSE_RESTRICTED",
    connectionDetail: "Personal plan embedding is not permitted.",
    lastVerifiedAt: "2026-12-13",
    published: true,
    createdAt: past,
    updatedAt: past,
  };

  const integrationPayload = {
    sourceKey: "biodigital_human",
    developerKey: "dk_test_123",
    backendProxyUrl: "https://api.rtmustafaa.example/biodigital/content",
    biodigitalModelId: "production/maleAdult/heart",
    apiAuthVerified: false,
    viewerLoadVerified: false,
    lastTestStatus: "LICENSE_RESTRICTED",
    lastTestHttpCode: 0,
    lastTestDetail: "Awaiting commercial license and dual verification",
    createdAt: past,
    updatedAt: past,
  };

  await assertFails(studentDb.collection("anatomy_source_policies").doc("biodigital_human").set(policyPayload));
  await assertSucceeds(realOwner.collection("anatomy_source_policies").doc("biodigital_human").set(policyPayload));
  await assertSucceeds(studentDb.collection("anatomy_source_policies").where("published", "==", true).get());
  await assertFails(studentDb.collection("anatomy_source_policies").get());

  await assertSucceeds(realOwner.collection("owner_integrations").doc("biodigital_human").set(integrationPayload));
  await assertSucceeds(realOwner.collection("owner_integrations").doc("biodigital_human").get());
  await assertFails(studentDb.collection("owner_integrations").doc("biodigital_human").get());
  await assertFails(studentDb.collection("owner_integrations").get());
  await assertFails(studentDb.collection("owner_integrations").doc("biodigital_human").set(integrationPayload));
});
