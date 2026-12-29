import { Router, type NextFunction, type Request, type Response } from "express";
import { requireAuth } from "../middleware/authMiddleware.ts";
import type { AuthService } from "../services/authService.ts";
import type { Phase7Service } from "../services/phase7Service.ts";

function asyncRoute(
  fn: (req: Request, res: Response, next: NextFunction) => Promise<void>,
) {
  return (req: Request, res: Response, next: NextFunction): void => {
    fn(req, res, next).catch(next);
  };
}

export function createPhase7Router(
  authService: AuthService,
  phase7Service: Phase7Service,
): Router {
  const router = Router();
  const authenticate = requireAuth(authService);

  router.get(
    "/portal/clients/:clientId",
    authenticate,
    asyncRoute(async (req, res) => {
      const client = await phase7Service.getClientProfile(req.auth!, String(req.params.clientId));
      res.json({ client });
    }),
  );

  router.patch(
    "/portal/clients/:clientId",
    authenticate,
    asyncRoute(async (req, res) => {
      const client = await phase7Service.updateClientContact(
        req.auth!,
        String(req.params.clientId),
        req.body ?? {},
      );
      res.json({ client });
    }),
  );

  router.get(
    "/portal/documents/:docId",
    authenticate,
    asyncRoute(async (req, res) => {
      const document = await phase7Service.getDocument(req.auth!, String(req.params.docId));
      res.json({ document });
    }),
  );

  router.get(
    "/portal/invoices",
    authenticate,
    asyncRoute(async (req, res) => {
      const invoices = await phase7Service.listInvoices(req.auth!);
      res.json({ invoices });
    }),
  );

  router.get(
    "/portal/invoices/:invoiceId",
    authenticate,
    asyncRoute(async (req, res) => {
      const invoice = await phase7Service.getInvoice(req.auth!, String(req.params.invoiceId));
      res.json({ invoice });
    }),
  );

  router.get(
    "/portal/payments",
    authenticate,
    asyncRoute(async (req, res) => {
      const payments = await phase7Service.listPayments(req.auth!);
      res.json({ payments });
    }),
  );

  router.get(
    "/portal/payments/:paymentId",
    authenticate,
    asyncRoute(async (req, res) => {
      const payment = await phase7Service.getPayment(req.auth!, String(req.params.paymentId));
      res.json({ payment });
    }),
  );

  router.get(
    "/conversations/:conversationId/messages",
    authenticate,
    asyncRoute(async (req, res) => {
      const messages = await phase7Service.listMessages(req.auth!, String(req.params.conversationId));
      res.json({ messages });
    }),
  );

  router.post(
    "/conversations/:conversationId/messages",
    authenticate,
    asyncRoute(async (req, res) => {
      const message = await phase7Service.sendMessage(
        req.auth!,
        String(req.params.conversationId),
        req.body ?? {},
      );
      res.status(201).json({ message });
    }),
  );

  router.post(
    "/conversations/:conversationId/messages/:messageId/read",
    authenticate,
    asyncRoute(async (req, res) => {
      const message = await phase7Service.markMessageRead(
        req.auth!,
        String(req.params.conversationId),
        String(req.params.messageId),
      );
      res.json({ message });
    }),
  );

  return router;
}
