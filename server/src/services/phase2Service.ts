import { BadRequestError, ForbiddenError, NotFoundError } from "../errors/httpErrors.ts";
import { hasPermission } from "./ownershipService.ts";
import type { AuthenticatedUser } from "../types/auth.ts";

export type LeadStage =
  | "new"
  | "contacted"
  | "qualified"
  | "proposal_sent"
  | "negotiation"
  | "won"
  | "lost";

export const LEAD_STAGES: readonly LeadStage[] = [
  "new",
  "contacted",
  "qualified",
  "proposal_sent",
  "negotiation",
  "won",
  "lost",
];

export interface LeadRecord {
  id: string;
  name: string;
  company: string;
  phone: string;
  email: string;
  source: string;
  service: string;
  estimatedValuePaise: number;
  assigneeEmployeeId: string | null;
  followUpDate: string | null;
  notes: string;
  stage: LeadStage;
  lostReason: string;
  convertedClientId: string | null;
  isArchived: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ClientRecord {
  id: string;
  clientCode: string;
  name: string;
  company: string;
  email: string;
  phone: string;
  address: string;
  state: string;
  gstin: string;
  category: string;
  accountManagerEmployeeId: string | null;
  status: "active" | "inactive" | "archived";
  notes: string;
  sourceLeadId: string | null;
  isArchived: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CrmActivity {
  id: string;
  actorUserId: string;
  type: string;
  note: string;
  createdAt: string;
}

export interface LeadConversionResult {
  client: ClientRecord;
  reusedExisting: boolean;
  alreadyConverted: boolean;
}

export interface Phase2Repository {
  runInTransaction<T>(fn: (tx: Phase2Tx) => Promise<T>): Promise<T>;
}

export interface Phase2Tx {
  listLeads(filter: { assignedEmployeeId?: string; includeArchived?: boolean }): Promise<LeadRecord[]>;
  getLeadById(id: string): Promise<LeadRecord | null>;
  createLead(input: Omit<LeadRecord, "id" | "createdAt" | "updatedAt" | "convertedClientId" | "isArchived">): Promise<LeadRecord>;
  updateLead(id: string, patch: Partial<LeadRecord>): Promise<LeadRecord>;
  addLeadActivity(leadId: string, actorUserId: string, type: string, note: string): Promise<CrmActivity>;
  listClients(filter: { accountManagerEmployeeId?: string; includeArchived?: boolean }): Promise<ClientRecord[]>;
  getClientById(id: string): Promise<ClientRecord | null>;
  findClientByEmailOrPhone(normalizedEmail: string, normalizedPhone: string): Promise<ClientRecord | null>;
  nextClientCode(): Promise<string>;
  createClient(input: Omit<ClientRecord, "id" | "createdAt" | "updatedAt" | "isArchived">): Promise<ClientRecord>;
  updateClient(id: string, patch: Partial<ClientRecord>): Promise<ClientRecord>;
  addClientActivity(clientId: string, actorUserId: string, type: string, note: string): Promise<CrmActivity>;
}

export function normalizePhoneDigits(raw: string): string {
  return raw.replace(/\D/g, "");
}

export function normalizeEmail(raw: string): string {
  return raw.trim().toLowerCase();
}

export class Phase2Service {
  private readonly repo: Phase2Repository;

  constructor(repo: Phase2Repository) {
    this.repo = repo;
  }

  private isFullCrmAccess(actor: AuthenticatedUser): boolean {
    return actor.roles.has("owner") || actor.roles.has("administrator");
  }

  private assertLeadReadPermission(actor: AuthenticatedUser): void {
    if (!hasPermission(actor, "leads.read").allowed) {
      throw new ForbiddenError("PERMISSION_DENIED", "You do not have permission to view leads.");
    }
  }

  private assertLeadWritePermission(actor: AuthenticatedUser): void {
    if (!hasPermission(actor, "leads.write").allowed) {
      throw new ForbiddenError("PERMISSION_DENIED", "You do not have permission to modify leads.");
    }
  }

  private assertClientReadPermission(actor: AuthenticatedUser): void {
    if (
      !hasPermission(actor, "clients.read").allowed &&
      !hasPermission(actor, "clients.read_limited").allowed
    ) {
      throw new ForbiddenError("PERMISSION_DENIED", "You do not have permission to view clients.");
    }
  }

  async listLeads(actor: AuthenticatedUser, includeArchived = false): Promise<LeadRecord[]> {
    this.assertLeadReadPermission(actor);
    return this.repo.runInTransaction((tx) =>
      tx.listLeads({
        assignedEmployeeId: this.isFullCrmAccess(actor) || actor.roles.has("project_manager")
          ? undefined
          : (actor.ownership.employeeId ?? "__none__"),
        includeArchived,
      }),
    );
  }

  async createLead(actor: AuthenticatedUser, body: Record<string, unknown>): Promise<LeadRecord> {
    this.assertLeadWritePermission(actor);
    const name = typeof body.name === "string" ? body.name.trim() : "";
    if (!name || name.length > 120) {
      throw new BadRequestError("INVALID_NAME", "Lead name is required (1–120 chars).");
    }
    const stageRaw = typeof body.stage === "string" ? body.stage : "new";
    if (!(LEAD_STAGES as readonly string[]).includes(stageRaw)) {
      throw new BadRequestError("INVALID_STAGE", "Unsupported lead stage.");
    }
    const stage = stageRaw as LeadStage;
    const lostReason = typeof body.lostReason === "string" ? body.lostReason.trim() : "";
    if (stage === "lost" && !lostReason) {
      throw new BadRequestError("LOST_REASON_REQUIRED", "A lost reason is required when marking a lead as Lost.");
    }
    const paise = Number(body.estimatedValuePaise ?? 0);
    if (!Number.isInteger(paise) || paise < 0) {
      throw new BadRequestError("INVALID_MONEY", "estimatedValuePaise must be a non-negative integer.");
    }

    const assignee = this.isFullCrmAccess(actor)
      ? (typeof body.assigneeEmployeeId === "string" ? body.assigneeEmployeeId : actor.ownership.employeeId)
      : actor.ownership.employeeId;

    return this.repo.runInTransaction(async (tx) => {
      const lead = await tx.createLead({
        name,
        company: typeof body.company === "string" ? body.company.trim().slice(0, 120) : "",
        phone: typeof body.phone === "string" ? body.phone.trim().slice(0, 32) : "",
        email: typeof body.email === "string" ? normalizeEmail(body.email).slice(0, 254) : "",
        source: typeof body.source === "string" ? body.source.trim().slice(0, 60) : "",
        service: typeof body.service === "string" ? body.service.trim().slice(0, 100) : "",
        estimatedValuePaise: paise,
        assigneeEmployeeId: assignee,
        followUpDate: typeof body.followUpDate === "string" ? body.followUpDate.trim() : null,
        notes: typeof body.notes === "string" ? body.notes.trim().slice(0, 4000) : "",
        stage,
        lostReason,
      });
      await tx.addLeadActivity(lead.id, actor.userId, "created", `Created lead in stage ${stage}`);
      return lead;
    });
  }

  async changeLeadStage(
    actor: AuthenticatedUser,
    leadId: string,
    stageRaw: unknown,
    lostReasonRaw?: unknown,
  ): Promise<LeadRecord> {
    this.assertLeadWritePermission(actor);
    if (typeof stageRaw !== "string" || !(LEAD_STAGES as readonly string[]).includes(stageRaw)) {
      throw new BadRequestError("INVALID_STAGE", "Unsupported lead stage.");
    }
    const stage = stageRaw as LeadStage;
    const lostReason = typeof lostReasonRaw === "string" ? lostReasonRaw.trim() : "";
    if (stage === "lost" && !lostReason) {
      throw new BadRequestError("LOST_REASON_REQUIRED", "A lost reason is required when marking a lead as Lost.");
    }

    return this.repo.runInTransaction(async (tx) => {
      const lead = await tx.getLeadById(leadId);
      if (!lead) throw new NotFoundError("LEAD_NOT_FOUND", "Lead not found.");
      if (!this.isFullCrmAccess(actor) && lead.assigneeEmployeeId !== actor.ownership.employeeId) {
        throw new ForbiddenError("OWNERSHIP_DENIED", "Employees may only modify assigned leads.");
      }
      const updated = await tx.updateLead(leadId, {
        stage,
        lostReason: stage === "lost" ? lostReason : lead.lostReason,
      });
      await tx.addLeadActivity(
        leadId,
        actor.userId,
        "stage_changed",
        stage === "lost" ? `Stage -> lost (${lostReason})` : `Stage -> ${stage}`,
      );
      return updated;
    });
  }

  async convertWonLead(actor: AuthenticatedUser, leadId: string): Promise<LeadConversionResult> {
    if (!this.isFullCrmAccess(actor)) {
      throw new ForbiddenError("PERMISSION_DENIED", "Only Owner or Administrator can convert leads to clients.");
    }

    return this.repo.runInTransaction(async (tx) => {
      const lead = await tx.getLeadById(leadId);
      if (!lead) throw new NotFoundError("LEAD_NOT_FOUND", "Lead not found.");
      if (lead.stage !== "won") {
        throw new BadRequestError("LEAD_NOT_WON", "Only Won leads can be converted to clients.");
      }
      if (lead.convertedClientId) {
        const existing = await tx.getClientById(lead.convertedClientId);
        if (existing) {
          return { client: existing, reusedExisting: true, alreadyConverted: true };
        }
      }

      const normEmail = normalizeEmail(lead.email);
      const normPhone = normalizePhoneDigits(lead.phone);
      const match = await tx.findClientByEmailOrPhone(normEmail, normPhone);
      if (match) {
        await tx.updateLead(leadId, { convertedClientId: match.id });
        await tx.addLeadActivity(leadId, actor.userId, "converted_linked", `Linked to existing client ${match.clientCode}`);
        await tx.addClientActivity(match.id, actor.userId, "lead_linked", `Linked from won lead: ${lead.name}`);
        return { client: match, reusedExisting: true, alreadyConverted: false };
      }

      const clientCode = await tx.nextClientCode();
      const client = await tx.createClient({
        clientCode,
        name: lead.name,
        company: lead.company,
        email: normEmail,
        phone: lead.phone,
        address: "",
        state: "",
        gstin: "",
        category: "General",
        accountManagerEmployeeId: lead.assigneeEmployeeId,
        status: "active",
        notes: lead.notes,
        sourceLeadId: lead.id,
      });
      await tx.updateLead(leadId, { convertedClientId: client.id });
      await tx.addLeadActivity(leadId, actor.userId, "converted_created", `Converted to new client ${client.clientCode}`);
      await tx.addClientActivity(client.id, actor.userId, "created_from_lead", `Created from won lead: ${lead.name}`);
      return { client, reusedExisting: false, alreadyConverted: false };
    });
  }

  async listClients(actor: AuthenticatedUser, includeArchived = false): Promise<ClientRecord[]> {
    this.assertClientReadPermission(actor);
    const seeAll =
      this.isFullCrmAccess(actor) ||
      actor.roles.has("project_manager") ||
      actor.roles.has("accountant");
    return this.repo.runInTransaction((tx) =>
      tx.listClients({
        accountManagerEmployeeId: seeAll ? undefined : (actor.ownership.employeeId ?? "__none__"),
        includeArchived,
      }),
    );
  }
}
