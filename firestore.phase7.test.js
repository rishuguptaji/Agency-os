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
  doc,
  getDoc,
  getDocs,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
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

test("client A cannot read client B profile, documents, projects, milestones, deliverables, attachments, or requirements by ID", async () => {
  await seedUser("cli_a", "a@alpha.example", "client");
  await seedUser("cli_b", "b@beta.example", "client");
  await seedUser("pm_uid", "pm@agency.example", "project_manager");

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = dbFor(ctx);
    await setDoc(doc(db, "clients", "client_a"), {
      clientCode: "CLT-0001",
      name: "Alpha Corp",
      clientUserUid: "cli_a",
      status: "active",
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await setDoc(doc(db, "clients", "client_a", "documents", "doc_a"), {
      title: "Alpha NDA",
      category: "Agreement",
      url: "https://files.agency.example/alpha-nda.pdf",
      uploadedByUid: "owner_uid",
      createdAt: serverTimestamp(),
    });
    await setDoc(doc(db, "projects", "proj_a"), {
      projectCode: "PRJ-0001",
      name: "Alpha Website",
      clientId: "client_a",
      clientName: "Alpha Corp",
      clientUserUid: "cli_a",
      managerUid: "pm_uid",
      teamMemberUids: ["pm_uid"],
      startDate: "2026-12-01",
      deadline: "2027-01-31",
      priority: "high",
      status: "in_progress",
      progressPercent: 50,
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await setDoc(doc(db, "projects", "proj_a", "attachments", "att_a"), {
      title: "Alpha Wireframe",
      category: "Design",
      url: "https://files.agency.example/alpha-wireframe.pdf",
      uploadedByUid: "pm_uid",
      createdAt: serverTimestamp(),
    });
    await setDoc(doc(db, "projects", "proj_a", "requirements", "req_a"), {
      title: "Add Hindi checkout copy",
      details: "Support bilingual checkout",
      priority: "medium",
      status: "open",
      attachmentUrl: "https://files.agency.example/alpha-req.pdf",
      submittedByUid: "cli_a",
      submittedByEmail: "a@alpha.example",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  });

  const dbA = dbFor(userCtx("cli_a", "a@alpha.example"));
  const dbB = dbFor(userCtx("cli_b", "b@beta.example"));

  // Client A can read own profile, document, project, attachment, requirement, and update own contact info
  await assertSucceeds(getDoc(doc(dbA, "clients", "client_a")));
  await assertSucceeds(getDoc(doc(dbA, "clients", "client_a", "documents", "doc_a")));
  await assertSucceeds(getDoc(doc(dbA, "projects", "proj_a")));
  await assertSucceeds(getDoc(doc(dbA, "projects", "proj_a", "attachments", "att_a")));
  await assertSucceeds(getDoc(doc(dbA, "projects", "proj_a", "requirements", "req_a")));
  await assertSucceeds(
    updateDoc(doc(dbA, "clients", "client_a"), {
      phone: "+919999900001",
      updatedAt: serverTimestamp(),
    }),
  );

  // Client A cannot tamper with status or clientUserUid
  await assertFails(
    updateDoc(doc(dbA, "clients", "client_a"), {
      clientUserUid: "cli_b",
      updatedAt: serverTimestamp(),
    }),
  );

  // Client B CANNOT read or write ANY of Client A's records or files by guessing IDs
  await assertFails(getDoc(doc(dbB, "clients", "client_a")));
  await assertFails(getDoc(doc(dbB, "clients", "client_a", "documents", "doc_a")));
  await assertFails(getDoc(doc(dbB, "projects", "proj_a")));
  await assertFails(getDoc(doc(dbB, "projects", "proj_a", "attachments", "att_a")));
  await assertFails(getDoc(doc(dbB, "projects", "proj_a", "requirements", "req_a")));
  await assertFails(
    setDoc(doc(dbB, "projects", "proj_a", "requirements", "req_spoof"), {
      title: "Injected requirement",
      priority: "urgent",
      status: "open",
      submittedByUid: "cli_b",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    setDoc(doc(dbB, "projects", "proj_a", "attachments", "att_spoof"), {
      title: "Spoof upload",
      category: "File",
      url: "https://files.agency.example/spoof.pdf",
      uploadedByUid: "cli_b",
      createdAt: serverTimestamp(),
    }),
  );
  await assertFails(
    setDoc(doc(dbB, "clients", "client_a", "documents", "doc_spoof"), {
      title: "Spoof doc",
      category: "File",
      url: "https://files.agency.example/spoof2.pdf",
      uploadedByUid: "cli_b",
      createdAt: serverTimestamp(),
    }),
  );
});

test("client A cannot read client B invoices, draft invoices, or payment receipts", async () => {
  await seedUser("cli_a", "a@alpha.example", "client");
  await seedUser("cli_b", "b@beta.example", "client");
  await seedUser("acc_uid", "acc@agency.example", "accountant");

  const accDb = dbFor(userCtx("acc_uid", "acc@agency.example"));
  const dbA = dbFor(userCtx("cli_a", "a@alpha.example"));
  const dbB = dbFor(userCtx("cli_b", "b@beta.example"));

  await assertSucceeds(
    setDoc(doc(accDb, "invoices", "inv_a_sent"), {
      invoiceNumber: "INV-0001",
      clientId: "client_a",
      clientUserUid: "cli_a",
      clientName: "Alpha Corp",
      status: "sent",
      currency: "INR",
      subtotalPaise: 100000,
      taxPaise: 18000,
      totalPaise: 118000,
      paidPaise: 50000,
      issueDate: "2026-12-01",
      dueDate: "2026-12-31",
      pdfUrl: "https://files.agency.example/inv-0001.pdf",
      createdByUid: "acc_uid",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  await assertSucceeds(
    setDoc(doc(accDb, "invoices", "inv_a_draft"), {
      invoiceNumber: "INV-0002",
      clientId: "client_a",
      clientUserUid: "cli_a",
      status: "draft",
      currency: "INR",
      subtotalPaise: 50000,
      taxPaise: 9000,
      totalPaise: 59000,
      paidPaise: 0,
      issueDate: "2026-12-10",
      dueDate: "2026-12-31",
      createdByUid: "acc_uid",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  await assertSucceeds(
    setDoc(doc(accDb, "payments", "pay_a_1"), {
      receiptNumber: "RCP-0001",
      invoiceId: "inv_a_sent",
      invoiceNumber: "INV-0001",
      clientId: "client_a",
      clientUserUid: "cli_a",
      clientName: "Alpha Corp",
      amountPaise: 50000,
      currency: "INR",
      paymentDate: "2026-12-12",
      method: "upi",
      reference: "UTR123456",
      receiptUrl: "https://files.agency.example/rcp-0001.pdf",
      recordedByUid: "acc_uid",
      createdAt: serverTimestamp(),
    }),
  );

  // Client A sees sent invoice and own receipt, NEVER draft invoice
  await assertSucceeds(getDoc(doc(dbA, "invoices", "inv_a_sent")));
  await assertFails(getDoc(doc(dbA, "invoices", "inv_a_draft")));
  await assertSucceeds(getDoc(doc(dbA, "payments", "pay_a_1")));

  // Client B is completely blocked from Client A invoices and receipts
  await assertFails(getDoc(doc(dbB, "invoices", "inv_a_sent")));
  await assertFails(getDoc(doc(dbB, "payments", "pay_a_1")));

  // Scoped list works for A, blocked for B when querying A's clientUserUid
  const aInvoices = await assertSucceeds(
    getDocs(
      query(
        collection(dbA, "invoices"),
        where("clientUserUid", "==", "cli_a"),
        where("status", "in", ["sent", "partially_paid", "paid", "overdue", "cancelled"]),
      ),
    ),
  );
  assert.equal(aInvoices.size, 1);

  await assertFails(
    getDocs(query(collection(dbB, "invoices"), where("clientUserUid", "==", "cli_a"))),
  );
});

test("clients cannot read internal rooms, other clients' conversations, or internal messages; read receipts work", async () => {
  await seedUser("cli_a", "a@alpha.example", "client");
  await seedUser("cli_b", "b@beta.example", "client");
  await seedUser("emp_uid", "emp@agency.example", "employee");

  const ownerDb = dbFor(ownerCtx());
  const empDb = dbFor(userCtx("emp_uid", "emp@agency.example"));
  const dbA = dbFor(userCtx("cli_a", "a@alpha.example"));
  const dbB = dbFor(userCtx("cli_b", "b@beta.example"));

  // Internal staff room
  await assertSucceeds(
    setDoc(doc(ownerDb, "conversations", "conv_internal"), {
      kind: "internal",
      title: "Delivery Sync",
      participantUids: ["owner_uid", "emp_uid"],
      readByUids: ["owner_uid"],
      createdByUid: "owner_uid",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Client A direct room
  await assertSucceeds(
    setDoc(doc(ownerDb, "conversations", "conv_cli_a"), {
      kind: "client",
      title: "Alpha Support",
      clientId: "client_a",
      clientUserUid: "cli_a",
      participantUids: ["owner_uid", "cli_a"],
      readByUids: ["owner_uid"],
      createdByUid: "owner_uid",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  await assertSucceeds(
    setDoc(doc(ownerDb, "conversations", "conv_cli_a", "messages", "msg_1"), {
      senderUid: "owner_uid",
      senderName: "Owner",
      senderRole: "owner",
      body: "Welcome to your portal!",
      isInternal: false,
      attachmentTitle: "Onboarding Guide",
      attachmentUrl: "https://files.agency.example/alpha-guide.pdf",
      readByUids: ["owner_uid"],
      createdAt: serverTimestamp(),
    }),
  );

  // Employee can read internal room
  await assertSucceeds(getDoc(doc(empDb, "conversations", "conv_internal")));

  // Client A can read own room + message and mark message read
  await assertSucceeds(getDoc(doc(dbA, "conversations", "conv_cli_a")));
  await assertSucceeds(getDoc(doc(dbA, "conversations", "conv_cli_a", "messages", "msg_1")));
  await assertSucceeds(
    updateDoc(doc(dbA, "conversations", "conv_cli_a", "messages", "msg_1"), {
      readByUids: ["owner_uid", "cli_a"],
    }),
  );

  // Client A cannot read internal room
  await assertFails(getDoc(doc(dbA, "conversations", "conv_internal")));

  // Client B CANNOT read Client A's room or message file link
  await assertFails(getDoc(doc(dbB, "conversations", "conv_cli_a")));
  await assertFails(getDoc(doc(dbB, "conversations", "conv_cli_a", "messages", "msg_1")));
  await assertFails(
    setDoc(doc(dbB, "conversations", "conv_cli_a", "messages", "msg_spoof"), {
      senderUid: "cli_b",
      body: "Hijack attempt",
      isInternal: false,
      readByUids: ["cli_b"],
      createdAt: serverTimestamp(),
    }),
  );
});

test("owning client can approve clientVisible milestones and log approval + activity; hidden fields and other clients are blocked", async () => {
  await seedUser("cli_a", "a@alpha.example", "client");
  await seedUser("cli_b", "b@beta.example", "client");
  await seedUser("pm_uid", "pm@agency.example", "project_manager");

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = dbFor(ctx);
    await setDoc(doc(db, "projects", "proj_a"), {
      projectCode: "PRJ-0001",
      name: "Alpha Website",
      clientId: "client_a",
      clientName: "Alpha Corp",
      clientUserUid: "cli_a",
      managerUid: "pm_uid",
      teamMemberUids: ["pm_uid"],
      startDate: "2026-12-01",
      deadline: "2027-01-31",
      priority: "high",
      status: "in_progress",
      progressPercent: 50,
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await setDoc(doc(db, "projects", "proj_a", "milestones", "ms_visible"), {
      title: "Homepage Design",
      description: "Final desktop and mobile hero layouts",
      dueDate: "2026-12-20",
      status: "in_progress",
      progressPercent: 80,
      clientVisible: true,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await setDoc(doc(db, "projects", "proj_a", "milestones", "ms_hidden"), {
      title: "Internal QA Audit",
      description: "Staff-only security checklist",
      dueDate: "2026-12-25",
      status: "in_progress",
      progressPercent: 40,
      clientVisible: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  });

  const dbA = dbFor(userCtx("cli_a", "a@alpha.example"));
  const dbB = dbFor(userCtx("cli_b", "b@beta.example"));

  // Client A cannot approve hidden milestone or tamper with fields / non-100 progress
  await assertFails(
    updateDoc(doc(dbA, "projects", "proj_a", "milestones", "ms_hidden"), {
      status: "completed",
      progressPercent: 100,
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    updateDoc(doc(dbA, "projects", "proj_a", "milestones", "ms_visible"), {
      title: "Tampered Title",
      status: "completed",
      progressPercent: 100,
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(
    updateDoc(doc(dbA, "projects", "proj_a", "milestones", "ms_visible"), {
      status: "completed",
      progressPercent: 90,
      updatedAt: serverTimestamp(),
    }),
  );

  // Client B cannot approve Client A's visible milestone
  await assertFails(
    updateDoc(doc(dbB, "projects", "proj_a", "milestones", "ms_visible"), {
      status: "completed",
      progressPercent: 100,
      updatedAt: serverTimestamp(),
    }),
  );

  // Owning client A can approve own visible milestone + write approval + activity records
  await assertSucceeds(
    updateDoc(doc(dbA, "projects", "proj_a", "milestones", "ms_visible"), {
      status: "completed",
      progressPercent: 100,
      updatedAt: serverTimestamp(),
    }),
  );
  await assertSucceeds(
    setDoc(doc(dbA, "projects", "proj_a", "approvals", "app_ms_1"), {
      deliverableId: "ms_ms_visible",
      deliverableTitle: "[Milestone] Homepage Design",
      decision: "approved",
      comment: "Looks great, approved.",
      decidedByUid: "cli_a",
      decidedByEmail: "a@alpha.example",
      decidedByRole: "client",
      decidedAt: serverTimestamp(),
    }),
  );
  await assertSucceeds(
    setDoc(doc(dbA, "projects", "proj_a", "activities", "act_ms_1"), {
      type: "approval_recorded",
      note: "Approved milestone Homepage Design",
      actorUid: "cli_a",
      actorEmail: "a@alpha.example",
      createdAt: serverTimestamp(),
    }),
  );
});

