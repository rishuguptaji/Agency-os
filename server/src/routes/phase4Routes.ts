import { Router, type NextFunction, type Request, type Response } from "express";
import { requireAuth } from "../middleware/authMiddleware.ts";
import type { AuthService } from "../services/authService.ts";
import type { Phase4Service } from "../services/phase4Service.ts";

function asyncRoute(
  fn: (req: Request, res: Response, next: NextFunction) => Promise<void>,
) {
  return (req: Request, res: Response, next: NextFunction): void => {
    fn(req, res, next).catch(next);
  };
}

export function createPhase4Router(
  authService: AuthService,
  phase4Service: Phase4Service,
): Router {
  const router = Router();
  const authenticate = requireAuth(authService);

  router.get(
    "/tasks",
    authenticate,
    asyncRoute(async (req, res) => {
      const includeArchived = req.query.archived === "true";
      const tasks = await phase4Service.listTasks(req.auth!, { includeArchived });
      res.json({ tasks });
    }),
  );

  router.post(
    "/tasks",
    authenticate,
    asyncRoute(async (req, res) => {
      const task = await phase4Service.createTask(req.auth!, req.body ?? {});
      res.status(201).json({ task });
    }),
  );

  router.patch(
    "/tasks/:id/status",
    authenticate,
    asyncRoute(async (req, res) => {
      const result = await phase4Service.transitionTaskStatus(
        req.auth!,
        String(req.params.id),
        req.body?.status,
        req.body?.progressPercent,
      );
      res.json(result);
    }),
  );

  router.get(
    "/tasks/:id/time-entries",
    authenticate,
    asyncRoute(async (req, res) => {
      const entries = await phase4Service.listTimeEntries(req.auth!, String(req.params.id));
      res.json({ entries });
    }),
  );

  router.post(
    "/tasks/:id/time-entries",
    authenticate,
    asyncRoute(async (req, res) => {
      const entry = await phase4Service.logTimeEntry(
        req.auth!,
        String(req.params.id),
        req.body ?? {},
      );
      res.status(201).json({ entry });
    }),
  );

  return router;
}
