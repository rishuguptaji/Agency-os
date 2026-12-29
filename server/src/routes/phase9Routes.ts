import { Router, type NextFunction, type Request, type Response } from "express";
import { requireAuth } from "../middleware/authMiddleware.ts";
import type { AuthService } from "../services/authService.ts";
import type { Phase9Service } from "../services/phase9Service.ts";

function asyncRoute(
  fn: (req: Request, res: Response, next: NextFunction) => Promise<void>,
) {
  return (req: Request, res: Response, next: NextFunction): void => {
    fn(req, res, next).catch(next);
  };
}

export function createPhase9Router(
  authService: AuthService,
  phase9Service: Phase9Service,
): Router {
  const router = Router();
  const authenticate = requireAuth(authService);

  // ---- Document Vault Folders ----
  router.get(
    "/vault/folders",
    authenticate,
    asyncRoute(async (req, res) => {
      const folders = await phase9Service.listFolders(req.auth!);
      res.json({ folders });
    }),
  );

  router.post(
    "/vault/folders",
    authenticate,
    asyncRoute(async (req, res) => {
      const folder = await phase9Service.createFolder(req.auth!, req.body ?? {});
      res.status(201).json({ folder });
    }),
  );

  // ---- Vault Documents & Versions ----
  router.get(
    "/vault/documents",
    authenticate,
    asyncRoute(async (req, res) => {
      const documents = await phase9Service.listDocuments(req.auth!);
      res.json({ documents });
    }),
  );

  router.post(
    "/vault/documents",
    authenticate,
    asyncRoute(async (req, res) => {
      const document = await phase9Service.createDocument(req.auth!, req.body ?? {});
      res.status(201).json({ document });
    }),
  );

  router.get(
    "/vault/documents/:docId",
    authenticate,
    asyncRoute(async (req, res) => {
      const document = await phase9Service.getDocument(req.auth!, String(req.params.docId));
      res.json({ document });
    }),
  );

  router.get(
    "/vault/documents/:docId/versions",
    authenticate,
    asyncRoute(async (req, res) => {
      const versions = await phase9Service.listVersions(req.auth!, String(req.params.docId));
      res.json({ versions });
    }),
  );

  router.post(
    "/vault/documents/:docId/versions",
    authenticate,
    asyncRoute(async (req, res) => {
      const result = await phase9Service.addDocumentVersion(
        req.auth!,
        String(req.params.docId),
        req.body ?? {},
      );
      res.status(201).json(result);
    }),
  );

  router.get(
    "/vault/documents/:docId/download-permission",
    authenticate,
    asyncRoute(async (req, res) => {
      const permission = await phase9Service.getDownloadPermission(
        req.auth!,
        String(req.params.docId),
      );
      res.json({ permission });
    }),
  );

  // ---- Notifications, Channel Status, Preferences & Scheduled Reminders ----
  router.get(
    "/notifications/channels",
    authenticate,
    (_req, res) => {
      res.json({ channels: phase9Service.getChannelStatus() });
    },
  );

  router.get(
    "/notifications",
    authenticate,
    asyncRoute(async (req, res) => {
      const notifications = await phase9Service.listNotifications(req.auth!);
      res.json({ notifications });
    }),
  );

  router.post(
    "/notifications/:notificationId/read",
    authenticate,
    asyncRoute(async (req, res) => {
      const notification = await phase9Service.markNotificationRead(
        req.auth!,
        String(req.params.notificationId),
      );
      res.json({ notification });
    }),
  );

  router.get(
    "/notifications/preferences",
    authenticate,
    asyncRoute(async (req, res) => {
      const preferences = await phase9Service.getPreferences(req.auth!);
      res.json({ preferences });
    }),
  );

  router.put(
    "/notifications/preferences",
    authenticate,
    asyncRoute(async (req, res) => {
      const preferences = await phase9Service.updatePreferences(req.auth!, req.body ?? {});
      res.json({ preferences });
    }),
  );

  router.post(
    "/notifications/reminders/run",
    authenticate,
    asyncRoute(async (req, res) => {
      const dateIso = typeof req.body?.dateIso === "string" ? req.body.dateIso : undefined;
      const summary = await phase9Service.runScheduledReminders(req.auth!, dateIso);
      res.json({ summary });
    }),
  );

  return router;
}
