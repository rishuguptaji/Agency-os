import { Router, type Request, type Response, type NextFunction } from "express";
import type { AuthService } from "../services/authService.ts";
import { requireAuth, requirePermission } from "../middleware/authMiddleware.ts";
import type { Phase1Service } from "../services/phase1Service.ts";

function asyncRoute(
  fn: (req: Request, res: Response, next: NextFunction) => Promise<void>,
) {
  return (req: Request, res: Response, next: NextFunction): void => {
    fn(req, res, next).catch(next);
  };
}

export function createPhase1Router(
  authService: AuthService,
  phase1Service: Phase1Service,
): Router {
  const router = Router();
  const authenticate = requireAuth(authService);

  router.get(
    "/users",
    authenticate,
    requirePermission(authService, "users.view"),
    asyncRoute(async (req, res) => {
      const users = await phase1Service.listUsers(req.auth!);
      res.json({ users });
    }),
  );

  router.get(
    "/users/invitations",
    authenticate,
    requirePermission(authService, "users.view"),
    asyncRoute(async (req, res) => {
      const invitations = await phase1Service.listInvitations(req.auth!);
      res.json({ invitations });
    }),
  );

  router.post(
    "/users/invitations",
    authenticate,
    requirePermission(authService, "users.invite"),
    asyncRoute(async (req, res) => {
      const invitation = await phase1Service.createInvitation(req.auth!, req.body ?? {});
      res.status(201).json({ invitation });
    }),
  );

  router.delete(
    "/users/invitations/:id",
    authenticate,
    requirePermission(authService, "users.invite"),
    asyncRoute(async (req, res) => {
      const invitation = await phase1Service.revokeInvitation(req.auth!, String(req.params.id));
      res.json({ invitation });
    }),
  );

  router.patch(
    "/users/:id/role",
    authenticate,
    requirePermission(authService, "users.invite"),
    asyncRoute(async (req, res) => {
      const user = await phase1Service.assignUserRole(
        req.auth!,
        String(req.params.id),
        req.body?.role,
      );
      res.json({ user });
    }),
  );

  router.patch(
    "/users/:id/status",
    authenticate,
    requirePermission(authService, "users.invite"),
    asyncRoute(async (req, res) => {
      const user = await phase1Service.setUserStatus(
        req.auth!,
        String(req.params.id),
        req.body?.status,
      );
      res.json({ user });
    }),
  );

  router.get(
    "/settings/agency",
    authenticate,
    asyncRoute(async (req, res) => {
      const settings = await phase1Service.getGeneralSettings(req.auth!);
      res.json({ settings });
    }),
  );

  router.put(
    "/settings/agency",
    authenticate,
    requirePermission(authService, "settings.agency"),
    asyncRoute(async (req, res) => {
      const settings = await phase1Service.updateGeneralSettings(req.auth!, req.body ?? {});
      res.json({ settings });
    }),
  );

  router.get(
    "/settings/finance",
    authenticate,
    requirePermission(authService, "settings.finance"),
    asyncRoute(async (req, res) => {
      const settings = await phase1Service.getFinanceSettings(req.auth!);
      res.json({ settings });
    }),
  );

  router.put(
    "/settings/finance",
    authenticate,
    requirePermission(authService, "settings.finance"),
    asyncRoute(async (req, res) => {
      const settings = await phase1Service.updateFinanceSettings(req.auth!, req.body ?? {});
      res.json({ settings });
    }),
  );

  router.get(
    "/settings/security",
    authenticate,
    requirePermission(authService, "settings.security"),
    asyncRoute(async (req, res) => {
      const settings = await phase1Service.getSecuritySettings(req.auth!);
      res.json({ settings });
    }),
  );

  router.put(
    "/settings/security",
    authenticate,
    requirePermission(authService, "settings.security"),
    asyncRoute(async (req, res) => {
      const settings = await phase1Service.updateSecuritySettings(req.auth!, req.body ?? {});
      res.json({ settings });
    }),
  );

  router.get(
    "/audit-logs",
    authenticate,
    requirePermission(authService, "audit_logs.view"),
    asyncRoute(async (req, res) => {
      const logs = await phase1Service.listAuditLogs(req.auth!, req.query.limit);
      res.json({ logs });
    }),
  );

  return router;
}
