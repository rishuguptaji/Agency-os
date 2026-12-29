import type {
  AccessDecision,
  AuthenticatedUser,
  PermissionCode,
  ResourceOwnershipTarget,
  SqlScopePredicate,
} from "../types/auth.ts";

const OWNER_ONLY_PERMISSIONS: ReadonlySet<PermissionCode> = new Set([
  "users.manage_owners",
  "settings.security",
]);

const FINANCE_SETTINGS_PERMISSIONS: ReadonlySet<PermissionCode> = new Set([
  "settings.finance",
]);

export function hasPermission(
  auth: AuthenticatedUser,
  permission: PermissionCode,
): AccessDecision {
  if (auth.roles.has("owner")) {
    return { allowed: true };
  }

  // Explicit hard guardrails regardless of accidental DB mapping drift:
  if (OWNER_ONLY_PERMISSIONS.has(permission)) {
    return {
      allowed: false,
      reason: "Only the agency Owner may perform owner-level or security actions.",
    };
  }

  if (
    auth.roles.has("administrator") &&
    !auth.roles.has("accountant") &&
    FINANCE_SETTINGS_PERMISSIONS.has(permission)
  ) {
    return {
      allowed: false,
      reason: "Administrators cannot modify financial settings.",
    };
  }

  if (!auth.permissions.has(permission)) {
    return {
      allowed: false,
      reason: `Missing required permission: ${permission}`,
    };
  }

  return { allowed: true };
}

export function evaluateResourceAccess(
  auth: AuthenticatedUser,
  target: ResourceOwnershipTarget,
): AccessDecision {
  // 1. Owner has unrestricted agency access.
  if (auth.roles.has("owner")) {
    return { allowed: true };
  }

  // 2. Owner-only and security-setting resources are strictly blocked for everyone else.
  if (
    target.type === "owner_account" ||
    target.type === "security_settings" ||
    target.isOwnerAccount === true
  ) {
    return {
      allowed: false,
      reason: "Only the Owner can access Owner accounts or security settings.",
    };
  }

  // 3. Pure Client portal isolation (checked strictly before any broader staff fallback).
  const isClientOnly =
    auth.roles.has("client") &&
    !auth.roles.has("administrator") &&
    !auth.roles.has("project_manager") &&
    !auth.roles.has("team_leader") &&
    !auth.roles.has("employee") &&
    !auth.roles.has("accountant");

  if (isClientOnly) {
    return evaluateClientAccess(auth, target);
  }

  // 4. Financial settings: Owner or Accountant ONLY (Administrator is explicitly barred).
  if (target.type === "finance_settings") {
    if (auth.roles.has("accountant")) {
      return { allowed: true };
    }
    return {
      allowed: false,
      reason: "Only Owner or Accountant may access financial settings.",
    };
  }

  // 5. Administrator: full operational control (already excluded Owner/security/finance_settings above).
  if (auth.roles.has("administrator")) {
    return { allowed: true };
  }

  // 6. Accountant: finance, limited client details, view projects, own profile/attendance.
  if (auth.roles.has("accountant")) {
    const decision = evaluateAccountantAccess(auth, target);
    if (decision.allowed) return decision;
  }

  // 7. Project Manager: full control of projects they manage (+ own profile/attendance/leave).
  if (auth.roles.has("project_manager")) {
    const decision = evaluateProjectManagerAccess(auth, target);
    if (decision.allowed) return decision;
  }

  // 8. Team Leader: tasks, workload, and review strictly for their own team.
  if (auth.roles.has("team_leader")) {
    const decision = evaluateTeamLeaderAccess(auth, target);
    if (decision.allowed) return decision;
  }

  // 9. Employee: assigned leads/clients/projects/tasks and own profile/attendance/leave.
  if (auth.roles.has("employee")) {
    const decision = evaluateEmployeeAccess(auth, target);
    if (decision.allowed) return decision;
  }

  return {
    allowed: false,
    reason: `Access denied for ${target.action} on ${target.type}.`,
  };
}

function evaluateClientAccess(
  auth: AuthenticatedUser,
  target: ResourceOwnershipTarget,
): AccessDecision {
  const clientId = auth.ownership.clientId;
  if (!clientId) {
    return { allowed: false, reason: "Client portal profile is not linked." };
  }

  // Explicitly forbid employee records, internal notes, internal expenses, leads, or reports.
  if (
    target.type === "employee" ||
    target.type === "attendance" ||
    target.type === "leave_request" ||
    target.type === "lead" ||
    target.type === "expense" ||
    target.type === "internal_note" ||
    target.type === "report_finance" ||
    target.type === "report_operations" ||
    target.type === "agency_settings" ||
    target.type === "finance_settings" ||
    target.isInternalNote === true
  ) {
    return { allowed: false, reason: "Internal agency records are not accessible to clients." };
  }

  // Own user profile (read or limited write)
  if (target.type === "user_profile") {
    const isSelf = target.ownerUserId === auth.userId;
    return isSelf
      ? { allowed: target.action === "read" || target.action === "write" }
      : { allowed: false, reason: "Clients may only access their own profile." };
  }

  // All remaining client-facing entities MUST match caller's clientId.
  if (!target.clientId || target.clientId !== clientId) {
    return { allowed: false, reason: "Resource does not belong to this client." };
  }

  // Deliverables / tasks / milestones / documents MUST be explicitly client-visible.
  if (
    target.type === "task" ||
    target.type === "milestone" ||
    target.type === "deliverable" ||
    target.type === "document"
  ) {
    if (target.clientVisible !== true) {
      return {
        allowed: false,
        reason: "Resource is not marked visible to clients.",
      };
    }
    if (target.type === "deliverable" && target.action === "approve") {
      return { allowed: true };
    }
    return { allowed: target.action === "read" };
  }

  if (target.type === "conversation") {
    return { allowed: target.action === "read" || target.action === "write" };
  }

  if (
    target.type === "client" ||
    target.type === "project" ||
    target.type === "invoice" ||
    target.type === "payment" ||
    target.type === "refund" ||
    target.type === "credit_note"
  ) {
    return { allowed: target.action === "read" };
  }

  return { allowed: false, reason: "Action not permitted for client portal role." };
}

function evaluateAccountantAccess(
  auth: AuthenticatedUser,
  target: ResourceOwnershipTarget,
): AccessDecision {
  if (
    target.type === "invoice" ||
    target.type === "payment" ||
    target.type === "refund" ||
    target.type === "credit_note" ||
    target.type === "expense" ||
    target.type === "report_finance"
  ) {
    return { allowed: true };
  }
  if (target.type === "client" && target.action === "read") {
    return { allowed: true };
  }
  if (target.type === "project" && target.action === "read") {
    return { allowed: true };
  }
  if (target.type === "document" && (target.action === "read" || target.action === "write")) {
    return { allowed: true };
  }
  return evaluateSelfRecord(auth, target);
}

function evaluateProjectManagerAccess(
  auth: AuthenticatedUser,
  target: ResourceOwnershipTarget,
): AccessDecision {
  const empId = auth.ownership.employeeId;
  if (!empId) return { allowed: false };

  const isManagedProject =
    (target.projectId && auth.ownership.managedProjectIds.has(target.projectId)) ||
    (target.type === "project" &&
      ((target.id && auth.ownership.managedProjectIds.has(target.id)) ||
        target.managerEmployeeId === empId));

  if (
    (target.type === "project" ||
      target.type === "milestone" ||
      target.type === "deliverable" ||
      target.type === "task" ||
      target.type === "document" ||
      target.type === "conversation" ||
      target.type === "internal_note") &&
    isManagedProject
  ) {
    return { allowed: true };
  }

  // Explicitly deny agency finance for Project Managers.
  if (
    target.type === "invoice" ||
    target.type === "payment" ||
    target.type === "refund" ||
    target.type === "credit_note" ||
    target.type === "expense" ||
    target.type === "report_finance"
  ) {
    return { allowed: false, reason: "Project Managers do not have agency finance access." };
  }

  if (target.type === "report_operations" && target.action === "read") {
    return { allowed: true };
  }

  if (
    target.type === "client" &&
    target.action === "read" &&
    (target.accountOwnerEmployeeId === empId ||
      (typeof target.projectId === "string" &&
        auth.ownership.managedProjectIds.has(target.projectId)))
  ) {
    return { allowed: true };
  }

  return evaluateSelfRecord(auth, target);
}

function evaluateTeamLeaderAccess(
  auth: AuthenticatedUser,
  target: ResourceOwnershipTarget,
): AccessDecision {
  const empId = auth.ownership.employeeId;
  if (!empId) return { allowed: false };

  const targetAssignee = target.assignedEmployeeId ?? target.employeeId;
  const isOwnTeamMember =
    typeof targetAssignee === "string" &&
    (targetAssignee === empId || auth.ownership.ledTeamMemberEmployeeIds.has(targetAssignee));

  if (target.type === "task" && isOwnTeamMember) {
    return {
      allowed:
        target.action === "read" ||
        target.action === "write" ||
        target.action === "approve",
    };
  }

  if (
    target.type === "project" &&
    target.action === "read" &&
    target.id &&
    auth.ownership.assignedProjectIds.has(target.id)
  ) {
    return { allowed: true };
  }

  if (target.type === "report_operations" && target.action === "read") {
    return { allowed: true };
  }

  return evaluateSelfRecord(auth, target);
}

function evaluateEmployeeAccess(
  auth: AuthenticatedUser,
  target: ResourceOwnershipTarget,
): AccessDecision {
  const empId = auth.ownership.employeeId;
  if (!empId) return { allowed: false };

  if (target.type === "lead" && target.assignedEmployeeId === empId) {
    return { allowed: target.action === "read" || target.action === "write" };
  }

  if (
    target.type === "client" &&
    target.action === "read" &&
    target.accountOwnerEmployeeId === empId
  ) {
    return { allowed: true };
  }

  if (
    target.type === "project" &&
    target.action === "read" &&
    target.id &&
    auth.ownership.assignedProjectIds.has(target.id)
  ) {
    return { allowed: true };
  }

  if (target.type === "task" && target.assignedEmployeeId === empId) {
    return { allowed: target.action === "read" || target.action === "write" };
  }

  if (
    target.type === "document" &&
    target.projectId &&
    auth.ownership.assignedProjectIds.has(target.projectId)
  ) {
    return { allowed: target.action === "read" || target.action === "write" };
  }

  return evaluateSelfRecord(auth, target);
}

function evaluateSelfRecord(
  auth: AuthenticatedUser,
  target: ResourceOwnershipTarget,
): AccessDecision {
  if (target.type === "user_profile" && target.ownerUserId === auth.userId) {
    return { allowed: target.action === "read" || target.action === "write" };
  }
  if (
    (target.type === "attendance" || target.type === "leave_request" || target.type === "employee") &&
    auth.ownership.employeeId &&
    target.employeeId === auth.ownership.employeeId
  ) {
    if (target.type === "employee") {
      return { allowed: target.action === "read" };
    }
    return { allowed: target.action === "read" || target.action === "write" };
  }
  return { allowed: false };
}

/**
 * Generates parameterised SQL WHERE fragments ($N placeholders) for list endpoints
 * so unauthorized rows never leave PostgreSQL.
 */
export function buildScopePredicate(
  auth: AuthenticatedUser,
  resource: "leads" | "clients" | "projects" | "tasks" | "invoices" | "documents",
  tableAlias: string,
  startingParamIndex = 1,
): SqlScopePredicate {
  // Validate alias against strict identifier pattern to prevent SQL identifier injection.
  if (!/^[a-zA-Z_][a-zA-Z0-9_]*$/.test(tableAlias)) {
    throw new Error(`Invalid SQL table alias: ${tableAlias}`);
  }

  if (auth.roles.has("owner") || auth.roles.has("administrator")) {
    return { clause: "TRUE", values: [] };
  }

  const p = `$${startingParamIndex}`;
  const isClientOnly =
    auth.roles.has("client") &&
    !auth.roles.has("project_manager") &&
    !auth.roles.has("team_leader") &&
    !auth.roles.has("employee") &&
    !auth.roles.has("accountant");

  if (isClientOnly) {
    const clientId = auth.ownership.clientId;
    if (!clientId) return { clause: "FALSE", values: [] };

    switch (resource) {
      case "clients":
        return { clause: `${tableAlias}.id = ${p}`, values: [clientId] };
      case "projects":
      case "invoices":
        return { clause: `${tableAlias}.client_id = ${p}`, values: [clientId] };
      case "tasks":
      case "documents":
        return {
          clause: `${tableAlias}.client_visible = TRUE AND EXISTS (SELECT 1 FROM projects sp WHERE sp.id = ${tableAlias}.project_id AND sp.client_id = ${p} AND sp.archived_at IS NULL)`,
          values: [clientId],
        };
      case "leads":
        return { clause: "FALSE", values: [] };
    }
  }

  if (auth.roles.has("accountant") && (resource === "invoices" || resource === "clients" || resource === "projects")) {
    return { clause: "TRUE", values: [] };
  }

  const empId = auth.ownership.employeeId;
  if (!empId) return { clause: "FALSE", values: [] };

  switch (resource) {
    case "leads":
      return { clause: `${tableAlias}.assigned_employee_id = ${p}`, values: [empId] };
    case "clients":
      return { clause: `${tableAlias}.account_owner_employee_id = ${p}`, values: [empId] };
    case "projects":
      return {
        clause: `(${tableAlias}.manager_employee_id = ${p} OR EXISTS (SELECT 1 FROM project_members pm WHERE pm.project_id = ${tableAlias}.id AND pm.employee_id = ${p}))`,
        values: [empId],
      };
    case "tasks":
      if (auth.roles.has("team_leader")) {
        return {
          clause: `(${tableAlias}.assignee_employee_id = ${p} OR ${tableAlias}.assignee_employee_id = ANY($${startingParamIndex + 1}::uuid[]))`,
          values: [empId, Array.from(auth.ownership.ledTeamMemberEmployeeIds)],
        };
      }
      if (auth.roles.has("project_manager")) {
        return {
          clause: `(${tableAlias}.assignee_employee_id = ${p} OR EXISTS (SELECT 1 FROM projects sp WHERE sp.id = ${tableAlias}.project_id AND sp.manager_employee_id = ${p}))`,
          values: [empId],
        };
      }
      return { clause: `${tableAlias}.assignee_employee_id = ${p}`, values: [empId] };
    case "documents":
      return {
        clause: `EXISTS (SELECT 1 FROM projects sp WHERE sp.id = ${tableAlias}.project_id AND (sp.manager_employee_id = ${p} OR EXISTS (SELECT 1 FROM project_members pm WHERE pm.project_id = sp.id AND pm.employee_id = ${p})))`,
        values: [empId],
      };
    case "invoices":
      return { clause: "FALSE", values: [] };
  }
}
