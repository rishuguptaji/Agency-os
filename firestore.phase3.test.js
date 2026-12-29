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

test("invalid project dates (deadline < startDate) and embedded budget fields are rejected", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  const ownerDb = dbFor(ownerCtx());

  // deadline < startDate rejected
  await assertFails(
    setDoc(doc(ownerDb, "projects", "prj_bad_date"), {
      projectCode: "PRJ-0001",
      name: "Bad Dates Project",
      managerUid: "owner_uid",
      teamMemberUids: [],
      startDate: "2026-12-20",
      deadline: "2026-12-10",
      priority: "high",
      status: "planning",
      progressPercent: 0,
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Embedded budgetPaise on main project doc rejected (must live in /finance/budget)
  await assertFails(
    setDoc(doc(ownerDb, "projects", "prj_leak"), {
      projectCode: "PRJ-0001",
      name: "Leaked Budget Project",
      managerUid: "owner_uid",
      teamMemberUids: [],
      startDate: "2026-12-10",
      deadline: "2026-12-20",
      priority: "high",
      status: "planning",
      progressPercent: 0,
      budgetPaise: 50000000,
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Valid project succeeds; hard delete blocked
  await assertSucceeds(
    setDoc(doc(ownerDb, "projects", "prj_ok"), {
      projectCode: "PRJ-0001",
      name: "Agency Website Revamp",
      managerUid: "owner_uid",
      teamMemberUids: [],
      startDate: "2026-12-10",
      deadline: "2027-01-31",
      priority: "high",
      status: "planning",
      progressPercent: 10,
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(deleteDoc(doc(ownerDb, "projects", "prj_ok")));
});

test("budget doc is hidden from employee, team_leader, and client; readable by owner/accountant/assigned PM", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  await seedUser("acct_uid", "acct@agency.example", "accountant");
  await seedUser("pm_uid", "pm@agency.example", "project_manager");
  await seedUser("tl_uid", "tl@agency.example", "team_leader");
  await seedUser("emp_uid", "emp@agency.example", "employee");
  await seedUser("cli_uid", "cli@client.example", "client");

  const ownerDb = dbFor(ownerCtx());
  const acctDb = dbFor(userCtx("acct_uid", "acct@agency.example"));
  const pmDb = dbFor(userCtx("pm_uid", "pm@agency.example"));
  const tlDb = dbFor(userCtx("tl_uid", "tl@agency.example"));
  const empDb = dbFor(userCtx("emp_uid", "emp@agency.example"));
  const cliDb = dbFor(userCtx("cli_uid", "cli@client.example"));

  await assertSucceeds(
    setDoc(doc(ownerDb, "projects", "prj_1"), {
      projectCode: "PRJ-0001",
      name: "Mobile Commerce Build",
      clientUserUid: "cli_uid",
      managerUid: "pm_uid",
      teamMemberUids: ["tl_uid", "emp_uid"],
      startDate: "2026-12-01",
      deadline: "2027-03-01",
      priority: "urgent",
      status: "in_progress",
      progressPercent: 45,
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Accountant writes budget
  await assertSucceeds(
    setDoc(doc(acctDb, "projects", "prj_1", "finance", "budget"), {
      budgetPaise: 150000000,
      spentPaise: 45000000,
      currency: "INR",
      notes: "FY 2026-27 retainer",
      updatedByUid: "acct_uid",
      updatedAt: serverTimestamp(),
    }),
  );

  // Owner, Accountant, and assigned PM CAN read budget
  await assertSucceeds(getDoc(doc(ownerDb, "projects", "prj_1", "finance", "budget")));
  await assertSucceeds(getDoc(doc(acctDb, "projects", "prj_1", "finance", "budget")));
  await assertSucceeds(getDoc(doc(pmDb, "projects", "prj_1", "finance", "budget")));

  // PM CANNOT write budget (finance authority required)
  await assertFails(
    updateDoc(doc(pmDb, "projects", "prj_1", "finance", "budget"), {
      budgetPaise: 200000000,
      updatedAt: serverTimestamp(),
    }),
  );

  // Employee, Team Leader, and Client CANNOT read budget
  await assertFails(getDoc(doc(empDb, "projects", "prj_1", "finance", "budget")));
  await assertFails(getDoc(doc(tlDb, "projects", "prj_1", "finance", "budget")));
  await assertFails(getDoc(doc(cliDb, "projects", "prj_1", "finance", "budget")));

  // Employee CAN query own assigned project list
  const empProjects = await assertSucceeds(
    getDocs(query(collection(empDb, "projects"), where("teamMemberUids", "array-contains", "emp_uid"))),
  );
  assert.equal(empProjects.size, 1);

  // Client CANNOT read internal discussions
  await assertSucceeds(
    setDoc(doc(pmDb, "projects", "prj_1", "discussions", "c_internal"), {
      authorUid: "pm_uid",
      authorEmail: "pm@agency.example",
      authorRole: "project_manager",
      body: "Internal vendor cost discussion",
      isInternal: true,
      createdAt: serverTimestamp(),
    }),
  );
  await assertFails(getDoc(doc(cliDb, "projects", "prj_1", "discussions", "c_internal")));
});

test("status changes log immutable activity and approval records are immutable", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  await seedUser("pm_uid", "pm@agency.example", "project_manager");
  await seedUser("cli_uid", "cli@client.example", "client");

  const ownerDb = dbFor(ownerCtx());
  const pmDb = dbFor(userCtx("pm_uid", "pm@agency.example"));
  const cliDb = dbFor(userCtx("cli_uid", "cli@client.example"));

  await assertSucceeds(
    setDoc(doc(ownerDb, "projects", "prj_flow"), {
      projectCode: "PRJ-0002",
      name: "Brand Identity",
      clientUserUid: "cli_uid",
      managerUid: "pm_uid",
      teamMemberUids: [],
      startDate: "2026-12-01",
      deadline: "2027-01-15",
      priority: "medium",
      status: "planning",
      progressPercent: 0,
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // PM atomically changes status AND logs activity
  const batch = writeBatch(pmDb);
  batch.update(doc(pmDb, "projects", "prj_flow"), {
    status: "in_review",
    progressPercent: 85,
    updatedAt: serverTimestamp(),
  });
  batch.set(doc(pmDb, "projects", "prj_flow", "activities", "act_1"), {
    actorUid: "pm_uid",
    actorEmail: "pm@agency.example",
    type: "status_changed",
    note: "Status changed from planning to in_review",
    createdAt: serverTimestamp(),
  });
  await assertSucceeds(batch.commit());

  // Activity cannot be updated or deleted
  await assertFails(
    updateDoc(doc(ownerDb, "projects", "prj_flow", "activities", "act_1"), {
      note: "Tampered",
    }),
  );
  await assertFails(deleteDoc(doc(ownerDb, "projects", "prj_flow", "activities", "act_1")));

  // Deliverable + immutable approval record by client
  await assertSucceeds(
    setDoc(doc(pmDb, "projects", "prj_flow", "deliverables", "del_1"), {
      title: "Logo Kit v2",
      description: "Final vector marks",
      milestoneId: "",
      url: "https://drive.example.com/logo-v2",
      status: "submitted",
      dueDate: "2027-01-10",
      clientVisible: true,
      createdByUid: "pm_uid",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  await assertSucceeds(
    updateDoc(doc(cliDb, "projects", "prj_flow", "deliverables", "del_1"), {
      status: "approved",
      updatedAt: serverTimestamp(),
    }),
  );
  await assertSucceeds(
    setDoc(doc(cliDb, "projects", "prj_flow", "approvals", "app_1"), {
      deliverableId: "del_1",
      deliverableTitle: "Logo Kit v2",
      decision: "approved",
      comment: "Looks crisp and ready for launch",
      decidedByUid: "cli_uid",
      decidedByEmail: "cli@client.example",
      decidedByRole: "client",
      decidedAt: serverTimestamp(),
    }),
  );

  // Even Owner cannot mutate or delete an approval record
  await assertFails(
    updateDoc(doc(ownerDb, "projects", "prj_flow", "approvals", "app_1"), {
      decision: "changes_requested",
    }),
  );
  await assertFails(deleteDoc(doc(ownerDb, "projects", "prj_flow", "approvals", "app_1")));
});
