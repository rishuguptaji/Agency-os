package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

interface AgencyHealthApi {
    @GET("api/v1/health")
    suspend fun getHealth(): Response<HealthPayload>

    @GET("api/v1/auth/me")
    suspend fun getAuthMe(
        @Header("Authorization") bearerHeader: String
    ): Response<AuthMeResponse>
}

object UrlValidator {
    fun normalize(raw: String): String = raw.trim().trimEnd('/')

    fun isValidBaseUrl(raw: String): Boolean {
        val cleaned = normalize(raw)
        if (cleaned.isEmpty()) return false
        if (!cleaned.startsWith("https://") && !cleaned.startsWith("http://")) return false
        return cleaned.toHttpUrlOrNull() != null
    }
}

class AgencyHealthService(
    private val httpClient: OkHttpClient = defaultClient(),
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
) {
    private fun createApi(normalizedBaseUrl: String): AgencyHealthApi =
        Retrofit.Builder()
            .baseUrl("$normalizedBaseUrl/")
            .client(httpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(AgencyHealthApi::class.java)

    suspend fun checkHealth(rawBaseUrl: String): HealthCheckResult = withContext(Dispatchers.IO) {
        val normalized = UrlValidator.normalize(rawBaseUrl)
        if (normalized.isEmpty()) {
            return@withContext HealthCheckResult.NotConfigured
        }
        val timestamp = formatIstTimestamp()
        val startedNanos = System.nanoTime()
        try {
            val response = createApi(normalized).getHealth()
            val latencyMs = ((System.nanoTime() - startedNanos) / 1_000_000L).coerceAtLeast(1L)

            if (response.isSuccessful) {
                val payload = response.body() ?: HealthPayload(status = "ok")
                HealthCheckResult.Connected(
                    url = "$normalized/api/v1/health",
                    httpCode = response.code(),
                    latencyMs = latencyMs,
                    payload = payload,
                    checkedAtIst = timestamp
                )
            } else {
                HealthCheckResult.Error(
                    url = "$normalized/api/v1/health",
                    httpCode = response.code(),
                    message = response.message().ifBlank { "HTTP ${response.code()}" },
                    checkedAtIst = timestamp
                )
            }
        } catch (e: IllegalArgumentException) {
            HealthCheckResult.Error(
                url = normalized,
                message = e.localizedMessage ?: "Invalid base URL",
                checkedAtIst = timestamp
            )
        } catch (e: IOException) {
            HealthCheckResult.Error(
                url = "$normalized/api/v1/health",
                message = e.localizedMessage ?: "Network unreachable",
                checkedAtIst = timestamp
            )
        }
    }

    suspend fun verifyBackendAuth(
        rawBaseUrl: String,
        firebaseIdToken: String
    ): BackendAuthResult = withContext(Dispatchers.IO) {
        val normalized = UrlValidator.normalize(rawBaseUrl)
        if (normalized.isEmpty()) {
            return@withContext BackendAuthResult.NotConfigured
        }
        try {
            val response = createApi(normalized).getAuthMe("Bearer $firebaseIdToken")
            if (response.isSuccessful) {
                val user = response.body()?.user
                if (user != null) {
                    BackendAuthResult.Verified(user)
                } else {
                    BackendAuthResult.Error(response.code(), "Empty user payload returned by /api/v1/auth/me.")
                }
            } else if (response.code() == 403 || response.code() == 401) {
                val errorBody = response.errorBody()?.string().orEmpty()
                val parsed = parseErrorEnvelope(errorBody)
                BackendAuthResult.AccessDenied(
                    code = parsed?.error?.code ?: "HTTP_${response.code()}",
                    message = parsed?.error?.message ?: "Access denied by backend server."
                )
            } else {
                BackendAuthResult.Error(
                    httpCode = response.code(),
                    message = response.message().ifBlank { "HTTP ${response.code()}" }
                )
            }
        } catch (e: IOException) {
            BackendAuthResult.Error(
                httpCode = null,
                message = e.localizedMessage ?: "Unable to reach backend server."
            )
        } catch (e: IllegalArgumentException) {
            BackendAuthResult.Error(
                httpCode = null,
                message = e.localizedMessage ?: "Invalid backend URL."
            )
        }
    }

    private fun parseErrorEnvelope(raw: String): ApiErrorEnvelope? {
        if (raw.isBlank()) return null
        return try {
            moshi.adapter(ApiErrorEnvelope::class.java).fromJson(raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun formatIstTimestamp(): String {
        val formatter = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US)
        formatter.timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        return formatter.format(Date())
    }

    companion object {
        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()
    }
}
