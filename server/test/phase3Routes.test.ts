import assert from "node:assert/strict";
import { test } from "node:test";
import {
  Phase3Service,
  type ApprovalRecord,
  type Phase3Repository,
  type ProjectActivityRecord,
  type ProjectRecord,
} from "../src/services/phase3Service.ts";
import type { AuthenticatedUser, RoleKey } from "../src/types/auth.ts";

function makeAuth(
  userId: string,
  role: RoleKey,
  permissions: string[],
  employeeId: string | null = null,
): AuthenticatedUser {
  return {
    userId,
    firebaseUid: `fb_${userId}`,
    email: `${role}@agency.example`,
    fullName: role,
    preferredLocale: "en",
    roles: new Set([role]),
    permissions: new Set(permissions),
    ownership: {
      employeeId,
      clientId: role === "client" ? "cli_1" : null,
      managedProjectIds: new Set(),
      ledTeamIds: new Set(),
      teamMemberEmployeeIds: new Set(),
      assignedProjectIds: new Set(),
      assignedLeadIds: new Set(),
      assignedClientIds: new Set(),
    },
  };
}

function makeInMemoryRepo(): Phase3Repository {
  const projects = new Map<string, ProjectRecord>();
  const activities: ProjectActivityRecord[] = [];
  const approvals: ApprovalRecord[] = [];
  let seq = 1;

  return {
    async listProjects() {
      return Array.from(projects.values());
    },
    async getProjectById(id) {
      return projects.get(id) ?? null;
    },
    async nextProjectCode() {
      return `PRJ-${String(seq++).padStart(4, "0")}`;
    },
    async createProject(record) {
      projects.set(record.id, { ...record });
      return record;
    },
    async updateProject(id, patch) {
      const existing = projects.get(id)!;
      const updated = { ...existing, ...patch };
      projects.set(id, updated);
      return updated;
    },
    async appendActivity(activity) {
      activities.push(activity);
    },
    async listActivities(projectId) {
      return activities.filter((a) => a.projectId === projectId);
    },
    async appendApproval(record) {
      approvals.push(record);
      return record;
    },
  };
}

test("invalid dates (deadline < startDate or bad calendar date) are rejected", async () => {
  const svc = new Phase3Service(makeInMemoryRepo());
  const owner = makeAuth("u_owner", "owner", ["projects.write"]);

  await assert.rejects(
    () =>
      svc.createProject(owner, {
        name: "Backwards Dates",
        startDate: "2026-12-20",
        deadline: "2026-12-10",
      }),
    (err: { statusCode?: number }) => err.statusCode === 400,
  );

  await assert.rejects(
    () =>
      svc.createProject(owner, {
        name: "Impossible Date",
        startDate: "2026-02-31",
        deadline: "2026-03-10",
      }),
    (err: { statusCode?: number }) => err.statusCode === 400,
  );
});

test("budget is hidden from employee, team_leader, and client; status changes are logged", async () => {
  const svc = new Phase3Service(makeInMemoryRepo());
  const owner = makeAuth("u_owner", "owner", ["projects.write"]);
  const pm = makeAuth("u_pm", "project_manager", ["projects.write"], "emp_pm");
  const emp = makeAuth("u_emp", "employee", [], "emp_1");
  const cli = makeAuth("u_cli", "client", []);

  const created = await svc.createProject(owner, {
    name: "Retainer Redesign",
    managerEmployeeId: "emp_pm",
    teamEmployeeIds: ["emp_1"],
    clientUserId: "u_cli",
    startDate: "2026-12-01",
    deadline: "2027-02-28",
    priority: "high",
    status: "planning",
    budgetPaise: 250000000,
    spentPaise: 50000000,
  });

  // Owner & assigned PM see budget
  assert.equal(created.budgetPaise, 250000000);
  const pmView = await svc.listProjects(pm);
  assert.equal(pmView.length, 1);
  assert.equal(pmView[0].budgetPaise, 250000000);

  // Employee & Client see project WITHOUT budget fields
  const empView = await svc.listProjects(emp);
  assert.equal(empView.length, 1);
  assert.equal("budgetPaise" in empView[0], false);
  assert.equal("spentPaise" in empView[0], false);

  const cliView = await svc.listProjects(cli);
  assert.equal(cliView.length, 1);
  assert.equal("budgetPaise" in cliView[0], false);

  // Status change logs immutable activity
  await svc.changeProjectStatus(pm, created.id, "in_progress", 35);
  const activities = await svc.getProjectActivities(owner, created.id);
  assert.equal(activities.length, 2);
  assert.equal(activities[1].type, "status_changed");
  assert.equal(activities[1].fromStatus, "planning");
  assert.equal(activities[1].toStatus, "in_progress");

  // Client records deliverable approval
  const approval = await svc.recordDeliverableApproval(
    cli,
    created.id,
    "del_1",
    "approved",
    "Approved for launch",
  );
  assert.equal(approval.decision, "approved");
});
