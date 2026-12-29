import { initializeApp, getApps, applicationDefault } from "firebase-admin/app";
import { getAuth, type Auth } from "firebase-admin/auth";
import { ServiceNotConfiguredError, UnauthorizedError } from "../errors/httpErrors.ts";
import type { TokenVerifier } from "../services/authService.ts";
import type { VerifiedIdentity } from "../types/auth.ts";

export class FirebaseTokenVerifier implements TokenVerifier {
  private readonly projectId: string | null;
  private authInstance: Auth | null = null;

  constructor(projectId: string | null) {
    this.projectId = projectId;
  }

  private getAuthClient(): Auth {
    if (this.authInstance) {
      return this.authInstance;
    }

    const hasCredentials =
      Boolean(process.env.GOOGLE_APPLICATION_CREDENTIALS) ||
      Boolean(process.env.FIREBASE_AUTH_EMULATOR_HOST) ||
      Boolean(this.projectId);

    if (!hasCredentials) {
      throw new ServiceNotConfiguredError("Firebase Authentication");
    }

    try {
      const app =
        getApps()[0] ??
        initializeApp(
          this.projectId
            ? { projectId: this.projectId, credential: applicationDefault() }
            : { credential: applicationDefault() },
        );
      this.authInstance = getAuth(app);
      return this.authInstance;
    } catch {
      throw new ServiceNotConfiguredError("Firebase Authentication");
    }
  }

  async verifyBearerToken(idToken: string): Promise<VerifiedIdentity> {
    const auth = this.getAuthClient();
    try {
      // checkRevoked = true ensures revoked or disabled Firebase accounts fail immediately.
      const decoded = await auth.verifyIdToken(idToken, true);
      return {
        uid: decoded.uid,
        email: decoded.email ?? null,
        emailVerified: Boolean(decoded.email_verified),
        displayName: typeof decoded.name === "string" ? decoded.name : null,
      };
    } catch (error) {
      const code =
        typeof error === "object" && error !== null && "code" in error
          ? String((error as { code?: unknown }).code)
          : "";
      if (code === "auth/id-token-revoked") {
        throw new UnauthorizedError("TOKEN_REVOKED", "Your session has been revoked.");
      }
      if (code === "auth/id-token-expired") {
        throw new UnauthorizedError("TOKEN_EXPIRED", "Your session has expired.");
      }
      if (code === "auth/user-disabled") {
        throw new UnauthorizedError("USER_DISABLED", "This sign-in account is disabled.");
      }
      throw new UnauthorizedError("INVALID_TOKEN", "Invalid authentication token.");
    }
  }
}
