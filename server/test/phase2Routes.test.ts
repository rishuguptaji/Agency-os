import assert from "node:assert/strict";
import { test } from "node:test";
import {
  normalizeEmail,
  normalizePhoneDigits,
  Phase2Service,
  type ClientRecord,
  type CrmActivity,
  type LeadRecord,
  type Phase2Repository,
} from "../src/services/phase2Service.ts";
import type { AuthenticatedUser, PermissionCode, RoleCode } from "../src/types/auth.ts";

function makeActor(uid: string, empId: string | null, role: RoleCode, perms: PermissionCode[]): AuthenticatedUser {
  return {
    userId: uid,
    firebaseUid: `fb_${uid}`,
    email: `${uid}@agency.example`,
    fullName: uid,
    preferredLocale: "en",
    status: "active",
    roles: new Set([role]),
    permissions: new Set(perms),
    ownership: {
      employeeId: empId,
      clientId: role === "client" ? "cli_self" : null,
      managedProjectIds: new Set(),
      assignedProjectIds: new Set(),
      ledTeamMemberEmployeeIds: new Set(),
    },
  };
}

function makeMemoryRepo(): { repo: Phase2Repository; leads: LeadRecord[]; clients: ClientRecord[]; activities: CrmActivity[] } {
  const leads: LeadRecord[] = [];
  const clients: ClientRecord[] = [];
  const activities: CrmActivity[] = [];
  let seq = 1;

  const repo: Phase2Repository = {
    async runInTransaction(fn) {
      return fn({
        async listLeads({ assignedEmployeeId, includeArchived }) {
          return leads.filter((l) =>
            (includeArchived || !l.isArchived) &&
            (!assignedEmployeeId || l.assigneeEmployeeId === assignedEmployeeId),
          );
        },
        async getLeadById(id) { return leads.find((l) => l.id === id) ?? null; },
        async createLead(input) {
          const rec: LeadRecord = {
            ...input,
            id: `lead_${leads.length + 1}`,
            convertedClientId: null,
            isArchived: false,
            createdAt: new Date().toISOString(),
            updatedAt: new Date().toISOString(),
          };
          leads.push(rec);
          return rec;
        },
        async updateLead(id, patch) {
          const idx = leads.findIndex((l) => l.id === id);
          leads[idx] = { ...leads[idx]!, ...patch, updatedAt: new Date().toISOString() };
          return leads[idx]!;
        },
        async addLeadActivity(_leadId, actorUserId, type, note) {
          const a = { id: `act_${activities.length + 1}`, actorUserId, type, note, createdAt: new Date().toISOString() };
          activities.push(a);
          return a;
        },
        async listClients({ accountManagerEmployeeId, includeArchived }) {
          return clients.filter((c) =>
            (includeArchived || !c.isArchived) &&
            (!accountManagerEmployeeId || c.accountManagerEmployeeId === accountManagerEmployeeId),
          );
        },
        async getClientById(id) { return clients.find((c) => c.id === id) ?? null; },
        async findClientByEmailOrPhone(email, phone) {
          return clients.find((c) =>
            (email && normalizeEmail(c.email) === email) ||
            (phone && normalizePhoneDigits(c.phone) === phone),
          ) ?? null;
        },
        async nextClientCode() {
          const code = `CLT-${String(seq).padStart(4, "0")}`;
          seq += 1;
          return code;
        },
        async createClient(input) {
          const rec: ClientRecord = {
            ...input,
            id: `cli_${clients.length + 1}`,
            isArchived: false,
            createdAt: new Date().toISOString(),
            updatedAt: new Date().toISOString(),
          };
          clients.push(rec);
          return rec;
        },
        async updateClient(id, patch) {
          const idx = clients.findIndex((c) => c.id === id);
          clients[idx] = { ...clients[idx]!, ...patch, updatedAt: new Date().toISOString() };
          return clients[idx]!;
        },
        async addClientActivity(_clientId, actorUserId, type, note) {
          const a = { id: `act_${activities.length + 1}`, actorUserId, type, note, createdAt: new Date().toISOString() };
          activities.push(a);
          return a;
        },
      });
    },
  };

  return { repo, leads, clients, activities };
}

test("lost stage requires lostReason; converting twice creates zero duplicates; matching phone/email links existing client", async () => {
  const { repo, clients } = makeMemoryRepo();
  const svc = new Phase2Service(repo);
  const owner = makeActor("owner", "emp_owner", "owner", ["leads.read", "leads.write", "clients.read", "clients.write"]);

  const l1 = await svc.createLead(owner, {
    name: "Neha Kapoor",
    company: "Kapoor Foods",
    email: "NEHA@Kapoor.in",
    phone: "+91 98111 22334",
    estimatedValuePaise: 75000000,
    stage: "qualified",
  });

  await assert.rejects(() => svc.changeLeadStage(owner, l1.id, "lost", ""), { code: "LOST_REASON_REQUIRED" });
  await assert.rejects(() => svc.convertWonLead(owner, l1.id), { code: "LEAD_NOT_WON" });

  await svc.changeLeadStage(owner, l1.id, "won");
  const c1 = await svc.convertWonLead(owner, l1.id);
  const c2 = await svc.convertWonLead(owner, l1.id);
  assert.equal(c1.alreadyConverted, false);
  assert.equal(c2.alreadyConverted, true);
  assert.equal(c1.client.id, c2.client.id);
  assert.equal(c1.client.clientCode, "CLT-0001");
  assert.equal(clients.length, 1);

  // Second won lead matching normalized phone links instead of creating duplicate
  const l2 = await svc.createLead(owner, {
    name: "Neha Kapoor Branch",
    email: "branch@kapoor.in",
    phone: "919811122334",
    estimatedValuePaise: 20000000,
    stage: "won",
  });
  const c3 = await svc.convertWonLead(owner, l2.id);
  assert.equal(c3.reusedExisting, true);
  assert.equal(c3.client.id, c1.client.id);
  assert.equal(clients.length, 1);
});

test("employees see only their own assigned leads and clients", async () => {
  const { repo } = makeMemoryRepo();
  const svc = new Phase2Service(repo);
  const owner = makeActor("owner", "emp_owner", "owner", ["leads.read", "leads.write", "clients.read", "clients.write"]);
  const empA = makeActor("emp_a", "emp_a_id", "employee", ["leads.read", "leads.write", "clients.read"]);
  const empB = makeActor("emp_b", "emp_b_id", "employee", ["leads.read", "leads.write", "clients.read"]);
  const client = makeActor("cli", null, "client", ["portal.access"]);

  await svc.createLead(owner, { name: "A Lead", assigneeEmployeeId: "emp_a_id", estimatedValuePaise: 1000 });
  const bLead = await svc.createLead(owner, { name: "B Lead", assigneeEmployeeId: "emp_b_id", estimatedValuePaise: 2000 });

  const empALeads = await svc.listLeads(empA);
  assert.equal(empALeads.length, 1);
  assert.equal(empALeads[0]!.name, "A Lead");

  await assert.rejects(() => svc.changeLeadStage(empA, bLead.id, "contacted"), { statusCode: 403 });
  await assert.rejects(() => svc.listLeads(client), { statusCode: 403 });
  await assert.rejects(() => svc.convertWonLead(empB, bLead.id), { statusCode: 403 });
});
