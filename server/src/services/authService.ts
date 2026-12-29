import { ForbiddenError, UnauthorizedError } from "../errors/httpErrors.ts";
import type {
  AuthenticatedUser,
  OwnershipContext,
  PermissionCode,
  RoleCode,
  VerifiedIdentity,
} from "../types/auth.ts";

export interface StoredUserRecord {
  id: string;
  firebaseUid: string | null;
  email: string;
  fullName: string;
  preferredLocale: "en" | "hi";
  status: "invited" | "active" | "suspended";
  archivedAt: string | null;
}

export interface AuditEntryInput {
  actorUserId: string | null;
  action: string;
  entityType: string;
  entityId?: string | null;
  ipAddress?: string | null;
  userAgent?: string | null;
  afterJson?: Record<string, unknown> | null;
}

export interface TokenVerifier {
  verifyBearerToken(idToken: string): Promise<VerifiedIdentity>;
}

export interface AuthRepository {
  findUserByFirebaseUid(firebaseUid: string): Promise<StoredUserRecord | null>;
  findUserByEmail(emailLower: string): Promise<StoredUserRecord | null>;
  countActiveOwners(): Promise<number>;
  ensureInitialOwnerUser(emailLower: string, firebaseUid: string | null): Promise<StoredUserRecord>;
  bindFirebaseUidAndActivate(userId: string, firebaseUid: string): Promise<StoredUserRecord>;
  touchLastLogin(userId: string): Promise<void>;
  getUserRolesAndPermissions(userId: string): Promise<{
    roles: RoleCode[];
    permissions: PermissionCode[];
  }>;
  getOwnershipContext(userId: string): Promise<OwnershipContext>;
  writeAuditLog(entry: AuditEntryInput): Promise<void>;
}

export interface AuthServiceOptions {
  initialOwnerEmail: string | null;
  initialOwnerFirebaseUid: string | null;
}

export interface RequestMeta {
  ipAddress?: string | null;
  userAgent?: string | null;
}

export class AuthService {
  private readonly verifier: TokenVerifier;
  private readonly repo: AuthRepository;
  private readonly options: AuthServiceOptions;

  constructor(
    verifier: TokenVerifier,
    repo: AuthRepository,
    options: AuthServiceOptions,
  ) {
    this.verifier = verifier;
    this.repo = repo;
    this.options = {
      initialOwnerEmail: options.initialOwnerEmail
        ? options.initialOwnerEmail.trim().toLowerCase()
        : null,
      initialOwnerFirebaseUid: options.initialOwnerFirebaseUid?.trim() || null,
    };
  }

  async bootstrapInitialOwner(): Promise<boolean> {
    if (!this.options.initialOwnerEmail) {
      return false;
    }
    const existingOwners = await this.repo.countActiveOwners();
    if (existingOwners > 0) {
      return false;
    }
    const owner = await this.repo.ensureInitialOwnerUser(
      this.options.initialOwnerEmail,
      this.options.initialOwnerFirebaseUid,
    );
    await this.repo.writeAuditLog({
      actorUserId: owner.id,
      action: "bootstrap.initial_owner",
      entityType: "users",
      entityId: owner.id,
      afterJson: { email: owner.email, role: "owner" },
    });
    return true;
  }

  async authenticateToken(
    idToken: string,
    meta: RequestMeta = {},
  ): Promise<AuthenticatedUser> {
    if (!idToken || idToken.trim().length < 10) {
      throw new UnauthorizedError("INVALID_TOKEN", "Missing or malformed bearer token.");
    }

    const identity = await this.verifier.verifyBearerToken(idToken);
    if (!identity.uid) {
      throw new UnauthorizedError("INVALID_TOKEN", "Verified token is missing user ID.");
    }

    let user = await this.repo.findUserByFirebaseUid(identity.uid);

    if (!user) {
      user = await this.resolveUnboundAccount(identity, meta);
    }

    if (user.archivedAt !== null) {
      throw new ForbiddenError("ACCOUNT_ARCHIVED", "This account has been archived.");
    }

    if (user.status === "suspended") {
      throw new ForbiddenError("ACCOUNT_SUSPENDED", "This account has been suspended.");
    }

    if (user.status === "invited") {
      // Bound UID already matched an invited row; require verified email before activation.
      if (!identity.emailVerified) {
        throw new ForbiddenError(
          "EMAIL_NOT_VERIFIED",
          "Please verify your email address before signing in.",
        );
      }
      user = await this.repo.bindFirebaseUidAndActivate(user.id, identity.uid);
      await this.repo.writeAuditLog({
        actorUserId: user.id,
        action: "auth.invite_activated",
        entityType: "users",
        entityId: user.id,
        ipAddress: meta.ipAddress ?? null,
        userAgent: meta.userAgent ?? null,
        afterJson: { status: "active" },
      });
    }

    const [{ roles, permissions }, ownership] = await Promise.all([
      this.repo.getUserRolesAndPermissions(user.id),
      this.repo.getOwnershipContext(user.id),
    ]);

    if (roles.length === 0) {
      throw new ForbiddenError("NO_ROLE_ASSIGNED", "No agency role is assigned to this account.");
    }

    await this.repo.touchLastLogin(user.id);

    return {
      userId: user.id,
      firebaseUid: identity.uid,
      email: user.email,
      fullName: user.fullName,
      preferredLocale: user.preferredLocale,
      status: "active",
      roles: new Set(roles),
      permissions: new Set(permissions),
      ownership,
    };
  }

  private async resolveUnboundAccount(
    identity: VerifiedIdentity,
    meta: RequestMeta,
  ): Promise<StoredUserRecord> {
    const normalizedEmail = identity.email?.trim().toLowerCase() ?? null;
    if (!normalizedEmail) {
      throw new ForbiddenError("NO_PUBLIC_SIGNUP", "Access is invite-only.");
    }
    if (!identity.emailVerified) {
      throw new ForbiddenError(
        "EMAIL_NOT_VERIFIED",
        "Verify your email address before accepting an invitation.",
      );
    }

    // Check if this is the configured first Owner before checking invited rows.
    const matchesInitialOwner =
      this.options.initialOwnerEmail !== null &&
      normalizedEmail === this.options.initialOwnerEmail;

    if (matchesInitialOwner) {
      if (
        this.options.initialOwnerFirebaseUid &&
        this.options.initialOwnerFirebaseUid !== identity.uid
      ) {
        throw new ForbiddenError(
          "OWNER_UID_MISMATCH",
          "Token identity does not match the configured initial owner.",
        );
      }
      const ownerCount = await this.repo.countActiveOwners();
      if (ownerCount === 0) {
        const bootstrapped = await this.repo.ensureInitialOwnerUser(
          normalizedEmail,
          identity.uid,
        );
        await this.repo.writeAuditLog({
          actorUserId: bootstrapped.id,
          action: "auth.initial_owner_claimed",
          entityType: "users",
          entityId: bootstrapped.id,
          ipAddress: meta.ipAddress ?? null,
          userAgent: meta.userAgent ?? null,
          afterJson: { email: normalizedEmail, role: "owner" },
        });
        return bootstrapped;
      }
    }

    const invited = await this.repo.findUserByEmail(normalizedEmail);
    if (!invited || invited.archivedAt !== null) {
      throw new ForbiddenError(
        "NO_PUBLIC_SIGNUP",
        "No active invitation exists for this account.",
      );
    }
    if (invited.status === "suspended") {
      throw new ForbiddenError("ACCOUNT_SUSPENDED", "This account has been suspended.");
    }
    if (invited.firebaseUid && invited.firebaseUid !== identity.uid) {
      throw new ForbiddenError(
        "IDENTITY_MISMATCH",
        "This email is already linked to a different login identity.",
      );
    }

    const activated = await this.repo.bindFirebaseUidAndActivate(invited.id, identity.uid);
    await this.repo.writeAuditLog({
      actorUserId: activated.id,
      action: "auth.invite_activated",
      entityType: "users",
      entityId: activated.id,
      ipAddress: meta.ipAddress ?? null,
      userAgent: meta.userAgent ?? null,
      afterJson: { email: activated.email, status: "active" },
    });
    return activated;
  }

  async recordDeniedAccess(
    auth: AuthenticatedUser | undefined,
    action: string,
    entityType: string,
    entityId: string | null,
    meta: RequestMeta = {},
    reason?: string,
  ): Promise<void> {
    try {
      await this.repo.writeAuditLog({
        actorUserId: auth?.userId ?? null,
        action: `authz.denied:${action}`,
        entityType,
        entityId,
        ipAddress: meta.ipAddress ?? null,
        userAgent: meta.userAgent ?? null,
        afterJson: reason ? { reason } : null,
      });
    } catch {
      // Never swallow an auth denial or crash the error response if audit logging fails transiently.
    }
  }
}
