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

function validTaskPayload(userId, now = new Date(Date.now() - 2000)) {
  return {
    userId,
    title: "Finalize Q4 launch deck",
    notes: "Review metrics and polish slides before standup",
    category: "WORK",
    priority: "HIGH",
    completed: false,
    dueAtMillis: Date.now() + 3600000,
    estimatedMinutes: 45,
    aiScore: 88,
    aiReason: "Tight deadline with high team visibility",
    aiSuggestedLeadMinutes: 60,
    reminderEnabled: true,
    completedAtMillis: 0,
    createdAt: now,
    updatedAt: now,
  };
}

function validReportPayload(userId, now = new Date(Date.now() - 2000)) {
  return {
    userId,
    weekLabel: "Dec 7 - Dec 13",
    productivityScore: 86,
    completedCount: 14,
    totalCount: 17,
    urgentOnTimeCount: 5,
    headline: "Strong execution on urgent milestones",
    summary: "You completed 82% of planned tasks and hit every critical deadline.",
    strengths: ["Consistent morning focus", "Zero missed critical deadlines"],
    recommendations: ["Batch errand tasks on Wednesday afternoons"],
    nextWeekFocus: "Protect two 90-minute deep work blocks each morning.",
    createdAt: now,
    updatedAt: now,
  };
}

function validPreferencesPayload(userId, now = new Date(Date.now() - 2000)) {
  return {
    userId,
    smartAlertsEnabled: true,
    urgentLeadMinutes: 60,
    highLeadMinutes: 120,
    quietHoursStart: 22,
    quietHoursEnd: 7,
    autoAiPrioritize: true,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user is denied access to tasks, reports, and preferences", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_1")
      .set(validTaskPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("weekly_reports").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("smart_alerts").get()
  );
});

test("Authenticated owner can create, list, toggle, AI-prioritize, edit, and delete tasks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tasksRef = aliceDb.collection("users").doc(ALICE_UID).collection("tasks");
  const taskDoc = tasksRef.doc("task_1");

  // List empty subcollection succeeds
  await assertSucceeds(tasksRef.get());

  // Create valid task (mirrors TaskRepository.createTask)
  await assertSucceeds(taskDoc.set(validTaskPayload(ALICE_UID)));

  // Action 1: Toggle completion (mirrors TaskRepository.toggleTaskCompleted)
  await assertSucceeds(
    taskDoc.update({
      completed: true,
      completedAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Apply AI prioritization (mirrors TaskRepository.applyAiPrioritization)
  await assertSucceeds(
    taskDoc.update({
      priority: "CRITICAL",
      aiScore: 96,
      aiReason: "Due in less than 2 hours",
      aiSuggestedLeadMinutes: 30,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Action 3: Full edit preserving createdAt and userId
  await assertSucceeds(
    taskDoc.update({
      title: "Finalize Q4 launch deck v2",
      notes: "Added CFO feedback",
      category: "WORK",
      priority: "CRITICAL",
      completed: false,
      dueAtMillis: Date.now() + 7200000,
      estimatedMinutes: 60,
      reminderEnabled: true,
      completedAtMillis: 0,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Read & Delete succeed
  await assertSucceeds(taskDoc.get());
  await assertSucceeds(taskDoc.delete());
});

test("Task security rejects cross-user access, ghost fields, immutable mutation, invalid enum, and future timestamps", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("tasks")
      .doc("bob_task")
      .set(validTaskPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobTaskRef = aliceDb.collection("users").doc(BOB_UID).collection("tasks").doc("bob_task");
  await assertFails(bobTaskRef.get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("tasks").get());
  await assertFails(bobTaskRef.update({ completed: true, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobTaskRef.delete());

  const aliceTasks = aliceDb.collection("users").doc(ALICE_UID).collection("tasks");

  // Reject ghost field / @DocumentId 'id' in payload
  await assertFails(
    aliceTasks.doc("task_ghost").set({
      ...validTaskPayload(ALICE_UID),
      id: "task_ghost",
    })
  );

  // Reject spoofed userId
  await assertFails(aliceTasks.doc("task_spoof").set(validTaskPayload(BOB_UID)));

  // Reject invalid priority enum
  await assertFails(
    aliceTasks.doc("task_bad_enum").set({
      ...validTaskPayload(ALICE_UID),
      priority: "URGENT_MAX",
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceTasks.doc("task_future").set(validTaskPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );

  // Reject createdAt mutation on update
  await assertSucceeds(aliceTasks.doc("task_immut").set(validTaskPayload(ALICE_UID)));
  await assertFails(
    aliceTasks.doc("task_immut").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Weekly reports and alert preferences enforce owner isolation and schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const reportDoc = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("weekly_reports")
    .doc("report_2026_w50");

  await assertSucceeds(reportDoc.set(validReportPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("weekly_reports").get());
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("weekly_reports")
      .doc("report_2026_w50")
      .get()
  );

  const prefDoc = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("preferences")
    .doc("smart_alerts");

  await assertSucceeds(prefDoc.set(validPreferencesPayload(ALICE_UID)));
  await assertSucceeds(
    prefDoc.update({
      urgentLeadMinutes: 45,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    prefDoc.update({
      urgentLeadMinutes: 9999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("smart_alerts").get()
  );
});
