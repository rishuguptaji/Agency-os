const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");
const {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  Timestamp,
} = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/firestore");

const PROJECT_ID = "gen-lang-client-0897801897";
const DATABASE_ID = "ai-studio-android-agencyos-f67f9e01-b9a4-4a77-8b99-c026effd4db8";
const rules = fs.readFileSync(path.join(__dirname, "firestore.rules"), "utf8");

let testEnv;

test.before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
      rules,
      host: "127.0.0.1",
      port: 8085,
    },
  });
});

test.after(async () => {
  await testEnv?.cleanup();
});

test.beforeEach(async () => {
  await testEnv.clearFirestore();
  const now = Timestamp.fromDate(new Date("2026-12-28T10:00:00Z"));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const users = [
      ["owner-1", "owner@agency.com", "owner"],
      ["emp-1", "emp@agency.com", "employee"],
      ["client-a", "a@client.com", "client"],
      ["client-b", "b@client.com", "client"],
    ];
    for (const [uid, email, role] of users) {
      await setDoc(doc(db, "users", uid), {
        userId: uid,
        email,
        displayName: uid,
        preferredLocale: "en",
        role,
        status: "active",
        createdAt: now,
        updatedAt: now,
      });
    }
    await setDoc(doc(db, "documents", "doc-client-a"), {
      title: "MSA Contract A",
      docType: "contract",
      folderId: "folder-a",
      linkedEntityType: "client",
      linkedEntityId: "c-a",
      clientUserUid: "client-a",
      ownerUid: "owner-1",
      mimeType: "application/pdf",
      sizeBytes: 24000,
      fileUrl: "https://files.example.com/msa-a.pdf",
      storagePath: "private/contracts/msa-a.pdf",
      isPublic: false,
      visibility: "client",
      allowDownloadRoleCodes: ["owner", "administrator", "client"],
      currentVersion: 1,
      isArchived: false,
      createdByUid: "owner-1",
      createdAt: now,
      updatedAt: now,
    });
    await setDoc(doc(db, "documents", "doc-client-a", "versions", "v1"), {
      versionNumber: 1,
      fileUrl: "https://files.example.com/msa-a.pdf",
      storagePath: "private/contracts/msa-a.pdf",
      mimeType: "application/pdf",
      sizeBytes: 24000,
      changeNote: "Initial upload",
      uploadedByUid: "owner-1",
      uploadedByEmail: "owner@agency.com",
      createdAt: now,
    });
    await setDoc(doc(db, "documents", "doc-emp-1"), {
      title: "Employee ID Proof",
      docType: "employee_doc",
      folderId: "",
      linkedEntityType: "employee",
      linkedEntityId: "emp-1",
      clientUserUid: "",
      ownerUid: "emp-1",
      mimeType: "application/pdf",
      sizeBytes: 12000,
      fileUrl: "https://files.example.com/emp1-id.pdf",
      storagePath: "private/hr/emp1-id.pdf",
      isPublic: false,
      visibility: "restricted",
      allowDownloadRoleCodes: ["owner", "administrator"],
      currentVersion: 1,
      isArchived: false,
      createdByUid: "owner-1",
      createdAt: now,
      updatedAt: now,
    });
    await setDoc(doc(db, "notifications", "notif-a"), {
      recipientUid: "client-a",
      eventType: "invoice_generated",
      title: "Invoice INV-0001 issued",
      body: "Please review your invoice.",
      entityType: "invoice",
      entityId: "inv-1",
      dedupeKey: "invoice_generated:inv-1:client-a",
      inAppStatus: "delivered",
      emailStatus: "not_configured",
      pushStatus: "not_configured",
      isRead: false,
      readAt: null,
      createdAt: now,
    });
  });
});

test("Phase 9: files with isPublic=true are rejected strictly", async () => {
  const owner = testEnv.authenticatedContext("owner-1", {
    email: "owner@agency.com",
    email_verified: true,
  });
  const now = Timestamp.fromDate(new Date("2026-12-28T11:00:00Z"));
  await assertFails(
    setDoc(doc(owner.firestore(), "documents", "doc-public"), {
      title: "Leaked Doc",
      docType: "general",
      folderId: "",
      linkedEntityType: "none",
      linkedEntityId: "",
      clientUserUid: "",
      ownerUid: "owner-1",
      mimeType: "application/pdf",
      sizeBytes: 1000,
      fileUrl: "https://files.example.com/leaked.pdf",
      storagePath: "public/leaked.pdf",
      isPublic: true,
      visibility: "internal",
      allowDownloadRoleCodes: ["owner"],
      currentVersion: 1,
      isArchived: false,
      createdByUid: "owner-1",
      createdAt: now,
      updatedAt: now,
    }),
  );
  await assertSucceeds(
    setDoc(doc(owner.firestore(), "documents", "doc-private"), {
      title: "Private Proposal",
      docType: "proposal",
      folderId: "",
      linkedEntityType: "none",
      linkedEntityId: "",
      clientUserUid: "",
      ownerUid: "owner-1",
      mimeType: "application/pdf",
      sizeBytes: 1500,
      fileUrl: "https://files.example.com/prop.pdf",
      storagePath: "private/prop.pdf",
      isPublic: false,
      visibility: "internal",
      allowDownloadRoleCodes: ["owner", "administrator"],
      currentVersion: 1,
      isArchived: false,
      createdByUid: "owner-1",
      createdAt: now,
      updatedAt: now,
    }),
  );
});

test("Phase 9: cross-client and employee document isolation enforced", async () => {
  const clientA = testEnv.authenticatedContext("client-a", {
    email: "a@client.com",
    email_verified: true,
  });
  const clientB = testEnv.authenticatedContext("client-b", {
    email: "b@client.com",
    email_verified: true,
  });
  const emp1 = testEnv.authenticatedContext("emp-1", {
    email: "emp@agency.com",
    email_verified: true,
  });

  // Client A can read own contract and its version
  await assertSucceeds(getDoc(doc(clientA.firestore(), "documents", "doc-client-a")));
  await assertSucceeds(getDoc(doc(clientA.firestore(), "documents", "doc-client-a", "versions", "v1")));

  // Client B cannot read Client A contract or version
  await assertFails(getDoc(doc(clientB.firestore(), "documents", "doc-client-a")));
  await assertFails(getDoc(doc(clientB.firestore(), "documents", "doc-client-a", "versions", "v1")));

  // Clients cannot read employee docs; owning employee can
  await assertFails(getDoc(doc(clientA.firestore(), "documents", "doc-emp-1")));
  await assertSucceeds(getDoc(doc(emp1.firestore(), "documents", "doc-emp-1")));
});

test("Phase 9: notifications and preferences strictly private per user", async () => {
  const clientA = testEnv.authenticatedContext("client-a", {
    email: "a@client.com",
    email_verified: true,
  });
  const clientB = testEnv.authenticatedContext("client-b", {
    email: "b@client.com",
    email_verified: true,
  });
  const now = Timestamp.fromDate(new Date("2026-12-28T11:30:00Z"));

  // Client A can read & mark own notification read; Client B denied
  await assertSucceeds(getDoc(doc(clientA.firestore(), "notifications", "notif-a")));
  await assertFails(getDoc(doc(clientB.firestore(), "notifications", "notif-a")));
  await assertSucceeds(
    updateDoc(doc(clientA.firestore(), "notifications", "notif-a"), {
      isRead: true,
      inAppStatus: "read",
      readAt: now,
    }),
  );

  // Self-only notification preferences
  await assertSucceeds(
    setDoc(doc(clientA.firestore(), "notification_preferences", "client-a"), {
      inAppEnabled: true,
      emailEnabled: false,
      pushEnabled: true,
      mutedEventTypes: ["task_due"],
      quietHoursStart: "22:00",
      quietHoursEnd: "08:00",
      updatedAt: now,
    }),
  );
  await assertFails(getDoc(doc(clientB.firestore(), "notification_preferences", "client-a")));
});
