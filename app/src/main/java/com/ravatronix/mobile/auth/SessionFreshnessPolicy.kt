package com.ravatronix.mobile.auth

object SessionFreshnessPolicy {
    fun shouldRefresh(
        session: AuthSession,
        nowEpochSeconds: Long,
        leewaySeconds: Long = 60
    ): Boolean {
        require(leewaySeconds >= 0) { "leewaySeconds must not be negative" }
        return session.expiresAtEpochSeconds <= nowEpochSeconds + leewaySeconds
    }
}
