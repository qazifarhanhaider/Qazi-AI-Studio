const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_studio_1";
const BOB_UID = "bob_studio_2";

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

function pastTime(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("characters").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("models").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("jobs").get());
});

test("User profile: owner create, partial update, cross-user denial, ghost field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Qazi Director",
      languageCode: "en",
      backendUrl: "https://studio-api.example.com",
      allowPaidProviders: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      languageCode: "ur",
      updatedAt: pastTime(1000),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );

  // Bob cannot read or write Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: pastTime(500) }));
});

test("Projects and Scenes: create, parent gate, update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  // Orphaned scene without existing parent project must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_missing").collection("scenes").doc("scene_1").set({
      userId: ALICE_UID,
      projectId: "proj_missing",
      sceneNumber: 1,
      sceneDescription: "Intro",
      characters: ["Amina"],
      location: "Lahore Fort",
      action: "Walking",
      dialogue: "Salam",
      narration: "Night falls",
      camera: "Wide",
      lighting: "Moonlight",
      backgroundDetails: "Archways",
      previousSceneReference: "None",
      imagePrompt: "Amina at Lahore Fort",
      videoPrompt: "Slow pan",
      durationSec: 5,
      approvalStatus: "pending",
      videoJobStatus: "idle",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Create valid project (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set({
      userId: ALICE_UID,
      title: "Lahore Midnight",
      language: "ur",
      storyText: "A brave traveler enters the old walled city at midnight.",
      aspectRatio: "16:9",
      targetDurationSec: 60,
      totalDurationSec: 0,
      workflowStage: "draft",
      sceneCount: 0,
      continuityNotes: "",
      exportedVideoPath: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Create valid scene under existing project
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("scenes").doc("scene_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      sceneNumber: 1,
      sceneDescription: "Amina enters the courtyard",
      characters: ["Amina"],
      location: "Lahore Fort Courtyard",
      action: "Walks slowly holding a lantern",
      dialogue: "Kaun hai wahan?",
      narration: "She stepped into the silent courtyard.",
      camera: "Medium wide tracking shot",
      lighting: "Warm lantern against cool moonlight",
      backgroundDetails: "Carved sandstone arches",
      previousSceneReference: "Opening frame",
      imagePrompt: "Cinematic frame of Amina with lantern in Lahore Fort",
      videoPrompt: "Slow push-in as lantern sways",
      durationSec: 6,
      approvalStatus: "pending",
      videoJobStatus: "idle",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update on scene continuity & approval
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("scenes").doc("scene_1").update({
      continuitySummary: "Lantern in right hand, emerald shawl",
      approvedImagePath: "/data/user/0/app/files/scene_1.png",
      approvalStatus: "approved",
      updatedAt: pastTime(1000),
    })
  );

  // Reject `@DocumentId` id injection on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2").set({
      id: "proj_2",
      userId: ALICE_UID,
      title: "Bad ID Field",
      language: "en",
      storyText: "Story",
      aspectRatio: "16:9",
      targetDurationSec: 30,
      totalDurationSec: 0,
      workflowStage: "draft",
      sceneCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("scenes").get());
});

test("Characters, Models, and Jobs: CRUD, terminal job lock, and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastTime();

  // Character create & approve
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("characters").doc("char_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      name: "Amina",
      appearanceDescription: "Young woman, expressive dark eyes, braided hair",
      clothingDescription: "Emerald embroidered shawl over charcoal kurta",
      voiceProfile: "Warm poetic Urdu female",
      voiceLanguage: "ur",
      voiceGender: "female",
      characterHistory: "Archivist of the walled city",
      faceImagePath: "",
      fullBodyImagePath: "",
      approvalStatus: "draft",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("characters").doc("char_1").update({
      approvalStatus: "approved",
      updatedAt: pastTime(1000),
    })
  );

  // Model registry entry (no secrets)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("models").doc("mod_gemini").set({
      userId: ALICE_UID,
      providerName: "Firebase AI Logic",
      modelName: "gemini-4-hydrogen",
      capability: "story",
      endpointUrl: "firebase://ai-logic",
      pricingTier: "free",
      usageLimitNote: "App Check protected tier",
      providerStatus: "ready",
      lastError: "",
      enabled: true,
      preferred: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Job lifecycle: processing -> completed -> immutable once completed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("jobs").doc("job_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      sceneId: "scene_1",
      jobType: "video",
      providerName: "Cloud Backend Video Adapter",
      jobStatus: "processing",
      progressPercent: 40,
      outputPath: "",
      errorMessage: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("jobs").doc("job_1").update({
      jobStatus: "completed",
      progressPercent: 100,
      outputPath: "/files/scene_1.mp4",
      updatedAt: pastTime(1000),
    })
  );
  // Terminal job state lock prevents modifying completed job
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("jobs").doc("job_1").update({
      jobStatus: "failed",
      progressPercent: 0,
      updatedAt: pastTime(500),
    })
  );
});
