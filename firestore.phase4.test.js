const assert = require("node:assert/strict");
const fs = require("node:fs");
const { after, before, beforeEach, test } = require("node:test");
const {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} = require("@firebase/rules-unit-testing");
const {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
} = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/firestore");

const PROJECT_ID = "gen-lang-client-0897801897";
const DATABASE_ID = "ai-studio-android-agencyos-f67f9e01-b9a4-4a77-8b99-c026effd4db8";
const OWNER_EMAIL = "rishuguptaji876@gmail.com";

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
      rules: fs.readFileSync("firestore.rules", "utf8"),
      host: "127.0.0.1",
      port: 8085,
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv?.cleanup();
});

const dbFor = (ctx) => ctx.firestore();
const ownerCtx = () =>
  testEnv.authenticatedContext("owner_uid", { email: OWNER_EMAIL, email_verified: true });
const userCtx = (uid, email) =>
  testEnv.authenticatedContext(uid, { email, email_verified: true });

async function seedUser(uid, email, role, status = "active") {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(dbFor(ctx), "users", uid), {
      userId: uid,
      email,
      displayName: role,
      preferredLocale: "en",
      role,
      status,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  });
}

test("only authorised reviewers can complete a task in review; employees blocked", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  await seedUser("tl_uid", "tl@agency.example", "team_leader");
  await seedUser("other_tl", "tl2@agency.example", "team_leader");
  await seedUser("emp_uid", "emp@agency.example", "employee");

  const ownerDb = dbFor(ownerCtx());
  const tlDb = dbFor(userCtx("tl_uid", "tl@agency.example"));
  const otherTlDb = dbFor(userCtx("other_tl", "tl2@agency.example"));
  const empDb = dbFor(userCtx("emp_uid", "emp@agency.example"));

  await assertSucceeds(
    setDoc(doc(ownerDb, "tasks", "tsk_1"), {
      taskCode: "TSK-0001",
      title: "Finalize Landing Copy",
      projectId: "prj_1",
      projectName: "Launch",
      clientUserUid: "",
      assigneeUids: ["emp_uid"],
      assigneeNames: ["emp"],
      teamLeaderUid: "tl_uid",
      teamLeaderName: "tl",
      priority: "high",
      status: "to_do",
      description: "Hero copy + CTA",
      deadline: "2026-12-30",
      progressPercent: 0,
      clientVisible: false,
      recurrenceRule: "none",
      recurrenceSeriesId: "",
      occurrenceKey: "",
      nextOccurrenceCreated: false,
      activeTimerByUid: "",
      totalMinutesLogged: 0,
      completedByUid: "",
      isArchived: false,
      createdByUid: "owner_uid",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Employee moves to in_progress and in_review
  await assertSucceeds(
    updateDoc(doc(empDb, "tasks", "tsk_1"), {
      status: "in_review",
      progressPercent: 90,
      updatedAt: serverTimestamp(),
    }),
  );

  // Employee CANNOT complete a task in review
  await assertFails(
    updateDoc(doc(empDb, "tasks", "tsk_1"), {
      status: "completed",
      progressPercent: 100,
      updatedAt: serverTimestamp(),
    }),
  );

  // Unassigned team leader CANNOT complete someone else's task
  await assertFails(
    updateDoc(doc(otherTlDb, "tasks", "tsk_1"), {
      status: "completed",
      progressPercent: 100,
      updatedAt: serverTimestamp(),
    }),
  );

  // Assigned team leader CAN mark revision_required, then complete
  await assertSucceeds(
    updateDoc(doc(tlDb, "tasks", "tsk_1"), {
      status: "revision_required",
      progressPercent: 80,
      updatedAt: serverTimestamp(),
    }),
  );
  await assertSucceeds(
    updateDoc(doc(tlDb, "tasks", "tsk_1"), {
      status: "completed",
      progressPercent: 100,
      completedByUid: "tl_uid",
      completedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Hard delete blocked
  await assertFails(deleteDoc(doc(ownerDb, "tasks", "tsk_1")));
});

test("recurrence dedup key prevents duplicate spawns atomically", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  const ownerDb = dbFor(ownerCtx());

  const keyRef = doc(ownerDb, "task_recurrence_keys", "tsk_root_2027-01-06");
  const batch1 = writeBatch(ownerDb);
  batch1.set(keyRef, {
    seriesId: "tsk_root",
    dueDate: "2027-01-06",
    taskId: "tsk_next_1",
    createdAt: serverTimestamp(),
  });
  batch1.set(doc(ownerDb, "tasks", "tsk_next_1"), {
    taskCode: "TSK-0002",
    title: "Weekly Analytics Check",
    assigneeUids: [],
    priority: "medium",
    status: "to_do",
    deadline: "2027-01-06",
    progressPercent: 0,
    clientVisible: false,
    recurrenceRule: "weekly",
    recurrenceSeriesId: "tsk_root",
    occurrenceKey: "tsk_root_2027-01-06",
    nextOccurrenceCreated: false,
    totalMinutesLogged: 0,
    isArchived: false,
    createdByUid: "owner_uid",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  await assertSucceeds(batch1.commit());

  // Attempting to reuse/overwrite the same recurrence lock key fails
  await assertFails(
    setDoc(keyRef, {
      seriesId: "tsk_root",
      dueDate: "2027-01-06",
      taskId: "tsk_next_duplicate",
      createdAt: serverTimestamp(),
    }),
  );
  await assertFails(deleteDoc(keyRef));
});

test("client sees only clientVisible own tasks, never internal comments or time entries", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  await seedUser("emp_uid", "emp@agency.example", "employee");
  await seedUser("cli_uid", "cli@client.example", "client");

  const ownerDb = dbFor(ownerCtx());
  const empDb = dbFor(userCtx("emp_uid", "emp@agency.example"));
  const cliDb = dbFor(userCtx("cli_uid", "cli@client.example"));

  await assertSucceeds(
    setDoc(doc(ownerDb, "tasks", "tsk_pub"), {
      taskCode: "TSK-0010",
      title: "Homepage Review",
      clientUserUid: "cli_uid",
      assigneeUids: ["emp_uid"],
      priority: "medium",
      status: "in_review",
      deadline: "2027-01-10",
      progressPercent: 90,
      clientVisible: true,
      recurrenceRule: "none",
      totalMinutesLogged: 45,
      isArchived: false,
      createdByUid: "owner_uid",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertSucceeds(
    setDoc(doc(ownerDb, "tasks", "tsk_priv"), {
      taskCode: "TSK-0011",
      title: "Internal Refactor",
      clientUserUid: "cli_uid",
      assigneeUids: ["emp_uid"],
      priority: "low",
      status: "in_progress",
      deadline: "2027-01-10",
      progressPercent: 20,
      clientVisible: false,
      recurrenceRule: "none",
      totalMinutesLogged: 30,
      isArchived: false,
      createdByUid: "owner_uid",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Client can read visible task, blocked from hidden task
  await assertSucceeds(getDoc(doc(cliDb, "tasks", "tsk_pub")));
  await assertFails(getDoc(doc(cliDb, "tasks", "tsk_priv")));

  // Client list query with clientVisible == true succeeds
  const cliList = await assertSucceeds(
    getDocs(
      query(
        collection(cliDb, "tasks"),
        where("clientUserUid", "==", "cli_uid"),
        where("clientVisible", "==", true),
      ),
    ),
  );
  assert.equal(cliList.size, 1);

  // Employee logs time entry; client CANNOT read it
  await assertSucceeds(
    setDoc(doc(empDb, "tasks", "tsk_pub", "time_entries", "te_1"), {
      userUid: "emp_uid",
      userEmail: "emp@agency.example",
      minutes: 45,
      mode: "manual",
      note: "Hero QA",
      workDate: "2026-12-27",
      createdAt: serverTimestamp(),
    }),
  );
  await assertFails(getDoc(doc(cliDb, "tasks", "tsk_pub", "time_entries", "te_1")));

  // Internal comment hidden from client
  await assertSucceeds(
    setDoc(doc(empDb, "tasks", "tsk_pub", "comments", "cm_int"), {
      authorUid: "emp_uid",
      authorEmail: "emp@agency.example",
      authorRole: "employee",
      body: "Internal note",
      isInternal: true,
      createdAt: serverTimestamp(),
    }),
  );
  await assertFails(getDoc(doc(cliDb, "tasks", "tsk_pub", "comments", "cm_int")));
});
