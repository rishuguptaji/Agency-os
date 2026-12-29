import assert from "node:assert/strict";
import { test } from "node:test";
import {
  Phase9Service,
  type DocumentFolderRecord,
  type DocumentVersionRecord,
  type NotificationPreferencesRecord,
  type NotificationRecord,
  type Phase9Repository,
  type VaultDocumentRecord,
} from "../src/services/phase9Service.ts";
import type { AuthenticatedUser } from "../src/types/auth.ts";

function makeUser(userId: string, role: string): AuthenticatedUser {
  return {
    userId,
    firebaseUid: `fb_${userId}`,
    email: `${userId}@example.com`,
    fullName: userId,
    preferredLocale: "en",
    isActive: true,
    roles: new Set([role as never]),
    permissions: new Set(),
    ownership: {
      userId,
      employeeId: null,
      clientId: role === "client" ? `client_${userId}` : null,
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

function createRepo(): Phase9Repository {
  const folders = new Map<string, DocumentFolderRecord>();
  const docs = new Map<string, VaultDocumentRecord>();
  const versions = new Map<string, DocumentVersionRecord[]>();
  const notifications = new Map<string, NotificationRecord>();
  const byDedupe = new Map<string, NotificationRecord>();
  const prefs = new Map<string, NotificationPreferencesRecord>();

  return {
    now: () => new Date("2026-12-28T10:00:00Z"),
    async createFolder(folder) {
      folders.set(folder.id, folder);
      return folder;
    },
    async listFolders() {
      return Array.from(folders.values());
    },
    async getFolderById(id) {
      return folders.get(id) ?? null;
    },
    async createDocument(doc, initialVersion) {
      docs.set(doc.id, doc);
      versions.set(doc.id, [initialVersion]);
      return doc;
    },
    async updateDocumentVersion(docId, newVersion, patch) {
      const cur = docs.get(docId)!;
      const next = { ...cur, ...patch, currentVersion: newVersion, isPublic: false as const };
      docs.set(docId, next);
      return next;
    },
    async getDocumentById(id) {
      return docs.get(id) ?? null;
    },
    async listDocuments() {
      return Array.from(docs.values());
    },
    async addVersion(version) {
      const list = versions.get(version.documentId) ?? [];
      list.push(version);
      versions.set(version.documentId, list);
      return version;
    },
    async listVersions(documentId) {
      return [...(versions.get(documentId) ?? [])];
    },
    async getNotificationByDedupeKey(key) {
      return byDedupe.get(key) ?? null;
    },
    async createNotification(n) {
      notifications.set(n.id, n);
      byDedupe.set(n.dedupeKey, n);
      return n;
    },
    async listNotificationsForUser(recipientUid) {
      return Array.from(notifications.values()).filter((n) => n.recipientUid === recipientUid);
    },
    async getNotificationById(id) {
      return notifications.get(id) ?? null;
    },
    async markNotificationRead(id, readAt) {
      const cur = notifications.get(id)!;
      const next = { ...cur, isRead: true, inAppStatus: "read" as const, readAt };
      notifications.set(id, next);
      byDedupe.set(cur.dedupeKey, next);
      return next;
    },
    async getPreferences(userId) {
      return prefs.get(userId) ?? null;
    },
    async savePreferences(p) {
      prefs.set(p.userId, p);
      return p;
    },
    async listReminderTasks() {
      return [
        {
          id: "task_due_1",
          title: "Deliver wireframes",
          deadline: "2026-12-28",
          status: "in_progress",
          assigneeUids: ["emp_1"],
        },
        {
          id: "task_over_1",
          title: "Fix header layout",
          deadline: "2026-12-25",
          status: "todo",
          assigneeUids: ["emp_1"],
        },
        {
          id: "task_done_1",
          title: "Already done",
          deadline: "2026-12-20",
          status: "completed",
          assigneeUids: ["emp_1"],
        },
      ];
    },
    async listReminderInvoices() {
      return [
        {
          id: "inv_over_1",
          invoiceNumber: "INV-0099",
          dueDate: "2026-12-20",
          status: "sent",
          totalPaise: 50000,
          paidPaise: 10000,
          clientUserUid: "cli_a",
          financeRecipientUids: ["acc_1"],
        },
      ];
    },
  };
}

test("vault rejects public files, enforces download permissions, versions immutably, and reports unconfigured storage honestly", async () => {
  const svc = new Phase9Service(createRepo(), {
    gcsBucketName: null,
    smtpHost: null,
    fcmServerKey: null,
  });
  const owner = makeUser("owner", "owner");
  const emp = makeUser("emp_1", "employee");
  const cliA = makeUser("cli_a", "client");
  const cliB = makeUser("cli_b", "client");

  // Public files are strictly forbidden
  await assert.rejects(
    () =>
      svc.createDocument(owner, {
        title: "Public leak attempt",
        docType: "contract",
        visibility: "client",
        clientUserUid: "cli_a",
        fileUrl: "https://files.agency.example/contract.pdf",
        mimeType: "application/pdf",
        isPublic: true,
      }),
    /never be marked public/i,
  );

  const doc = await svc.createDocument(owner, {
    title: "Master Contract",
    docType: "contract",
    visibility: "client",
    clientUserUid: "cli_a",
    fileUrl: "https://files.agency.example/contract-v1.pdf",
    mimeType: "application/pdf",
    sizeBytes: 24500,
    allowDownloadRoleCodes: ["owner", "administrator", "client"],
  });
  assert.equal(doc.isPublic, false);
  assert.equal(doc.currentVersion, 1);

  const v2 = await svc.addDocumentVersion(owner, doc.id, {
    fileUrl: "https://files.agency.example/contract-v2.pdf",
    changeNote: "Signed addendum",
  });
  assert.equal(v2.document.currentVersion, 2);
  assert.equal((await svc.listVersions(owner, doc.id)).length, 2);

  // Client A can download metadata, but storage is honestly not_configured (no fake signed link)
  const permA = await svc.getDownloadPermission(cliA, doc.id);
  assert.equal(permA.allowed, true);
  assert.equal(permA.isPublic, false);
  assert.equal(permA.storageStatus, "not_configured");
  assert.equal(permA.downloadUrl, null);

  // Client B and Employee (not in allowDownloadRoleCodes) are denied
  await assert.rejects(() => svc.getDownloadPermission(cliB, doc.id), /does not have download permission/i);
  await assert.rejects(() => svc.getDownloadPermission(emp, doc.id), /does not have download permission/i);
});

test("channel status reports unconfigured email/push honestly and scheduled reminders run strictly once per event", async () => {
  const svc = new Phase9Service(createRepo(), {
    gcsBucketName: null,
    smtpHost: null,
    fcmServerKey: null,
  });
  const owner = makeUser("owner", "owner");
  const emp = makeUser("emp_1", "employee");
  const cliA = makeUser("cli_a", "client");
  const acc = makeUser("acc_1", "accountant");

  assert.deepEqual(svc.getChannelStatus(), {
    inApp: "configured",
    email: "not_configured",
    push: "not_configured",
    storage: "not_configured",
  });

  // Enable email & push preference for emp to prove unconfigured channels stay honest
  await svc.updatePreferences(emp, { emailEnabled: true, pushEnabled: true });

  // Non-admin cannot run scheduled reminders
  await assert.rejects(() => svc.runScheduledReminders(emp, "2026-12-28"), /Only Owners and Administrators/i);

  // First run creates 4 notifications: task_due (emp_1), task_overdue (emp_1), invoice_overdue (acc_1, cli_a)
  const firstRun = await svc.runScheduledReminders(owner, "2026-12-28");
  assert.equal(firstRun.createdCount, 4);
  assert.equal(firstRun.skippedDuplicateCount, 0);

  const empNotifications = await svc.listNotifications(emp);
  assert.equal(empNotifications.length, 2);
  assert.equal(empNotifications[0].emailStatus, "not_configured");
  assert.equal(empNotifications[0].pushStatus, "not_configured");
  assert.equal(empNotifications[0].inAppStatus, "delivered");

  // Second run for the same date creates ZERO duplicates
  const secondRun = await svc.runScheduledReminders(owner, "2026-12-28");
  assert.equal(secondRun.createdCount, 0);
  assert.equal(secondRun.skippedDuplicateCount, 4);

  // Notification privacy: another user cannot mark emp's notification read
  await assert.rejects(() => svc.markNotificationRead(cliA, empNotifications[0].id), /another user/i);
  const read = await svc.markNotificationRead(emp, empNotifications[0].id);
  assert.equal(read.isRead, true);
  assert.equal((await svc.listNotifications(acc)).length, 1);
  assert.equal((await svc.listNotifications(cliA)).length, 1);
});
