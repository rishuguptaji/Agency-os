import assert from "node:assert/strict";
import { test } from "node:test";
import {
  Phase5Service,
  isCheckInLate,
  type AttendanceRecord,
  type BreakRecord,
  type CalendarEventRecord,
  type EmployeeRecord,
  type LeaveRequestRecord,
  type Phase5Repository,
} from "../src/services/phase5Service.ts";
import type { AuthenticatedUser } from "../src/types/auth.ts";

function makeUser(userId: string, role: string): AuthenticatedUser {
  return {
    userId,
    firebaseUid: `fb_${userId}`,
    email: `${role}@agency.example`,
    fullName: role,
    preferredLocale: "en",
    isActive: true,
    roles: new Set([role as never]),
    permissions: new Set(),
    ownership: {
      userId,
      employeeId: null,
      clientId: null,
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

function createRepo(initialNow: Date): Phase5Repository & { advanceMinutes(m: number): void } {
  let clock = new Date(initialNow.getTime());
  let seq = 1;
  const employees = new Map<string, EmployeeRecord>();
  const attendance = new Map<string, AttendanceRecord>();
  const breaks = new Map<string, BreakRecord>();
  const leaves = new Map<string, LeaveRequestRecord>();
  const events = new Map<string, CalendarEventRecord>();

  return {
    advanceMinutes(m: number) {
      clock = new Date(clock.getTime() + m * 60_000);
    },
    now() {
      return new Date(clock.getTime());
    },
    async nextEmployeeCode() {
      return `EMP-${String(seq++).padStart(4, "0")}`;
    },
    async listEmployees() {
      return Array.from(employees.values());
    },
    async getEmployeeById(id) {
      return employees.get(id) ?? null;
    },
    async getEmployeeByUserId(userId) {
      return Array.from(employees.values()).find((e) => e.userId === userId) ?? null;
    },
    async createEmployee(record) {
      employees.set(record.id, { ...record });
      return { ...record };
    },
    async updateEmployee(id, patch) {
      const cur = employees.get(id);
      if (!cur) throw new Error("missing");
      const next = { ...cur, ...patch };
      employees.set(id, next);
      return { ...next };
    },
    async getAttendanceById(id) {
      return attendance.get(id) ?? null;
    },
    async listAttendance(filter) {
      return Array.from(attendance.values()).filter((a) => {
        if (filter?.userId && a.userId !== filter.userId) return false;
        if (filter?.month && !a.workDate.startsWith(filter.month)) return false;
        return true;
      });
    },
    async createAttendance(record) {
      attendance.set(record.id, { ...record });
      return { ...record };
    },
    async updateAttendance(id, patch) {
      const cur = attendance.get(id);
      if (!cur) throw new Error("missing");
      const next = { ...cur, ...patch };
      attendance.set(id, next);
      return { ...next };
    },
    async listBreaks(attendanceId) {
      return Array.from(breaks.values()).filter((b) => b.attendanceId === attendanceId);
    },
    async createBreak(record) {
      breaks.set(record.id, { ...record });
      return { ...record };
    },
    async updateBreak(id, patch) {
      const cur = breaks.get(id);
      if (!cur) throw new Error("missing");
      const next = { ...cur, ...patch };
      breaks.set(id, next);
      return { ...next };
    },
    async listLeaveRequests() {
      return Array.from(leaves.values());
    },
    async getLeaveRequestById(id) {
      return leaves.get(id) ?? null;
    },
    async createLeaveRequest(record) {
      leaves.set(record.id, { ...record });
      return { ...record };
    },
    async updateLeaveRequest(id, patch) {
      const cur = leaves.get(id);
      if (!cur) throw new Error("missing");
      const next = { ...cur, ...patch };
      leaves.set(id, next);
      return { ...next };
    },
    async listCalendarEvents() {
      return Array.from(events.values());
    },
    async createCalendarEvent(record) {
      events.set(record.id, { ...record });
      return { ...record };
    },
  };
}

test("attendance enforces server time, blocks double check-in, blocks location fields, and aggregates monthly report", async () => {
  // 2026-12-28 04:15Z == 09:45 IST (15m late for 09:30 schedule)
  const repo = createRepo(new Date("2026-12-28T04:15:00Z"));
  const svc = new Phase5Service(repo);
  const emp = makeUser("u_emp", "employee");
  const cli = makeUser("u_cli", "client");

  assert.equal(isCheckInLate(new Date("2026-12-28T04:15:00Z"), "09:30"), true);
  assert.equal(isCheckInLate(new Date("2026-12-28T03:55:00Z"), "09:30"), false);

  await assert.rejects(() => svc.checkIn(emp, { checkInAt: "2026-12-28T03:00:00Z" }), /server/i);
  await assert.rejects(() => svc.checkIn(emp, { latitude: 28.6 }), /location/i);
  await assert.rejects(() => svc.checkIn(cli), /Clients/i);

  const inRec = await svc.checkIn(emp);
  assert.equal(inRec.isLate, true);
  assert.equal(inRec.workDate, "2026-12-28");

  // Double check-in rejected
  await assert.rejects(() => svc.checkIn(emp), /Already checked in/i);

  repo.advanceMinutes(120);
  const outRec = await svc.checkOut(emp);
  assert.equal(outRec.workedMinutes, 120);
  assert.equal(outRec.status, "checked_out");

  const report = await svc.getMonthlyReport(emp, "2026-12");
  assert.equal(report.length, 1);
  assert.equal(report[0].daysPresent, 1);
  assert.equal(report[0].lateDays, 1);
  assert.equal(report[0].totalWorkedMinutes, 120);
});

test("leave approval strictly prevents self-approval including Owner", async () => {
  const repo = createRepo(new Date("2026-12-28T05:00:00Z"));
  const svc = new Phase5Service(repo);
  const owner = makeUser("u_owner", "owner");
  const admin = makeUser("u_admin", "administrator");
  const emp = makeUser("u_emp", "employee");

  const ownerLeave = await svc.submitLeaveRequest(owner, {
    leaveType: "casual",
    startDate: "2026-12-29",
    endDate: "2026-12-30",
    reason: "Personal travel",
  });
  assert.equal(ownerLeave.daysCount, 2);

  // Owner CANNOT approve own leave
  await assert.rejects(() => svc.decideLeaveRequest(owner, ownerLeave.id, "approved"), /own leave/i);
  await assert.rejects(() => svc.decideLeaveRequest(owner, ownerLeave.id, "rejected"), /own leave/i);

  // Admin can approve Owner's leave
  const approved = await svc.decideLeaveRequest(admin, ownerLeave.id, "approved", "Covered");
  assert.equal(approved.status, "approved");

  // Employee cannot approve anyone's leave
  const otherLeave = await svc.submitLeaveRequest(admin, {
    leaveType: "sick",
    startDate: "2026-12-31",
    endDate: "2026-12-31",
    reason: "Clinic visit",
  });
  await assert.rejects(() => svc.decideLeaveRequest(emp, otherLeave.id, "approved"), /permission/i);
});

test("employee self-update restricts privileged fields and clients cannot view staff", async () => {
  const repo = createRepo(new Date("2026-12-28T05:00:00Z"));
  const svc = new Phase5Service(repo);
  const owner = makeUser("u_owner", "owner");
  const emp = makeUser("u_emp", "employee");
  const cli = makeUser("u_cli", "client");

  const created = await svc.createEmployee(owner, {
    userId: "u_emp",
    fullName: "Riya Sharma",
    email: "riya@agency.example",
    joiningDate: "2026-01-15",
    department: "Design",
    designation: "UI Designer",
    performanceRating: 4,
  });
  assert.equal(created.employeeCode, "EMP-0001");

  await assert.rejects(() => svc.listEmployees(cli), /Clients/i);
  await assert.rejects(() => svc.updateEmployee(emp, created.id, { performanceRating: 5 }), /restricted/i);

  const updated = await svc.updateEmployee(emp, created.id, { phone: "+919876543210" });
  assert.equal(updated.phone, "+919876543210");
});
