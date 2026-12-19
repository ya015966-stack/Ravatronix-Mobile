package com.ravatronix.mobile.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionFreshnessPolicyTest {
    @Test
    fun refreshesWhenSessionExpiresWithinSafetyWindow() {
        val session = AuthSession("access", "refresh", expiresAtEpochSeconds = 150L)
        assertTrue(SessionFreshnessPolicy.shouldRefresh(session, nowEpochSeconds = 100L))
    }

    @Test
    fun keepsSessionWhenExpiryIsOutsideSafetyWindow() {
        val session = AuthSession("access", "refresh", expiresAtEpochSeconds = 161L)
        assertFalse(SessionFreshnessPolicy.shouldRefresh(session, nowEpochSeconds = 100L))
    }

    @Test
    fun refreshesAlreadyExpiredSession() {
        val session = AuthSession("access", "refresh", expiresAtEpochSeconds = 99L)
        assertTrue(SessionFreshnessPolicy.shouldRefresh(session, nowEpochSeconds = 100L))
    }

    @Test
    fun honorsCustomSafetyWindow() {
        val session = AuthSession("access", "refresh", expiresAtEpochSeconds = 125L)
        assertTrue(
            SessionFreshnessPolicy.shouldRefresh(
                session,
                nowEpochSeconds = 100L,
                leewaySeconds = 30L
            )
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeSafetyWindow() {
        val session = AuthSession("access", "refresh", expiresAtEpochSeconds = 150L)
        SessionFreshnessPolicy.shouldRefresh(
            session,
            nowEpochSeconds = 100L,
            leewaySeconds = -1L
        )
    }
}
