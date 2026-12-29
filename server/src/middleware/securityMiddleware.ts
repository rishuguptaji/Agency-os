import crypto from "node:crypto";
import cors from "cors";
import rateLimit from "express-rate-limit";
import helmet from "helmet";
import type { ErrorRequestHandler, NextFunction, Request, RequestHandler, Response } from "express";
import type { ServerConfig } from "../config/env.ts";
import { AppHttpError } from "../errors/httpErrors.ts";

export function attachRequestId(): RequestHandler {
  return (req: Request, res: Response, next: NextFunction): void => {
    const incoming = req.headers["x-request-id"];
    const requestId =
      typeof incoming === "string" && /^[a-zA-Z0-9_-]{8,64}$/.test(incoming)
        ? incoming
        : crypto.randomUUID();
    req.requestId = requestId;
    res.setHeader("x-request-id", requestId);
    next();
  };
}

export function createSecurityHeaders(): RequestHandler {
  return helmet({
    contentSecurityPolicy: {
      directives: {
        defaultSrc: ["'none'"],
        frameAncestors: ["'none'"],
      },
    },
    crossOriginResourcePolicy: { policy: "same-site" },
    referrerPolicy: { policy: "no-referrer" },
  });
}

export function createCorsMiddleware(config: ServerConfig): RequestHandler {
  const allowSet = new Set(config.corsAllowedOrigins);
  return cors({
    origin(origin, callback) {
      // Allow non-browser clients (Android app, curl) that omit Origin header.
      if (!origin) {
        callback(null, true);
        return;
      }
      if (allowSet.has(origin)) {
        callback(null, true);
        return;
      }
      callback(new AppHttpError(403, "CORS_DENIED", "Origin is not permitted."));
    },
    credentials: true,
    methods: ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"],
    allowedHeaders: ["Authorization", "Content-Type", "X-Requested-With", "X-Request-Id"],
    maxAge: 600,
  });
}

export function createApiRateLimiter(config: ServerConfig): RequestHandler {
  return rateLimit({
    windowMs: config.rateLimitWindowMs,
    max: config.rateLimitMaxRequests,
    standardHeaders: true,
    legacyHeaders: false,
    message: {
      error: {
        code: "RATE_LIMITED",
        message: "Too many requests. Please try again shortly.",
      },
    },
  });
}

export function createAuthRateLimiter(config: ServerConfig): RequestHandler {
  return rateLimit({
    windowMs: config.rateLimitWindowMs,
    max: config.authRateLimitMaxRequests,
    standardHeaders: true,
    legacyHeaders: false,
    message: {
      error: {
        code: "AUTH_RATE_LIMITED",
        message: "Too many authentication attempts. Please try again shortly.",
      },
    },
  });
}

/**
 * Verifies Origin / custom header on cookie-authenticated mutations to mitigate CSRF.
 * Safe no-op for pure Bearer-token API requests.
 */
export function csrfProtection(config: ServerConfig): RequestHandler {
  const allowSet = new Set(config.corsAllowedOrigins);
  const unsafeMethods = new Set(["POST", "PUT", "PATCH", "DELETE"]);

  return (req: Request, _res: Response, next: NextFunction): void => {
    if (!unsafeMethods.has(req.method.toUpperCase())) {
      next();
      return;
    }

    const usesCookies = typeof req.headers.cookie === "string" && req.headers.cookie.length > 0;
    const usesBearer =
      typeof req.headers.authorization === "string" &&
      req.headers.authorization.toLowerCase().startsWith("bearer ");

    if (!usesCookies || usesBearer) {
      next();
      return;
    }

    const origin = req.headers.origin;
    const requestedWith = req.headers["x-requested-with"];
    const hasTrustedOrigin = typeof origin === "string" && allowSet.has(origin);
    const hasCustomHeader = typeof requestedWith === "string" && requestedWith.length > 0;

    if (!hasTrustedOrigin && !hasCustomHeader) {
      next(new AppHttpError(403, "CSRF_BLOCKED", "Request origin verification failed."));
      return;
    }

    next();
  };
}

export function errorHandler(): ErrorRequestHandler {
  return (err: unknown, req: Request, res: Response, _next: NextFunction): void => {
    const requestId = req.requestId ?? "unknown";

    if (err instanceof AppHttpError) {
      res.status(err.statusCode).json({
        error: {
          code: err.code,
          message: err.message,
          requestId,
        },
      });
      return;
    }

    res.status(500).json({
      error: {
        code: "INTERNAL_ERROR",
        message: "An unexpected server error occurred.",
        requestId,
      },
    });
  };
}
