package com.example.data.remote

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class HealthPayload(
    val status: String? = null,
    val service: String? = null,
    val version: String? = null,
    val database: String? = null
)

@JsonClass(generateAdapter = true)
data class BackendUserPayload(
    val id: String = "",
    val email: String = "",
    val fullName: String = "",
    val preferredLocale: String = "en",
    val roles: List<String> = emptyList(),
    val permissions: List<String> = emptyList(),
    val employeeId: String? = null,
    val clientId: String? = null
)

@JsonClass(generateAdapter = true)
data class AuthMeResponse(
    val user: BackendUserPayload? = null
)

@JsonClass(generateAdapter = true)
data class ApiErrorDetail(
    val code: String? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class ApiErrorEnvelope(
    val error: ApiErrorDetail? = null
)

sealed interface HealthCheckResult {
    data object NotConfigured : HealthCheckResult
    data object Checking : HealthCheckResult
    data class Connected(
        val url: String,
        val httpCode: Int,
        val latencyMs: Long,
        val payload: HealthPayload,
        val checkedAtIst: String
    ) : HealthCheckResult
    data class Error(
        val url: String,
        val httpCode: Int? = null,
        val message: String,
        val checkedAtIst: String
    ) : HealthCheckResult
}

sealed interface BackendAuthResult {
    data object NotConfigured : BackendAuthResult
    data object Checking : BackendAuthResult
    data class Verified(val user: BackendUserPayload) : BackendAuthResult
    data class AccessDenied(val code: String, val message: String) : BackendAuthResult
    data class Error(val httpCode: Int?, val message: String) : BackendAuthResult
}
