import assert from "node:assert/strict";
import { test } from "node:test";
import { AuthService } from "../src/services/authService.ts";
import {
  Phase1Service,
  type AgencyFinanceSettingsInput,
  type AgencyGeneralSettingsInput,
  type AgencySecuritySettingsInput,
  type AuditLogEntry,
  type InvitationRecord,
  type ManagedUserRecord,
  type Phase1Repository,
} from "../src/services/phase1Service.ts";
import { hasPermission } from "../src/services/ownershipService.ts";
import type { AuthenticatedUser, PermissionCode, RoleCode } from "../src/types/auth.ts";

const ROLE_PERMS: Record<RoleCode, PermissionCode[]> = {
  owner: [
    "users.manage_owners", "settings.security", "settings.finance", "settings.agency",
    "users.invite", "users.view", "audit_logs.view",
  ],
  administrator: [
    "settings.agency", "users.invite", "users.view", "audit_logs.view",
  ],
  project_manager: ["projects.read", "projects.write", "tasks.read", "tasks.write"],
  team_leader: ["projects.read", "tasks.read", "tasks.review"],
  employee: ["projects.read", "tasks.read", "tasks.write"],
  accountant: ["settings.finance", "invoices.read", "invoices.write", "reports.finance"],
  client: ["portal.access", "projects.read", "invoices.read"],
};

function makeActor(uid: string, role: RoleCode, email = `${role}@agency.example`): AuthenticatedUser {
  return {
    userId: uid,
    firebaseUid: `fb_${uid}`,
    email,
    fullName: role,
    preferredLocale: "en",
    status: "active",
    roles: new Set([role]),
    permissions: new Set(ROLE_PERMS[role]),
    ownership: {
      employeeId: role === "client" ? null : `emp_${uid}`,
      clientId: role === "client" ? `cli_${uid}` : null,
      managedProjectIds: new Set(),
      assignedProjectIds: new Set(),
      ledTeamMemberEmployeeIds: new Set(),
    },
  };
}

function createInMemoryPhase1Repo(): {
  repo: Phase1Repository;
  users: Map<string, ManagedUserRecord>;
  invites: Map<string, InvitationRecord>;
  logs: AuditLogEntry[];
} {
  const users = new Map<string, ManagedUserRecord>([
    ["u_owner", { id: "u_owner", email: "owner@agency.example", fullName: "Owner", role: "owner", status: "active", preferredLocale: "en", deactivatedAt: null, updatedAt: new Date().toISOString() }],
    ["u_admin", { id: "u_admin", email: "admin@agency.example", fullName: "Admin", role: "administrator", status: "active", preferredLocale: "en", deactivatedAt: null, updatedAt: new Date().toISOString() }],
    ["u_emp", { id: "u_emp", email: "emp@agency.example", fullName: "Emp", role: "employee", status: "active", preferredLocale: "en", deactivatedAt: null, updatedAt: new Date().toISOString() }],
  ]);
  const invites = new Map<string, InvitationRecord>();
  const logs: AuditLogEntry[] = [];
  let general: AgencyGeneralSettingsInput = {
    agencyName: "AgencyOS",
    stateCode: "27",
    timezone: "Asia/Kolkata",
    defaultLanguage: "en",
    workingDays: ["MON", "TUE", "WED", "THU", "FRI"],
    workStartTime: "09:30",
    workEndTime: "18:30",
  };
  let finance: AgencyFinanceSettingsInput = {
    currency: "INR",
    invoicePrefix: "AOS",
    fiscalYearStartMonth: 4,
    defaultGstRateBps: 1800,
    paymentTermsDays: 30,
  };
  let security: AgencySecuritySettingsInput = {
    sessionTimeoutMinutes: 60,
    requireMfaForAdmins: false,
    passwordMinLength: 10,
    inviteExpiryDays: 7,
    enforceVerifiedEmail: true,
  };

  const repo: Phase1Repository = {
    async listUsers() { return Array.from(users.values()); },
    async findUserById(id) { return users.get(id) ?? null; },
    async updateUserRole(id, role) {
      const u = users.get(id)!;
      const next = { ...u, role, updatedAt: new Date().toISOString() };
      users.set(id, next);
      return next;
    },
    async updateUserStatus(id, status, deactivatedAt) {
      const u = users.get(id)!;
      const next = { ...u, status, deactivatedAt, updatedAt: new Date().toISOString() };
      users.set(id, next);
      return next;
    },
    async listInvitations() { return Array.from(invites.values()); },
    async createInvitation(input) {
      const rec: InvitationRecord = {
        id: `inv_${invites.size + 1}`,
        email: input.email,
        displayName: input.displayName,
        role: input.role,
        status: "pending",
        invitedByUid: input.invitedByUid,
        expiresAt: input.expiresAt,
        createdAt: new Date().toISOString(),
      };
      invites.set(rec.id, rec);
      return rec;
    },
    async revokeInvitation(id) {
      const found = invites.get(id);
      if (!found) return null;
      const next = { ...found, status: "revoked" as const };
      invites.set(id, next);
      return next;
    },
    async findInvitationById(id) { return invites.get(id) ?? null; },
    async getGeneralSettings() { return general; },
    async saveGeneralSettings(s) { general = s; return general; },
    async getFinanceSettings() { return finance; },
    async saveFinanceSettings(s) { finance = s; return finance; },
    async getSecuritySettings() { return security; },
    async saveSecuritySettings(s) { security = s; return security; },
    async listAuditLogs(limit) { return logs.slice(-limit); },
    async appendAuditLog(entry) {
      logs.push({ ...entry, id: `log_${logs.length + 1}`, createdAt: new Date().toISOString() });
    },
  };

  return { repo, users, invites, logs };
}

test("uninvited user and deactivated user are rejected immediately by AuthService", async () => {
  const uninvitedAuth = new AuthService(
    {
      async verifyBearerToken() {
        return { uid: "new_uid", email: "nobody@example.com", emailVerified: true, displayName: "Nobody" };
      },
    },
    {
      async findUserByFirebaseUid() { return null; },
      async findUserByEmail() { return null; },
      async linkFirebaseUid() {},
      async loadRolesAndPermissions() { return { roles: new Set(), permissions: new Set() }; },
      async loadOwnershipContext() {
        return { employeeId: null, clientId: null, managedProjectIds: new Set(), assignedProjectIds: new Set(), ledTeamMemberEmployeeIds: new Set() };
      },
      async createInitialOwnerIfAbsent() { return false; },
      async writeAuditLog() {},
    },
    { initialOwnerEmail: "owner@agency.example", initialOwnerFirebaseUid: "owner_uid" },
  );
  await assert.rejects(() => uninvitedAuth.authenticateToken("valid_test_token_1234567890", { ipAddress: null, userAgent: null }), {
    code: "NO_PUBLIC_SIGNUP",
  });

  const suspendedAuth = new AuthService(
    {
      async verifyBearerToken() {
        return { uid: "emp_uid", email: "emp@agency.example", emailVerified: true, displayName: "Emp" };
      },
    },
    {
      async findUserByFirebaseUid() {
        return { id: "u_emp", firebaseUid: "emp_uid", email: "emp@agency.example", fullName: "Emp", preferredLocale: "en", status: "suspended", archivedAt: null };
      },
      async findUserByEmail() { return null; },
      async linkFirebaseUid() {},
      async loadRolesAndPermissions() { return { roles: new Set(["employee"]), permissions: new Set(["tasks.read"]) }; },
      async loadOwnershipContext() {
        return { employeeId: "e1", clientId: null, managedProjectIds: new Set(), assignedProjectIds: new Set(), ledTeamMemberEmployeeIds: new Set() };
      },
      async createInitialOwnerIfAbsent() { return false; },
      async writeAuditLog() {},
    },
    { initialOwnerEmail: "owner@agency.example", initialOwnerFirebaseUid: "owner_uid" },
  );
  await assert.rejects(() => suspendedAuth.authenticateToken("valid_test_token_1234567890", { ipAddress: null, userAgent: null }), {
    code: "ACCOUNT_SUSPENDED",
  });
});

test("every role is rejected on forbidden Phase 1 endpoints", async () => {
  const { repo } = createInMemoryPhase1Repo();
  const svc = new Phase1Service(repo);

  const rolesToRejectOnSecurity: RoleCode[] = [
    "administrator", "project_manager", "team_leader", "employee", "accountant", "client",
  ];
  for (const role of rolesToRejectOnSecurity) {
    const actor = makeActor(`id_${role}`, role);
    await assert.rejects(() => svc.getSecuritySettings(actor), { statusCode: 403 });
    await assert.rejects(
      () => svc.updateSecuritySettings(actor, { sessionTimeoutMinutes: 30, requireMfaForAdmins: true, passwordMinLength: 10, inviteExpiryDays: 7, enforceVerifiedEmail: true }),
      { statusCode: 403 },
    );
  }

  // Administrator is blocked from finance settings, Owner invite/role/deactivation
  const admin = makeActor("u_admin", "administrator");
  await assert.rejects(() => svc.getFinanceSettings(admin), { statusCode: 403 });
  await assert.rejects(
    () => svc.createInvitation(admin, { email: "x@agency.example", displayName: "X", role: "owner" }),
    { statusCode: 403 },
  );
  await assert.rejects(() => svc.setUserStatus(admin, "u_owner", "suspended"), { statusCode: 403 });

  // Accountant can edit finance, blocked from user invites & general agency settings
  const acct = makeActor("u_acct", "accountant");
  await svc.updateFinanceSettings(acct, {
    currency: "INR", invoicePrefix: "INV", gstin: "27ABCDE1234F1Z5", fiscalYearStartMonth: 4, defaultGstRateBps: 1800, paymentTermsDays: 15,
  });
  await assert.rejects(() => svc.listUsers(acct), { statusCode: 403 });
  await assert.rejects(() => svc.updateGeneralSettings(acct, { agencyName: "No", stateCode: "27", workingDays: ["MON"], workStartTime: "09:00", workEndTime: "18:00" }), { statusCode: 403 });

  // PM, Team Leader, Employee, Client blocked from admin endpoints
  for (const role of ["project_manager", "team_leader", "employee", "client"] as RoleCode[]) {
    const actor = makeActor(`id_${role}`, role);
    await assert.rejects(() => svc.listUsers(actor), { statusCode: 403 });
    await assert.rejects(() => svc.listAuditLogs(actor), { statusCode: 403 });
    await assert.rejects(() => svc.getFinanceSettings(actor), { statusCode: 403 });
    await assert.rejects(() => svc.createInvitation(actor, { email: "z@agency.example", displayName: "Z", role: "employee" }), { statusCode: 403 });
    assert.equal(hasPermission(actor, "users.manage_owners").allowed, false);
  }
});

test("owner lifecycle: invite, revoke, role assign, deactivate, audit logs, and URL validation", async () => {
  const { repo, logs } = createInMemoryPhase1Repo();
  const svc = new Phase1Service(repo);
  const owner = makeActor("u_owner", "owner");

  const inv = await svc.createInvitation(owner, {
    email: "Riya@Agency.Example",
    displayName: "Riya Shah",
    role: "project_manager",
  });
  assert.equal(inv.email, "riya@agency.example");
  assert.equal(inv.status, "pending");

  const revoked = await svc.revokeInvitation(owner, inv.id);
  assert.equal(revoked.status, "revoked");

  const promoted = await svc.assignUserRole(owner, "u_emp", "team_leader");
  assert.equal(promoted.role, "team_leader");

  const deactivated = await svc.setUserStatus(owner, "u_emp", "suspended");
  assert.equal(deactivated.status, "suspended");
  assert.ok(deactivated.deactivatedAt);

  // Self-deactivation blocked
  await assert.rejects(() => svc.setUserStatus(owner, "u_owner", "suspended"), { statusCode: 403 });

  // Unsafe logo URL rejected
  await assert.rejects(
    () => svc.updateGeneralSettings(owner, {
      agencyName: "AgencyOS",
      logoUrl: "javascript:alert(1)",
      stateCode: "27",
      workingDays: ["MON", "TUE"],
      workStartTime: "09:30",
      workEndTime: "18:30",
    }),
    { statusCode: 400 },
  );

  assert.equal(logs.length, 4);
  const audit = await svc.listAuditLogs(owner, 10);
  assert.equal(audit.length, 4);
});
