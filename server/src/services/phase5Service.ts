import {
  AppHttpError,
  BadRequestError,
  ForbiddenError,
  NotFoundError,
} from "../errors/httpErrors.ts";
import { isValidIsoDate } from "./phase4Service.ts";
import type { AuthenticatedUser } from "../types/auth.ts";

export type EmployeeStatus = "active" | "on_leave" | "inactive";
export const EMPLOYEE_STATUSES: readonly EmployeeStatus[] = ["active", "on_leave", "inactive"];

export type AttendanceStatus = "checked_in" | "checked_out";
export type LeaveType = "casual" | "sick" | "earned" | "unpaid";
export const LEAVE_TYPES: readonly LeaveType[] = ["casual", "sick", "earned", "unpaid"];
export type LeaveStatus = "pending" | "approved" | "rejected" | "cancelled";

export type CalendarEventType = "meeting" | "event" | "follow_up" | "payment_due" | "deadline";
export const CALENDAR_EVENT_TYPES: readonly CalendarEventType[] = [
  "meeting",
  "event",
  "follow_up",
  "payment_due",
  "deadline",
];

const FORBIDDEN_LOCATION_KEYS = [
  "lat",
  "lng",
  "latitude",
  "longitude",
  "location",
  "gps",
  "coords",
  "coordinates",
] as const;

const HH_MM_REGEX = /^([01]\d|2[0-3]):[0-5]\d$/;

export interface EmployeeRecord {
  id: string;
  employeeCode: string;
  userId: string;
  fullName: string;
  email: string;
  phone: string;
  photoUrl: string;
  department: string;
  designation: string;
  joiningDate: string;
  status: EmployeeStatus;
  managerUserId: string | null;
  scheduleDays: string[];
  scheduleStart: string;
  scheduleEnd: string;
  emergencyContactName: string;
  emergencyContactPhone: string;
  teams: string[];
  performanceRating: number;
  isArchived: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface BreakRecord {
  id: string;
  attendanceId: string;
  userId: string;
  startedAt: string;
  endedAt: string | null;
  breakMinutes: number;
}

export interface AttendanceRecord {
  id: string;
  userId: string;
  employeeName: string;
  workDate: string;
  checkInAt: string;
  checkOutAt: string | null;
  status: AttendanceStatus;
  scheduledStart: string;
  isLate: boolean;
  workedMinutes: number;
  totalBreakMinutes: number;
  createdAt: string;
  updatedAt: string;
}

export interface MonthlyAttendanceSummary {
  month: string;
  userId: string;
  daysPresent: number;
  lateDays: number;
  totalWorkedMinutes: number;
  totalBreakMinutes: number;
}

export interface LeaveRequestRecord {
  id: string;
  userId: string;
  employeeName: string;
  leaveType: LeaveType;
  startDate: string;
  endDate: string;
  daysCount: number;
  reason: string;
  status: LeaveStatus;
  reviewedByUserId: string | null;
  reviewedByName: string | null;
  reviewNote: string | null;
  reviewedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CalendarEventRecord {
  id: string;
  title: string;
  eventType: CalendarEventType;
  startDate: string;
  endDate: string;
  startTime: string | null;
  endTime: string | null;
  description: string;
  clientVisible: boolean;
  createdByUserId: string;
  createdAt: string;
  updatedAt: string;
}

export interface Phase5Repository {
  now(): Date;
  nextEmployeeCode(): Promise<string>;
  listEmployees(): Promise<EmployeeRecord[]>;
  getEmployeeById(id: string): Promise<EmployeeRecord | null>;
  getEmployeeByUserId(userId: string): Promise<EmployeeRecord | null>;
  createEmployee(record: EmployeeRecord): Promise<EmployeeRecord>;
  updateEmployee(id: string, patch: Partial<EmployeeRecord>): Promise<EmployeeRecord>;

  getAttendanceById(id: string): Promise<AttendanceRecord | null>;
  listAttendance(filter?: { userId?: string; month?: string }): Promise<AttendanceRecord[]>;
  createAttendance(record: AttendanceRecord): Promise<AttendanceRecord>;
  updateAttendance(id: string, patch: Partial<AttendanceRecord>): Promise<AttendanceRecord>;
  listBreaks(attendanceId: string): Promise<BreakRecord[]>;
  createBreak(record: BreakRecord): Promise<BreakRecord>;
  updateBreak(id: string, patch: Partial<BreakRecord>): Promise<BreakRecord>;

  listLeaveRequests(): Promise<LeaveRequestRecord[]>;
  getLeaveRequestById(id: string): Promise<LeaveRequestRecord | null>;
  createLeaveRequest(record: LeaveRequestRecord): Promise<LeaveRequestRecord>;
  updateLeaveRequest(id: string, patch: Partial<LeaveRequestRecord>): Promise<LeaveRequestRecord>;

  listCalendarEvents(): Promise<CalendarEventRecord[]>;
  createCalendarEvent(record: CalendarEventRecord): Promise<CalendarEventRecord>;
}

function assertNoLocationFields(body: Record<string, unknown>): void {
  for (const key of FORBIDDEN_LOCATION_KEYS) {
    if (key in body && body[key] !== undefined) {
      throw new BadRequestError("LOCATION_FORBIDDEN", "Location tracking is disabled in AgencyOS.");
    }
  }
}

function isOwnerOrAdmin(auth: AuthenticatedUser): boolean {
  return auth.roles.has("owner") || auth.roles.has("administrator");
}

function isStaff(auth: AuthenticatedUser): boolean {
  return !auth.roles.has("client") || auth.roles.size > 1;
}

function canReadAllHr(auth: AuthenticatedUser): boolean {
  return (
    isOwnerOrAdmin(auth) ||
    auth.roles.has("project_manager") ||
    auth.roles.has("team_leader") ||
    auth.roles.has("accountant")
  );
}

function canReviewLeave(auth: AuthenticatedUser): boolean {
  return (
    isOwnerOrAdmin(auth) ||
    auth.roles.has("project_manager") ||
    auth.roles.has("team_leader")
  );
}

function isValidHttpsOrEmpty(url: unknown): url is string {
  if (url === undefined || url === null || url === "") return true;
  if (typeof url !== "string") return false;
  return /^https:\/\/[^\s]+$/.test(url) && url.length <= 512;
}

/** Converts a Date to ISO YYYY-MM-DD in Asia/Kolkata (IST, UTC+05:30). */
export function toIstDateString(date: Date): string {
  const istMs = date.getTime() + 330 * 60_000;
  return new Date(istMs).toISOString().slice(0, 10);
}

/** Computes whether an attendance check-in instant is late vs scheduledStart HH:MM (IST). */
export function isCheckInLate(checkInDate: Date, scheduledStart: string): boolean {
  if (!HH_MM_REGEX.test(scheduledStart)) return false;
  const istMs = checkInDate.getTime() + 330 * 60_000;
  const ist = new Date(istMs);
  const actualMinutes = ist.getUTCHours() * 60 + ist.getUTCMinutes();
  const [h, m] = scheduledStart.split(":").map(Number);
  return actualMinutes > h * 60 + m;
}

export function computeDaysInclusive(startDate: string, endDate: string): number {
  const start = new Date(`${startDate}T00:00:00Z`).getTime();
  const end = new Date(`${endDate}T00:00:00Z`).getTime();
  return Math.floor((end - start) / 86_400_000) + 1;
}

export class Phase5Service {
  private readonly repo: Phase5Repository;

  constructor(repo: Phase5Repository) {
    this.repo = repo;
  }

  // ---- Employees ----

  async listEmployees(auth: AuthenticatedUser): Promise<EmployeeRecord[]> {
    if (auth.roles.has("client") && auth.roles.size === 1) {
      throw new ForbiddenError("CLIENT_FORBIDDEN", "Clients cannot access employee records.");
    }
    const all = await this.repo.listEmployees();
    if (canReadAllHr(auth)) return all.filter((e) => !e.isArchived);
    return all.filter((e) => !e.isArchived && e.userId === auth.userId);
  }

  async createEmployee(auth: AuthenticatedUser, input: Record<string, unknown>): Promise<EmployeeRecord> {
    if (!isOwnerOrAdmin(auth)) {
      throw new ForbiddenError("HR_ADMIN_REQUIRED", "Only Owner or Administrator can create employee records.");
    }
    const userId = typeof input.userId === "string" ? input.userId.trim() : "";
    const fullName = typeof input.fullName === "string" ? input.fullName.trim() : "";
    const email = typeof input.email === "string" ? input.email.trim().toLowerCase() : "";
    const joiningDate = input.joiningDate;
    if (!userId || !fullName || !email) {
      throw new BadRequestError("MISSING_FIELDS", "userId, fullName, and email are required.");
    }
    if (!isValidIsoDate(joiningDate)) {
      throw new BadRequestError("INVALID_JOINING_DATE", "joiningDate must be a valid YYYY-MM-DD date.");
    }
    const status = (typeof input.status === "string" ? input.status : "active") as EmployeeStatus;
    if (!EMPLOYEE_STATUSES.includes(status)) {
      throw new BadRequestError("INVALID_STATUS", "Invalid employee status.");
    }
    const scheduleStart = typeof input.scheduleStart === "string" ? input.scheduleStart : "09:30";
    const scheduleEnd = typeof input.scheduleEnd === "string" ? input.scheduleEnd : "18:30";
    if (!HH_MM_REGEX.test(scheduleStart) || !HH_MM_REGEX.test(scheduleEnd)) {
      throw new BadRequestError("INVALID_SCHEDULE", "scheduleStart and scheduleEnd must use HH:MM format.");
    }
    if (!isValidHttpsOrEmpty(input.photoUrl)) {
      throw new BadRequestError("INVALID_URL", "photoUrl must be an HTTPS URL.");
    }
    const rating =
      typeof input.performanceRating === "number" ? input.performanceRating : 0;
    if (!Number.isInteger(rating) || rating < 0 || rating > 5) {
      throw new BadRequestError("INVALID_RATING", "performanceRating must be an integer between 0 and 5.");
    }

    const nowIso = this.repo.now().toISOString();
    const record: EmployeeRecord = {
      id: `emp_${crypto.randomUUID()}`,
      employeeCode: await this.repo.nextEmployeeCode(),
      userId,
      fullName,
      email,
      phone: typeof input.phone === "string" ? input.phone.trim() : "",
      photoUrl: typeof input.photoUrl === "string" ? input.photoUrl.trim() : "",
      department: typeof input.department === "string" ? input.department.trim() : "",
      designation: typeof input.designation === "string" ? input.designation.trim() : "",
      joiningDate,
      status,
      managerUserId: typeof input.managerUserId === "string" ? input.managerUserId.trim() || null : null,
      scheduleDays: Array.isArray(input.scheduleDays)
        ? input.scheduleDays.filter((d): d is string => typeof d === "string")
        : ["Mon", "Tue", "Wed", "Thu", "Fri"],
      scheduleStart,
      scheduleEnd,
      emergencyContactName:
        typeof input.emergencyContactName === "string" ? input.emergencyContactName.trim() : "",
      emergencyContactPhone:
        typeof input.emergencyContactPhone === "string" ? input.emergencyContactPhone.trim() : "",
      teams: Array.isArray(input.teams)
        ? input.teams.filter((t): t is string => typeof t === "string")
        : [],
      performanceRating: rating,
      isArchived: false,
      createdAt: nowIso,
      updatedAt: nowIso,
    };
    return this.repo.createEmployee(record);
  }

  async updateEmployee(
    auth: AuthenticatedUser,
    id: string,
    input: Record<string, unknown>,
  ): Promise<EmployeeRecord> {
    const existing = await this.repo.getEmployeeById(id);
    if (!existing) throw new NotFoundError("EMPLOYEE_NOT_FOUND", "Employee not found.");

    const nowIso = this.repo.now().toISOString();
    if (isOwnerOrAdmin(auth)) {
      const patch: Partial<EmployeeRecord> = { updatedAt: nowIso };
      if (typeof input.fullName === "string") patch.fullName = input.fullName.trim();
      if (typeof input.phone === "string") patch.phone = input.phone.trim();
      if (input.photoUrl !== undefined) {
        if (!isValidHttpsOrEmpty(input.photoUrl)) {
          throw new BadRequestError("INVALID_URL", "photoUrl must be an HTTPS URL.");
        }
        patch.photoUrl = typeof input.photoUrl === "string" ? input.photoUrl.trim() : "";
      }
      if (typeof input.department === "string") patch.department = input.department.trim();
      if (typeof input.designation === "string") patch.designation = input.designation.trim();
      if (typeof input.status === "string") {
        if (!EMPLOYEE_STATUSES.includes(input.status as EmployeeStatus)) {
          throw new BadRequestError("INVALID_STATUS", "Invalid employee status.");
        }
        patch.status = input.status as EmployeeStatus;
      }
      if (typeof input.performanceRating === "number") {
        if (!Number.isInteger(input.performanceRating) || input.performanceRating < 0 || input.performanceRating > 5) {
          throw new BadRequestError("INVALID_RATING", "performanceRating must be an integer between 0 and 5.");
        }
        patch.performanceRating = input.performanceRating;
      }
      if (typeof input.emergencyContactName === "string") {
        patch.emergencyContactName = input.emergencyContactName.trim();
      }
      if (typeof input.emergencyContactPhone === "string") {
        patch.emergencyContactPhone = input.emergencyContactPhone.trim();
      }
      if (Array.isArray(input.teams)) {
        patch.teams = input.teams.filter((t): t is string => typeof t === "string");
      }
      return this.repo.updateEmployee(id, patch);
    }

    if (existing.userId !== auth.userId || !isStaff(auth)) {
      throw new ForbiddenError("SELF_ONLY", "You can only update your own contact details.");
    }
    const allowedSelfKeys = new Set([
      "phone",
      "photoUrl",
      "emergencyContactName",
      "emergencyContactPhone",
    ]);
    for (const key of Object.keys(input)) {
      if (!allowedSelfKeys.has(key)) {
        throw new ForbiddenError("RESTRICTED_FIELD", `Employees cannot modify restricted field '${key}'.`);
      }
    }
    if (input.photoUrl !== undefined && !isValidHttpsOrEmpty(input.photoUrl)) {
      throw new BadRequestError("INVALID_URL", "photoUrl must be an HTTPS URL.");
    }
    return this.repo.updateEmployee(id, {
      phone: typeof input.phone === "string" ? input.phone.trim() : existing.phone,
      photoUrl: typeof input.photoUrl === "string" ? input.photoUrl.trim() : existing.photoUrl,
      emergencyContactName:
        typeof input.emergencyContactName === "string"
          ? input.emergencyContactName.trim()
          : existing.emergencyContactName,
      emergencyContactPhone:
        typeof input.emergencyContactPhone === "string"
          ? input.emergencyContactPhone.trim()
          : existing.emergencyContactPhone,
      updatedAt: nowIso,
    });
  }

  // ---- Attendance (server time ONLY, NO double check-in, NO location) ----

  async checkIn(auth: AuthenticatedUser, body: Record<string, unknown> = {}): Promise<AttendanceRecord> {
    if (!isStaff(auth)) {
      throw new ForbiddenError("CLIENT_FORBIDDEN", "Clients cannot record attendance.");
    }
    assertNoLocationFields(body);
    if ("checkInAt" in body || "checkOutAt" in body || "workDate" in body || "timestamp" in body) {
      throw new ForbiddenError("SERVER_TIME_ONLY", "Attendance timestamps are assigned strictly by the server.");
    }

    const serverNow = this.repo.now();
    const workDate = toIstDateString(serverNow);
    const attId = `${auth.userId}_${workDate}`;
    const existing = await this.repo.getAttendanceById(attId);
    if (existing) {
      throw new AppHttpError(409, "ALREADY_CHECKED_IN", "Already checked in for today.");
    }

    const emp = await this.repo.getEmployeeByUserId(auth.userId);
    const scheduledStart = emp?.scheduleStart ?? "09:30";
    const isoNow = serverNow.toISOString();

    const record: AttendanceRecord = {
      id: attId,
      userId: auth.userId,
      employeeName: emp?.fullName ?? auth.fullName,
      workDate,
      checkInAt: isoNow,
      checkOutAt: null,
      status: "checked_in",
      scheduledStart,
      isLate: isCheckInLate(serverNow, scheduledStart),
      workedMinutes: 0,
      totalBreakMinutes: 0,
      createdAt: isoNow,
      updatedAt: isoNow,
    };
    return this.repo.createAttendance(record);
  }

  async checkOut(auth: AuthenticatedUser, body: Record<string, unknown> = {}): Promise<AttendanceRecord> {
    if (!isStaff(auth)) {
      throw new ForbiddenError("CLIENT_FORBIDDEN", "Clients cannot record attendance.");
    }
    assertNoLocationFields(body);
    if ("checkInAt" in body || "checkOutAt" in body || "workDate" in body || "timestamp" in body) {
      throw new ForbiddenError("SERVER_TIME_ONLY", "Attendance timestamps are assigned strictly by the server.");
    }

    const serverNow = this.repo.now();
    const workDate = toIstDateString(serverNow);
    const attId = `${auth.userId}_${workDate}`;
    const existing = await this.repo.getAttendanceById(attId);
    if (!existing) {
      throw new NotFoundError("NO_CHECK_IN", "No active check-in found for today.");
    }
    if (existing.status === "checked_out") {
      throw new AppHttpError(409, "ALREADY_CHECKED_OUT", "Already checked out for today.");
    }

    // Close any open break automatically using server time
    const breaks = await this.repo.listBreaks(attId);
    let totalBreakMinutes = 0;
    const isoNow = serverNow.toISOString();
    for (const b of breaks) {
      if (!b.endedAt) {
        const mins = Math.max(
          0,
          Math.floor((serverNow.getTime() - new Date(b.startedAt).getTime()) / 60_000),
        );
        await this.repo.updateBreak(b.id, { endedAt: isoNow, breakMinutes: mins });
        totalBreakMinutes += mins;
      } else {
        totalBreakMinutes += b.breakMinutes;
      }
    }

    const grossMinutes = Math.max(
      0,
      Math.floor((serverNow.getTime() - new Date(existing.checkInAt).getTime()) / 60_000),
    );
    const workedMinutes = Math.max(0, grossMinutes - totalBreakMinutes);

    return this.repo.updateAttendance(attId, {
      status: "checked_out",
      checkOutAt: isoNow,
      totalBreakMinutes,
      workedMinutes,
      updatedAt: isoNow,
    });
  }

  async getMonthlyReport(
    auth: AuthenticatedUser,
    month: string,
    targetUserId?: string,
  ): Promise<MonthlyAttendanceSummary[]> {
    if (!isStaff(auth)) {
      throw new ForbiddenError("CLIENT_FORBIDDEN", "Clients cannot access attendance reports.");
    }
    if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(month)) {
      throw new BadRequestError("INVALID_MONTH", "month must use YYYY-MM format.");
    }
    const scopedUserId = canReadAllHr(auth) ? targetUserId : auth.userId;
    if (!canReadAllHr(auth) && targetUserId && targetUserId !== auth.userId) {
      throw new ForbiddenError("SELF_ONLY", "Employees can only view their own attendance report.");
    }
    const rows = await this.repo.listAttendance({ userId: scopedUserId, month });
    const byUser = new Map<string, MonthlyAttendanceSummary>();
    for (const row of rows) {
      const current = byUser.get(row.userId) ?? {
        month,
        userId: row.userId,
        daysPresent: 0,
        lateDays: 0,
        totalWorkedMinutes: 0,
        totalBreakMinutes: 0,
      };
      current.daysPresent += 1;
      if (row.isLate) current.lateDays += 1;
      current.totalWorkedMinutes += row.workedMinutes;
      current.totalBreakMinutes += row.totalBreakMinutes;
      byUser.set(row.userId, current);
    }
    return Array.from(byUser.values());
  }

  // ---- Leave requests (strictly NO self-approval) ----

  async listLeaveRequests(auth: AuthenticatedUser): Promise<LeaveRequestRecord[]> {
    if (!isStaff(auth)) {
      throw new ForbiddenError("CLIENT_FORBIDDEN", "Clients cannot access leave requests.");
    }
    const all = await this.repo.listLeaveRequests();
    if (canReviewLeave(auth)) return all;
    return all.filter((l) => l.userId === auth.userId);
  }

  async submitLeaveRequest(
    auth: AuthenticatedUser,
    input: Record<string, unknown>,
  ): Promise<LeaveRequestRecord> {
    if (!isStaff(auth)) {
      throw new ForbiddenError("CLIENT_FORBIDDEN", "Clients cannot submit leave requests.");
    }
    const leaveType = input.leaveType as LeaveType;
    if (!LEAVE_TYPES.includes(leaveType)) {
      throw new BadRequestError("INVALID_LEAVE_TYPE", "Invalid leave type.");
    }
    if (!isValidIsoDate(input.startDate) || !isValidIsoDate(input.endDate)) {
      throw new BadRequestError("INVALID_DATES", "startDate and endDate must be valid YYYY-MM-DD dates.");
    }
    if (input.endDate < input.startDate) {
      throw new BadRequestError("INVALID_DATE_RANGE", "endDate cannot be earlier than startDate.");
    }
    const reason = typeof input.reason === "string" ? input.reason.trim() : "";
    if (!reason) throw new BadRequestError("REASON_REQUIRED", "Leave reason is required.");

    const nowIso = this.repo.now().toISOString();
    const record: LeaveRequestRecord = {
      id: `lvr_${crypto.randomUUID()}`,
      userId: auth.userId,
      employeeName: auth.fullName,
      leaveType,
      startDate: input.startDate,
      endDate: input.endDate,
      daysCount: computeDaysInclusive(input.startDate, input.endDate),
      reason,
      status: "pending",
      reviewedByUserId: null,
      reviewedByName: null,
      reviewNote: null,
      reviewedAt: null,
      createdAt: nowIso,
      updatedAt: nowIso,
    };
    return this.repo.createLeaveRequest(record);
  }

  async decideLeaveRequest(
    auth: AuthenticatedUser,
    id: string,
    decision: unknown,
    reviewNote?: unknown,
  ): Promise<LeaveRequestRecord> {
    if (!canReviewLeave(auth)) {
      throw new ForbiddenError("LEAVE_REVIEW_FORBIDDEN", "You do not have permission to review leave requests.");
    }
    if (decision !== "approved" && decision !== "rejected") {
      throw new BadRequestError("INVALID_DECISION", "decision must be 'approved' or 'rejected'.");
    }
    const existing = await this.repo.getLeaveRequestById(id);
    if (!existing) throw new NotFoundError("LEAVE_NOT_FOUND", "Leave request not found.");
    if (existing.status !== "pending") {
      throw new AppHttpError(409, "LEAVE_ALREADY_DECIDED", "Only pending leave requests can be decided.");
    }
    if (existing.userId === auth.userId) {
      throw new ForbiddenError("SELF_APPROVAL_FORBIDDEN", "Nobody can approve or reject their own leave request.");
    }

    const nowIso = this.repo.now().toISOString();
    return this.repo.updateLeaveRequest(id, {
      status: decision,
      reviewedByUserId: auth.userId,
      reviewedByName: auth.fullName,
      reviewNote: typeof reviewNote === "string" ? reviewNote.trim() : "",
      reviewedAt: nowIso,
      updatedAt: nowIso,
    });
  }

  // ---- Calendar events ----

  async listCalendarEvents(auth: AuthenticatedUser): Promise<CalendarEventRecord[]> {
    const all = await this.repo.listCalendarEvents();
    if (auth.roles.has("client") && auth.roles.size === 1) {
      return all.filter((e) => e.clientVisible);
    }
    return all;
  }

  async createCalendarEvent(
    auth: AuthenticatedUser,
    input: Record<string, unknown>,
  ): Promise<CalendarEventRecord> {
    if (!canReadAllHr(auth)) {
      throw new ForbiddenError("EVENT_CREATE_FORBIDDEN", "Only authorized staff can create calendar events.");
    }
    const title = typeof input.title === "string" ? input.title.trim() : "";
    if (!title) throw new BadRequestError("TITLE_REQUIRED", "Event title is required.");
    const eventType = input.eventType as CalendarEventType;
    if (!CALENDAR_EVENT_TYPES.includes(eventType)) {
      throw new BadRequestError("INVALID_EVENT_TYPE", "Invalid calendar event type.");
    }
    if (!isValidIsoDate(input.startDate) || !isValidIsoDate(input.endDate)) {
      throw new BadRequestError("INVALID_DATES", "startDate and endDate must be valid YYYY-MM-DD dates.");
    }
    if (input.endDate < input.startDate) {
      throw new BadRequestError("INVALID_DATE_RANGE", "endDate cannot be earlier than startDate.");
    }
    const nowIso = this.repo.now().toISOString();
    const record: CalendarEventRecord = {
      id: `evt_${crypto.randomUUID()}`,
      title,
      eventType,
      startDate: input.startDate,
      endDate: input.endDate,
      startTime: typeof input.startTime === "string" && HH_MM_REGEX.test(input.startTime) ? input.startTime : null,
      endTime: typeof input.endTime === "string" && HH_MM_REGEX.test(input.endTime) ? input.endTime : null,
      description: typeof input.description === "string" ? input.description.trim() : "",
      clientVisible: Boolean(input.clientVisible),
      createdByUserId: auth.userId,
      createdAt: nowIso,
      updatedAt: nowIso,
    };
    return this.repo.createCalendarEvent(record);
  }
}
