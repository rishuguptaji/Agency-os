import crypto from "node:crypto";
import {
  BadRequestError,
  ForbiddenError,
  NotFoundError,
} from "../errors/httpErrors.ts";
import type { AuthenticatedUser } from "../types/auth.ts";
import { isValidIsoDate } from "./phase4Service.ts";

export type FolderScope =
  | "agency"
  | "client"
  | "project"
  | "employee"
  | "contract"
  | "proposal"
  | "invoice";

export type VaultDocType =
  | "general"
  | "contract"
  | "proposal"
  | "invoice_attachment"
  | "client_doc"
  | "project_doc"
  | "employee_doc";

export type VaultVisibility = "internal" | "client" | "restricted";

export type VaultEntityType = "none" | "client" | "project" | "employee" | "invoice";

export type NotificationEventType =
  | "task_assigned"
  | "task_due"
  | "task_overdue"
  | "project_created"
  | "project_status_changed"
  | "client_message"
  | "client_approval"
  | "invoice_generated"
  | "invoice_overdue"
  | "payment_received"
  | "leave_requested"
  | "leave_decided";

export type DeliveryStatus =
  | "not_configured"
  | "disabled_by_user"
  | "queued"
  | "sent"
  | "failed";

export interface DocumentFolderRecord {
  id: string;
  name: string;
  scope: FolderScope;
  parentFolderId: string;
  linkedEntityId: string;
  clientUserUid: string;
  visibility: VaultVisibility;
  isArchived: boolean;
  createdByUid: string;
  createdAt: string;
  updatedAt: string;
}

export interface VaultDocumentRecord {
  id: string;
  title: string;
  docType: VaultDocType;
  folderId: string;
  linkedEntityType: VaultEntityType;
  linkedEntityId: string;
  clientUserUid: string;
  ownerUid: string;
  mimeType: string;
  sizeBytes: number;
  fileUrl: string;
  storagePath: string;
  isPublic: false;
  visibility: VaultVisibility;
  allowDownloadRoleCodes: string[];
  currentVersion: number;
  isArchived: boolean;
  createdByUid: string;
  createdAt: string;
  updatedAt: string;
}

export interface DocumentVersionRecord {
  id: string;
  documentId: string;
  versionNumber: number;
  fileUrl: string;
  storagePath: string;
  mimeType: string;
  sizeBytes: number;
  changeNote: string;
  uploadedByUid: string;
  uploadedByEmail: string;
  createdAt: string;
}

export interface DownloadPermissionResult {
  documentId: string;
  allowed: boolean;
  isPublic: false;
  storageStatus: "configured" | "not_configured";
  downloadUrl: string | null;
  reason: string;
}

export interface ChannelStatus {
  inApp: "configured";
  email: "configured" | "not_configured";
  push: "configured" | "not_configured";
  storage: "configured" | "not_configured";
}

export interface NotificationRecord {
  id: string;
  recipientUid: string;
  eventType: NotificationEventType;
  title: string;
  body: string;
  entityType: string;
  entityId: string;
  dedupeKey: string;
  inAppStatus: "delivered" | "read";
  emailStatus: DeliveryStatus;
  pushStatus: DeliveryStatus;
  isRead: boolean;
  readAt: string | null;
  createdAt: string;
}

export interface NotificationPreferencesRecord {
  userId: string;
  inAppEnabled: boolean;
  emailEnabled: boolean;
  pushEnabled: boolean;
  mutedEventTypes: NotificationEventType[];
  quietHoursStart: string;
  quietHoursEnd: string;
  updatedAt: string;
}

export interface ReminderTaskSource {
  id: string;
  title: string;
  deadline: string;
  status: string;
  assigneeUids: string[];
}

export interface ReminderInvoiceSource {
  id: string;
  invoiceNumber: string;
  dueDate: string;
  status: string;
  totalPaise: number;
  paidPaise: number;
  clientUserUid: string;
  financeRecipientUids: string[];
}

export interface ReminderRunSummary {
  dateIso: string;
  scannedTasks: number;
  scannedInvoices: number;
  createdCount: number;
  skippedDuplicateCount: number;
  notifications: NotificationRecord[];
}

export interface Phase9ChannelConfig {
  gcsBucketName: string | null;
  smtpHost: string | null;
  fcmServerKey: string | null;
}

export interface Phase9Repository {
  now(): Date;
  createFolder(folder: DocumentFolderRecord): Promise<DocumentFolderRecord>;
  listFolders(): Promise<DocumentFolderRecord[]>;
  getFolderById(id: string): Promise<DocumentFolderRecord | null>;
  createDocument(doc: VaultDocumentRecord, initialVersion: DocumentVersionRecord): Promise<VaultDocumentRecord>;
  updateDocumentVersion(docId: string, newVersion: number, patch: Partial<VaultDocumentRecord>): Promise<VaultDocumentRecord>;
  getDocumentById(id: string): Promise<VaultDocumentRecord | null>;
  listDocuments(): Promise<VaultDocumentRecord[]>;
  addVersion(version: DocumentVersionRecord): Promise<DocumentVersionRecord>;
  listVersions(documentId: string): Promise<DocumentVersionRecord[]>;
  getNotificationByDedupeKey(dedupeKey: string): Promise<NotificationRecord | null>;
  createNotification(notification: NotificationRecord): Promise<NotificationRecord>;
  listNotificationsForUser(recipientUid: string): Promise<NotificationRecord[]>;
  getNotificationById(id: string): Promise<NotificationRecord | null>;
  markNotificationRead(id: string, readAt: string): Promise<NotificationRecord>;
  getPreferences(userId: string): Promise<NotificationPreferencesRecord | null>;
  savePreferences(prefs: NotificationPreferencesRecord): Promise<NotificationPreferencesRecord>;
  listReminderTasks(): Promise<ReminderTaskSource[]>;
  listReminderInvoices(): Promise<ReminderInvoiceSource[]>;
}

const VALID_FOLDER_SCOPES = new Set<FolderScope>([
  "agency",
  "client",
  "project",
  "employee",
  "contract",
  "proposal",
  "invoice",
]);

const VALID_DOC_TYPES = new Set<VaultDocType>([
  "general",
  "contract",
  "proposal",
  "invoice_attachment",
  "client_doc",
  "project_doc",
  "employee_doc",
]);

const VALID_VISIBILITIES = new Set<VaultVisibility>(["internal", "client", "restricted"]);

const VALID_ENTITY_TYPES = new Set<VaultEntityType>([
  "none",
  "client",
  "project",
  "employee",
  "invoice",
]);

export const ALL_NOTIFICATION_EVENTS: readonly NotificationEventType[] = [
  "task_assigned",
  "task_due",
  "task_overdue",
  "project_created",
  "project_status_changed",
  "client_message",
  "client_approval",
  "invoice_generated",
  "invoice_overdue",
  "payment_received",
  "leave_requested",
  "leave_decided",
] as const;

const VALID_EVENT_TYPES = new Set<string>(ALL_NOTIFICATION_EVENTS);
const TIME_RE = /^([01][0-9]|2[0-3]):[0-5][0-9]$/;
const HTTPS_RE = /^https:\/\/[^\s]+$/;

function isOwnerOrAdmin(auth: AuthenticatedUser): boolean {
  return auth.roles.has("owner") || auth.roles.has("administrator");
}

function isOnlyClient(auth: AuthenticatedUser): boolean {
  return auth.roles.has("client") && auth.roles.size === 1;
}

function primaryRole(auth: AuthenticatedUser): string {
  const first = auth.roles.values().next().value;
  return typeof first === "string" ? first : "client";
}

function isValidHttpsUrl(url: unknown): url is string {
  return typeof url === "string" && HTTPS_RE.test(url.trim()) && url.trim().length <= 512;
}

function canReadFolder(auth: AuthenticatedUser, folder: DocumentFolderRecord): boolean {
  if (isOwnerOrAdmin(auth)) return true;
  if (auth.roles.has("accountant")) {
    return ["agency", "client", "contract", "invoice", "proposal"].includes(folder.scope);
  }
  if (isOnlyClient(auth)) {
    return (
      folder.visibility === "client" &&
      ["client", "project", "contract", "proposal", "invoice"].includes(folder.scope) &&
      folder.clientUserUid === auth.userId
    );
  }
  return folder.scope !== "employee" && folder.visibility !== "restricted";
}

function canReadDocument(auth: AuthenticatedUser, doc: VaultDocumentRecord): boolean {
  if (isOwnerOrAdmin(auth)) return true;
  if (auth.roles.has("accountant")) {
    return ["general", "contract", "proposal", "invoice_attachment", "client_doc"].includes(doc.docType);
  }
  if (auth.roles.has("project_manager") || auth.roles.has("team_leader")) {
    return doc.docType !== "employee_doc" && doc.visibility !== "restricted";
  }
  if (isOnlyClient(auth)) {
    return (
      doc.visibility === "client" &&
      doc.docType !== "employee_doc" &&
      doc.clientUserUid === auth.userId
    );
  }
  // Employee
  if (doc.docType === "employee_doc") {
    return doc.ownerUid === auth.userId;
  }
  return (
    doc.visibility === "internal" &&
    (doc.createdByUid === auth.userId || ["project_doc", "proposal", "general"].includes(doc.docType))
  );
}

function canDownloadDocument(auth: AuthenticatedUser, doc: VaultDocumentRecord): boolean {
  if (!canReadDocument(auth, doc)) return false;
  if (isOwnerOrAdmin(auth)) return true;
  return Array.from(auth.roles).some((role) => doc.allowDownloadRoleCodes.includes(role));
}

function defaultPreferences(userId: string, nowIso: string): NotificationPreferencesRecord {
  return {
    userId,
    inAppEnabled: true,
    emailEnabled: false,
    pushEnabled: false,
    mutedEventTypes: [],
    quietHoursStart: "",
    quietHoursEnd: "",
    updatedAt: nowIso,
  };
}

export class Phase9Service {
  private readonly repo: Phase9Repository;
  private readonly channelConfig: Phase9ChannelConfig;

  constructor(repo: Phase9Repository, channelConfig: Phase9ChannelConfig) {
    this.repo = repo;
    this.channelConfig = channelConfig;
  }

  getChannelStatus(): ChannelStatus {
    return {
      inApp: "configured",
      email: this.channelConfig.smtpHost ? "configured" : "not_configured",
      push: this.channelConfig.fcmServerKey ? "configured" : "not_configured",
      storage: this.channelConfig.gcsBucketName ? "configured" : "not_configured",
    };
  }

  // ---- Document Folders ----

  async createFolder(
    auth: AuthenticatedUser,
    input: Record<string, unknown>,
  ): Promise<DocumentFolderRecord> {
    if (!isOwnerOrAdmin(auth) && !auth.roles.has("project_manager") && !auth.roles.has("accountant")) {
      throw new ForbiddenError("FOLDER_CREATE_DENIED", "You are not authorized to create folders.");
    }
    const name = typeof input.name === "string" ? input.name.trim() : "";
    if (!name || name.length > 120) {
      throw new BadRequestError("INVALID_NAME", "Folder name must be 1 to 120 characters.");
    }
    const scope = typeof input.scope === "string" ? (input.scope as FolderScope) : "agency";
    if (!VALID_FOLDER_SCOPES.has(scope)) {
      throw new BadRequestError("INVALID_SCOPE", "Invalid folder scope.");
    }
    const visibility = typeof input.visibility === "string" ? (input.visibility as VaultVisibility) : "internal";
    if (!VALID_VISIBILITIES.has(visibility)) {
      throw new BadRequestError("INVALID_VISIBILITY", "Invalid folder visibility.");
    }
    const nowIso = this.repo.now().toISOString();
    return this.repo.createFolder({
      id: `fld_${crypto.randomUUID()}`,
      name,
      scope,
      parentFolderId: typeof input.parentFolderId === "string" ? input.parentFolderId.trim() : "",
      linkedEntityId: typeof input.linkedEntityId === "string" ? input.linkedEntityId.trim() : "",
      clientUserUid: typeof input.clientUserUid === "string" ? input.clientUserUid.trim() : "",
      visibility,
      isArchived: false,
      createdByUid: auth.userId,
      createdAt: nowIso,
      updatedAt: nowIso,
    });
  }

  async listFolders(auth: AuthenticatedUser): Promise<DocumentFolderRecord[]> {
    const all = await this.repo.listFolders();
    return all.filter((f) => !f.isArchived && canReadFolder(auth, f));
  }

  // ---- Vault Documents & Versions ----

  async createDocument(
    auth: AuthenticatedUser,
    input: Record<string, unknown>,
  ): Promise<VaultDocumentRecord> {
    // Strictly reject public files
    if (input.isPublic === true) {
      throw new BadRequestError("PUBLIC_FILE_FORBIDDEN", "Files can never be marked public.");
    }
    const title = typeof input.title === "string" ? input.title.trim() : "";
    if (!title || title.length > 160) {
      throw new BadRequestError("INVALID_TITLE", "Document title must be 1 to 160 characters.");
    }
    const docType = typeof input.docType === "string" ? (input.docType as VaultDocType) : "general";
    if (!VALID_DOC_TYPES.has(docType)) {
      throw new BadRequestError("INVALID_DOC_TYPE", "Invalid document type.");
    }
    const visibility = typeof input.visibility === "string" ? (input.visibility as VaultVisibility) : "internal";
    if (!VALID_VISIBILITIES.has(visibility)) {
      throw new BadRequestError("INVALID_VISIBILITY", "Invalid document visibility.");
    }
    const linkedEntityType =
      typeof input.linkedEntityType === "string" ? (input.linkedEntityType as VaultEntityType) : "none";
    if (!VALID_ENTITY_TYPES.has(linkedEntityType)) {
      throw new BadRequestError("INVALID_ENTITY_TYPE", "Invalid linkedEntityType.");
    }
    if (!isValidHttpsUrl(input.fileUrl)) {
      throw new BadRequestError("INVALID_URL", "fileUrl must be a valid HTTPS URL.");
    }
    const mimeType = typeof input.mimeType === "string" ? input.mimeType.trim() : "application/octet-stream";
    if (mimeType.length < 3 || mimeType.length > 120) {
      throw new BadRequestError("INVALID_MIME", "Invalid mimeType.");
    }
    const sizeBytes = typeof input.sizeBytes === "number" ? Math.floor(input.sizeBytes) : 0;
    if (!Number.isFinite(sizeBytes) || sizeBytes < 0 || sizeBytes > 524_288_000) {
      throw new BadRequestError("INVALID_SIZE", "sizeBytes must be between 0 and 500MB.");
    }

    const clientUserUid = typeof input.clientUserUid === "string" ? input.clientUserUid.trim() : "";
    if (isOnlyClient(auth)) {
      if (
        visibility !== "client" ||
        !["client_doc", "project_doc"].includes(docType) ||
        clientUserUid !== auth.userId
      ) {
        throw new ForbiddenError("CLIENT_UPLOAD_DENIED", "Clients may only upload private files to their own scope.");
      }
    } else if (!isOwnerOrAdmin(auth) && !auth.roles.has("project_manager") && !auth.roles.has("accountant")) {
      if (!["general", "project_doc", "proposal"].includes(docType)) {
        throw new ForbiddenError("DOC_UPLOAD_DENIED", "Not authorized to upload this document type.");
      }
    }

    const rawRoles = Array.isArray(input.allowDownloadRoleCodes)
      ? input.allowDownloadRoleCodes.filter((r): r is string => typeof r === "string" && r.trim().length > 0)
      : ["owner", "administrator"];
    const nowIso = this.repo.now().toISOString();
    const docId = `doc_${crypto.randomUUID()}`;
    const doc: VaultDocumentRecord = {
      id: docId,
      title,
      docType,
      folderId: typeof input.folderId === "string" ? input.folderId.trim() : "",
      linkedEntityType,
      linkedEntityId: typeof input.linkedEntityId === "string" ? input.linkedEntityId.trim() : "",
      clientUserUid,
      ownerUid: typeof input.ownerUid === "string" ? input.ownerUid.trim() : "",
      mimeType,
      sizeBytes,
      fileUrl: input.fileUrl.trim(),
      storagePath: typeof input.storagePath === "string" ? input.storagePath.trim() : "",
      isPublic: false,
      visibility,
      allowDownloadRoleCodes: Array.from(new Set(rawRoles)).slice(0, 10),
      currentVersion: 1,
      isArchived: false,
      createdByUid: auth.userId,
      createdAt: nowIso,
      updatedAt: nowIso,
    };
    const initialVersion: DocumentVersionRecord = {
      id: `ver_${crypto.randomUUID()}`,
      documentId: docId,
      versionNumber: 1,
      fileUrl: doc.fileUrl,
      storagePath: doc.storagePath,
      mimeType: doc.mimeType,
      sizeBytes: doc.sizeBytes,
      changeNote: typeof input.changeNote === "string" ? input.changeNote.trim() : "Initial version",
      uploadedByUid: auth.userId,
      uploadedByEmail: auth.email,
      createdAt: nowIso,
    };
    return this.repo.createDocument(doc, initialVersion);
  }

  async listDocuments(auth: AuthenticatedUser): Promise<VaultDocumentRecord[]> {
    const all = await this.repo.listDocuments();
    return all.filter((d) => !d.isArchived && canReadDocument(auth, d));
  }

  async getDocument(auth: AuthenticatedUser, docId: string): Promise<VaultDocumentRecord> {
    const doc = await this.repo.getDocumentById(docId);
    if (!doc) throw new NotFoundError("DOCUMENT_NOT_FOUND", "Document not found.");
    if (!canReadDocument(auth, doc)) {
      throw new ForbiddenError("DOCUMENT_ACCESS_DENIED", "You are not authorized to view this document.");
    }
    return doc;
  }

  async addDocumentVersion(
    auth: AuthenticatedUser,
    docId: string,
    input: Record<string, unknown>,
  ): Promise<{ document: VaultDocumentRecord; version: DocumentVersionRecord }> {
    const doc = await this.getDocument(auth, docId);
    const canUploadVersion =
      isOwnerOrAdmin(auth) ||
      auth.roles.has("project_manager") ||
      auth.roles.has("accountant") ||
      doc.createdByUid === auth.userId ||
      (isOnlyClient(auth) && doc.clientUserUid === auth.userId && doc.visibility === "client");
    if (!canUploadVersion) {
      throw new ForbiddenError("VERSION_UPLOAD_DENIED", "Not authorized to upload a new version.");
    }
    if (!isValidHttpsUrl(input.fileUrl)) {
      throw new BadRequestError("INVALID_URL", "fileUrl must be a valid HTTPS URL.");
    }
    const mimeType = typeof input.mimeType === "string" ? input.mimeType.trim() : doc.mimeType;
    const sizeBytes = typeof input.sizeBytes === "number" ? Math.floor(input.sizeBytes) : doc.sizeBytes;
    const nextVersion = doc.currentVersion + 1;
    const nowIso = this.repo.now().toISOString();
    const version: DocumentVersionRecord = {
      id: `ver_${crypto.randomUUID()}`,
      documentId: doc.id,
      versionNumber: nextVersion,
      fileUrl: input.fileUrl.trim(),
      storagePath: typeof input.storagePath === "string" ? input.storagePath.trim() : doc.storagePath,
      mimeType,
      sizeBytes,
      changeNote: typeof input.changeNote === "string" ? input.changeNote.trim().slice(0, 500) : `Version ${nextVersion}`,
      uploadedByUid: auth.userId,
      uploadedByEmail: auth.email,
      createdAt: nowIso,
    };
    await this.repo.addVersion(version);
    const updated = await this.repo.updateDocumentVersion(doc.id, nextVersion, {
      fileUrl: version.fileUrl,
      storagePath: version.storagePath,
      mimeType: version.mimeType,
      sizeBytes: version.sizeBytes,
      updatedAt: nowIso,
    });
    return { document: updated, version };
  }

  async listVersions(auth: AuthenticatedUser, docId: string): Promise<DocumentVersionRecord[]> {
    await this.getDocument(auth, docId);
    const list = await this.repo.listVersions(docId);
    return list.sort((a, b) => b.versionNumber - a.versionNumber);
  }

  async getDownloadPermission(
    auth: AuthenticatedUser,
    docId: string,
  ): Promise<DownloadPermissionResult> {
    const doc = await this.repo.getDocumentById(docId);
    if (!doc) throw new NotFoundError("DOCUMENT_NOT_FOUND", "Document not found.");
    const storageStatus = this.channelConfig.gcsBucketName ? "configured" : "not_configured";
    if (!canDownloadDocument(auth, doc)) {
      throw new ForbiddenError(
        "DOWNLOAD_DENIED",
        `Role '${primaryRole(auth)}' does not have download permission for this document.`,
      );
    }
    return {
      documentId: doc.id,
      allowed: true,
      isPublic: false,
      storageStatus,
      // Never return a fake signed URL when cloud storage is not configured
      downloadUrl: storageStatus === "configured" ? doc.fileUrl : null,
      reason:
        storageStatus === "configured"
          ? "Download permitted."
          : "Cloud storage is not configured; returning private metadata only.",
    };
  }

  // ---- Notifications & Preferences ----

  async listNotifications(auth: AuthenticatedUser): Promise<NotificationRecord[]> {
    return this.repo.listNotificationsForUser(auth.userId);
  }

  async markNotificationRead(auth: AuthenticatedUser, notificationId: string): Promise<NotificationRecord> {
    const item = await this.repo.getNotificationById(notificationId);
    if (!item) throw new NotFoundError("NOTIFICATION_NOT_FOUND", "Notification not found.");
    if (item.recipientUid !== auth.userId) {
      throw new ForbiddenError("NOTIFICATION_DENIED", "Cannot modify another user's notification.");
    }
    if (item.isRead) return item;
    return this.repo.markNotificationRead(item.id, this.repo.now().toISOString());
  }

  async getPreferences(auth: AuthenticatedUser): Promise<NotificationPreferencesRecord> {
    const existing = await this.repo.getPreferences(auth.userId);
    return existing ?? defaultPreferences(auth.userId, this.repo.now().toISOString());
  }

  async updatePreferences(
    auth: AuthenticatedUser,
    input: Record<string, unknown>,
  ): Promise<NotificationPreferencesRecord> {
    const cur = await this.getPreferences(auth);
    const mutedRaw = Array.isArray(input.mutedEventTypes)
      ? input.mutedEventTypes.filter((e): e is NotificationEventType => typeof e === "string" && VALID_EVENT_TYPES.has(e))
      : cur.mutedEventTypes;
    const quietStart = typeof input.quietHoursStart === "string" ? input.quietHoursStart.trim() : cur.quietHoursStart;
    const quietEnd = typeof input.quietHoursEnd === "string" ? input.quietHoursEnd.trim() : cur.quietHoursEnd;
    if (quietStart !== "" && !TIME_RE.test(quietStart)) {
      throw new BadRequestError("INVALID_TIME", "quietHoursStart must be HH:MM.");
    }
    if (quietEnd !== "" && !TIME_RE.test(quietEnd)) {
      throw new BadRequestError("INVALID_TIME", "quietHoursEnd must be HH:MM.");
    }
    const next: NotificationPreferencesRecord = {
      userId: auth.userId,
      inAppEnabled: typeof input.inAppEnabled === "boolean" ? input.inAppEnabled : cur.inAppEnabled,
      emailEnabled: typeof input.emailEnabled === "boolean" ? input.emailEnabled : cur.emailEnabled,
      pushEnabled: typeof input.pushEnabled === "boolean" ? input.pushEnabled : cur.pushEnabled,
      mutedEventTypes: Array.from(new Set(mutedRaw)),
      quietHoursStart: quietStart,
      quietHoursEnd: quietEnd,
      updatedAt: this.repo.now().toISOString(),
    };
    return this.repo.savePreferences(next);
  }

  async emitNotification(params: {
    recipientUid: string;
    eventType: NotificationEventType;
    title: string;
    body: string;
    entityType: string;
    entityId: string;
    dedupeKey: string;
  }): Promise<{ created: boolean; notification: NotificationRecord }> {
    const existing = await this.repo.getNotificationByDedupeKey(params.dedupeKey);
    if (existing) {
      return { created: false, notification: existing };
    }
    const prefs =
      (await this.repo.getPreferences(params.recipientUid)) ??
      defaultPreferences(params.recipientUid, this.repo.now().toISOString());
    const muted = prefs.mutedEventTypes.includes(params.eventType);
    const channels = this.getChannelStatus();

    const emailStatus: DeliveryStatus = muted || !prefs.emailEnabled
      ? "disabled_by_user"
      : channels.email === "configured"
        ? "queued"
        : "not_configured";
    const pushStatus: DeliveryStatus = muted || !prefs.pushEnabled
      ? "disabled_by_user"
      : channels.push === "configured"
        ? "queued"
        : "not_configured";

    const notification: NotificationRecord = {
      id: `ntf_${crypto.randomUUID()}`,
      recipientUid: params.recipientUid,
      eventType: params.eventType,
      title: params.title.trim().slice(0, 160),
      body: params.body.trim().slice(0, 1000),
      entityType: params.entityType.trim().slice(0, 60),
      entityId: params.entityId.trim().slice(0, 128),
      dedupeKey: params.dedupeKey.trim().slice(0, 200),
      inAppStatus: "delivered",
      emailStatus,
      pushStatus,
      isRead: false,
      readAt: null,
      createdAt: this.repo.now().toISOString(),
    };
    const saved = await this.repo.createNotification(notification);
    return { created: true, notification: saved };
  }

  // ---- Idempotent Server-Side Scheduled Reminder Runner ----

  async runScheduledReminders(
    auth: AuthenticatedUser,
    dateIsoInput?: string,
  ): Promise<ReminderRunSummary> {
    if (!isOwnerOrAdmin(auth)) {
      throw new ForbiddenError("REMINDER_RUNNER_DENIED", "Only Owners and Administrators can trigger scheduled reminders.");
    }
    const dateIso = dateIsoInput && dateIsoInput.trim()
      ? dateIsoInput.trim()
      : this.repo.now().toISOString().slice(0, 10);
    if (!isValidIsoDate(dateIso)) {
      throw new BadRequestError("INVALID_DATE", "dateIso must be YYYY-MM-DD.");
    }

    const tasks = await this.repo.listReminderTasks();
    const invoices = await this.repo.listReminderInvoices();
    let createdCount = 0;
    let skippedDuplicateCount = 0;
    const created: NotificationRecord[] = [];

    for (const task of tasks) {
      if (task.status === "completed" || task.status === "cancelled" || !task.deadline) continue;
      let eventType: NotificationEventType | null = null;
      if (task.deadline === dateIso) eventType = "task_due";
      else if (task.deadline < dateIso) eventType = "task_overdue";
      if (!eventType) continue;

      for (const uid of new Set(task.assigneeUids)) {
        const dedupeKey = `${eventType}:task:${task.id}:${dateIso}:${uid}`;
        const result = await this.emitNotification({
          recipientUid: uid,
          eventType,
          title: eventType === "task_due" ? `Task due today: ${task.title}` : `Task overdue: ${task.title}`,
          body: `Deadline ${task.deadline} (${task.status}).`,
          entityType: "task",
          entityId: task.id,
          dedupeKey,
        });
        if (result.created) {
          createdCount += 1;
          created.push(result.notification);
        } else {
          skippedDuplicateCount += 1;
        }
      }
    }

    for (const inv of invoices) {
      if (inv.status === "paid" || inv.status === "cancelled" || inv.status === "draft") continue;
      if (!inv.dueDate || inv.dueDate >= dateIso || inv.paidPaise >= inv.totalPaise) continue;

      const recipients = new Set<string>(inv.financeRecipientUids);
      if (inv.clientUserUid) recipients.add(inv.clientUserUid);

      for (const uid of recipients) {
        const dedupeKey = `invoice_overdue:invoice:${inv.id}:${dateIso}:${uid}`;
        const result = await this.emitNotification({
          recipientUid: uid,
          eventType: "invoice_overdue",
          title: `Invoice overdue: ${inv.invoiceNumber}`,
          body: `Due date ${inv.dueDate}. Outstanding balance remains.`,
          entityType: "invoice",
          entityId: inv.id,
          dedupeKey,
        });
        if (result.created) {
          createdCount += 1;
          created.push(result.notification);
        } else {
          skippedDuplicateCount += 1;
        }
      }
    }

    return {
      dateIso,
      scannedTasks: tasks.length,
      scannedInvoices: invoices.length,
      createdCount,
      skippedDuplicateCount,
      notifications: created,
    };
  }
}
