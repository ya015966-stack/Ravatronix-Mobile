package com.ravatronix.mobile.auth

import com.google.gson.JsonParser

object AuthTokenParser {
    fun parse(json: String, nowEpochSeconds: Long): AuthSession {
        val root = JsonParser.parseString(json).asJsonObject
        val accessToken = root.get("access_token")?.takeIf { it.isJsonPrimitive }?.asString
        val refreshToken = root.get("refresh_token")?.takeIf { it.isJsonPrimitive }?.asString
        require(!accessToken.isNullOrBlank()) { "پاسخ ورود فاقد access token است." }
        require(!refreshToken.isNullOrBlank()) { "پاسخ ورود فاقد refresh token است." }
        val expiresIn = root.get("expires_in")?.takeIf { it.isJsonPrimitive }?.asLong ?: 3600L
        require(expiresIn > 0L) { "مدت اعتبار نشست نامعتبر است." }
        return AuthSession(accessToken, refreshToken, nowEpochSeconds + expiresIn)
    }
}
