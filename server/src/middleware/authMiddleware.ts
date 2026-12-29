import type { NextFunction, Request, RequestHandler, Response } from "express";
import {
  ForbiddenError,
  NotFoundError,
  UnauthorizedError,
} from "../errors/httpErrors.ts";
import type { AuthService, RequestMeta } from "../services/authService.ts";
import {
  evaluateResourceAccess,
  hasPermission,
} from "../services/ownershipService.ts";
import type {
  AuthenticatedUser,
  PermissionCode,
  ResourceOwnershipTarget,
} from "../types/auth.ts";

function extractBearerToken(req: Request): string | null {
  const header = req.headers.authorization;
  if (!header || typeof header !== "string") {
    return null;
  }
  const parts = header.trim().split(/\s+/);
  if (parts.length !== 2 || parts[0]?.toLowerCase() !== "bearer") {
    return null;
  }
  return parts[1]?.trim() || null;
}

function getRequestMeta(req: Request): RequestMeta {
  const ua = req.headers["user-agent"];
  return {
    ipAddress: req.ip ?? null,
    userAgent: typeof ua === "string" ? ua.slice(0, 512) : null,
  };
}

/**
 * Verifies the Firebase ID token, checks invite-only/active status in PostgreSQL,
 * loads authoritative roles/permissions/ownership scope, and attaches req.auth.
 */
export function requireAuth(authService: AuthService): RequestHandler {
  return async (req: Request, _res: Response, next: NextFunction): Promise<void> => {
    try {
      const token = extractBearerToken(req);
      if (!token) {
        throw new UnauthorizedError(
          "MISSING_BEARER_TOKEN",
          "Authorization Bearer token is required.",
        );
      }
      req.auth = await authService.authenticateToken(token, getRequestMeta(req));
      next();
    } catch (error) {
      next(error);
    }
  };
}

/**
 * Enforces that req.auth holds ALL requested permissions in PostgreSQL
 * (with hard guardrails blocking non-owners from Owner/security/finance actions).
 */
export function requirePermission(
  authService: AuthService,
  ...required: PermissionCode[]
): RequestHandler {
  return async (req: Request, _res: Response, next: NextFunction): Promise<void> => {
    try {
      const auth = req.auth;
      if (!auth) {
        throw new UnauthorizedError();
      }
      for (const perm of required) {
        const decision = hasPermission(auth, perm);
        if (!decision.allowed) {
          await authService.recordDeniedAccess(
            auth,
            perm,
            "permission",
            null,
            getRequestMeta(req),
            decision.reason,
          );
          throw new ForbiddenError("PERMISSION_DENIED", decision.reason);
        }
      }
      next();
    } catch (error) {
      next(error);
    }
  };
}

/**
 * Enforces that req.auth holds at least ONE of the specified permissions.
 */
export function requireAnyPermission(
  authService: AuthService,
  ...candidates: PermissionCode[]
): RequestHandler {
  return async (req: Request, _res: Response, next: NextFunction): Promise<void> => {
    try {
      const auth = req.auth;
      if (!auth) {
        throw new UnauthorizedError();
      }
      const allowed = candidates.some((perm) => hasPermission(auth, perm).allowed);
      if (!allowed) {
        await authService.recordDeniedAccess(
          auth,
          candidates.join("|"),
          "permission",
          null,
          getRequestMeta(req),
          "Caller lacks all required permissions.",
        );
        throw new ForbiddenError();
      }
      next();
    } catch (error) {
      next(error);
    }
  };
}

export interface OwnershipGuardOptions {
  authService: AuthService;
  loadTarget: (req: Request, auth: AuthenticatedUser) => Promise<ResourceOwnershipTarget | null>;
  /**
   * When true, unauthorized client requests receive 404 instead of 403
   * so record IDs belonging to other clients cannot be enumerated.
   */
  maskForbiddenAsNotFoundForClients?: boolean;
}

/**
 * Loads the target resource via a parameterised loader and enforces
 * server-side ownership rules before the route handler executes.
 */
export function requireOwnership(options: OwnershipGuardOptions): RequestHandler {
  return async (req: Request, _res: Response, next: NextFunction): Promise<void> => {
    try {
      const auth = req.auth;
      if (!auth) {
        throw new UnauthorizedError();
      }

      const target = await options.loadTarget(req, auth);
      if (!target) {
        throw new NotFoundError();
      }

      const decision = evaluateResourceAccess(auth, target);
      if (!decision.allowed) {
        await options.authService.recordDeniedAccess(
          auth,
          target.action,
          target.type,
          target.id ?? null,
          getRequestMeta(req),
          decision.reason,
        );

        const shouldMask =
          options.maskForbiddenAsNotFoundForClients === true &&
          auth.roles.has("client") &&
          !auth.roles.has("owner") &&
          !auth.roles.has("administrator");

        if (shouldMask) {
          throw new NotFoundError();
        }
        throw new ForbiddenError("OWNERSHIP_DENIED", decision.reason);
      }

      next();
    } catch (error) {
      next(error);
    }
  };
}

/**
 * Convenience guard allowing either the record's own user or a fallback permission.
 */
export function requireSelfOrPermission(
  authService: AuthService,
  getOwnerUserId: (req: Request) => string | null,
  fallbackPermission: PermissionCode,
): RequestHandler {
  return async (req: Request, _res: Response, next: NextFunction): Promise<void> => {
    try {
      const auth = req.auth;
      if (!auth) {
        throw new UnauthorizedError();
      }
      const ownerUserId = getOwnerUserId(req);
      if (ownerUserId && ownerUserId === auth.userId) {
        next();
        return;
      }
      const decision = hasPermission(auth, fallbackPermission);
      if (!decision.allowed) {
        await authService.recordDeniedAccess(
          auth,
          fallbackPermission,
          "user_profile",
          ownerUserId,
          getRequestMeta(req),
          decision.reason,
        );
        throw new ForbiddenError("FORBIDDEN", decision.reason);
      }
      next();
    } catch (error) {
      next(error);
    }
  };
}
