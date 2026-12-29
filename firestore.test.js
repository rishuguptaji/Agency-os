const assert = require("node:assert/strict");
const crypto = require("node:crypto");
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
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
} = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/firestore");

const PROJECT_ID = "gen-lang-client-0897801897";
const DATABASE_ID = "ai-studio-android-agencyos-f67f9e01-b9a4-4a77-8b99-c026effd4db8";
const OWNER_EMAIL = "rishuguptaji876@gmail.com";

const sha256 = (email) =>
  crypto.createHash("sha256").update(email.trim().toLowerCase()).digest("hex");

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
  testEnv.authenticatedContext("owner_uid", {
    email: OWNER_EMAIL,
    email_verified: true,
  });

const userCtx = (uid, email, verified = true) =>
  testEnv.authenticatedContext(uid, {
    email,
    email_verified: verified,
  });

const futureTs = () => Timestamp.fromMillis(Date.now() + 7 * 24 * 3600 * 1000);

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

test("unauthenticated and uninvited users cannot access agency data", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");

  const anonDb = dbFor(testEnv.unauthenticatedContext());
  await assertFails(getDoc(doc(anonDb, "agency_settings", "general")));
  await assertFails(getDoc(doc(anonDb, "agency_settings", "finance")));
  await assertFails(getDoc(doc(anonDb, "agency_settings", "security")));
  await assertFails(getDocs(collection(anonDb, "users")));

  const strangerDb = dbFor(userCtx("stranger_uid", "stranger@example.com", true));
  await assertFails(getDoc(doc(strangerDb, "agency_settings", "general")));
  await assertFails(
    setDoc(doc(strangerDb, "users", "stranger_uid"), {
      userId: "stranger_uid",
      email: "stranger@example.com",
      displayName: "Stranger",
      preferredLocale: "en",
      role: "employee",
      status: "active",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
});

test("owner invites employee; verified invitee claims account and cannot escalate role", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  const ownerDb = dbFor(ownerCtx());
  const inviteEmail = "dev@agency.example";
  const inviteId = sha256(inviteEmail);

  await assertSucceeds(
    setDoc(doc(ownerDb, "invitations", inviteId), {
      email: inviteEmail,
      displayName: "Riya Dev",
      role: "employee",
      status: "pending",
      invitedByUid: "owner_uid",
      invitedByEmail: OWNER_EMAIL,
      expiresAt: futureTs(),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Invitee with wrong role is rejected
  const devDb = dbFor(userCtx("dev_uid", inviteEmail, true));
  await assertSucceeds(getDoc(doc(devDb, "invitations", inviteId)));
  await assertFails(
    setDoc(doc(devDb, "users", "dev_uid"), {
      userId: "dev_uid",
      email: inviteEmail,
      displayName: "Riya Dev",
      preferredLocale: "en",
      role: "owner",
      status: "active",
      inviteId,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Invitee with exact invited role succeeds
  await assertSucceeds(
    setDoc(doc(devDb, "users", "dev_uid"), {
      userId: "dev_uid",
      email: inviteEmail,
      displayName: "Riya Dev",
      preferredLocale: "en",
      role: "employee",
      status: "active",
      inviteId,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertSucceeds(
    updateDoc(doc(devDb, "invitations", inviteId), {
      status: "accepted",
      acceptedByUid: "dev_uid",
      acceptedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Employee cannot self-promote or invite others
  await assertFails(
    updateDoc(doc(devDb, "users", "dev_uid"), {
      role: "administrator",
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(getDocs(collection(devDb, "invitations")));
});

test("deactivated user is blocked immediately on settings, AI sessions, and profile updates", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  await seedUser("emp_uid", "emp@agency.example", "employee", "active");

  const ownerDb = dbFor(ownerCtx());
  const empDb = dbFor(userCtx("emp_uid", "emp@agency.example"));

  await assertSucceeds(
    setDoc(doc(ownerDb, "agency_settings", "general"), {
      agencyName: "AgencyOS",
      stateCode: "27",
      timezone: "Asia/Kolkata",
      defaultLanguage: "en",
      workingDays: ["MON", "TUE", "WED", "THU", "FRI"],
      workStartTime: "09:30",
      workEndTime: "18:30",
      updatedAt: serverTimestamp(),
    }),
  );

  // Active employee can read general settings and create AI session
  await assertSucceeds(getDoc(doc(empDb, "agency_settings", "general")));
  await assertSucceeds(
    setDoc(doc(empDb, "users", "emp_uid", "ai_sessions", "sess1"), {
      userId: "emp_uid",
      prompt: "Plan sprint",
      response: "Sprint plan",
      modelName: "gemini-4-carbon",
      thinkingLevel: "HIGH",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Owner deactivates employee
  await assertSucceeds(
    updateDoc(doc(ownerDb, "users", "emp_uid"), {
      status: "suspended",
      deactivatedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Deactivated user can still read own status doc (for immediate UI lockout)
  const ownSnap = await assertSucceeds(getDoc(doc(empDb, "users", "emp_uid")));
  assert.equal(ownSnap.data().status, "suspended");

  // Deactivated user is IMMEDIATELY blocked from everything else
  await assertFails(getDoc(doc(empDb, "agency_settings", "general")));
  await assertFails(getDoc(doc(empDb, "users", "emp_uid", "ai_sessions", "sess1")));
  await assertFails(getDocs(collection(empDb, "users", "emp_uid", "ai_sessions")));
  await assertFails(
    updateDoc(doc(empDb, "users", "emp_uid"), {
      preferredLocale: "hi",
      updatedAt: serverTimestamp(),
    }),
  );
});

test("role segregation: Admin blocked from finance, security, and Owner accounts; Accountant allowed finance only", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  await seedUser("admin_uid", "admin@agency.example", "administrator");
  await seedUser("acct_uid", "acct@agency.example", "accountant");
  await seedUser("client_uid", "client@agency.example", "client");

  const ownerDb = dbFor(ownerCtx());
  const adminDb = dbFor(userCtx("admin_uid", "admin@agency.example"));
  const acctDb = dbFor(userCtx("acct_uid", "acct@agency.example"));
  const clientDb = dbFor(userCtx("client_uid", "client@agency.example"));

  // General settings: Admin can write; Accountant & Client cannot
  await assertSucceeds(
    setDoc(doc(adminDb, "agency_settings", "general"), {
      agencyName: "AgencyOS Studio",
      logoUrl: "https://example.com/logo.png",
      address: "Mumbai",
      stateName: "Maharashtra",
      stateCode: "27",
      contactEmail: "hello@agency.example",
      contactPhone: "+91-9876543210",
      website: "https://agency.example",
      timezone: "Asia/Kolkata",
      defaultLanguage: "en",
      workingDays: ["MON", "TUE", "WED", "THU", "FRI"],
      workStartTime: "09:30",
      workEndTime: "18:30",
      updatedByUid: "admin_uid",
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    updateDoc(doc(acctDb, "agency_settings", "general"), {
      agencyName: "Hacked",
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    updateDoc(doc(clientDb, "agency_settings", "general"), {
      agencyName: "Hacked",
      updatedAt: serverTimestamp(),
    }),
  );

  // Finance settings: Accountant & Owner can write; Admin & Client REJECTED
  await assertSucceeds(
    setDoc(doc(acctDb, "agency_settings", "finance"), {
      currency: "INR",
      gstin: "27ABCDE1234F1Z5",
      invoicePrefix: "AOS",
      fiscalYearStartMonth: 4,
      defaultGstRateBps: 1800,
      paymentTermsDays: 30,
      bankDetailsNote: "ICICI Current Account",
      updatedByUid: "acct_uid",
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(getDoc(doc(adminDb, "agency_settings", "finance")));
  await assertFails(
    updateDoc(doc(adminDb, "agency_settings", "finance"), {
      invoicePrefix: "BAD",
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(getDoc(doc(clientDb, "agency_settings", "finance")));

  // Security settings: Owner ONLY writable; Admin & Accountant REJECTED
  await assertSucceeds(
    setDoc(doc(ownerDb, "agency_settings", "security"), {
      sessionTimeoutMinutes: 60,
      requireMfaForAdmins: true,
      passwordMinLength: 12,
      inviteExpiryDays: 7,
      enforceVerifiedEmail: true,
      updatedByUid: "owner_uid",
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    updateDoc(doc(adminDb, "agency_settings", "security"), {
      sessionTimeoutMinutes: 1440,
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    updateDoc(doc(acctDb, "agency_settings", "security"), {
      sessionTimeoutMinutes: 1440,
      updatedAt: serverTimestamp(),
    }),
  );

  // Admin cannot deactivate Owner or invite an Owner
  await assertFails(
    updateDoc(doc(adminDb, "users", "owner_uid"), {
      status: "suspended",
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    setDoc(doc(adminDb, "invitations", sha256("fakeowner@agency.example")), {
      email: "fakeowner@agency.example",
      displayName: "Fake Owner",
      role: "owner",
      status: "pending",
      invitedByUid: "admin_uid",
      invitedByEmail: "admin@agency.example",
      expiresAt: futureTs(),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
});

test("audit_logs are append-only for Owner/Admin/Accountant and immutable", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  await seedUser("admin_uid", "admin@agency.example", "administrator");
  await seedUser("emp_uid", "emp@agency.example", "employee");

  const ownerDb = dbFor(ownerCtx());
  const adminDb = dbFor(userCtx("admin_uid", "admin@agency.example"));
  const empDb = dbFor(userCtx("emp_uid", "emp@agency.example"));

  await assertSucceeds(
    setDoc(doc(adminDb, "audit_logs", "log_1"), {
      actorUid: "admin_uid",
      actorEmail: "admin@agency.example",
      action: "USER_INVITED",
      targetType: "invitation",
      targetId: "abc123",
      summary: "Invited employee",
      createdAt: serverTimestamp(),
    }),
  );

  // Employee cannot read or forge audit logs
  await assertFails(getDocs(collection(empDb, "audit_logs")));
  await assertFails(
    setDoc(doc(empDb, "audit_logs", "log_2"), {
      actorUid: "emp_uid",
      actorEmail: "emp@agency.example",
      action: "FORGED",
      targetType: "user",
      targetId: "emp_uid",
      summary: "Forged",
      createdAt: serverTimestamp(),
    }),
  );

  // Even Owner cannot update or delete existing audit logs
  await assertSucceeds(getDoc(doc(ownerDb, "audit_logs", "log_1")));
  await assertFails(
    updateDoc(doc(ownerDb, "audit_logs", "log_1"), {
      summary: "Tampered",
    }),
  );
  await assertFails(deleteDoc(doc(ownerDb, "audit_logs", "log_1")));
});
