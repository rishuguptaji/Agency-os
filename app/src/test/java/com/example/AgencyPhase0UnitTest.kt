package com.example

import com.example.data.preferences.AppLanguage
import com.example.data.preferences.ThemeMode
import com.example.data.remote.UrlValidator
import com.example.domain.model.RoleCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgencyPhase0UnitTest {

    @Test
    fun urlValidator_acceptsValidAndNormalizesTrailingSlash() {
        assertTrue(UrlValidator.isValidBaseUrl("https://api.agency.example"))
        assertTrue(UrlValidator.isValidBaseUrl("https://api.agency.example/"))
        assertTrue(UrlValidator.isValidBaseUrl("http://10.0.2.2:8080"))
        assertEquals("https://api.agency.example", UrlValidator.normalize("  https://api.agency.example/// "))
    }

    @Test
    fun urlValidator_rejectsInvalidOrMissingScheme() {
        assertFalse(UrlValidator.isValidBaseUrl(""))
        assertFalse(UrlValidator.isValidBaseUrl("   "))
        assertFalse(UrlValidator.isValidBaseUrl("api.agency.example"))
        assertFalse(UrlValidator.isValidBaseUrl("ftp://api.agency.example"))
    }

    @Test
    fun roleCatalog_containsExactSevenSystemRoles() {
        val codes = RoleCatalog.allRoles.map { it.code }.toSet()
        assertEquals(
            setOf(
                "owner",
                "administrator",
                "project_manager",
                "team_leader",
                "employee",
                "accountant",
                "client"
            ),
            codes
        )
    }

    @Test
    fun roleCatalog_enforcesExplicitPermissionBoundaries() {
        val byCode = RoleCatalog.allRoles.associateBy { it.code }
        val ownerPerms = byCode.getValue("owner").permissions.toSet()
        val adminPerms = byCode.getValue("administrator").permissions.toSet()
        val pmPerms = byCode.getValue("project_manager").permissions.toSet()
        val accountantPerms = byCode.getValue("accountant").permissions.toSet()
        val clientPerms = byCode.getValue("client").permissions.toSet()

        assertEquals(35, ownerPerms.size)

        // Admin cannot manage owners, security, finance settings, or portal
        assertFalse(adminPerms.contains("users.manage_owners"))
        assertFalse(adminPerms.contains("settings.security"))
        assertFalse(adminPerms.contains("settings.finance"))
        assertFalse(adminPerms.contains("portal.access"))

        // Project Manager has no agency finance or security
        assertFalse(pmPerms.contains("invoices.write"))
        assertFalse(pmPerms.contains("payments.manage"))
        assertFalse(pmPerms.contains("settings.finance"))
        assertFalse(pmPerms.contains("settings.security"))

        // Accountant has finance + limited clients, no security/owner/HR attendance edits
        assertTrue(accountantPerms.contains("invoices.write"))
        assertTrue(accountantPerms.contains("payments.manage"))
        assertTrue(accountantPerms.contains("settings.finance"))
        assertTrue(accountantPerms.contains("clients.read_limited"))
        assertFalse(accountantPerms.contains("clients.read"))
        assertFalse(accountantPerms.contains("attendance.manage"))
        assertFalse(accountantPerms.contains("users.manage_owners"))

        // Client strictly portal-scoped
        assertTrue(clientPerms.contains("portal.access"))
        assertFalse(clientPerms.contains("employees.read"))
        assertFalse(clientPerms.contains("expenses.manage"))
        assertFalse(clientPerms.contains("leads.read"))
        assertFalse(clientPerms.contains("audit_logs.view"))
    }

    @Test
    fun preferenceEnums_defaultSafely() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("unknown"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromTag("hi"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
    }
}
