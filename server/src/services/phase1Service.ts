import { BadRequestError, ForbiddenError, NotFoundError } from "../errors/httpErrors.ts";
import { hasPermission } from "./ownershipService.ts";
import type { AuthenticatedUser, RoleCode } from "../types/auth.ts";

export const ALL_ROLES: readonly RoleCode[] = [
  "owner",
  "administrator",
  "project_manager",
  "team_leader",
  "employee",
  "accountant",
  "client",
];

export type UserLifecycleStatus = "invited" | "active" | "suspended";
export type InvitationStatus = "pending" | "accepted" | "revoked";

export interface ManagedUserRecord {
  id: string;
  email: string;
  fullName: string;
  role: RoleCode;
  status: UserLifecycleStatus;
  preferredLocale: "en" | "hi";
  deactivatedAt: string | null;
  updatedAt: string;
}

export interface InvitationRecord {
  id: string;
  email: string;
  displayName: string;
  role: RoleCode;
  status: InvitationStatus;
  invitedByUid: string;
  expiresAt: string;
  createdAt: string;
}

export interface AgencyGeneralSettingsInput {
  agencyName: string;
  logoUrl?: string;
  address?: string;
  stateName?: string;
  stateCode: string;
  contactEmail?: string;
  contactPhone?: string;
  website?: string;
  timezone: string;
  defaultLanguage: "en" | "hi";
  workingDays: string[];
  workStartTime: string;
  workEndTime: string;
}

export interface AgencyFinanceSettingsInput {
  currency: "INR" | "USD" | "EUR" | "GBP";
  gstin?: string;
  invoicePrefix: string;
  fiscalYearStartMonth: number;
  defaultGstRateBps: number;
  paymentTermsDays: number;
  bankDetailsNote?: string;
}

export interface AgencySecuritySettingsInput {
  sessionTimeoutMinutes: number;
  requireMfaForAdmins: boolean;
  passwordMinLength: number;
  inviteExpiryDays: number;
  enforceVerifiedEmail: boolean;
}

export interface AuditLogEntry {
  id: string;
  actorUid: string;
  actorEmail: string;
  action: string;
  targetType: string;
  targetId: string;
  summary: string;
  createdAt: string;
}

export interface Phase1Repository {
  listUsers(): Promise<ManagedUserRecord[]>;
  findUserById(userId: string): Promise<ManagedUserRecord | null>;
  updateUserRole(userId: string, role: RoleCode): Promise<ManagedUserRecord>;
  updateUserStatus(
    userId: string,
    status: UserLifecycleStatus,
    deactivatedAt: string | null,
  ): Promise<ManagedUserRecord>;
  listInvitations(): Promise<InvitationRecord[]>;
  createInvitation(input: {
    email: string;
    displayName: string;
    role: RoleCode;
    invitedByUid: string;
    expiresAt: string;
  }): Promise<InvitationRecord>;
  revokeInvitation(inviteId: string): Promise<InvitationRecord | null>;
  findInvitationById(inviteId: string): Promise<InvitationRecord | null>;
  getGeneralSettings(): Promise<AgencyGeneralSettingsInput>;
  saveGeneralSettings(settings: AgencyGeneralSettingsInput, actorUid: string): Promise<AgencyGeneralSettingsInput>;
  getFinanceSettings(): Promise<AgencyFinanceSettingsInput>;
  saveFinanceSettings(settings: AgencyFinanceSettingsInput, actorUid: string): Promise<AgencyFinanceSettingsInput>;
  getSecuritySettings(): Promise<AgencySecuritySettingsInput>;
  saveSecuritySettings(settings: AgencySecuritySettingsInput, actorUid: string): Promise<AgencySecuritySettingsInput>;
  listAuditLogs(limit: number): Promise<AuditLogEntry[]>;
  appendAuditLog(entry: Omit<AuditLogEntry, "id" | "createdAt">): Promise<void>;
}

const VALID_DAYS = new Set(["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"]);
const VALID_CURRENCIES = new Set(["INR", "USD", "EUR", "GBP"]);
const TIME_RE = /^([01][0-9]|2[0-3]):[0-5][0-9]$/;
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function isValidRoleCode(value: unknown): value is RoleCode {
  return typeof value === "string" && (ALL_ROLES as readonly string[]).includes(value);
}

function validateSafeUrl(value: unknown, field: string): string {
  if (value === undefined || value === null || value === "") return "";
  if (typeof value !== "string") {
    throw new BadRequestError("INVALID_URL", `${field} must be a string.`);
  }
  const trimmed = value.trim();
  if (trimmed === "") return "";
  if (trimmed.length > 512) {
    throw new BadRequestError("INVALID_URL", `${field} exceeds maximum length.`);
  }
  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    throw new BadRequestError("INVALID_URL", `${field} must be a valid https:// URL.`);
  }
  if (parsed.protocol !== "https:") {
    throw new BadRequestError("INVALID_URL", `${field} must use https://.`);
  }
  return parsed.toString();
}

export class Phase1Service {
  private readonly repo: Phase1Repository;

  constructor(repo: Phase1Repository) {
    this.repo = repo;
  }

  private assertPermission(actor: AuthenticatedUser, permission: Parameters<typeof hasPermission>[1]): void {
    const decision = hasPermission(actor, permission);
    if (!decision.allowed) {
      throw new ForbiddenError("PERMISSION_DENIED", decision.reason ?? `Missing permission: ${permission}`);
    }
  }

  async listUsers(actor: AuthenticatedUser): Promise<ManagedUserRecord[]> {
    this.assertPermission(actor, "users.view");
    return this.repo.listUsers();
  }

  async listInvitations(actor: AuthenticatedUser): Promise<InvitationRecord[]> {
    this.assertPermission(actor, "users.view");
    return this.repo.listInvitations();
  }

  async createInvitation(
    actor: AuthenticatedUser,
    body: Record<string, unknown>,
  ): Promise<InvitationRecord> {
    this.assertPermission(actor, "users.invite");
    const email = typeof body.email === "string" ? body.email.trim().toLowerCase() : "";
    const displayName = typeof body.displayName === "string" ? body.displayName.trim() : "";
    const role = body.role;

    if (!EMAIL_RE.test(email) || email.length > 254) {
      throw new BadRequestError("INVALID_EMAIL", "A valid email address is required.");
    }
    if (displayName.length < 1 || displayName.length > 120) {
      throw new BadRequestError("INVALID_NAME", "Display name must be 1–120 characters.");
    }
    if (!isValidRoleCode(role)) {
      throw new BadRequestError("INVALID_ROLE", "Unsupported role code.");
    }
    if (role === "owner" && !actor.roles.has("owner")) {
      throw new ForbiddenError("OWNER_ONLY", "Only the Owner can invite another Owner.");
    }

    const security = await this.repo.getSecuritySettings();
    const expiresAt = new Date(Date.now() + security.inviteExpiryDays * 86_400_000).toISOString();

    const record = await this.repo.createInvitation({
      email,
      displayName,
      role,
      invitedByUid: actor.userId,
      expiresAt,
    });

    await this.repo.appendAuditLog({
      actorUid: actor.userId,
      actorEmail: actor.email,
      action: "USER_INVITED",
      targetType: "invitation",
      targetId: record.id,
      summary: `Invited ${email} as ${role}`,
    });

    return record;
  }

  async revokeInvitation(actor: AuthenticatedUser, inviteId: string): Promise<InvitationRecord> {
    this.assertPermission(actor, "users.invite");
    const existing = await this.repo.findInvitationById(inviteId);
    if (!existing) {
      throw new NotFoundError("INVITATION_NOT_FOUND", "Invitation not found.");
    }
    if (existing.role === "owner" && !actor.roles.has("owner")) {
      throw new ForbiddenError("OWNER_ONLY", "Only the Owner can revoke an Owner invitation.");
    }
    const revoked = await this.repo.revokeInvitation(inviteId);
    if (!revoked) {
      throw new NotFoundError("INVITATION_NOT_FOUND", "Invitation not found.");
    }
    await this.repo.appendAuditLog({
      actorUid: actor.userId,
      actorEmail: actor.email,
      action: "INVITATION_REVOKED",
      targetType: "invitation",
      targetId: inviteId,
      summary: `Revoked invitation for ${existing.email}`,
    });
    return revoked;
  }

  async assignUserRole(
    actor: AuthenticatedUser,
    targetUserId: string,
    role: unknown,
  ): Promise<ManagedUserRecord> {
    this.assertPermission(actor, "users.invite");
    if (!isValidRoleCode(role)) {
      throw new BadRequestError("INVALID_ROLE", "Unsupported role code.");
    }
    if (targetUserId === actor.userId) {
      throw new ForbiddenError("SELF_ROLE_CHANGE_BLOCKED", "You cannot change your own role.");
    }
    const target = await this.repo.findUserById(targetUserId);
    if (!target) {
      throw new NotFoundError("USER_NOT_FOUND", "User account not found.");
    }
    if ((target.role === "owner" || role === "owner") && !actor.roles.has("owner")) {
      throw new ForbiddenError("OWNER_ONLY", "Only the Owner can modify or assign the Owner role.");
    }
    const updated = await this.repo.updateUserRole(targetUserId, role);
    await this.repo.appendAuditLog({
      actorUid: actor.userId,
      actorEmail: actor.email,
      action: "USER_ROLE_CHANGED",
      targetType: "user_profile",
      targetId: targetUserId,
      summary: `Changed ${target.email} role from ${target.role} to ${role}`,
    });
    return updated;
  }

  async setUserStatus(
    actor: AuthenticatedUser,
    targetUserId: string,
    status: unknown,
  ): Promise<ManagedUserRecord> {
    this.assertPermission(actor, "users.invite");
    if (status !== "active" && status !== "suspended") {
      throw new BadRequestError("INVALID_STATUS", "Status must be 'active' or 'suspended'.");
    }
    if (targetUserId === actor.userId) {
      throw new ForbiddenError("SELF_DEACTIVATION_BLOCKED", "You cannot deactivate your own account.");
    }
    const target = await this.repo.findUserById(targetUserId);
    if (!target) {
      throw new NotFoundError("USER_NOT_FOUND", "User account not found.");
    }
    if (target.role === "owner" && !actor.roles.has("owner")) {
      throw new ForbiddenError("OWNER_ONLY", "Only the Owner can change an Owner account status.");
    }
    const deactivatedAt = status === "suspended" ? new Date().toISOString() : null;
    const updated = await this.repo.updateUserStatus(targetUserId, status, deactivatedAt);
    await this.repo.appendAuditLog({
      actorUid: actor.userId,
      actorEmail: actor.email,
      action: status === "suspended" ? "USER_DEACTIVATED" : "USER_REACTIVATED",
      targetType: "user_profile",
      targetId: targetUserId,
      summary: `${status === "suspended" ? "Deactivated" : "Reactivated"} ${target.email}`,
    });
    return updated;
  }

  async getGeneralSettings(_actor: AuthenticatedUser): Promise<AgencyGeneralSettingsInput> {
    return this.repo.getGeneralSettings();
  }

  async updateGeneralSettings(
    actor: AuthenticatedUser,
    body: Record<string, unknown>,
  ): Promise<AgencyGeneralSettingsInput> {
    this.assertPermission(actor, "settings.agency");
    const agencyName = typeof body.agencyName === "string" ? body.agencyName.trim() : "";
    const stateCode = typeof body.stateCode === "string" ? body.stateCode.trim() : "";
    const timezone = typeof body.timezone === "string" ? body.timezone.trim() : "Asia/Kolkata";
    const defaultLanguage = body.defaultLanguage === "hi" ? "hi" : "en";
    const workingDaysRaw = Array.isArray(body.workingDays) ? body.workingDays : [];
    const workingDays = workingDaysRaw
      .filter((d): d is string => typeof d === "string" && VALID_DAYS.has(d));
    const workStartTime = typeof body.workStartTime === "string" ? body.workStartTime.trim() : "";
    const workEndTime = typeof body.workEndTime === "string" ? body.workEndTime.trim() : "";

    if (agencyName.length < 1 || agencyName.length > 120) {
      throw new BadRequestError("INVALID_NAME", "Agency name must be 1–120 characters.");
    }
    if (!/^\d{2}$/.test(stateCode)) {
      throw new BadRequestError("INVALID_STATE_CODE", "State code must be a 2-digit GST code.");
    }
    if (workingDays.length === 0) {
      throw new BadRequestError("INVALID_WORKING_DAYS", "Select at least one working day.");
    }
    if (!TIME_RE.test(workStartTime) || !TIME_RE.test(workEndTime)) {
      throw new BadRequestError("INVALID_TIME", "Working hours must use HH:mm format.");
    }

    const sanitized: AgencyGeneralSettingsInput = {
      agencyName,
      logoUrl: validateSafeUrl(body.logoUrl, "logoUrl"),
      address: typeof body.address === "string" ? body.address.trim().slice(0, 400) : "",
      stateName: typeof body.stateName === "string" ? body.stateName.trim().slice(0, 80) : "",
      stateCode,
      contactEmail: typeof body.contactEmail === "string" ? body.contactEmail.trim().slice(0, 254) : "",
      contactPhone: typeof body.contactPhone === "string" ? body.contactPhone.trim().slice(0, 32) : "",
      website: validateSafeUrl(body.website, "website"),
      timezone: timezone.slice(0, 64) || "Asia/Kolkata",
      defaultLanguage,
      workingDays,
      workStartTime,
      workEndTime,
    };

    const saved = await this.repo.saveGeneralSettings(sanitized, actor.userId);
    await this.repo.appendAuditLog({
      actorUid: actor.userId,
      actorEmail: actor.email,
      action: "AGENCY_SETTINGS_UPDATED",
      targetType: "agency_settings",
      targetId: "general",
      summary: `Updated general agency settings for ${agencyName}`,
    });
    return saved;
  }

  async getFinanceSettings(actor: AuthenticatedUser): Promise<AgencyFinanceSettingsInput> {
    this.assertPermission(actor, "settings.finance");
    return this.repo.getFinanceSettings();
  }

  async updateFinanceSettings(
    actor: AuthenticatedUser,
    body: Record<string, unknown>,
  ): Promise<AgencyFinanceSettingsInput> {
    this.assertPermission(actor, "settings.finance");
    const currency = typeof body.currency === "string" ? body.currency.trim().toUpperCase() : "INR";
    const invoicePrefix = typeof body.invoicePrefix === "string" ? body.invoicePrefix.trim().toUpperCase() : "";
    const gstin = typeof body.gstin === "string" ? body.gstin.trim().toUpperCase() : "";
    const fiscalYearStartMonth = Number(body.fiscalYearStartMonth ?? 4);
    const defaultGstRateBps = Number(body.defaultGstRateBps ?? 1800);
    const paymentTermsDays = Number(body.paymentTermsDays ?? 30);

    if (!VALID_CURRENCIES.has(currency)) {
      throw new BadRequestError("INVALID_CURRENCY", "Currency must be INR, USD, EUR, or GBP.");
    }
    if (invoicePrefix.length < 1 || invoicePrefix.length > 12) {
      throw new BadRequestError("INVALID_PREFIX", "Invoice prefix must be 1–12 characters.");
    }
    if (gstin.length > 20) {
      throw new BadRequestError("INVALID_GSTIN", "GSTIN exceeds 20 characters.");
    }
    if (!Number.isInteger(fiscalYearStartMonth) || fiscalYearStartMonth < 1 || fiscalYearStartMonth > 12) {
      throw new BadRequestError("INVALID_FY_MONTH", "Fiscal year start month must be 1–12.");
    }
    if (!Number.isInteger(defaultGstRateBps) || defaultGstRateBps < 0 || defaultGstRateBps > 10000) {
      throw new BadRequestError("INVALID_GST_RATE", "GST rate bps must be 0–10000.");
    }
    if (!Number.isInteger(paymentTermsDays) || paymentTermsDays < 0 || paymentTermsDays > 365) {
      throw new BadRequestError("INVALID_PAYMENT_TERMS", "Payment terms must be 0–365 days.");
    }

    const sanitized: AgencyFinanceSettingsInput = {
      currency: currency as AgencyFinanceSettingsInput["currency"],
      gstin,
      invoicePrefix,
      fiscalYearStartMonth,
      defaultGstRateBps,
      paymentTermsDays,
      bankDetailsNote: typeof body.bankDetailsNote === "string" ? body.bankDetailsNote.trim().slice(0, 500) : "",
    };

    const saved = await this.repo.saveFinanceSettings(sanitized, actor.userId);
    await this.repo.appendAuditLog({
      actorUid: actor.userId,
      actorEmail: actor.email,
      action: "FINANCE_SETTINGS_UPDATED",
      targetType: "finance_settings",
      targetId: "finance",
      summary: `Updated finance settings (${currency}, prefix ${invoicePrefix})`,
    });
    return saved;
  }

  async getSecuritySettings(actor: AuthenticatedUser): Promise<AgencySecuritySettingsInput> {
    this.assertPermission(actor, "settings.security");
    return this.repo.getSecuritySettings();
  }

  async updateSecuritySettings(
    actor: AuthenticatedUser,
    body: Record<string, unknown>,
  ): Promise<AgencySecuritySettingsInput> {
    this.assertPermission(actor, "settings.security");
    const sessionTimeoutMinutes = Number(body.sessionTimeoutMinutes);
    const passwordMinLength = Number(body.passwordMinLength);
    const inviteExpiryDays = Number(body.inviteExpiryDays);

    if (!Number.isInteger(sessionTimeoutMinutes) || sessionTimeoutMinutes < 5 || sessionTimeoutMinutes > 1440) {
      throw new BadRequestError("INVALID_SESSION_TIMEOUT", "Session timeout must be 5–1440 minutes.");
    }
    if (!Number.isInteger(passwordMinLength) || passwordMinLength < 8 || passwordMinLength > 64) {
      throw new BadRequestError("INVALID_PASSWORD_LENGTH", "Minimum password length must be 8–64.");
    }
    if (!Number.isInteger(inviteExpiryDays) || inviteExpiryDays < 1 || inviteExpiryDays > 30) {
      throw new BadRequestError("INVALID_INVITE_EXPIRY", "Invite expiry must be 1–30 days.");
    }

    const sanitized: AgencySecuritySettingsInput = {
      sessionTimeoutMinutes,
      requireMfaForAdmins: Boolean(body.requireMfaForAdmins),
      passwordMinLength,
      inviteExpiryDays,
      enforceVerifiedEmail: Boolean(body.enforceVerifiedEmail),
    };

    const saved = await this.repo.saveSecuritySettings(sanitized, actor.userId);
    await this.repo.appendAuditLog({
      actorUid: actor.userId,
      actorEmail: actor.email,
      action: "SECURITY_SETTINGS_UPDATED",
      targetType: "security_settings",
      targetId: "security",
      summary: `Updated security settings (timeout ${sessionTimeoutMinutes}m, MFA=${sanitized.requireMfaForAdmins})`,
    });
    return saved;
  }

  async listAuditLogs(actor: AuthenticatedUser, limitRaw?: unknown): Promise<AuditLogEntry[]> {
    this.assertPermission(actor, "audit_logs.view");
    const parsed = Number(limitRaw ?? 50);
    const limit = Number.isInteger(parsed) ? Math.min(Math.max(parsed, 1), 200) : 50;
    return this.repo.listAuditLogs(limit);
  }
}
