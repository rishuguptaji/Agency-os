# AgencyOS Phase 0 — RBAC & Ownership Middleware Specification

Every endpoint under `/api/v1` executes this exact guard chain on the Node.js / Express server:

1. **Security headers & rate limiting**: `helmet`, strict CORS allowlist, per-IP + per-user rate limits, CSRF protection where session cookies are used, Zod/Valibot input validation, parameterised SQL (`$1, $2...`).
2. **`requireAuth`**: Verify Firebase ID token via Firebase Admin SDK. Look up `users` row by `firebase_uid` (or bind first-time login strictly when `email` matches an active `invited` row or server env `INITIAL_OWNER_EMAIL` / `INITIAL_OWNER_FIREBASE_UID`). Reject `suspended` or unknown accounts with `403`.
3. **`requirePermission(permissionCode)`**: Query PostgreSQL (`user_roles -> role_permissions -> permissions`) — never trust roles in client payloads or custom claims alone.
4. **Ownership predicate in SQL**: Every query injects the caller's scope directly into the `WHERE` clause:
   - `owner`: full agency scope (`TRUE`).
   - `administrator`: full operational scope, blocked on `users.manage_owners`, `settings.security`, and `settings.finance`.
   - `project_manager`: `projects.manager_employee_id = $callerEmployeeId` for write/manage operations; read access limited to managed or assigned projects.
   - `team_leader`: `tasks` and workload restricted to employees in `team_members` where `teams.leader_employee_id = $callerEmployeeId`.
   - `employee`: `assigned_employee_id = $callerEmployeeId` (leads), `account_owner_employee_id = $callerEmployeeId` (clients), `project_members.employee_id = $callerEmployeeId` (projects), `assignee_employee_id = $callerEmployeeId` (tasks), own HR records.
   - `accountant`: full access to `invoices`, `payments`, `refunds`, `credit_notes`, `expenses`, `settings.finance`, financial reports; `clients` select omits `internal_notes`; read-only on `projects`.
   - `client`: `client_id = $callerClientId` ONLY, `client_visible = TRUE` on milestones/deliverables/tasks/documents/attachments, never selects `internal_notes`, `hourly_cost_paise`, or employee tables.

## First Owner Bootstrap (No Public Sign-Up)

Set on the Express server environment only (never in client code):

```env
DATABASE_URL=postgres://...
INITIAL_OWNER_EMAIL=owner@your-agency.com
INITIAL_OWNER_FIREBASE_UID=
GCS_BUCKET_NAME=agencyos-private-files
CORS_ALLOWED_ORIGINS=https://app.your-agency.com
```

On server startup (inside a transaction), if `users` has zero `owner` assignments and `INITIAL_OWNER_EMAIL` is set, upsert the single `owner` user as `invited`/`active` and attach the `owner` role. All subsequent accounts must be invited by Owner/Admin.

## Health Check Contract (`GET /api/v1/health`)

The Phase 0 Android client checks this public endpoint:

```json
{
  "status": "ok",
  "service": "agencyos-api",
  "version": "1.0.0",
  "database": "connected"
}
```
