import { Router, type NextFunction, type Request, type Response } from "express";
import { requireAuth } from "../middleware/authMiddleware.ts";
import type { AuthService } from "../services/authService.ts";
import type { Phase2Service } from "../services/phase2Service.ts";

function asyncRoute(
  fn: (req: Request, res: Response, next: NextFunction) => Promise<void>,
) {
  return (req: Request, res: Response, next: NextFunction): void => {
    fn(req, res, next).catch(next);
  };
}

export function createPhase2Router(
  authService: AuthService,
  phase2Service: Phase2Service,
): Router {
  const router = Router();
  const authenticate = requireAuth(authService);

  router.get(
    "/leads",
    authenticate,
    asyncRoute(async (req, res) => {
      const includeArchived = req.query.archived === "true";
      const leads = await phase2Service.listLeads(req.auth!, includeArchived);
      res.json({ leads });
    }),
  );

  router.post(
    "/leads",
    authenticate,
    asyncRoute(async (req, res) => {
      const lead = await phase2Service.createLead(req.auth!, req.body ?? {});
      res.status(201).json({ lead });
    }),
  );

  router.patch(
    "/leads/:id/stage",
    authenticate,
    asyncRoute(async (req, res) => {
      const lead = await phase2Service.changeLeadStage(
        req.auth!,
        String(req.params.id),
        req.body?.stage,
        req.body?.lostReason,
      );
      res.json({ lead });
    }),
  );

  router.post(
    "/leads/:id/convert",
    authenticate,
    asyncRoute(async (req, res) => {
      const result = await phase2Service.convertWonLead(req.auth!, String(req.params.id));
      res.status(result.alreadyConverted ? 200 : 201).json(result);
    }),
  );

  router.get(
    "/clients",
    authenticate,
    asyncRoute(async (req, res) => {
      const includeArchived = req.query.archived === "true";
      const clients = await phase2Service.listClients(req.auth!, includeArchived);
      res.json({ clients });
    }),
  );

  return router;
}
