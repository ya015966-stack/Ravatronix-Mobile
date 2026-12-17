package com.ravatronix.mobile.auth

import com.google.gson.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class SupabaseAuthClient(
    private val projectUrl: String,
    private val anonKey: String,
    private val client: OkHttpClient = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
) {
    fun signIn(email: String, password: String): AuthSession {
        requireConfigured()
        val payload = JsonObject().apply {
            addProperty("email", email)
            addProperty("password", password)
        }
        return executeTokenRequest("grant_type=password", payload)
    }

    fun refresh(refreshToken: String): AuthSession {
        requireConfigured()
        require(refreshToken.isNotBlank()) { "نشست قابل تمدید نیست." }
        val payload = JsonObject().apply { addProperty("refresh_token", refreshToken) }
        return executeTokenRequest("grant_type=refresh_token", payload)
    }

    private fun executeTokenRequest(grant: String, payload: JsonObject): AuthSession {
        val url = projectUrl.trimEnd('/') + "/auth/v1/token?" + grant
        val request = Request.Builder().url(url)
            .header("apikey", anonKey)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON)).build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val safeMessage = when (response.code) {
                    400, 401 -> "اطلاعات ورود یا نشست معتبر نیست."
                    429 -> "تعداد درخواست‌ها زیاد است؛ کمی بعد تلاش کنید."
                    in 500..599 -> "سرویس ورود موقتاً در دسترس نیست."
                    else -> "ورود ناموفق بود (کد ${response.code})."
                }
                throw IOException(safeMessage)
            }
            return AuthTokenParser.parse(body, System.currentTimeMillis() / 1000L)
        }
    }

    private fun requireConfigured() {
        require(projectUrl.startsWith("https://") && anonKey.isNotBlank()) {
            "تنظیمات Supabase در نسخه ساخت‌شده وارد نشده است."
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
