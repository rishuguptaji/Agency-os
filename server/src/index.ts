import express, { type Express } from "express";
import { Pool } from "pg";
import { FirebaseTokenVerifier } from "./auth/firebaseVerifier.ts";
import { loadConfig, type ServerConfig } from "./config/env.ts";
import { PgAuthRepository } from "./db/pgAuthRepository.ts";
import {
  requireAuth,
  requireOwnership,
  requirePermission,
} from "./middleware/authMiddleware.ts";
import {
  attachRequestId,
  createApiRateLimiter,
  createAuthRateLimiter,
  createCorsMiddleware,
  createSecurityHeaders,
  csrfProtection,
  errorHandler,
} from "./middleware/securityMiddleware.ts";
import { AuthService } from "./services/authService.ts";
import { Phase1Service } from "./services/phase1Service.ts";
import { createPhase1Router } from "./routes/phase1Routes.ts";
import { Phase2Service } from "./services/phase2Service.ts";
import { createPhase2Router } from "./routes/phase2Routes.ts";
import { Phase3Service } from "./services/phase3Service.ts";
import { createPhase3Router } from "./routes/phase3Routes.ts";
import { Phase4Service } from "./services/phase4Service.ts";
import { createPhase4Router } from "./routes/phase4Routes.ts";
import { Phase5Service } from "./services/phase5Service.ts";
import { createPhase5Router } from "./routes/phase5Routes.ts";
import { Phase7Service } from "./services/phase7Service.ts";
import { createPhase7Router } from "./routes/phase7Routes.ts";
import { Phase9Service } from "./services/phase9Service.ts";
import { createPhase9Router } from "./routes/phase9Routes.ts";

export interface AppDependencies {
  config: ServerConfig;
  pool: Pool | null;
  authService: AuthService;
  phase1Service?: Phase1Service;
  phase2Service?: Phase2Service;
  phase3Service?: Phase3Service;
  phase4Service?: Phase4Service;
  phase5Service?: Phase5Service;
  phase7Service?: Phase7Service;
  phase9Service?: Phase9Service;
}

export function createApp(deps: AppDependencies): Express {
  const app = express();
  app.disable("x-powered-by");
  app.set("trust proxy", 1);

  app.use(attachRequestId());
  app.use(createSecurityHeaders());
  app.use(createCorsMiddleware(deps.config));
  app.use(express.json({ limit: "1mb" }));
  app.use(csrfProtection(deps.config));
  app.use("/api/v1", createApiRateLimiter(deps.config));

  const authRateLimiter = createAuthRateLimiter(deps.config);
  const authenticate = requireAuth(deps.authService);

  // Public health check matching Android Phase 0 contract
  app.get("/api/v1/health", async (_req, res) => {
    let dbStatus = "not_configured";
    if (deps.pool) {
      try {
        await deps.pool.query("SELECT 1");
        dbStatus = "connected";
      } catch {
        dbStatus = "error";
      }
    }
    res.status(dbStatus === "error" ? 503 : 200).json({
      status: dbStatus === "error" ? "degraded" : "ok",
      service: "agencyos-api",
      version: "1.0.0",
      database: dbStatus,
    });
  });

  // Returns the caller's authoritative PostgreSQL identity, roles, permissions, and scope summary
  app.get("/api/v1/auth/me", authRateLimiter, authenticate, (req, res) => {
    const auth = req.auth!;
    res.json({
      user: {
        id: auth.userId,
        email: auth.email,
        fullName: auth.fullName,
        preferredLocale: auth.preferredLocale,
        roles: Array.from(auth.roles),
        permissions: Array.from(auth.permissions),
        employeeId: auth.ownership.employeeId,
        clientId: auth.ownership.clientId,
      },
    });
  });

  // Example guarded security endpoint demonstrating Owner-only enforcement
  app.get(
    "/api/v1/security/status",
    authRateLimiter,
    authenticate,
    requirePermission(deps.authService, "settings.security"),
    (_req, res) => {
      res.json({
        firebaseConfigured: Boolean(
          process.env.GOOGLE_APPLICATION_CREDENTIALS ||
            process.env.FIREBASE_AUTH_EMULATOR_HOST ||
            deps.config.firebaseProjectId,
        ),
        databaseConfigured: Boolean(deps.pool),
        cloudStorageConfigured: Boolean(deps.config.gcsBucketName),
        ownerBootstrapConfigured: Boolean(deps.config.initialOwnerEmail),
      });
    },
  );

  if (deps.phase1Service) {
    app.use("/api/v1", authRateLimiter, createPhase1Router(deps.authService, deps.phase1Service));
  }

  if (deps.phase2Service) {
    app.use("/api/v1", authRateLimiter, createPhase2Router(deps.authService, deps.phase2Service));
  }

  if (deps.phase3Service) {
    app.use("/api/v1", authRateLimiter, createPhase3Router(deps.authService, deps.phase3Service));
  }

  if (deps.phase4Service) {
    app.use("/api/v1", authRateLimiter, createPhase4Router(deps.authService, deps.phase4Service));
  }

  if (deps.phase5Service) {
    app.use("/api/v1", authRateLimiter, createPhase5Router(deps.authService, deps.phase5Service));
  }

  if (deps.phase7Service) {
    app.use("/api/v1", authRateLimiter, createPhase7Router(deps.authService, deps.phase7Service));
  }

  if (deps.phase9Service) {
    app.use("/api/v1", authRateLimiter, createPhase9Router(deps.authService, deps.phase9Service));
  }

  app.use(errorHandler());
  return app;
}

export {
  AuthService,
  Phase1Service,
  createPhase1Router,
  Phase2Service,
  createPhase2Router,
  Phase3Service,
  createPhase3Router,
  Phase4Service,
  createPhase4Router,
  Phase5Service,
  createPhase5Router,
  Phase7Service,
  createPhase7Router,
  Phase9Service,
  createPhase9Router,
  PgAuthRepository,
  FirebaseTokenVerifier,
  requireAuth,
  requirePermission,
  requireOwnership,
  loadConfig,
};

// Direct CLI entrypoint when running `node dist/index.js`
const isEntrypoint =
  process.argv[1] && import.meta.url.endsWith(process.argv[1].replace(/\\/g, "/"));

if (isEntrypoint) {
  const config = loadConfig();
  if (!config.databaseUrl) {
    throw new Error("DATABASE_URL is required to start AgencyOS API server.");
  }
  const pool = new Pool({
    connectionString: config.databaseUrl,
    ssl: config.nodeEnv === "production" ? { rejectUnauthorized: true } : false,
  });
  const repo = new PgAuthRepository(pool);
  const verifier = new FirebaseTokenVerifier(config.firebaseProjectId);
  const authService = new AuthService(verifier, repo, {
    initialOwnerEmail: config.initialOwnerEmail,
    initialOwnerFirebaseUid: config.initialOwnerFirebaseUid,
  });

  authService
    .bootstrapInitialOwner()
    .then((created) => {
      if (created) {
        console.log("Initial Owner account bootstrapped from environment configuration.");
      }
      const app = createApp({ config, pool, authService });
      app.listen(config.port, () => {
        console.log(`AgencyOS API listening on port ${config.port}`);
      });
    })
    .catch((err) => {
      console.error("Failed to start AgencyOS API:", err instanceof Error ? err.message : err);
      process.exit(1);
    });
}
