import assert from "node:assert/strict";
import test from "node:test";
import { ForbiddenError, NotFoundError, UnauthorizedError } from "../src/errors/httpErrors.ts";
import {
  requireAuth,
  requireOwnership,
  requirePermission,
  requireSelfOrPermission,
} from "../src/middleware/authMiddleware.ts";
import {
  AuthService,
  type AuditEntryInput,
  type AuthRepository,
  type StoredUserRecord,
  type TokenVerifier,
} from "../src/services/authService.ts";
import {
  buildScopePredicate,
  evaluateResourceAccess,
  hasPermission,
} from "../src/services/ownershipService.ts";
import type {
  AuthenticatedUser,
  OwnershipContext,
  PermissionCode,
  RoleCode,
  VerifiedIdentity,
} from "../src/types/auth.ts";

class StubVerifier implements TokenVerifier {
  tokens = new Map<string, VerifiedIdentity>();
  async verifyBearerToken(idToken: string): Promise<VerifiedIdentity> {
    const found = this.tokens.get(idToken);
    if (!found) {
      throw new UnauthorizedError("INVALID_TOKEN", "Invalid authentication token.");
    }
    return found;
  }
}

class InMemoryAuthRepo implements AuthRepository {
  users: StoredUserRecord[] = [];
  rolesByUser = new Map<string, RoleCode[]>();
  permsByUser = new Map<string, PermissionCode[]>();
  ownershipByUser = new Map<string, OwnershipContext>();
  audits: AuditEntryInput[] = [];
  private seq = 1;

  async findUserByFirebaseUid(uid: string): Promise<StoredUserRecord | null> {
    return this.users.find((u) => u.firebaseUid === uid) ?? null;
  }

  async findUserByEmail(emailLower: string): Promise<StoredUserRecord | null> {
    return this.users.find((u) => u.email.toLowerCase() === emailLower.toLowerCase()) ?? null;
  }

  async countActiveOwners(): Promise<number> {
    return this.users.filter(
      (u) =>
        u.archivedAt === null &&
        u.status !== "suspended" &&
        (this.rolesByUser.get(u.id) ?? []).includes("owner"),
    ).length;
  }

  async ensureInitialOwnerUser(
    emailLower: string,
    firebaseUid: string | null,
  ): Promise<StoredUserRecord> {
    let existing = this.users.find((u) => u.email.toLowerCase() === emailLower.toLowerCase());
    if (!existing) {
      existing = {
        id: `user-${this.seq++}`,
        firebaseUid,
        email: emailLower,
        fullName: "Agency Owner",
        preferredLocale: "en",
        status: firebaseUid ? "active" : "invited",
        archivedAt: null,
      };
      this.users.push(existing);
    } else if (!existing.firebaseUid && firebaseUid) {
      existing.firebaseUid = firebaseUid;
      existing.status = "active";
    }
    this.rolesByUser.set(existing.id, ["owner"]);
    this.permsByUser.set(existing.id, ["settings.security", "users.manage_owners", "settings.finance"]);
    return { ...existing };
  }

  async bindFirebaseUidAndActivate(userId: string, firebaseUid: string): Promise<StoredUserRecord> {
    const user = this.users.find((u) => u.id === userId);
    if (!user) throw new Error("User not found");
    user.firebaseUid = firebaseUid;
    user.status = "active";
    return { ...user };
  }

  async touchLastLogin(): Promise<void> {}

  async getUserRolesAndPermissions(userId: string) {
    return {
      roles: this.rolesByUser.get(userId) ?? [],
      permissions: this.permsByUser.get(userId) ?? [],
    };
  }

  async getOwnershipContext(userId: string): Promise<OwnershipContext> {
    return (
      this.ownershipByUser.get(userId) ?? {
        employeeId: null,
        clientId: null,
        managedProjectIds: new Set(),
        assignedProjectIds: new Set(),
        ledTeamMemberEmployeeIds: new Set(),
      }
    );
  }

  async writeAuditLog(entry: AuditEntryInput): Promise<void> {
    this.audits.push(entry);
  }
}

function makeAuthUser(overrides: Partial<AuthenticatedUser>): AuthenticatedUser {
  return {
    userId: overrides.userId ?? "u-1",
    firebaseUid: overrides.firebaseUid ?? "fb-1",
    email: overrides.email ?? "user@agency.test",
    fullName: overrides.fullName ?? "Test User",
    preferredLocale: overrides.preferredLocale ?? "en",
    status: "active",
    roles: overrides.roles ?? new Set(),
    permissions: overrides.permissions ?? new Set(),
    ownership: overrides.ownership ?? {
      employeeId: null,
      clientId: null,
      managedProjectIds: new Set(),
      assignedProjectIds: new Set(),
      ledTeamMemberEmployeeIds: new Set(),
    },
  };
}

async function runMiddleware(
  mw: (req: any, res: any, next: (err?: unknown) => void) => void | Promise<void>,
  req: any,
): Promise<unknown> {
  return new Promise((resolve) => {
    const next = (err?: unknown) => resolve(err ?? null);
    Promise.resolve(mw(req, {}, next)).catch(resolve);
  });
}

test("requireAuth rejects missing bearer token with 401", async () => {
  const service = new AuthService(new StubVerifier(), new InMemoryAuthRepo(), {
    initialOwnerEmail: null,
    initialOwnerFirebaseUid: null,
  });
  const err = await runMiddleware(requireAuth(service), { headers: {} });
  assert.ok(err instanceof UnauthorizedError);
  assert.equal(err.statusCode, 401);
});

test("blocks public sign-up for uninvited verified user", async () => {
  const verifier = new StubVerifier();
  verifier.tokens.set("tok-stranger-1234", {
    uid: "fb-stranger",
    email: "stranger@outside.test",
    emailVerified: true,
    displayName: "Stranger",
  });
  const service = new AuthService(verifier, new InMemoryAuthRepo(), {
    initialOwnerEmail: "owner@agency.test",
    initialOwnerFirebaseUid: null,
  });
  const err = await runMiddleware(requireAuth(service), {
    headers: { authorization: "Bearer tok-stranger-1234" },
  });
  assert.ok(err instanceof ForbiddenError);
  assert.equal(err.code, "NO_PUBLIC_SIGNUP");
});

test("bootstraps initial owner on verified first sign-in and rejects UID mismatch", async () => {
  const verifier = new StubVerifier();
  verifier.tokens.set("tok-wrong-owner-uid", {
    uid: "fb-impostor",
    email: "owner@agency.test",
    emailVerified: true,
    displayName: "Impostor",
  });
  verifier.tokens.set("tok-real-owner-uid", {
    uid: "fb-owner-pinned",
    email: "owner@agency.test",
    emailVerified: true,
    displayName: "Owner",
  });
  const repo = new InMemoryAuthRepo();
  const service = new AuthService(verifier, repo, {
    initialOwnerEmail: "owner@agency.test",
    initialOwnerFirebaseUid: "fb-owner-pinned",
  });

  const denied = await runMiddleware(requireAuth(service), {
    headers: { authorization: "Bearer tok-wrong-owner-uid" },
  });
  assert.ok(denied instanceof ForbiddenError);
  assert.equal(denied.code, "OWNER_UID_MISMATCH");

  const req: any = { headers: { authorization: "Bearer tok-real-owner-uid" } };
  const ok = await runMiddleware(requireAuth(service), req);
  assert.equal(ok, null);
  assert.ok(req.auth?.roles.has("owner"));
  assert.equal(repo.audits.length, 1);
  assert.equal(repo.audits[0]?.action, "auth.initial_owner_claimed");
});

test("activates invited user and rejects suspended/archived accounts", async () => {
  const verifier = new StubVerifier();
  verifier.tokens.set("tok-invited-12345", {
    uid: "fb-emp-1",
    email: "emp@agency.test",
    emailVerified: true,
    displayName: "Emp",
  });
  verifier.tokens.set("tok-suspended-123", {
    uid: "fb-susp",
    email: "susp@agency.test",
    emailVerified: true,
    displayName: "Susp",
  });

  const repo = new InMemoryAuthRepo();
  repo.users.push({
    id: "u-emp",
    firebaseUid: null,
    email: "emp@agency.test",
    fullName: "Emp",
    preferredLocale: "hi",
    status: "invited",
    archivedAt: null,
  });
  repo.rolesByUser.set("u-emp", ["employee"]);
  repo.permsByUser.set("u-emp", ["tasks.read", "tasks.write"]);
  repo.users.push({
    id: "u-susp",
    firebaseUid: "fb-susp",
    email: "susp@agency.test",
    fullName: "Susp",
    preferredLocale: "en",
    status: "suspended",
    archivedAt: null,
  });

  const service = new AuthService(verifier, repo, {
    initialOwnerEmail: null,
    initialOwnerFirebaseUid: null,
  });

  const empReq: any = { headers: { authorization: "Bearer tok-invited-12345" } };
  assert.equal(await runMiddleware(requireAuth(service), empReq), null);
  assert.equal(empReq.auth.status, "active");
  assert.equal(empReq.auth.preferredLocale, "hi");

  const suspErr = await runMiddleware(requireAuth(service), {
    headers: { authorization: "Bearer tok-suspended-123" },
  });
  assert.ok(suspErr instanceof ForbiddenError);
  assert.equal(suspErr.code, "ACCOUNT_SUSPENDED");
});

test("requirePermission blocks administrator from owner/security/finance settings", async () => {
  const repo = new InMemoryAuthRepo();
  const service = new AuthService(new StubVerifier(), repo, {
    initialOwnerEmail: null,
    initialOwnerFirebaseUid: null,
  });
  const adminAuth = makeAuthUser({
    userId: "u-admin",
    roles: new Set(["administrator"]),
    // Even if a misconfigured DB grant ever slipped in, guardrails still deny:
    permissions: new Set(["settings.security", "settings.finance", "users.manage_owners", "projects.write"]),
  });

  assert.equal(hasPermission(adminAuth, "projects.write").allowed, true);
  assert.equal(hasPermission(adminAuth, "settings.security").allowed, false);
  assert.equal(hasPermission(adminAuth, "users.manage_owners").allowed, false);
  assert.equal(hasPermission(adminAuth, "settings.finance").allowed, false);

  const err = await runMiddleware(requirePermission(service, "settings.security"), {
    auth: adminAuth,
    headers: {},
  });
  assert.ok(err instanceof ForbiddenError);
  assert.equal(repo.audits[0]?.action, "authz.denied:settings.security");
});

test("ownership rules enforce PM, Team Leader, Employee, Accountant, and Client isolation", async () => {
  const repo = new InMemoryAuthRepo();
  const service = new AuthService(new StubVerifier(), repo, {
    initialOwnerEmail: null,
    initialOwnerFirebaseUid: null,
  });

  const pm = makeAuthUser({
    userId: "u-pm",
    roles: new Set(["project_manager"]),
    ownership: {
      employeeId: "emp-pm",
      clientId: null,
      managedProjectIds: new Set(["proj-1"]),
      assignedProjectIds: new Set(["proj-1"]),
      ledTeamMemberEmployeeIds: new Set(),
    },
  });
  assert.equal(evaluateResourceAccess(pm, { type: "project", action: "manage", id: "proj-1" }).allowed, true);
  assert.equal(evaluateResourceAccess(pm, { type: "project", action: "read", id: "proj-2" }).allowed, false);
  assert.equal(evaluateResourceAccess(pm, { type: "invoice", action: "read", clientId: "cli-1" }).allowed, false);
  assert.equal(evaluateResourceAccess(pm, { type: "client", action: "read", projectId: "proj-1" }).allowed, true);
  assert.equal(evaluateResourceAccess(pm, { type: "client", action: "read", projectId: "proj-2" }).allowed, false);

  const tl = makeAuthUser({
    userId: "u-tl",
    roles: new Set(["team_leader"]),
    ownership: {
      employeeId: "emp-tl",
      clientId: null,
      managedProjectIds: new Set(),
      assignedProjectIds: new Set(["proj-1"]),
      ledTeamMemberEmployeeIds: new Set(["emp-member"]),
    },
  });
  assert.equal(evaluateResourceAccess(tl, { type: "task", action: "approve", assignedEmployeeId: "emp-member" }).allowed, true);
  assert.equal(evaluateResourceAccess(tl, { type: "task", action: "approve", assignedEmployeeId: "emp-other" }).allowed, false);

  const emp = makeAuthUser({
    userId: "u-emp",
    roles: new Set(["employee"]),
    ownership: {
      employeeId: "emp-1",
      clientId: null,
      managedProjectIds: new Set(),
      assignedProjectIds: new Set(["proj-1"]),
      ledTeamMemberEmployeeIds: new Set(),
    },
  });
  assert.equal(evaluateResourceAccess(emp, { type: "lead", action: "write", assignedEmployeeId: "emp-1" }).allowed, true);
  assert.equal(evaluateResourceAccess(emp, { type: "lead", action: "read", assignedEmployeeId: "emp-2" }).allowed, false);
  assert.equal(evaluateResourceAccess(emp, { type: "leave_request", action: "write", employeeId: "emp-1" }).allowed, true);
  assert.equal(evaluateResourceAccess(emp, { type: "leave_request", action: "read", employeeId: "emp-2" }).allowed, false);

  const acct = makeAuthUser({
    userId: "u-acct",
    roles: new Set(["accountant"]),
    ownership: {
      employeeId: "emp-acct",
      clientId: null,
      managedProjectIds: new Set(),
      assignedProjectIds: new Set(),
      ledTeamMemberEmployeeIds: new Set(),
    },
  });
  assert.equal(evaluateResourceAccess(acct, { type: "finance_settings", action: "write" }).allowed, true);
  assert.equal(evaluateResourceAccess(acct, { type: "invoice", action: "write" }).allowed, true);
  assert.equal(evaluateResourceAccess(acct, { type: "security_settings", action: "read" }).allowed, false);
  assert.equal(evaluateResourceAccess(acct, { type: "attendance", action: "write", employeeId: "emp-other" }).allowed, false);

  const client = makeAuthUser({
    userId: "u-client",
    roles: new Set(["client"]),
    ownership: {
      employeeId: null,
      clientId: "cli-A",
      managedProjectIds: new Set(),
      assignedProjectIds: new Set(),
      ledTeamMemberEmployeeIds: new Set(),
    },
  });
  assert.equal(evaluateResourceAccess(client, { type: "task", action: "read", clientId: "cli-A", clientVisible: true }).allowed, true);
  assert.equal(evaluateResourceAccess(client, { type: "task", action: "read", clientId: "cli-A", clientVisible: false }).allowed, false);
  assert.equal(evaluateResourceAccess(client, { type: "project", action: "read", clientId: "cli-B" }).allowed, false);
  assert.equal(evaluateResourceAccess(client, { type: "employee", action: "read" }).allowed, false);
  assert.equal(evaluateResourceAccess(client, { type: "internal_note", action: "read", clientId: "cli-A" }).allowed, false);

  // Verify client existence masking (404 instead of 403)
  const maskedErr = await runMiddleware(
    requireOwnership({
      authService: service,
      maskForbiddenAsNotFoundForClients: true,
      loadTarget: async () => ({ type: "project", action: "read", id: "proj-b", clientId: "cli-B" }),
    }),
    { auth: client, headers: {} },
  );
  assert.ok(maskedErr instanceof NotFoundError);
});

test("requireSelfOrPermission allows own profile and checks fallback permission otherwise", async () => {
  const service = new AuthService(new StubVerifier(), new InMemoryAuthRepo(), {
    initialOwnerEmail: null,
    initialOwnerFirebaseUid: null,
  });
  const emp = makeAuthUser({ userId: "u-self", roles: new Set(["employee"]) });

  const selfOk = await runMiddleware(
    requireSelfOrPermission(service, () => "u-self", "employees.write"),
    { auth: emp, headers: {} },
  );
  assert.equal(selfOk, null);

  const otherDenied = await runMiddleware(
    requireSelfOrPermission(service, () => "u-other", "employees.write"),
    { auth: emp, headers: {} },
  );
  assert.ok(otherDenied instanceof ForbiddenError);
});

test("buildScopePredicate emits parameterised SQL and blocks invalid table aliases", () => {
  const client = makeAuthUser({
    roles: new Set(["client"]),
    ownership: {
      employeeId: null,
      clientId: "cli-99",
      managedProjectIds: new Set(),
      assignedProjectIds: new Set(),
      ledTeamMemberEmployeeIds: new Set(),
    },
  });
  const taskScope = buildScopePredicate(client, "tasks", "t", 2);
  assert.ok(taskScope.clause.includes("t.client_visible = TRUE"));
  assert.ok(taskScope.clause.includes("$2"));
  assert.deepEqual(taskScope.values, ["cli-99"]);

  assert.throws(() => buildScopePredicate(client, "tasks", "t; DROP TABLE users;--"));
});
