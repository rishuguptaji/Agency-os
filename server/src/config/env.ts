import { z } from "zod";

const envSchema = z.object({
  PORT: z.coerce.number().int().min(1).max(65535).default(8080),
  NODE_ENV: z.enum(["development", "test", "production"]).default("production"),
  DATABASE_URL: z.string().trim().default(""),
  CORS_ALLOWED_ORIGINS: z.string().trim().default(""),
  INITIAL_OWNER_EMAIL: z.string().trim().email().optional().or(z.literal("")),
  INITIAL_OWNER_FIREBASE_UID: z.string().trim().optional().or(z.literal("")),
  FIREBASE_PROJECT_ID: z.string().trim().optional().or(z.literal("")),
  GCS_BUCKET_NAME: z.string().trim().optional().or(z.literal("")),
  SMTP_HOST: z.string().trim().optional().or(z.literal("")),
  FCM_SERVER_KEY: z.string().trim().optional().or(z.literal("")),
  RATE_LIMIT_WINDOW_MS: z.coerce.number().int().positive().default(60_000),
  RATE_LIMIT_MAX_REQUESTS: z.coerce.number().int().positive().default(120),
  AUTH_RATE_LIMIT_MAX_REQUESTS: z.coerce.number().int().positive().default(25),
});

export interface ServerConfig {
  port: number;
  nodeEnv: "development" | "test" | "production";
  databaseUrl: string;
  corsAllowedOrigins: string[];
  initialOwnerEmail: string | null;
  initialOwnerFirebaseUid: string | null;
  firebaseProjectId: string | null;
  gcsBucketName: string | null;
  smtpHost: string | null;
  fcmServerKey: string | null;
  rateLimitWindowMs: number;
  rateLimitMaxRequests: number;
  authRateLimitMaxRequests: number;
}

export function loadConfig(rawEnv: NodeJS.ProcessEnv = process.env): ServerConfig {
  const parsed = envSchema.parse(rawEnv);
  const origins = parsed.CORS_ALLOWED_ORIGINS
    ? parsed.CORS_ALLOWED_ORIGINS.split(",").map((o) => o.trim()).filter(Boolean)
    : [];

  return {
    port: parsed.PORT,
    nodeEnv: parsed.NODE_ENV,
    databaseUrl: parsed.DATABASE_URL,
    corsAllowedOrigins: origins,
    initialOwnerEmail: parsed.INITIAL_OWNER_EMAIL ? parsed.INITIAL_OWNER_EMAIL.toLowerCase() : null,
    initialOwnerFirebaseUid: parsed.INITIAL_OWNER_FIREBASE_UID || null,
    firebaseProjectId: parsed.FIREBASE_PROJECT_ID || null,
    gcsBucketName: parsed.GCS_BUCKET_NAME || null,
    smtpHost: parsed.SMTP_HOST || null,
    fcmServerKey: parsed.FCM_SERVER_KEY || null,
    rateLimitWindowMs: parsed.RATE_LIMIT_WINDOW_MS,
    rateLimitMaxRequests: parsed.RATE_LIMIT_MAX_REQUESTS,
    authRateLimitMaxRequests: parsed.AUTH_RATE_LIMIT_MAX_REQUESTS,
  };
}
