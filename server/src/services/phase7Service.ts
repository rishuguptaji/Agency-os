import {
  BadRequestError,
  ForbiddenError,
  NotFoundError,
} from "../errors/httpErrors.ts";
import { isValidIsoDate } from "./phase4Service.ts";
import type { AuthenticatedUser } from "../types/auth.ts";

export type RequirementStatus = "open" | "in_progress" | "clarification" | "accepted" | "completed";
export type InvoiceStatus = "draft" | "sent" | "partially_paid" | "paid" | "overdue" | "cancelled";
export type ConversationKind = "internal" | "project" | "client";
export type PaymentMethod = "bank_transfer" | "upi" | "card" | "cash" | "cheque" | "other";

export interface PortalClientProfile {
  id: string;
  clientCode: string;
  name: string;
  company: string;
  email: string;
  phone: string;
  address: string;
  state: string;
  gstin: string;
  clientUserId: string;
}

export interface PortalDocument {
  id: string;
  clientId: string;
  projectId: string | null;
  title: string;
  category: string;
  url: string;
  uploadedByUserId: string;
  createdAt: string;
}

export interface PortalRequirement {
  id: string;
  projectId: string;
  clientUserId: string;
  title: string;
  details: string;
  priority: "low" | "medium" | "high" | "urgent";
  status: RequirementStatus;
  attachmentUrl: string;
  submittedByUserId: string;
  createdAt: string;
  updatedAt: string;
}

export interface PortalInvoice {
  id: string;
  invoiceNumber: string;
  clientId: string;
  clientUserId: string;
  projectId: string | null;
  status: InvoiceStatus;
  currency: "INR" | "USD" | "EUR" | "GBP";
  subtotalPaise: number;
  taxPaise: number;
  totalPaise: number;
  paidPaise: number;
  issueDate: string;
  dueDate: string;
  pdfUrl: string;
  createdByUserId: string;
  createdAt: string;
  updatedAt: string;
}

export interface PortalPayment {
  id: string;
  receiptNumber: string;
  invoiceId: string;
  clientId: string;
  clientUserId: string;
  amountPaise: number;
  currency: "INR" | "USD" | "EUR" | "GBP";
  paymentDate: string;
  method: PaymentMethod;
  reference: string;
  receiptUrl: string;
  recordedByUserId: string;
  createdAt: string;
}

export interface ConversationRecord {
  id: string;
  kind: ConversationKind;
  title: string;
  projectId: string | null;
  clientId: string | null;
  clientUserId: string | null;
  participantUserIds: string[];
  readByUserIds: string[];
  lastMessagePreview: string;
  createdByUserId: string;
  createdAt: string;
  updatedAt: string;
}

export interface MessageRecord {
  id: string;
  conversationId: string;
  senderUserId: string;
  body: string;
  isInternal: boolean;
  attachmentTitle: string;
  attachmentUrl: string;
  readByUserIds: string[];
  createdAt: string;
}

export interface Phase7Repository {
  now(): Date;
  getClientById(id: string): Promise<PortalClientProfile | null>;
  updateClientContact(id: string, patch: Partial<Pick<PortalClientProfile, "phone" | "address" | "state" | "gstin">>): Promise<PortalClientProfile>;
  getDocumentById(id: string): Promise<PortalDocument | null>;
  createDocument(doc: PortalDocument): Promise<PortalDocument>;
  getRequirementById(id: string): Promise<PortalRequirement | null>;
  createRequirement(req: PortalRequirement): Promise<PortalRequirement>;
  getInvoiceById(id: string): Promise<PortalInvoice | null>;
  listInvoices(): Promise<PortalInvoice[]>;
  getPaymentById(id: string): Promise<PortalPayment | null>;
  listPayments(): Promise<PortalPayment[]>;
  getConversationById(id: string): Promise<ConversationRecord | null>;
  listConversations(): Promise<ConversationRecord[]>;
  getMessageById(conversationId: string, messageId: string): Promise<MessageRecord | null>;
  listMessages(conversationId: string): Promise<MessageRecord[]>;
  createMessage(msg: MessageRecord): Promise<MessageRecord>;
  markMessageRead(conversationId: string, messageId: string, userId: string): Promise<MessageRecord>;
}

function isOwnerOrAdmin(auth: AuthenticatedUser): boolean {
  return auth.roles.has("owner") || auth.roles.has("administrator");
}

function isFinanceStaff(auth: AuthenticatedUser): boolean {
  return isOwnerOrAdmin(auth) || auth.roles.has("accountant");
}

function isOnlyClient(auth: AuthenticatedUser): boolean {
  return auth.roles.has("client") && auth.roles.size === 1;
}

function isValidHttpsOrEmpty(url: unknown): url is string {
  if (url === undefined || url === null || url === "") return true;
  if (typeof url !== "string") return false;
  return /^https:\/\/[^\s]+$/.test(url) && url.length <= 512;
}

function canReadConversation(auth: AuthenticatedUser, conv: ConversationRecord): boolean {
  if (isOwnerOrAdmin(auth) || auth.roles.has("project_manager")) return true;
  if (isOnlyClient(auth)) {
    return (
      conv.kind !== "internal" &&
      conv.clientUserId === auth.userId &&
      conv.participantUserIds.includes(auth.userId)
    );
  }
  return conv.kind === "internal" || conv.participantUserIds.includes(auth.userId);
}

export class Phase7Service {
  private readonly repo: Phase7Repository;

  constructor(repo: Phase7Repository) {
    this.repo = repo;
  }

  async getClientProfile(auth: AuthenticatedUser, clientId: string): Promise<PortalClientProfile> {
    const client = await this.repo.getClientById(clientId);
    if (!client) throw new NotFoundError("CLIENT_NOT_FOUND", "Client not found.");
    if (isOnlyClient(auth) && client.clientUserId !== auth.userId) {
      throw new ForbiddenError("CROSS_CLIENT_DENIED", "You cannot access another client's profile.");
    }
    return client;
  }

  async updateClientContact(
    auth: AuthenticatedUser,
    clientId: string,
    input: Record<string, unknown>,
  ): Promise<PortalClientProfile> {
    const client = await this.getClientProfile(auth, clientId);
    if (isOnlyClient(auth)) {
      const allowed = new Set(["phone", "address", "state", "gstin"]);
      for (const k of Object.keys(input)) {
        if (!allowed.has(k)) {
          throw new ForbiddenError("RESTRICTED_FIELD", `Clients cannot modify '${k}'.`);
        }
      }
    }
    return this.repo.updateClientContact(client.id, {
      phone: typeof input.phone === "string" ? input.phone.trim() : client.phone,
      address: typeof input.address === "string" ? input.address.trim() : client.address,
      state: typeof input.state === "string" ? input.state.trim() : client.state,
      gstin: typeof input.gstin === "string" ? input.gstin.trim().toUpperCase() : client.gstin,
    });
  }

  async getDocument(auth: AuthenticatedUser, docId: string): Promise<PortalDocument> {
    const doc = await this.repo.getDocumentById(docId);
    if (!doc) throw new NotFoundError("DOCUMENT_NOT_FOUND", "Document not found.");
    if (isOnlyClient(auth)) {
      const client = await this.repo.getClientById(doc.clientId);
      if (!client || client.clientUserId !== auth.userId) {
        throw new ForbiddenError("CROSS_CLIENT_DENIED", "You cannot access another client's file.");
      }
    }
    return doc;
  }

  async getInvoice(auth: AuthenticatedUser, invoiceId: string): Promise<PortalInvoice> {
    const inv = await this.repo.getInvoiceById(invoiceId);
    if (!inv) throw new NotFoundError("INVOICE_NOT_FOUND", "Invoice not found.");
    if (isFinanceStaff(auth)) return inv;
    if (isOnlyClient(auth)) {
      if (inv.clientUserId !== auth.userId) {
        throw new ForbiddenError("CROSS_CLIENT_DENIED", "You cannot access another client's invoice.");
      }
      if (inv.status === "draft") {
        throw new ForbiddenError("DRAFT_INVOICE_HIDDEN", "Draft invoices are not visible to clients.");
      }
      return inv;
    }
    throw new ForbiddenError("FINANCE_FORBIDDEN", "Not authorized to read invoices.");
  }

  async listInvoices(auth: AuthenticatedUser): Promise<PortalInvoice[]> {
    const all = await this.repo.listInvoices();
    if (isFinanceStaff(auth)) return all;
    if (isOnlyClient(auth)) {
      return all.filter((i) => i.clientUserId === auth.userId && i.status !== "draft");
    }
    throw new ForbiddenError("FINANCE_FORBIDDEN", "Not authorized to list invoices.");
  }

  async getPayment(auth: AuthenticatedUser, paymentId: string): Promise<PortalPayment> {
    const pay = await this.repo.getPaymentById(paymentId);
    if (!pay) throw new NotFoundError("PAYMENT_NOT_FOUND", "Payment receipt not found.");
    if (isFinanceStaff(auth)) return pay;
    if (isOnlyClient(auth) && pay.clientUserId === auth.userId) return pay;
    throw new ForbiddenError("CROSS_CLIENT_DENIED", "You cannot access another client's payment receipt.");
  }

  async listPayments(auth: AuthenticatedUser): Promise<PortalPayment[]> {
    const all = await this.repo.listPayments();
    if (isFinanceStaff(auth)) return all;
    if (isOnlyClient(auth)) return all.filter((p) => p.clientUserId === auth.userId);
    throw new ForbiddenError("FINANCE_FORBIDDEN", "Not authorized to list payments.");
  }

  async submitRequirement(
    auth: AuthenticatedUser,
    projectId: string,
    ownerClientUserId: string,
    input: Record<string, unknown>,
  ): Promise<PortalRequirement> {
    if (isOnlyClient(auth) && ownerClientUserId !== auth.userId) {
      throw new ForbiddenError("CROSS_CLIENT_DENIED", "Cannot submit requirements to another client's project.");
    }
    const title = typeof input.title === "string" ? input.title.trim() : "";
    if (!title) throw new BadRequestError("TITLE_REQUIRED", "Requirement title is required.");
    if (!isValidHttpsOrEmpty(input.attachmentUrl)) {
      throw new BadRequestError("INVALID_URL", "attachmentUrl must be an HTTPS link.");
    }
    const nowIso = this.repo.now().toISOString();
    return this.repo.createRequirement({
      id: `req_${crypto.randomUUID()}`,
      projectId,
      clientUserId: ownerClientUserId,
      title,
      details: typeof input.details === "string" ? input.details.trim() : "",
      priority: (input.priority as PortalRequirement["priority"]) ?? "medium",
      status: "open",
      attachmentUrl: typeof input.attachmentUrl === "string" ? input.attachmentUrl.trim() : "",
      submittedByUserId: auth.userId,
      createdAt: nowIso,
      updatedAt: nowIso,
    });
  }

  async getConversation(auth: AuthenticatedUser, conversationId: string): Promise<ConversationRecord> {
    const conv = await this.repo.getConversationById(conversationId);
    if (!conv) throw new NotFoundError("CONVERSATION_NOT_FOUND", "Conversation not found.");
    if (!canReadConversation(auth, conv)) {
      throw new ForbiddenError("CONVERSATION_DENIED", "You do not have access to this conversation.");
    }
    return conv;
  }

  async listMessages(auth: AuthenticatedUser, conversationId: string): Promise<MessageRecord[]> {
    await this.getConversation(auth, conversationId);
    const msgs = await this.repo.listMessages(conversationId);
    if (isOnlyClient(auth)) return msgs.filter((m) => !m.isInternal);
    return msgs;
  }

  async sendMessage(
    auth: AuthenticatedUser,
    conversationId: string,
    input: Record<string, unknown>,
  ): Promise<MessageRecord> {
    await this.getConversation(auth, conversationId);
    const body = typeof input.body === "string" ? input.body.trim() : "";
    if (!body) throw new BadRequestError("EMPTY_MESSAGE", "Message body is required.");
    if (!isValidHttpsOrEmpty(input.attachmentUrl)) {
      throw new BadRequestError("INVALID_URL", "attachmentUrl must be an HTTPS link.");
    }
    const requestedInternal = Boolean(input.isInternal);
    if (isOnlyClient(auth) && requestedInternal) {
      throw new ForbiddenError("INTERNAL_MESSAGE_DENIED", "Clients cannot send internal messages.");
    }
    const nowIso = this.repo.now().toISOString();
    return this.repo.createMessage({
      id: `msg_${crypto.randomUUID()}`,
      conversationId,
      senderUserId: auth.userId,
      body,
      isInternal: requestedInternal,
      attachmentTitle: typeof input.attachmentTitle === "string" ? input.attachmentTitle.trim() : "",
      attachmentUrl: typeof input.attachmentUrl === "string" ? input.attachmentUrl.trim() : "",
      readByUserIds: [auth.userId],
      createdAt: nowIso,
    });
  }

  async markMessageRead(
    auth: AuthenticatedUser,
    conversationId: string,
    messageId: string,
  ): Promise<MessageRecord> {
    await this.getConversation(auth, conversationId);
    const msg = await this.repo.getMessageById(conversationId, messageId);
    if (!msg) throw new NotFoundError("MESSAGE_NOT_FOUND", "Message not found.");
    if (isOnlyClient(auth) && msg.isInternal) {
      throw new ForbiddenError("INTERNAL_MESSAGE_DENIED", "Clients cannot access internal messages.");
    }
    return this.repo.markMessageRead(conversationId, messageId, auth.userId);
  }
}

export function isValidInvoiceDateRange(issueDate: string, dueDate: string): boolean {
  return isValidIsoDate(issueDate) && isValidIsoDate(dueDate) && dueDate >= issueDate;
}
