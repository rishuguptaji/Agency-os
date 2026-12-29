const assert = require("node:assert/strict");
const fs = require("node:fs");
const { after, before, beforeEach, test } = require("node:test");
const {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} = require("@firebase/rules-unit-testing");
const {
  deleteDoc,
  doc,
  getDoc,
  serverTimestamp,
  setDoc,
  updateDoc,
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

test("attendance blocks double check-in, fake client timestamps, location fields, and timestamp edits", async () => {
  await seedUser("emp_uid", "emp@agency.example", "employee");
  await seedUser("cli_uid", "cli@client.example", "client");
  const empDb = dbFor(userCtx("emp_uid", "emp@agency.example"));
  const cliDb = dbFor(userCtx("cli_uid", "cli@client.example"));

  const attRef = doc(empDb, "attendance", "emp_uid_2026-12-28");

  // Fake backdated client timestamp MUST fail
  await assertFails(
    setDoc(attRef, {
      userUid: "emp_uid",
      employeeName: "emp",
      workDate: "2026-12-28",
      checkInAt: new Date("2026-12-28T03:00:00Z"),
      status: "checked_in",
      scheduledStart: "09:30",
      isLate: false,
      workedMinutes: 0,
      totalBreakMinutes: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Location fields MUST be rejected
  await assertFails(
    setDoc(attRef, {
      userUid: "emp_uid",
      employeeName: "emp",
      workDate: "2026-12-28",
      checkInAt: serverTimestamp(),
      status: "checked_in",
      scheduledStart: "09:30",
      isLate: false,
      workedMinutes: 0,
      totalBreakMinutes: 0,
      latitude: 28.6139,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Valid server-time check-in succeeds
  await assertSucceeds(
    setDoc(attRef, {
      userUid: "emp_uid",
      employeeName: "emp",
      workDate: "2026-12-28",
      checkInAt: serverTimestamp(),
      status: "checked_in",
      scheduledStart: "09:30",
      isLate: false,
      workedMinutes: 0,
      totalBreakMinutes: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Second check-in on same date MUST fail
  await assertFails(
    setDoc(attRef, {
      userUid: "emp_uid",
      employeeName: "emp",
      workDate: "2026-12-28",
      checkInAt: serverTimestamp(),
      status: "checked_in",
      scheduledStart: "09:30",
      isLate: false,
      workedMinutes: 0,
      totalBreakMinutes: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Editing checkInAt timestamp MUST fail
  await assertFails(
    updateDoc(attRef, {
      checkInAt: new Date("2026-12-28T01:00:00Z"),
      updatedAt: serverTimestamp(),
    }),
  );

  // Server-time checkout succeeds
  await assertSucceeds(
    updateDoc(attRef, {
      status: "checked_out",
      checkOutAt: serverTimestamp(),
      workedMinutes: 480,
      totalBreakMinutes: 30,
      updatedAt: serverTimestamp(),
    }),
  );

  // Editing after checkout or deleting MUST fail
  await assertFails(
    updateDoc(attRef, {
      checkOutAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(deleteDoc(attRef));

  // Client cannot read attendance
  await assertFails(getDoc(doc(cliDb, "attendance", "emp_uid_2026-12-28")));
});

test("nobody can approve or reject their own leave request", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  await seedUser("tl_uid", "tl@agency.example", "team_leader");
  await seedUser("emp_uid", "emp@agency.example", "employee");

  const ownerDb = dbFor(ownerCtx());
  const tlDb = dbFor(userCtx("tl_uid", "tl@agency.example"));
  const empDb = dbFor(userCtx("emp_uid", "emp@agency.example"));

  // TL creates own leave request
  await assertSucceeds(
    setDoc(doc(tlDb, "leave_requests", "lv_tl"), {
      userUid: "tl_uid",
      employeeName: "tl",
      leaveType: "casual",
      startDate: "2027-01-05",
      endDate: "2027-01-06",
      daysCount: 2,
      reason: "Family travel",
      status: "pending",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // TL CANNOT approve own leave request
  await assertFails(
    updateDoc(doc(tlDb, "leave_requests", "lv_tl"), {
      status: "approved",
      reviewedByUid: "tl_uid",
      reviewedByName: "tl",
      reviewedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Owner (another user) CAN approve TL's leave request
  await assertSucceeds(
    updateDoc(doc(ownerDb, "leave_requests", "lv_tl"), {
      status: "approved",
      reviewedByUid: "owner_uid",
      reviewedByName: "owner",
      reviewedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Owner creates own leave request -> even Owner CANNOT self-approve!
  await assertSucceeds(
    setDoc(doc(ownerDb, "leave_requests", "lv_owner"), {
      userUid: "owner_uid",
      employeeName: "owner",
      leaveType: "earned",
      startDate: "2027-01-10",
      endDate: "2027-01-12",
      daysCount: 3,
      reason: "Offsite",
      status: "pending",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    updateDoc(doc(ownerDb, "leave_requests", "lv_owner"), {
      status: "approved",
      reviewedByUid: "owner_uid",
      reviewedByName: "owner",
      reviewedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Employee CAN cancel own pending leave request, CANNOT approve own
  await assertSucceeds(
    setDoc(doc(empDb, "leave_requests", "lv_emp"), {
      userUid: "emp_uid",
      employeeName: "emp",
      leaveType: "sick",
      startDate: "2027-01-08",
      endDate: "2027-01-08",
      daysCount: 1,
      reason: "Fever",
      status: "pending",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    updateDoc(doc(empDb, "leave_requests", "lv_emp"), {
      status: "approved",
      reviewedByUid: "emp_uid",
      reviewedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertSucceeds(
    updateDoc(doc(empDb, "leave_requests", "lv_emp"), {
      status: "cancelled",
      updatedAt: serverTimestamp(),
    }),
  );
});

test("employees cannot edit performance/status and clients are blocked from employee records", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  await seedUser("emp_uid", "emp@agency.example", "employee");
  await seedUser("cli_uid", "cli@client.example", "client");

  const ownerDb = dbFor(ownerCtx());
  const empDb = dbFor(userCtx("emp_uid", "emp@agency.example"));
  const cliDb = dbFor(userCtx("cli_uid", "cli@client.example"));

  await assertSucceeds(
    setDoc(doc(ownerDb, "employees", "emp_1"), {
      employeeCode: "EMP-0001",
      userUid: "emp_uid",
      fullName: "Asha Rao",
      email: "emp@agency.example",
      phone: "9876543210",
      photoUrl: "",
      department: "Design",
      designation: "Senior Designer",
      joiningDate: "2025-06-01",
      status: "active",
      managerUid: "owner_uid",
      managerName: "owner",
      scheduleDays: ["MON", "TUE", "WED", "THU", "FRI"],
      scheduleStart: "09:30",
      scheduleEnd: "18:30",
      emergencyContactName: "Rao",
      emergencyContactPhone: "9876543211",
      teams: ["Brand"],
      performanceRating: 4,
      performanceNotes: "Strong delivery",
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Employee can update phone & emergency contact only
  await assertSucceeds(
    updateDoc(doc(empDb, "employees", "emp_1"), {
      phone: "9999988888",
      updatedAt: serverTimestamp(),
    }),
  );

  // Employee CANNOT alter own performanceRating
  await assertFails(
    updateDoc(doc(empDb, "employees", "emp_1"), {
      performanceRating: 5,
      updatedAt: serverTimestamp(),
    }),
  );

  // Client CANNOT read employees
  await assertFails(getDoc(doc(cliDb, "employees", "emp_1")));
});
