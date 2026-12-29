import { Router, type NextFunction, type Request, type Response } from "express";
import { requireAuth } from "../middleware/authMiddleware.ts";
import type { AuthService } from "../services/authService.ts";
import type { Phase3Service } from "../services/phase3Service.ts";

function asyncRoute(
  fn: (req: Request, res: Response, next: NextFunction) => Promise<void>,
) {
  return (req: Request, res: Response, next: NextFunction): void => {
    fn(req, res, next).catch(next);
  };
}

export function createPhase3Router(
  authService: AuthService,
  phase3Service: Phase3Service,
): Router {
  const router = Router();
  const authenticate = requireAuth(authService);

  router.get(
    "/projects",
    authenticate,
    asyncRoute(async (req, res) => {
      const includeArchived = req.query.archived === "true";
      const projects = await phase3Service.listProjects(req.auth!, includeArchived);
      res.json({ projects });
    }),
  );

  router.post(
    "/projects",
    authenticate,
    asyncRoute(async (req, res) => {
      const project = await phase3Service.createProject(req.auth!, req.body ?? {});
      res.status(201).json({ project });
    }),
  );

  router.patch(
    "/projects/:id/status",
    authenticate,
    asyncRoute(async (req, res) => {
      const project = await phase3Service.changeProjectStatus(
        req.auth!,
        String(req.params.id),
        req.body?.status,
        req.body?.progressPercent,
      );
      res.json({ project });
    }),
  );

  router.get(
    "/projects/:id/activities",
    authenticate,
    asyncRoute(async (req, res) => {
      const activities = await phase3Service.getProjectActivities(req.auth!, String(req.params.id));
      res.json({ activities });
    }),
  );

  router.post(
    "/projects/:id/deliverables/:deliverableId/approvals",
    authenticate,
    asyncRoute(async (req, res) => {
      const approval = await phase3Service.recordDeliverableApproval(
        req.auth!,
        String(req.params.id),
        String(req.params.deliverableId),
        req.body?.decision,
        req.body?.comment,
      );
      res.status(201).json({ approval });
    }),
  );

  return router;
}
