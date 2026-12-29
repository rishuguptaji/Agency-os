export type RoleCode =
  | "owner"
  | "administrator"
  | "project_manager"
  | "team_leader"
  | "employee"
  | "accountant"
  | "client";

export type PermissionCode =
  | "users.manage_owners"
  | "settings.security"
  | "settings.finance"
  | "settings.agency"
  | "users.invite"
  | "users.view"
  | "audit_logs.view"
  | "leads.read"
  | "leads.write"
  | "clients.read"
  | "clients.read_limited"
  | "clients.write"
  | "projects.read"
  | "projects.write"
  | "projects.manage_members"
  | "milestones.manage"
  | "tasks.read"
  | "tasks.write"
  | "tasks.review"
  | "employees.read"
  | "employees.write"
  | "attendance.self"
  | "attendance.manage"
  | "events.read"
  | "events.write"
  | "invoices.read"
  | "invoices.write"
  | "payments.manage"
  | "expenses.manage"
  | "reports.finance"
  | "reports.operations"
  | "documents.read"
  | "documents.write"
  | "messages.use"
  | "portal.access";

export type ResourceAction = "read" | "write" | "manage" | "delete" | "approve";

export type ResourceType =
  | "owner_account"
  | "security_settings"
  | "finance_settings"
  | "agency_settings"
  | "user_profile"
  | "employee"
  | "attendance"
  | "leave_request"
  | "lead"
  | "client"
  | "project"
  | "milestone"
  | "deliverable"
  | "task"
  | "invoice"
  | "payment"
  | "refund"
  | "credit_note"
  | "expense"
  | "document"
  | "conversation"
  | "internal_note"
  | "report_finance"
  | "report_operations";

export interface VerifiedIdentity {
  uid: string;
  email: string | null;
  emailVerified: boolean;
  displayName: string | null;
}

export interface OwnershipContext {
  employeeId: string | null;
  clientId: string | null;
  managedProjectIds: ReadonlySet<string>;
  assignedProjectIds: ReadonlySet<string>;
  ledTeamMemberEmployeeIds: ReadonlySet<string>;
}

export interface AuthenticatedUser {
  userId: string;
  firebaseUid: string;
  email: string;
  fullName: string;
  preferredLocale: "en" | "hi";
  status: "active";
  roles: ReadonlySet<RoleCode>;
  permissions: ReadonlySet<PermissionCode>;
  ownership: OwnershipContext;
}

export interface ResourceOwnershipTarget {
  type: ResourceType;
  action: ResourceAction;
  id?: string | null;
  ownerUserId?: string | null;
  employeeId?: string | null;
  assignedEmployeeId?: string | null;
  accountOwnerEmployeeId?: string | null;
  managerEmployeeId?: string | null;
  projectId?: string | null;
  clientId?: string | null;
  clientVisible?: boolean;
  isInternalNote?: boolean;
  isOwnerAccount?: boolean;
}

export interface SqlScopePredicate {
  clause: string;
  values: unknown[];
}

export interface AccessDecision {
  allowed: boolean;
  reason?: string;
}

declare global {
  namespace Express {
    interface Request {
      auth?: AuthenticatedUser;
      requestId?: string;
    }
  }
}
