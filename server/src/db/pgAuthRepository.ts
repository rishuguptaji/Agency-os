import type { Pool, PoolClient } from "pg";
import type {
  AuditEntryInput,
  AuthRepository,
  StoredUserRecord,
} from "../services/authService.ts";
import type { OwnershipContext, PermissionCode, RoleCode } from "../types/auth.ts";

interface UserRow {
  id: string;
  firebase_uid: string | null;
  email: string;
  full_name: string;
  preferred_locale: "en" | "hi";
  status: "invited" | "active" | "suspended";
  archived_at: Date | string | null;
}

function mapUserRow(row: UserRow): StoredUserRecord {
  return {
    id: row.id,
    firebaseUid: row.firebase_uid,
    email: row.email,
    fullName: row.full_name,
    preferredLocale: row.preferred_locale === "hi" ? "hi" : "en",
    status: row.status,
    archivedAt: row.archived_at ? new Date(row.archived_at).toISOString() : null,
  };
}

export class PgAuthRepository implements AuthRepository {
  private readonly pool: Pool;

  constructor(pool: Pool) {
    this.pool = pool;
  }

  async findUserByFirebaseUid(firebaseUid: string): Promise<StoredUserRecord | null> {
    const result = await this.pool.query<UserRow>(
      `SELECT id, firebase_uid, email, full_name, preferred_locale, status, archived_at
       FROM users
       WHERE firebase_uid = $1
       LIMIT 1`,
      [firebaseUid],
    );
    return result.rows[0] ? mapUserRow(result.rows[0]) : null;
  }

  async findUserByEmail(emailLower: string): Promise<StoredUserRecord | null> {
    const result = await this.pool.query<UserRow>(
      `SELECT id, firebase_uid, email, full_name, preferred_locale, status, archived_at
       FROM users
       WHERE LOWER(email) = LOWER($1)
       LIMIT 1`,
      [emailLower],
    );
    return result.rows[0] ? mapUserRow(result.rows[0]) : null;
  }

  async countActiveOwners(): Promise<number> {
    const result = await this.pool.query<{ count: string }>(
      `SELECT COUNT(*)::text AS count
       FROM user_roles ur
       JOIN roles r ON r.id = ur.role_id
       JOIN users u ON u.id = ur.user_id
       WHERE r.code = 'owner'
         AND u.archived_at IS NULL
         AND u.status <> 'suspended'`,
    );
    return Number(result.rows[0]?.count ?? "0");
  }

  async ensureInitialOwnerUser(
    emailLower: string,
    firebaseUid: string | null,
  ): Promise<StoredUserRecord> {
    const client: PoolClient = await this.pool.connect();
    try {
      await client.query("BEGIN");

      const status = firebaseUid ? "active" : "invited";
      const userResult = await client.query<UserRow>(
        `INSERT INTO users (firebase_uid, email, full_name, status)
         VALUES ($1, $2, $3, $4)
         ON CONFLICT (email) DO UPDATE
           SET firebase_uid = COALESCE(users.firebase_uid, EXCLUDED.firebase_uid),
               status = CASE
                 WHEN users.status = 'invited' AND EXCLUDED.firebase_uid IS NOT NULL THEN 'active'
                 ELSE users.status
               END,
               updated_at = NOW()
         RETURNING id, firebase_uid, email, full_name, preferred_locale, status, archived_at`,
        [firebaseUid, emailLower, "Agency Owner", status],
      );

      const userRow = userResult.rows[0];
      if (!userRow) {
        throw new Error("Failed to bootstrap initial owner user.");
      }

      const roleResult = await client.query<{ id: string }>(
        `SELECT id FROM roles WHERE code = 'owner' LIMIT 1`,
      );
      const ownerRoleId = roleResult.rows[0]?.id;
      if (!ownerRoleId) {
        throw new Error("Owner role missing. Run 002_seed_roles_permissions.sql first.");
      }

      await client.query(
        `INSERT INTO user_roles (user_id, role_id, assigned_by_user_id)
         VALUES ($1, $2, $1)
         ON CONFLICT (user_id, role_id) DO NOTHING`,
        [userRow.id, ownerRoleId],
      );

      await client.query("COMMIT");
      return mapUserRow(userRow);
    } catch (error) {
      await client.query("ROLLBACK");
      throw error;
    } finally {
      client.release();
    }
  }

  async bindFirebaseUidAndActivate(
    userId: string,
    firebaseUid: string,
  ): Promise<StoredUserRecord> {
    const result = await this.pool.query<UserRow>(
      `UPDATE users
       SET firebase_uid = $2,
           status = 'active',
           last_login_at = NOW(),
           updated_at = NOW()
       WHERE id = $1
         AND archived_at IS NULL
         AND status <> 'suspended'
         AND (firebase_uid IS NULL OR firebase_uid = $2)
       RETURNING id, firebase_uid, email, full_name, preferred_locale, status, archived_at`,
      [userId, firebaseUid],
    );
    const updated = result.rows[0];
    if (!updated) {
      throw new Error("Unable to bind identity to user account.");
    }
    return mapUserRow(updated);
  }

  async touchLastLogin(userId: string): Promise<void> {
    await this.pool.query(
      `UPDATE users SET last_login_at = NOW(), updated_at = NOW() WHERE id = $1`,
      [userId],
    );
  }

  async getUserRolesAndPermissions(userId: string): Promise<{
    roles: RoleCode[];
    permissions: PermissionCode[];
  }> {
    const rolesResult = await this.pool.query<{ code: RoleCode }>(
      `SELECT r.code
       FROM user_roles ur
       JOIN roles r ON r.id = ur.role_id
       WHERE ur.user_id = $1`,
      [userId],
    );

    const permsResult = await this.pool.query<{ code: PermissionCode }>(
      `SELECT DISTINCT p.code
       FROM user_roles ur
       JOIN role_permissions rp ON rp.role_id = ur.role_id
       JOIN permissions p ON p.id = rp.permission_id
       WHERE ur.user_id = $1`,
      [userId],
    );

    return {
      roles: rolesResult.rows.map((r) => r.code),
      permissions: permsResult.rows.map((p) => p.code),
    };
  }

  async getOwnershipContext(userId: string): Promise<OwnershipContext> {
    const [employeeRes, clientRes] = await Promise.all([
      this.pool.query<{ id: string }>(
        `SELECT id FROM employees WHERE user_id = $1 AND archived_at IS NULL LIMIT 1`,
        [userId],
      ),
      this.pool.query<{ client_id: string }>(
        `SELECT client_id FROM client_users WHERE user_id = $1 LIMIT 1`,
        [userId],
      ),
    ]);

    const employeeId = employeeRes.rows[0]?.id ?? null;
    const clientId = clientRes.rows[0]?.client_id ?? null;

    if (!employeeId) {
      return {
        employeeId: null,
        clientId,
        managedProjectIds: new Set(),
        assignedProjectIds: new Set(),
        ledTeamMemberEmployeeIds: new Set(),
      };
    }

    const [managedRes, assignedRes, teamRes] = await Promise.all([
      this.pool.query<{ id: string }>(
        `SELECT id FROM projects WHERE manager_employee_id = $1 AND archived_at IS NULL`,
        [employeeId],
      ),
      this.pool.query<{ project_id: string }>(
        `SELECT project_id FROM project_members WHERE employee_id = $1`,
        [employeeId],
      ),
      this.pool.query<{ employee_id: string }>(
        `SELECT DISTINCT tm.employee_id
         FROM teams t
         JOIN team_members tm ON tm.team_id = t.id
         WHERE t.leader_employee_id = $1
           AND t.archived_at IS NULL`,
        [employeeId],
      ),
    ]);

    return {
      employeeId,
      clientId,
      managedProjectIds: new Set(managedRes.rows.map((r) => r.id)),
      assignedProjectIds: new Set(assignedRes.rows.map((r) => r.project_id)),
      ledTeamMemberEmployeeIds: new Set(teamRes.rows.map((r) => r.employee_id)),
    };
  }

  async writeAuditLog(entry: AuditEntryInput): Promise<void> {
    await this.pool.query(
      `INSERT INTO audit_logs (
         actor_user_id, action, entity_type, entity_id, ip_address, user_agent, after_json
       )
       VALUES ($1, $2, $3, $4, $5, $6, $7::jsonb)`,
      [
        entry.actorUserId,
        entry.action,
        entry.entityType,
        entry.entityId ?? null,
        entry.ipAddress ?? null,
        entry.userAgent ?? null,
        entry.afterJson ? JSON.stringify(entry.afterJson) : null,
      ],
    );
  }
}
