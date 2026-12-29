package com.example.domain.model

import androidx.annotation.StringRes
import com.example.R

data class RoleSpec(
    val code: String,
    @StringRes val nameRes: Int,
    @StringRes val scopeRes: Int,
    @StringRes val denyRes: Int,
    val permissions: List<String>
)

/**
 * Mirrors docs/phase0/migrations/002_seed_roles_permissions.sql.
 * Reference RBAC specification only — never used as fake business records.
 */
object RoleCatalog {
    val allRoles: List<RoleSpec> = listOf(
        RoleSpec(
            code = "owner",
            nameRes = R.string.role_owner,
            scopeRes = R.string.role_owner_scope,
            denyRes = R.string.role_owner_deny,
            permissions = listOf(
                "users.manage_owners", "settings.security", "settings.finance", "settings.agency",
                "users.invite", "users.view", "audit_logs.view",
                "leads.read", "leads.write", "clients.read", "clients.read_limited", "clients.write",
                "projects.read", "projects.write", "projects.manage_members", "milestones.manage",
                "tasks.read", "tasks.write", "tasks.review",
                "employees.read", "employees.write", "attendance.self", "attendance.manage",
                "events.read", "events.write",
                "invoices.read", "invoices.write", "payments.manage", "expenses.manage",
                "reports.finance", "reports.operations",
                "documents.read", "documents.write", "messages.use", "portal.access"
            )
        ),
        RoleSpec(
            code = "administrator",
            nameRes = R.string.role_administrator,
            scopeRes = R.string.role_administrator_scope,
            denyRes = R.string.role_administrator_deny,
            permissions = listOf(
                "settings.agency", "users.invite", "users.view", "audit_logs.view",
                "leads.read", "leads.write", "clients.read", "clients.read_limited", "clients.write",
                "projects.read", "projects.write", "projects.manage_members", "milestones.manage",
                "tasks.read", "tasks.write", "tasks.review",
                "employees.read", "employees.write", "attendance.self", "attendance.manage",
                "events.read", "events.write",
                "invoices.read", "invoices.write", "payments.manage", "expenses.manage",
                "reports.finance", "reports.operations",
                "documents.read", "documents.write", "messages.use"
            )
        ),
        RoleSpec(
            code = "project_manager",
            nameRes = R.string.role_project_manager,
            scopeRes = R.string.role_project_manager_scope,
            denyRes = R.string.role_project_manager_deny,
            permissions = listOf(
                "leads.read", "clients.read_limited", "projects.read", "projects.write",
                "projects.manage_members", "milestones.manage",
                "tasks.read", "tasks.write", "tasks.review",
                "attendance.self", "events.read", "events.write",
                "reports.operations", "documents.read", "documents.write", "messages.use"
            )
        ),
        RoleSpec(
            code = "team_leader",
            nameRes = R.string.role_team_leader,
            scopeRes = R.string.role_team_leader_scope,
            denyRes = R.string.role_team_leader_deny,
            permissions = listOf(
                "projects.read", "tasks.read", "tasks.write", "tasks.review",
                "attendance.self", "events.read", "reports.operations",
                "documents.read", "messages.use"
            )
        ),
        RoleSpec(
            code = "employee",
            nameRes = R.string.role_employee,
            scopeRes = R.string.role_employee_scope,
            denyRes = R.string.role_employee_deny,
            permissions = listOf(
                "leads.read", "leads.write", "clients.read", "projects.read",
                "tasks.read", "tasks.write", "attendance.self", "events.read",
                "documents.read", "documents.write", "messages.use"
            )
        ),
        RoleSpec(
            code = "accountant",
            nameRes = R.string.role_accountant,
            scopeRes = R.string.role_accountant_scope,
            denyRes = R.string.role_accountant_deny,
            permissions = listOf(
                "settings.finance", "clients.read_limited", "projects.read",
                "invoices.read", "invoices.write", "payments.manage", "expenses.manage",
                "reports.finance", "attendance.self", "documents.read", "documents.write",
                "messages.use"
            )
        ),
        RoleSpec(
            code = "client",
            nameRes = R.string.role_client,
            scopeRes = R.string.role_client_scope,
            denyRes = R.string.role_client_deny,
            permissions = listOf(
                "portal.access", "projects.read", "tasks.read",
                "invoices.read", "documents.read", "messages.use"
            )
        )
    )

    val upcomingModules: List<Int> = listOf(
        R.string.module_dashboard,
        R.string.module_finance,
        R.string.module_reports
    )
}
