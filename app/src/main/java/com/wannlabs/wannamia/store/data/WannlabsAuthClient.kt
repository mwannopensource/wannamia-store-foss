package com.wannlabs.wannamia.store.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class WannlabsSession(
    val email: String,
    val accessToken: String,
    val refreshToken: String = ""
)

sealed class StoreAuthResult {
    data class Authenticated(val session: WannlabsSession) : StoreAuthResult()
    data class ConfirmationNeeded(val message: String) : StoreAuthResult()
    data class Error(val message: String) : StoreAuthResult()
}

/**
 * Direct Wannlabs Account authentication client for Wannamia Store
 * (Sign In, Create Free Account, Email Code OTP, Sign Out — zero Google auth).
 */
class WannlabsAuthClient(
    context: Context,
    private val httpClient: OkHttpClient
) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            ENCRYPTED_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        ).also { encrypted ->
            // Migrate and wipe any legacy plaintext session storage
            val legacy = appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            if (legacy.all.isNotEmpty()) {
                if (encrypted.getString(KEY_ACCESS_TOKEN, null).isNullOrBlank()) {
                    encrypted.edit()
                        .putString(KEY_EMAIL, legacy.getString(KEY_EMAIL, null))
                        .putString(KEY_ACCESS_TOKEN, legacy.getString(KEY_ACCESS_TOKEN, null))
                        .putString(KEY_REFRESH_TOKEN, legacy.getString(KEY_REFRESH_TOKEN, null))
                        .apply()
                }
                legacy.edit().clear().apply()
            }
        }
    }.getOrElse {
        appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun getSavedSession(): WannlabsSession? {
        val email = prefs.getString(KEY_EMAIL, null)?.trim().orEmpty()
        val token = prefs.getString(KEY_ACCESS_TOKEN, null)?.trim().orEmpty()
        if (email.isBlank() || token.isBlank()) return null
        return WannlabsSession(
            email = email,
            accessToken = token,
            refreshToken = prefs.getString(KEY_REFRESH_TOKEN, "").orEmpty()
        )
    }

    fun signOut() {
        prefs.edit().clear().apply()
    }

    suspend fun signInWithPassword(email: String, password: String): StoreAuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains('@')) {
            return@withContext StoreAuthResult.Error("Enter a valid email address.")
        }
        if (password.length < 6) {
            return@withContext StoreAuthResult.Error("Enter your Wannlabs password.")
        }
        val body = JSONObject()
            .put("email", cleanEmail)
            .put("password", password)
            .toString()
            .toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("$SUPABASE_URL/auth/v1/token?grant_type=password")
            .header("apikey", SUPABASE_ANON_KEY)
            .header("Content-Type", "application/json")
            .post(body)
            .build()
        executeAuthRequest(req, cleanEmail)
    }

    suspend fun signUpFree(email: String, password: String): StoreAuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains('@')) {
            return@withContext StoreAuthResult.Error("Enter a valid email address.")
        }
        if (password.length < 8) {
            return@withContext StoreAuthResult.Error("Password must be at least 8 characters.")
        }
        val body = JSONObject()
            .put("email", cleanEmail)
            .put("password", password)
            .toString()
            .toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("$SUPABASE_URL/auth/v1/signup")
            .header("apikey", SUPABASE_ANON_KEY)
            .header("Content-Type", "application/json")
            .post(body)
            .build()
        executeAuthRequest(req, cleanEmail)
    }

    suspend fun requestEmailOtp(email: String): StoreAuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains('@')) {
            return@withContext StoreAuthResult.Error("Enter a valid email address.")
        }
        val body = JSONObject()
            .put("email", cleanEmail)
            .put("create_user", true)
            .toString()
            .toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("$SUPABASE_URL/auth/v1/otp")
            .header("apikey", SUPABASE_ANON_KEY)
            .header("Content-Type", "application/json")
            .post(body)
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    StoreAuthResult.ConfirmationNeeded("Verification code sent to $cleanEmail. Enter the code below.")
                } else {
                    val err = parseError(resp.body?.string().orEmpty(), resp.code)
                    StoreAuthResult.Error(err)
                }
            }
        }.getOrElse { StoreAuthResult.Error(it.message ?: "Network error sending code.") }
    }

    suspend fun verifyEmailOtp(email: String, tokenCode: String): StoreAuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim().lowercase()
        val cleanCode = tokenCode.trim()
        if (cleanCode.length < 6) {
            return@withContext StoreAuthResult.Error("Enter the 6-digit code from your email.")
        }
        val body = JSONObject()
            .put("email", cleanEmail)
            .put("token", cleanCode)
            .put("type", "email")
            .toString()
            .toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("$SUPABASE_URL/auth/v1/verify")
            .header("apikey", SUPABASE_ANON_KEY)
            .header("Content-Type", "application/json")
            .post(body)
            .build()
        executeAuthRequest(req, cleanEmail)
    }

    private fun executeAuthRequest(request: Request, fallbackEmail: String): StoreAuthResult = runCatching {
        httpClient.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return@use StoreAuthResult.Error(parseError(raw, resp.code))
            }
            val json = JSONObject(raw)
            val accessToken = json.optString("access_token", "").trim()
            val refreshToken = json.optString("refresh_token", "").trim()
            val resolvedEmail = json.optJSONObject("user")?.optString("email", fallbackEmail)
                ?.takeIf { it.isNotBlank() } ?: fallbackEmail

            if (accessToken.isBlank()) {
                return@use StoreAuthResult.ConfirmationNeeded(
                    "Account created! Check $resolvedEmail to confirm your email, then sign in."
                )
            }
            val session = WannlabsSession(
                email = resolvedEmail,
                accessToken = accessToken,
                refreshToken = refreshToken
            )
            saveSession(session)
            StoreAuthResult.Authenticated(session)
        }
    }.getOrElse { err ->
        StoreAuthResult.Error(err.message ?: "Could not reach Wannlabs authentication server.")
    }

    private fun saveSession(session: WannlabsSession) {
        prefs.edit()
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_ACCESS_TOKEN, session.accessToken)
            .putString(KEY_REFRESH_TOKEN, session.refreshToken)
            .apply()
    }

    private fun parseError(raw: String, httpCode: Int): String {
        val parsed = runCatching {
            val j = JSONObject(raw)
            j.optString("error_description")
                .ifBlank { j.optString("msg") }
                .ifBlank { j.optString("message") }
        }.getOrNull().orEmpty()
        return parsed.ifBlank { "Authentication failed (HTTP $httpCode)." }
    }

    companion object {
        private const val ENCRYPTED_PREFS_NAME = "wannamia_store_auth_secure"
        private const val LEGACY_PREFS_NAME = "wannamia_store_auth"
        private const val KEY_EMAIL = "email"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"

        private const val SUPABASE_URL = "https://sb.getopensign.com"
        private const val SUPABASE_ANON_KEY =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJyb2xlIjoiYW5vbiIsImlzcyI6InN1cGFiYXNlIiwiaWF0IjoxNzkwMDkxMDI1LCJleHAiOjE5NDc3NzEwMjV9.SR2fxLiSSD4sOvsGpK3IUdCICDa-IDLz2ILBQThorls"
    }
}
