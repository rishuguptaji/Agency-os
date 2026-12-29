import assert from "node:assert/strict";
import { test } from "node:test";
import {
  Phase7Service,
  type ConversationRecord,
  type MessageRecord,
  type Phase7Repository,
  type PortalClientProfile,
  type PortalDocument,
  type PortalInvoice,
  type PortalPayment,
  type PortalRequirement,
} from "../src/services/phase7Service.ts";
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

function createRepo(): Phase7Repository {
  const clients = new Map<string, PortalClientProfile>([
    [
      "client_a",
      {
        id: "client_a",
        clientCode: "CLT-0001",
        name: "Alpha",
        company: "Alpha Corp",
        email: "a@alpha.example",
        phone: "111",
        address: "Mumbai",
        state: "MH",
        gstin: "",
        clientUserId: "cli_a",
      },
    ],
  ]);
  const docs = new Map<string, PortalDocument>([
    [
      "doc_a",
      {
        id: "doc_a",
        clientId: "client_a",
        projectId: "proj_a",
        title: "Alpha NDA",
        category: "Agreement",
        url: "https://files.agency.example/alpha-nda.pdf",
        uploadedByUserId: "owner",
        createdAt: "2026-12-01T00:00:00Z",
      },
    ],
  ]);
  const invoices = new Map<string, PortalInvoice>([
    [
      "inv_a_sent",
      {
        id: "inv_a_sent",
        invoiceNumber: "INV-0001",
        clientId: "client_a",
        clientUserId: "cli_a",
        projectId: "proj_a",
        status: "sent",
        currency: "INR",
        subtotalPaise: 100000,
        taxPaise: 18000,
        totalPaise: 118000,
        paidPaise: 50000,
        issueDate: "2026-12-01",
        dueDate: "2026-12-31",
        pdfUrl: "https://files.agency.example/inv-0001.pdf",
        createdByUserId: "acc",
        createdAt: "2026-12-01T00:00:00Z",
        updatedAt: "2026-12-01T00:00:00Z",
      },
    ],
    [
      "inv_a_draft",
      {
        id: "inv_a_draft",
        invoiceNumber: "INV-0002",
        clientId: "client_a",
        clientUserId: "cli_a",
        projectId: "proj_a",
        status: "draft",
        currency: "INR",
        subtotalPaise: 50000,
        taxPaise: 9000,
        totalPaise: 59000,
        paidPaise: 0,
        issueDate: "2026-12-05",
        dueDate: "2026-12-31",
        pdfUrl: "",
        createdByUserId: "acc",
        createdAt: "2026-12-05T00:00:00Z",
        updatedAt: "2026-12-05T00:00:00Z",
      },
    ],
  ]);
  const payments = new Map<string, PortalPayment>([
    [
      "pay_a",
      {
        id: "pay_a",
        receiptNumber: "RCP-0001",
        invoiceId: "inv_a_sent",
        clientId: "client_a",
        clientUserId: "cli_a",
        amountPaise: 50000,
        currency: "INR",
        paymentDate: "2026-12-10",
        method: "upi",
        reference: "UTR999",
        receiptUrl: "https://files.agency.example/rcp-0001.pdf",
        recordedByUserId: "acc",
        createdAt: "2026-12-10T00:00:00Z",
      },
    ],
  ]);
  const convs = new Map<string, ConversationRecord>([
    [
      "conv_internal",
      {
        id: "conv_internal",
        kind: "internal",
        title: "Staff Room",
        projectId: null,
        clientId: null,
        clientUserId: null,
        participantUserIds: ["owner", "emp"],
        readByUserIds: ["owner"],
        lastMessagePreview: "",
        createdByUserId: "owner",
        createdAt: "2026-12-01T00:00:00Z",
        updatedAt: "2026-12-01T00:00:00Z",
      },
    ],
    [
      "conv_a",
      {
        id: "conv_a",
        kind: "client",
        title: "Alpha Thread",
        projectId: null,
        clientId: "client_a",
        clientUserId: "cli_a",
        participantUserIds: ["owner", "cli_a"],
        readByUserIds: ["owner"],
        lastMessagePreview: "",
        createdByUserId: "owner",
        createdAt: "2026-12-01T00:00:00Z",
        updatedAt: "2026-12-01T00:00:00Z",
      },
    ],
  ]);
  const messages = new Map<string, MessageRecord[]>([
    [
      "conv_a",
      [
        {
          id: "msg_1",
          conversationId: "conv_a",
          senderUserId: "owner",
          body: "Hello Alpha",
          isInternal: false,
          attachmentTitle: "Spec PDF",
          attachmentUrl: "https://files.agency.example/alpha-spec.pdf",
          readByUserIds: ["owner"],
          createdAt: "2026-12-01T00:00:00Z",
        },
        {
          id: "msg_internal",
          conversationId: "conv_a",
          senderUserId: "owner",
          body: "Internal margin note",
          isInternal: true,
          attachmentTitle: "",
          attachmentUrl: "",
          readByUserIds: ["owner"],
          createdAt: "2026-12-01T00:01:00Z",
        },
      ],
    ],
  ]);
  const reqs = new Map<string, PortalRequirement>();

  return {
    now: () => new Date("2026-12-28T10:00:00Z"),
    async getClientById(id) {
      return clients.get(id) ?? null;
    },
    async updateClientContact(id, patch) {
      const cur = clients.get(id)!;
      const next = { ...cur, ...patch };
      clients.set(id, next);
      return next;
    },
    async getDocumentById(id) {
      return docs.get(id) ?? null;
    },
    async createDocument(doc) {
      docs.set(doc.id, doc);
      return doc;
    },
    async getRequirementById(id) {
      return reqs.get(id) ?? null;
    },
    async createRequirement(req) {
      reqs.set(req.id, req);
      return req;
    },
    async getInvoiceById(id) {
      return invoices.get(id) ?? null;
    },
    async listInvoices() {
      return Array.from(invoices.values());
    },
    async getPaymentById(id) {
      return payments.get(id) ?? null;
    },
    async listPayments() {
      return Array.from(payments.values());
    },
    async getConversationById(id) {
      return convs.get(id) ?? null;
    },
    async listConversations() {
      return Array.from(convs.values());
    },
    async getMessageById(conversationId, messageId) {
      return (messages.get(conversationId) ?? []).find((m) => m.id === messageId) ?? null;
    },
    async listMessages(conversationId) {
      return [...(messages.get(conversationId) ?? [])];
    },
    async createMessage(msg) {
      const list = messages.get(msg.conversationId) ?? [];
      list.push(msg);
      messages.set(msg.conversationId, list);
      return msg;
    },
    async markMessageRead(conversationId, messageId, userId) {
      const list = messages.get(conversationId) ?? [];
      const idx = list.findIndex((m) => m.id === messageId);
      const cur = list[idx];
      const next = {
        ...cur,
        readByUserIds: cur.readByUserIds.includes(userId) ? cur.readByUserIds : [...cur.readByUserIds, userId],
      };
      list[idx] = next;
      return next;
    },
  };
}

test("cross-client ID/link tampering is denied across profiles, files, invoices, receipts, requirements, and conversations", async () => {
  const svc = new Phase7Service(createRepo());
  const cliA = makeUser("cli_a", "client");
  const cliB = makeUser("cli_b", "client");

  // Client A accesses own data and sees only non-draft invoices & non-internal messages
  assert.equal((await svc.getClientProfile(cliA, "client_a")).id, "client_a");
  assert.equal((await svc.getDocument(cliA, "doc_a")).id, "doc_a");
  assert.equal((await svc.getInvoice(cliA, "inv_a_sent")).id, "inv_a_sent");
  assert.equal((await svc.getPayment(cliA, "pay_a")).id, "pay_a");
  assert.equal((await svc.listInvoices(cliA)).length, 1);
  assert.equal((await svc.listMessages(cliA, "conv_a")).length, 1);

  // Draft invoice and internal room hidden even from Client A
  await assert.rejects(() => svc.getInvoice(cliA, "inv_a_draft"), /Draft invoices/i);
  await assert.rejects(() => svc.listMessages(cliA, "conv_internal"), /do not have access/i);
  await assert.rejects(() => svc.sendMessage(cliA, "conv_a", { body: "sneak", isInternal: true }), /internal/i);

  // Read receipt updates cleanly for Client A
  const readMsg = await svc.markMessageRead(cliA, "conv_a", "msg_1");
  assert.deepEqual(readMsg.readByUserIds, ["owner", "cli_a"]);

  // Client B changing ANY ID or link gets 403 Forbidden
  await assert.rejects(() => svc.getClientProfile(cliB, "client_a"), /another client/i);
  await assert.rejects(() => svc.getDocument(cliB, "doc_a"), /another client/i);
  await assert.rejects(() => svc.getInvoice(cliB, "inv_a_sent"), /another client/i);
  await assert.rejects(() => svc.getPayment(cliB, "pay_a"), /another client/i);
  await assert.rejects(() => svc.listMessages(cliB, "conv_a"), /do not have access/i);
  await assert.rejects(() => svc.sendMessage(cliB, "conv_a", { body: "hijack" }), /do not have access/i);
  await assert.rejects(() => svc.submitRequirement(cliB, "proj_a", "cli_a", { title: "fake" }), /another client/i);
  assert.equal((await svc.listInvoices(cliB)).length, 0);
  assert.equal((await svc.listPayments(cliB)).length, 0);
});
