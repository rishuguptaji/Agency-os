import { Router, type NextFunction, type Request, type Response } from "express";
import { requireAuth } from "../middleware/authMiddleware.ts";
import type { AuthService } from "../services/authService.ts";
import type { Phase5Service } from "../services/phase5Service.ts";

function asyncRoute(
  fn: (req: Request, res: Response, next: NextFunction) => Promise<void>,
) {
  return (req: Request, res: Response, next: NextFunction): void => {
    fn(req, res, next).catch(next);
  };
}

export function createPhase5Router(
  authService: AuthService,
  phase5Service: Phase5Service,
): Router {
  const router = Router();
  const authenticate = requireAuth(authService);

  router.get(
    "/employees",
    authenticate,
    asyncRoute(async (req, res) => {
      const employees = await phase5Service.listEmployees(req.auth!);
      res.json({ employees });
    }),
  );

  router.post(
    "/employees",
    authenticate,
    asyncRoute(async (req, res) => {
      const employee = await phase5Service.createEmployee(req.auth!, req.body ?? {});
      res.status(201).json({ employee });
    }),
  );

  router.patch(
    "/employees/:id",
    authenticate,
    asyncRoute(async (req, res) => {
      const employee = await phase5Service.updateEmployee(
        req.auth!,
        String(req.params.id),
        req.body ?? {},
      );
      res.json({ employee });
    }),
  );

  router.post(
    "/attendance/check-in",
    authenticate,
    asyncRoute(async (req, res) => {
      const attendance = await phase5Service.checkIn(req.auth!, req.body ?? {});
      res.status(201).json({ attendance });
    }),
  );

  router.post(
    "/attendance/check-out",
    authenticate,
    asyncRoute(async (req, res) => {
      const attendance = await phase5Service.checkOut(req.auth!, req.body ?? {});
      res.json({ attendance });
    }),
  );

  router.get(
    "/attendance/report",
    authenticate,
    asyncRoute(async (req, res) => {
      const month = String(req.query.month ?? "");
      const userId = typeof req.query.userId === "string" ? req.query.userId : undefined;
      const report = await phase5Service.getMonthlyReport(req.auth!, month, userId);
      res.json({ report });
    }),
  );

  router.get(
    "/leave-requests",
    authenticate,
    asyncRoute(async (req, res) => {
      const leaveRequests = await phase5Service.listLeaveRequests(req.auth!);
      res.json({ leaveRequests });
    }),
  );

  router.post(
    "/leave-requests",
    authenticate,
    asyncRoute(async (req, res) => {
      const leaveRequest = await phase5Service.submitLeaveRequest(req.auth!, req.body ?? {});
      res.status(201).json({ leaveRequest });
    }),
  );

  router.post(
    "/leave-requests/:id/decision",
    authenticate,
    asyncRoute(async (req, res) => {
      const leaveRequest = await phase5Service.decideLeaveRequest(
        req.auth!,
        String(req.params.id),
        req.body?.decision,
        req.body?.reviewNote,
      );
      res.json({ leaveRequest });
    }),
  );

  router.get(
    "/calendar-events",
    authenticate,
    asyncRoute(async (req, res) => {
      const events = await phase5Service.listCalendarEvents(req.auth!);
      res.json({ events });
    }),
  );

  router.post(
    "/calendar-events",
    authenticate,
    asyncRoute(async (req, res) => {
      const event = await phase5Service.createCalendarEvent(req.auth!, req.body ?? {});
      res.status(201).json({ event });
    }),
  );

  return router;
}
