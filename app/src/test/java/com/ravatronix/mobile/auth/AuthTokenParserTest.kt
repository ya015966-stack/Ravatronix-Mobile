package com.ravatronix.mobile.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AuthTokenParserTest {
    @Test
    fun parsesAccessAndRefreshTokensAndExpiry() {
        val session = AuthTokenParser.parse(
            """{"access_token":"access","refresh_token":"refresh","expires_in":3600}""",
            nowEpochSeconds = 100L
        )
        assertEquals("access", session.accessToken)
        assertEquals("refresh", session.refreshToken)
        assertEquals(3700L, session.expiresAtEpochSeconds)
    }

    @Test
    fun rejectsResponseWithoutAccessToken() {
        assertThrows(IllegalArgumentException::class.java) {
            AuthTokenParser.parse("""{"refresh_token":"refresh"}""", 100L)
        }
    }
}
