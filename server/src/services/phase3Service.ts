import { BadRequestError, ForbiddenError, NotFoundError } from "../errors/httpErrors.ts";
import { hasPermission } from "./ownershipService.ts";
import type { AuthenticatedUser } from "../types/auth.ts";

export type ProjectStatus =
  | "planning"
  | "not_started"
  | "in_progress"
  | "on_hold"
  | "in_review"
  | "completed"
  | "cancelled";

export const PROJECT_STATUSES: readonly ProjectStatus[] = [
  "planning",
  "not_started",
  "in_progress",
  "on_hold",
  "in_review",
  "completed",
  "cancelled",
];

export type ProjectPriority = "low" | "medium" | "high" | "urgent";

export const PROJECT_PRIORITIES: readonly ProjectPriority[] = [
  "low",
  "medium",
  "high",
  "urgent",
];

export interface ProjectRecord {
  id: string;
  projectCode: string;
  name: string;
  clientId: string | null;
  category: string;
  description: string;
  managerEmployeeId: string | null;
  teamEmployeeIds: string[];
  clientUserId: string | null;
  startDate: string;
  deadline: string;
  priority: ProjectPriority;
  status: ProjectStatus;
  progressPercent: number;
  budgetPaise?: number;
  spentPaise?: number;
  isArchived: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ProjectActivityRecord {
  id: string;
  projectId: string;
  actorUserId: string;
  type: string;
  note: string;
  fromStatus?: ProjectStatus;
  toStatus?: ProjectStatus;
  createdAt: string;
}

export interface ApprovalRecord {
  id: string;
  projectId: string;
  deliverableId: string;
  decision: "approved" | "changes_requested";
  comment: string;
  decidedByUserId: string;
  decidedAt: string;
}

export interface Phase3Repository {
  listProjects(): Promise<ProjectRecord[]>;
  getProjectById(id: string): Promise<ProjectRecord | null>;
  nextProjectCode(): Promise<string>;
  createProject(record: ProjectRecord): Promise<ProjectRecord>;
  updateProject(id: string, patch: Partial<ProjectRecord>): Promise<ProjectRecord>;
  appendActivity(activity: ProjectActivityRecord): Promise<void>;
  listActivities(projectId: string): Promise<ProjectActivityRecord[]>;
  appendApproval(record: ApprovalRecord): Promise<ApprovalRecord>;
}

const ISO_DATE_REGEX = /^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/;

function isValidIsoDate(val: unknown): val is string {
  if (typeof val !== "string" || !ISO_DATE_REGEX.test(val)) return false;
  const parsed = new Date(`${val}T00:00:00Z`);
  if (Number.isNaN(parsed.getTime())) return false;
  return parsed.toISOString().slice(0, 10) === val;
}

function canSeeBudget(auth: AuthenticatedUser, project: ProjectRecord): boolean {
  if (
    auth.roles.has("owner") ||
    auth.roles.has("administrator") ||
    auth.roles.has("accountant")
  ) {
    return true;
  }
  return (
    auth.roles.has("project_manager") &&
    Boolean(auth.ownership.employeeId && project.managerEmployeeId === auth.ownership.employeeId)
  );
}

function canReadProject(auth: AuthenticatedUser, project: ProjectRecord): boolean {
  if (
    auth.roles.has("owner") ||
    auth.roles.has("administrator") ||
    auth.roles.has("accountant")
  ) {
    return true;
  }
  if (
    auth.roles.has("project_manager") &&
    auth.ownership.employeeId &&
    project.managerEmployeeId === auth.ownership.employeeId
  ) {
    return true;
  }
  if (
    (auth.roles.has("team_leader") || auth.roles.has("employee")) &&
    auth.ownership.employeeId &&
    project.teamEmployeeIds.includes(auth.ownership.employeeId)
  ) {
    return true;
  }
  if (auth.roles.has("client") && project.clientUserId === auth.userId) {
    return true;
  }
  return false;
}

function redactBudgetIfUnauthorized(
  auth: AuthenticatedUser,
  project: ProjectRecord,
): ProjectRecord {
  if (canSeeBudget(auth, project)) {
    return project;
  }
  const { budgetPaise: _b, spentPaise: _s, ...safe } = project;
  return safe;
}

export class Phase3Service {
  private readonly repo: Phase3Repository;

  constructor(repo: Phase3Repository) {
    this.repo = repo;
  }

  async listProjects(auth: AuthenticatedUser, includeArchived = false): Promise<ProjectRecord[]> {
    const all = await this.repo.listProjects();
    return all
      .filter((p) => (includeArchived ? true : !p.isArchived))
      .filter((p) => canReadProject(auth, p))
      .map((p) => redactBudgetIfUnauthorized(auth, p));
  }

  async createProject(
    auth: AuthenticatedUser,
    input: {
      name?: unknown;
      clientId?: unknown;
      category?: unknown;
      description?: unknown;
      managerEmployeeId?: unknown;
      teamEmployeeIds?: unknown;
      clientUserId?: unknown;
      startDate?: unknown;
      deadline?: unknown;
      priority?: unknown;
      status?: unknown;
      progressPercent?: unknown;
      budgetPaise?: unknown;
      spentPaise?: unknown;
    },
  ): Promise<ProjectRecord> {
    if (!hasPermission(auth, "projects.write")) {
      throw new ForbiddenError("You do not have permission to create projects.");
    }

    const name = typeof input.name === "string" ? input.name.trim() : "";
    if (!name) throw new BadRequestError("Project name is required.");

    if (!isValidIsoDate(input.startDate) || !isValidIsoDate(input.deadline)) {
      throw new BadRequestError("startDate and deadline must be valid YYYY-MM-DD dates.");
    }
    if (input.deadline < input.startDate) {
      throw new BadRequestError("deadline cannot be earlier than startDate.");
    }

    const priority = (typeof input.priority === "string" ? input.priority : "medium") as ProjectPriority;
    if (!PROJECT_PRIORITIES.includes(priority)) {
      throw new BadRequestError("Invalid project priority.");
    }

    const status = (typeof input.status === "string" ? input.status : "planning") as ProjectStatus;
    if (!PROJECT_STATUSES.includes(status)) {
      throw new BadRequestError("Invalid project status.");
    }

    const progress =
      typeof input.progressPercent === "number" && Number.isInteger(input.progressPercent)
        ? input.progressPercent
        : 0;
    if (progress < 0 || progress > 100) {
      throw new BadRequestError("progressPercent must be an integer between 0 and 100.");
    }

    const canWriteBudget =
      auth.roles.has("owner") || auth.roles.has("administrator") || auth.roles.has("accountant");
    const budgetPaise =
      canWriteBudget && typeof input.budgetPaise === "number" && Number.isInteger(input.budgetPaise) && input.budgetPaise >= 0
        ? input.budgetPaise
        : undefined;
    const spentPaise =
      canWriteBudget && typeof input.spentPaise === "number" && Number.isInteger(input.spentPaise) && input.spentPaise >= 0
        ? input.spentPaise
        : undefined;

    const now = new Date().toISOString();
    const code = await this.repo.nextProjectCode();
    const record: ProjectRecord = {
      id: `prj_${crypto.randomUUID()}`,
      projectCode: code,
      name,
      clientId: typeof input.clientId === "string" && input.clientId.trim() ? input.clientId.trim() : null,
      category: typeof input.category === "string" ? input.category.trim() : "",
      description: typeof input.description === "string" ? input.description.trim() : "",
      managerEmployeeId:
        auth.roles.has("project_manager") && !auth.roles.has("owner") && !auth.roles.has("administrator")
          ? auth.ownership.employeeId
          : typeof input.managerEmployeeId === "string" && input.managerEmployeeId.trim()
            ? input.managerEmployeeId.trim()
            : null,
      teamEmployeeIds: Array.isArray(input.teamEmployeeIds)
        ? input.teamEmployeeIds.filter((x): x is string => typeof x === "string" && x.trim().length > 0)
        : [],
      clientUserId: typeof input.clientUserId === "string" && input.clientUserId.trim() ? input.clientUserId.trim() : null,
      startDate: input.startDate,
      deadline: input.deadline,
      priority,
      status,
      progressPercent: progress,
      ...(budgetPaise !== undefined ? { budgetPaise } : {}),
      ...(spentPaise !== undefined ? { spentPaise } : {}),
      isArchived: false,
      createdAt: now,
      updatedAt: now,
    };

    const created = await this.repo.createProject(record);
    await this.repo.appendActivity({
      id: `act_${crypto.randomUUID()}`,
      projectId: created.id,
      actorUserId: auth.userId,
      type: "project_created",
      note: `Created project ${created.projectCode} (${created.status})`,
      toStatus: created.status,
      createdAt: now,
    });
    return redactBudgetIfUnauthorized(auth, created);
  }

  async changeProjectStatus(
    auth: AuthenticatedUser,
    projectId: string,
    targetStatusRaw: unknown,
    progressPercentRaw?: unknown,
  ): Promise<ProjectRecord> {
    const project = await this.repo.getProjectById(projectId);
    if (!project) throw new NotFoundError("Project not found.");

    const isManager =
      auth.roles.has("owner") ||
      auth.roles.has("administrator") ||
      (auth.roles.has("project_manager") && project.managerEmployeeId === auth.ownership.employeeId);
    if (!isManager) {
      throw new ForbiddenError("You do not have authority to change this project's status.");
    }

    const nextStatus = typeof targetStatusRaw === "string" ? targetStatusRaw : "";
    if (!PROJECT_STATUSES.includes(nextStatus as ProjectStatus)) {
      throw new BadRequestError("Invalid project status.");
    }

    let nextProgress = project.progressPercent;
    if (progressPercentRaw !== undefined) {
      if (
        typeof progressPercentRaw !== "number" ||
        !Number.isInteger(progressPercentRaw) ||
        progressPercentRaw < 0 ||
        progressPercentRaw > 100
      ) {
        throw new BadRequestError("progressPercent must be an integer between 0 and 100.");
      }
      nextProgress = progressPercentRaw;
    }

    const now = new Date().toISOString();
    const updated = await this.repo.updateProject(projectId, {
      status: nextStatus as ProjectStatus,
      progressPercent: nextProgress,
      updatedAt: now,
    });

    await this.repo.appendActivity({
      id: `act_${crypto.randomUUID()}`,
      projectId,
      actorUserId: auth.userId,
      type: "status_changed",
      note: `Status changed from ${project.status} to ${nextStatus}`,
      fromStatus: project.status,
      toStatus: nextStatus as ProjectStatus,
      createdAt: now,
    });

    return redactBudgetIfUnauthorized(auth, updated);
  }

  async getProjectActivities(
    auth: AuthenticatedUser,
    projectId: string,
  ): Promise<ProjectActivityRecord[]> {
    const project = await this.repo.getProjectById(projectId);
    if (!project) throw new NotFoundError("Project not found.");
    if (!canReadProject(auth, project)) {
      throw new ForbiddenError("Access denied to this project.");
    }
    return this.repo.listActivities(projectId);
  }

  async recordDeliverableApproval(
    auth: AuthenticatedUser,
    projectId: string,
    deliverableId: string,
    decisionRaw: unknown,
    commentRaw: unknown,
  ): Promise<ApprovalRecord> {
    const project = await this.repo.getProjectById(projectId);
    if (!project) throw new NotFoundError("Project not found.");

    const canApprove =
      auth.roles.has("owner") ||
      auth.roles.has("administrator") ||
      (auth.roles.has("project_manager") && project.managerEmployeeId === auth.ownership.employeeId) ||
      (auth.roles.has("client") && project.clientUserId === auth.userId);
    if (!canApprove) {
      throw new ForbiddenError("You are not authorized to record approvals for this project.");
    }

    if (decisionRaw !== "approved" && decisionRaw !== "changes_requested") {
      throw new BadRequestError("decision must be 'approved' or 'changes_requested'.");
    }

    const now = new Date().toISOString();
    const record: ApprovalRecord = {
      id: `apr_${crypto.randomUUID()}`,
      projectId,
      deliverableId,
      decision: decisionRaw,
      comment: typeof commentRaw === "string" ? commentRaw.trim() : "",
      decidedByUserId: auth.userId,
      decidedAt: now,
    };
    return this.repo.appendApproval(record);
  }
}
