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
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
} = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/firestore");

const PROJECT_ID = "gen-lang-client-0897801897";
const DATABASE_ID = "ai-studio-android-agencyos-f67f9e01-b9a4-4a77-8b99-c026effd4db8";
const OWNER_EMAIL = "rishuguptaji876@gmail.com";

const sha256 = (v) => crypto.createHash("sha256").update(v).digest("hex");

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

test("moving lead to lost requires lostReason; hard delete is forbidden", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  const db = dbFor(ownerCtx());

  await assertSucceeds(
    setDoc(doc(db, "leads", "lead_1"), {
      name: "Asha Mehta",
      company: "Mehta Retail",
      phone: "+91 9820012345",
      email: "asha@mehtaretail.in",
      source: "Referral",
      service: "Web Redesign",
      estimatedValuePaise: 25000000,
      assigneeUid: "emp_a",
      assigneeName: "Emp A",
      followUpDate: "2026-12-30",
      notes: "Initial call",
      stage: "new",
      lostReason: "",
      convertedClientId: "",
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Lost without reason rejected
  await assertFails(
    updateDoc(doc(db, "leads", "lead_1"), {
      stage: "lost",
      lostReason: "",
      updatedAt: serverTimestamp(),
    }),
  );

  // Lost with reason accepted
  await assertSucceeds(
    updateDoc(doc(db, "leads", "lead_1"), {
      stage: "lost",
      lostReason: "Budget deferred to next quarter",
      updatedAt: serverTimestamp(),
    }),
  );

  // Hard delete blocked
  await assertFails(deleteDoc(doc(db, "leads", "lead_1")));
});

test("employees see ONLY assigned leads and assigned clients", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  await seedUser("emp_a", "a@agency.example", "employee");
  await seedUser("emp_b", "b@agency.example", "employee");

  const ownerDb = dbFor(ownerCtx());
  const empADb = dbFor(userCtx("emp_a", "a@agency.example"));

  await assertSucceeds(
    setDoc(doc(ownerDb, "leads", "lead_a"), {
      name: "Lead A",
      estimatedValuePaise: 100000,
      assigneeUid: "emp_a",
      stage: "qualified",
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertSucceeds(
    setDoc(doc(ownerDb, "leads", "lead_b"), {
      name: "Lead B",
      estimatedValuePaise: 200000,
      assigneeUid: "emp_b",
      stage: "qualified",
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  // Unfiltered list rejected for Employee
  await assertFails(getDocs(collection(empADb, "leads")));
  // Reading another employee's lead rejected
  await assertFails(getDoc(doc(empADb, "leads", "lead_b")));
  // Filtered query for own leads succeeds and returns ONLY lead_a
  const ownLeads = await assertSucceeds(
    getDocs(query(collection(empADb, "leads"), where("assigneeUid", "==", "emp_a"))),
  );
  assert.equal(ownLeads.size, 1);
  assert.equal(ownLeads.docs[0].id, "lead_a");

  // Same isolation for clients
  await assertSucceeds(
    setDoc(doc(ownerDb, "clients", "cli_a"), {
      clientCode: "CLT-0001",
      name: "Client A",
      accountManagerUid: "emp_a",
      status: "active",
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertSucceeds(
    setDoc(doc(ownerDb, "clients", "cli_b"), {
      clientCode: "CLT-0002",
      name: "Client B",
      accountManagerUid: "emp_b",
      status: "active",
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  await assertFails(getDocs(collection(empADb, "clients")));
  await assertFails(getDoc(doc(empADb, "clients", "cli_b")));
  const ownClients = await assertSucceeds(
    getDocs(query(collection(empADb, "clients"), where("accountManagerUid", "==", "emp_a"))),
  );
  assert.equal(ownClients.size, 1);
  assert.equal(ownClients.docs[0].id, "cli_a");
});

test("won lead conversion transaction creates client once and links existing client by email/phone", async () => {
  await seedUser("owner_uid", OWNER_EMAIL, "owner");
  const db = dbFor(ownerCtx());

  const lead1Ref = doc(db, "leads", "lead_w1");
  await assertSucceeds(
    setDoc(lead1Ref, {
      name: "Vikram Rao",
      company: "Rao Labs",
      email: "vikram@raolabs.in",
      phone: "9876543210",
      estimatedValuePaise: 50000000,
      stage: "won",
      convertedClientId: "",
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );

  const emailKeyRef = doc(db, "client_keys", `email_${sha256("vikram@raolabs.in")}`);
  const counterRef = doc(db, "counters", "client_code");

  async function convert(leadRef) {
    return runTransaction(db, async (tx) => {
      const leadSnap = await tx.get(leadRef);
      const data = leadSnap.data();
      if (data.convertedClientId) return { clientId: data.convertedClientId, reused: true };

      const keySnap = await tx.get(emailKeyRef);
      if (keySnap.exists()) {
        const existingId = keySnap.data().clientId;
        tx.update(leadRef, {
          convertedClientId: existingId,
          convertedAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
        return { clientId: existingId, reused: true };
      }

      const counterSnap = await tx.get(counterRef);
      const nextNum = counterSnap.exists() ? counterSnap.data().nextValue : 1;
      const clientCode = `CLT-${String(nextNum).padStart(4, "0")}`;
      const newClientRef = doc(collection(db, "clients"));

      if (counterSnap.exists()) {
        tx.update(counterRef, { nextValue: nextNum + 1, updatedAt: serverTimestamp() });
      } else {
        tx.set(counterRef, { nextValue: 2, updatedAt: serverTimestamp() });
      }
      tx.set(newClientRef, {
        clientCode,
        name: data.name,
        company: data.company,
        email: data.email,
        phone: data.phone,
        status: "active",
        sourceLeadId: leadRef.id,
        isArchived: false,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      tx.set(emailKeyRef, { clientId: newClientRef.id, kind: "email", createdAt: serverTimestamp() });
      tx.update(leadRef, {
        convertedClientId: newClientRef.id,
        convertedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      return { clientId: newClientRef.id, reused: false };
    });
  }

  const first = await assertSucceeds(convert(lead1Ref));
  const second = await assertSucceeds(convert(lead1Ref));
  assert.equal(first.reused, false);
  assert.equal(second.reused, true);
  assert.equal(first.clientId, second.clientId);

  const allClients = await getDocs(collection(db, "clients"));
  assert.equal(allClients.size, 1);

  // Second won lead with same email links to existing client (still only 1 client!)
  const lead2Ref = doc(db, "leads", "lead_w2");
  await assertSucceeds(
    setDoc(lead2Ref, {
      name: "Vikram Rao (Renewal)",
      company: "Rao Labs",
      email: "vikram@raolabs.in",
      phone: "9876543210",
      estimatedValuePaise: 30000000,
      stage: "won",
      convertedClientId: "",
      isArchived: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }),
  );
  const third = await assertSucceeds(convert(lead2Ref));
  assert.equal(third.reused, true);
  assert.equal(third.clientId, first.clientId);

  const allClientsAfter = await getDocs(collection(db, "clients"));
  assert.equal(allClientsAfter.size, 1);
});
