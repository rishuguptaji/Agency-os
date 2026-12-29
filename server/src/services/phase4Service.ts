import { BadRequestError, ForbiddenError, NotFoundError } from "../errors/httpErrors.ts";
import { hasPermission } from "./ownershipService.ts";
import type { AuthenticatedUser } from "../types/auth.ts";

export type TaskStatus =
  | "to_do"
  | "in_progress"
  | "in_review"
  | "revision_required"
  | "completed"
  | "cancelled";

export const TASK_STATUSES: readonly TaskStatus[] = [
  "to_do",
  "in_progress",
  "in_review",
  "revision_required",
  "completed",
  "cancelled",
];

export type TaskPriority = "low" | "medium" | "high" | "urgent";

export const TASK_PRIORITIES: readonly TaskPriority[] = ["low", "medium", "high", "urgent"];

export type TaskRecurrenceRule = "none" | "daily" | "weekly" | "monthly";

export const TASK_RECURRENCE_RULES: readonly TaskRecurrenceRule[] = [
  "none",
  "daily",
  "weekly",
  "monthly",
];

export interface TaskRecord {
  id: string;
  taskCode: string;
  title: string;
  projectId: string | null;
  clientUserId: string | null;
  assigneeEmployeeIds: string[];
  teamLeaderEmployeeId: string | null;
  priority: TaskPriority;
  status: TaskStatus;
  description: string;
  deadline: string;
  progressPercent: number;
  clientVisible: boolean;
  recurrenceRule: TaskRecurrenceRule;
  recurrenceSeriesId: string | null;
  occurrenceKey: string | null;
  nextOccurrenceCreated: boolean;
  totalMinutesLogged: number;
  isArchived: boolean;
  completedByUserId: string | null;
  completedAt: string | null;
  createdByUserId: string;
  createdAt: string;
  updatedAt: string;
}

export interface TaskViewRecord extends TaskRecord {
  isOverdue: boolean;
}

export interface TimeEntryRecord {
  id: string;
  taskId: string;
  userId: string;
  minutes: number;
  mode: "timer" | "manual";
  note: string;
  workDate: string;
  createdAt: string;
}

export interface Phase4Repository {
  listTasks(): Promise<TaskRecord[]>;
  getTaskById(id: string): Promise<TaskRecord | null>;
  nextTaskCode(): Promise<string>;
  createTask(record: TaskRecord): Promise<TaskRecord>;
  updateTask(id: string, patch: Partial<TaskRecord>): Promise<TaskRecord>;
  hasRecurrenceKey(key: string): Promise<boolean>;
  claimRecurrenceKey(key: string, taskId: string): Promise<boolean>;
  appendTimeEntry(entry: TimeEntryRecord): Promise<TimeEntryRecord>;
  listTimeEntries(taskId: string): Promise<TimeEntryRecord[]>;
}

const ISO_DATE_REGEX = /^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/;

export function isValidIsoDate(val: unknown): val is string {
  if (typeof val !== "string" || !ISO_DATE_REGEX.test(val)) return false;
  const parsed = new Date(`${val}T00:00:00Z`);
  if (Number.isNaN(parsed.getTime())) return false;
  return parsed.toISOString().slice(0, 10) === val;
}

/** Pure overdue computation derived strictly from deadline and status. */
export function isTaskOverdue(
  deadline: string,
  status: TaskStatus,
  todayIso: string = new Date().toISOString().slice(0, 10),
): boolean {
  if (status === "completed" || status === "cancelled") return false;
  if (!isValidIsoDate(deadline) || !isValidIsoDate(todayIso)) return false;
  return deadline < todayIso;
}

/** Advances an ISO YYYY-MM-DD date by daily, weekly, or monthly recurrence interval. */
export function computeNextDeadline(currentDeadline: string, rule: TaskRecurrenceRule): string | null {
  if (rule === "none" || !isValidIsoDate(currentDeadline)) return null;
  const date = new Date(`${currentDeadline}T00:00:00Z`);
  if (rule === "daily") {
    date.setUTCDate(date.getUTCDate() + 1);
  } else if (rule === "weekly") {
    date.setUTCDate(date.getUTCDate() + 7);
  } else if (rule === "monthly") {
    const day = date.getUTCDate();
    date.setUTCMonth(date.getUTCMonth() + 1, 1);
    const maxDay = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + 1, 0)).getUTCDate();
    date.setUTCDate(Math.min(day, maxDay));
  }
  return date.toISOString().slice(0, 10);
}

function canReadTask(auth: AuthenticatedUser, task: TaskRecord): boolean {
  if (
    auth.roles.has("owner") ||
    auth.roles.has("administrator") ||
    auth.roles.has("project_manager")
  ) {
    return true;
  }
  const empId = auth.ownership.employeeId;
  if (
    auth.roles.has("team_leader") &&
    empId &&
    (task.teamLeaderEmployeeId === empId || task.assigneeEmployeeIds.includes(empId))
  ) {
    return true;
  }
  if (
    (auth.roles.has("employee") || auth.roles.has("accountant")) &&
    empId &&
    task.assigneeEmployeeIds.includes(empId)
  ) {
    return true;
  }
  if (auth.roles.has("client") && task.clientVisible && task.clientUserId === auth.userId) {
    return true;
  }
  return false;
}

function canReviewTask(auth: AuthenticatedUser, task: TaskRecord): boolean {
  if (
    auth.roles.has("owner") ||
    auth.roles.has("administrator") ||
    auth.roles.has("project_manager")
  ) {
    return true;
  }
  return (
    auth.roles.has("team_leader") &&
    Boolean(auth.ownership.employeeId && task.teamLeaderEmployeeId === auth.ownership.employeeId)
  );
}

function toView(task: TaskRecord, todayIso?: string): TaskViewRecord {
  return {
    ...task,
    isOverdue: isTaskOverdue(task.deadline, task.status, todayIso),
  };
}

export class Phase4Service {
  private readonly repo: Phase4Repository;

  constructor(repo: Phase4Repository) {
    this.repo = repo;
  }

  async listTasks(
    auth: AuthenticatedUser,
    options: { includeArchived?: boolean; todayIso?: string } = {},
  ): Promise<TaskViewRecord[]> {
    const all = await this.repo.listTasks();
    return all
      .filter((t) => (options.includeArchived ? true : !t.isArchived))
      .filter((t) => canReadTask(auth, t))
      .map((t) => toView(t, options.todayIso));
  }

  async createTask(
    auth: AuthenticatedUser,
    input: {
      title?: unknown;
      projectId?: unknown;
      clientUserId?: unknown;
      assigneeEmployeeIds?: unknown;
      teamLeaderEmployeeId?: unknown;
      priority?: unknown;
      status?: unknown;
      description?: unknown;
      deadline?: unknown;
      progressPercent?: unknown;
      clientVisible?: unknown;
      recurrenceRule?: unknown;
    },
  ): Promise<TaskViewRecord> {
    if (!hasPermission(auth, "tasks.write") && !auth.roles.has("owner") && !auth.roles.has("administrator")) {
      throw new ForbiddenError("You do not have permission to create tasks.");
    }
    if (auth.roles.has("client") || (auth.roles.has("employee") && !auth.roles.has("team_leader"))) {
      throw new ForbiddenError("Only Owner, Admin, PM, or Team Leader can create tasks.");
    }

    const title = typeof input.title === "string" ? input.title.trim() : "";
    if (!title) throw new BadRequestError("Task title is required.");
    if (!isValidIsoDate(input.deadline)) {
      throw new BadRequestError("deadline must be a valid YYYY-MM-DD date.");
    }

    const priority = (typeof input.priority === "string" ? input.priority : "medium") as TaskPriority;
    if (!TASK_PRIORITIES.includes(priority)) {
      throw new BadRequestError("Invalid task priority.");
    }
    const status = (typeof input.status === "string" ? input.status : "to_do") as TaskStatus;
    if (!TASK_STATUSES.includes(status)) {
      throw new BadRequestError("Invalid task status.");
    }
    const recurrenceRule = (
      typeof input.recurrenceRule === "string" ? input.recurrenceRule : "none"
    ) as TaskRecurrenceRule;
    if (!TASK_RECURRENCE_RULES.includes(recurrenceRule)) {
      throw new BadRequestError("Invalid recurrence rule.");
    }

    const progress =
      typeof input.progressPercent === "number" && Number.isInteger(input.progressPercent)
        ? input.progressPercent
        : 0;
    if (progress < 0 || progress > 100) {
      throw new BadRequestError("progressPercent must be an integer between 0 and 100.");
    }

    const now = new Date().toISOString();
    const id = `tsk_${crypto.randomUUID()}`;
    const code = await this.repo.nextTaskCode();
    const record: TaskRecord = {
      id,
      taskCode: code,
      title,
      projectId: typeof input.projectId === "string" && input.projectId.trim() ? input.projectId.trim() : null,
      clientUserId: typeof input.clientUserId === "string" && input.clientUserId.trim() ? input.clientUserId.trim() : null,
      assigneeEmployeeIds: Array.isArray(input.assigneeEmployeeIds)
        ? Array.from(new Set(input.assigneeEmployeeIds.filter((x): x is string => typeof x === "string" && x.trim().length > 0)))
        : [],
      teamLeaderEmployeeId:
        typeof input.teamLeaderEmployeeId === "string" && input.teamLeaderEmployeeId.trim()
          ? input.teamLeaderEmployeeId.trim()
          : auth.roles.has("team_leader")
            ? auth.ownership.employeeId
            : null,
      priority,
      status,
      description: typeof input.description === "string" ? input.description.trim() : "",
      deadline: input.deadline,
      progressPercent: progress,
      clientVisible: input.clientVisible === true,
      recurrenceRule,
      recurrenceSeriesId: recurrenceRule !== "none" ? id : null,
      occurrenceKey: recurrenceRule !== "none" ? `${id}_${input.deadline}` : null,
      nextOccurrenceCreated: false,
      totalMinutesLogged: 0,
      isArchived: false,
      completedByUserId: null,
      completedAt: null,
      createdByUserId: auth.userId,
      createdAt: now,
      updatedAt: now,
    };

    const created = await this.repo.createTask(record);
    return toView(created);
  }

  /**
   * Transitions task status while enforcing:
   *  - Only authorised reviewers can move a task in review (or any task) to Completed or Revision Required.
   *  - Completing a recurring task spawns the next occurrence at most ONCE via atomic lock key.
   */
  async transitionTaskStatus(
    auth: AuthenticatedUser,
    taskId: string,
    targetStatusRaw: unknown,
    progressPercentRaw?: unknown,
    todayIso?: string,
  ): Promise<{ task: TaskViewRecord; spawnedNextTask: TaskViewRecord | null }> {
    const task = await this.repo.getTaskById(taskId);
    if (!task) throw new NotFoundError("Task not found.");
    if (!canReadTask(auth, task)) {
      throw new ForbiddenError("Access denied to this task.");
    }

    const nextStatus = typeof targetStatusRaw === "string" ? targetStatusRaw : "";
    if (!TASK_STATUSES.includes(nextStatus as TaskStatus)) {
      throw new BadRequestError("Invalid task status.");
    }

    const reviewer = canReviewTask(auth, task);
    if (
      (nextStatus === "completed" ||
        nextStatus === "revision_required" ||
        nextStatus === "cancelled" ||
        (task.status === "in_review" && nextStatus !== "in_review")) &&
      !reviewer
    ) {
      throw new ForbiddenError("Only an authorised reviewer may approve, complete, or revise this task.");
    }

    let nextProgress = task.progressPercent;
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
    } else if (nextStatus === "completed") {
      nextProgress = 100;
    }

    const now = new Date().toISOString();
    const updated = await this.repo.updateTask(taskId, {
      status: nextStatus as TaskStatus,
      progressPercent: nextProgress,
      ...(nextStatus === "completed"
        ? { completedByUserId: auth.userId, completedAt: now }
        : {}),
      updatedAt: now,
    });

    let spawnedNextTask: TaskRecord | null = null;
    if (nextStatus === "completed" && updated.recurrenceRule !== "none" && !updated.nextOccurrenceCreated) {
      const nextDeadline = computeNextDeadline(updated.deadline, updated.recurrenceRule);
      const seriesId = updated.recurrenceSeriesId ?? updated.id;
      if (nextDeadline) {
        const key = `${seriesId}_${nextDeadline}`;
        const nextId = `tsk_${crypto.randomUUID()}`;
        const claimed = await this.repo.claimRecurrenceKey(key, nextId);
        if (claimed) {
          const nextCode = await this.repo.nextTaskCode();
          spawnedNextTask = await this.repo.createTask({
            ...updated,
            id: nextId,
            taskCode: nextCode,
            status: "to_do",
            deadline: nextDeadline,
            progressPercent: 0,
            recurrenceSeriesId: seriesId,
            occurrenceKey: key,
            nextOccurrenceCreated: false,
            totalMinutesLogged: 0,
            completedByUserId: null,
            completedAt: null,
            createdAt: now,
            updatedAt: now,
          });
        }
        await this.repo.updateTask(taskId, { nextOccurrenceCreated: true, updatedAt: now });
      }
    }

    return {
      task: toView(updated, todayIso),
      spawnedNextTask: spawnedNextTask ? toView(spawnedNextTask, todayIso) : null,
    };
  }

  async logTimeEntry(
    auth: AuthenticatedUser,
    taskId: string,
    input: { minutes?: unknown; mode?: unknown; note?: unknown; workDate?: unknown },
  ): Promise<TimeEntryRecord> {
    if (auth.roles.has("client")) {
      throw new ForbiddenError("Clients cannot log or inspect employee time entries.");
    }
    const task = await this.repo.getTaskById(taskId);
    if (!task) throw new NotFoundError("Task not found.");
    if (!canReadTask(auth, task)) {
      throw new ForbiddenError("Access denied to this task.");
    }
    const minutes = input.minutes;
    if (typeof minutes !== "number" || !Number.isInteger(minutes) || minutes < 1 || minutes > 1440) {
      throw new BadRequestError("minutes must be an integer between 1 and 1440.");
    }
    const mode = input.mode === "timer" ? "timer" : "manual";
    const workDate = isValidIsoDate(input.workDate)
      ? input.workDate
      : new Date().toISOString().slice(0, 10);

    const now = new Date().toISOString();
    const entry = await this.repo.appendTimeEntry({
      id: `te_${crypto.randomUUID()}`,
      taskId,
      userId: auth.userId,
      minutes,
      mode,
      note: typeof input.note === "string" ? input.note.trim().slice(0, 500) : "",
      workDate,
      createdAt: now,
    });
    await this.repo.updateTask(taskId, {
      totalMinutesLogged: task.totalMinutesLogged + minutes,
      updatedAt: now,
    });
    return entry;
  }

  async listTimeEntries(auth: AuthenticatedUser, taskId: string): Promise<TimeEntryRecord[]> {
    if (auth.roles.has("client")) {
      throw new ForbiddenError("Clients cannot view employee time entries.");
    }
    const task = await this.repo.getTaskById(taskId);
    if (!task) throw new NotFoundError("Task not found.");
    if (!canReadTask(auth, task)) {
      throw new ForbiddenError("Access denied to this task.");
    }
    return this.repo.listTimeEntries(taskId);
  }
}
