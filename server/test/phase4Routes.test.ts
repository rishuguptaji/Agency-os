import assert from "node:assert/strict";
import { test } from "node:test";
import {
  Phase4Service,
  computeNextDeadline,
  isTaskOverdue,
  type Phase4Repository,
  type TaskRecord,
  type TimeEntryRecord,
} from "../src/services/phase4Service.ts";
import type { AuthenticatedUser } from "../src/types/auth.ts";

function makeUser(
  userId: string,
  role: string,
  employeeId: string | null,
  permissions: string[],
): AuthenticatedUser {
  return {
    userId,
    firebaseUid: `fb_${userId}`,
    email: `${role}@agency.example`,
    fullName: role,
    preferredLocale: "en",
    isActive: true,
    roles: new Set([role as never]),
    permissions: new Set(permissions),
    ownership: {
      userId,
      employeeId,
      clientId: role === "client" ? "cli_1" : null,
      managedProjectIds: new Set(),
      ledTeamIds: new Set(),
      teamMemberEmployeeIds: new Set(),
      assignedLeadIds: new Set(),
      assignedClientIds: new Set(),
      assignedProjectIds: new Set(),
      assignedTaskIds: new Set(),
    },
  };
}

function createRepo(): Phase4Repository {
  let seq = 1;
  const tasks = new Map<string, TaskRecord>();
  const recKeys = new Map<string, string>();
  const entries = new Map<string, TimeEntryRecord[]>();

  return {
    async listTasks() {
      return Array.from(tasks.values());
    },
    async getTaskById(id) {
      return tasks.get(id) ?? null;
    },
    async nextTaskCode() {
      return `TSK-${String(seq++).padStart(4, "0")}`;
    },
    async createTask(record) {
      tasks.set(record.id, { ...record });
      return { ...record };
    },
    async updateTask(id, patch) {
      const cur = tasks.get(id);
      if (!cur) throw new Error("Missing task");
      const next = { ...cur, ...patch };
      tasks.set(id, next);
      return { ...next };
    },
    async hasRecurrenceKey(key) {
      return recKeys.has(key);
    },
    async claimRecurrenceKey(key, taskId) {
      if (recKeys.has(key)) return false;
      recKeys.set(key, taskId);
      return true;
    },
    async appendTimeEntry(entry) {
      const list = entries.get(entry.taskId) ?? [];
      list.push({ ...entry });
      entries.set(entry.taskId, list);
      return { ...entry };
    },
    async listTimeEntries(taskId) {
      return [...(entries.get(taskId) ?? [])];
    },
  };
}

test("recurrence spawns next occurrence exactly once and handles month-end rollover", async () => {
  assert.equal(computeNextDeadline("2027-01-31", "monthly"), "2027-02-28");
  assert.equal(computeNextDeadline("2026-12-27", "weekly"), "2027-01-03");

  const repo = createRepo();
  const svc = new Phase4Service(repo);
  const owner = makeUser("u_owner", "owner", "emp_owner", ["tasks.write", "tasks.review"]);

  const created = await svc.createTask(owner, {
    title: "Weekly SEO Audit",
    deadline: "2026-12-27",
    priority: "medium",
    recurrenceRule: "weekly",
    teamLeaderEmployeeId: "emp_tl",
    assigneeEmployeeIds: ["emp_1"],
  });

  const first = await svc.transitionTaskStatus(owner, created.id, "completed", 100, "2026-12-28");
  assert.ok(first.spawnedNextTask);
  assert.equal(first.spawnedNextTask!.deadline, "2027-01-03");

  // Completing again MUST NOT create a duplicate next occurrence
  const second = await svc.transitionTaskStatus(owner, created.id, "completed", 100, "2026-12-28");
  assert.equal(second.spawnedNextTask, null);

  const all = await repo.listTasks();
  assert.equal(all.length, 2);
});

test("only authorised reviewers can complete a task in review; overdue derived strictly from deadline", async () => {
  assert.equal(isTaskOverdue("2026-12-20", "in_progress", "2026-12-27"), true);
  assert.equal(isTaskOverdue("2026-12-20", "completed", "2026-12-27"), false);
  assert.equal(isTaskOverdue("2026-12-27", "in_progress", "2026-12-27"), false);

  const repo = createRepo();
  const svc = new Phase4Service(repo);
  const owner = makeUser("u_owner", "owner", "emp_owner", ["tasks.write", "tasks.review"]);
  const emp = makeUser("u_emp", "employee", "emp_1", ["tasks.write"]);
  const tl = makeUser("u_tl", "team_leader", "emp_tl", ["tasks.write", "tasks.review"]);
  const cli = makeUser("u_cli", "client", null, ["tasks.read"]);

  const task = await svc.createTask(owner, {
    title: "API Auth Integration",
    deadline: "2026-12-20",
    assigneeEmployeeIds: ["emp_1"],
    teamLeaderEmployeeId: "emp_tl",
    clientUserId: "u_cli",
    clientVisible: true,
  });

  // Employee can submit to in_review
  const inReview = await svc.transitionTaskStatus(emp, task.id, "in_review", 90, "2026-12-27");
  assert.equal(inReview.task.status, "in_review");
  assert.equal(inReview.task.isOverdue, true);

  // Employee CANNOT complete task in review
  await assert.rejects(
    () => svc.transitionTaskStatus(emp, task.id, "completed", 100, "2026-12-27"),
    (err: { statusCode?: number }) => err.statusCode === 403,
  );

  // Client CANNOT read or log time entries
  await assert.rejects(
    () => svc.listTimeEntries(cli, task.id),
    (err: { statusCode?: number }) => err.statusCode === 403,
  );

  // Assigned team leader completes the task in review -> no longer overdue
  const done = await svc.transitionTaskStatus(tl, task.id, "completed", 100, "2026-12-27");
  assert.equal(done.task.status, "completed");
  assert.equal(done.task.isOverdue, false);
});
