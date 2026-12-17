package com.ravatronix.mobile.auth

/** Keeps tokens in memory only; a fresh sign-in is required after process death. */
class SessionStore {
    @Volatile private var current: AuthSession? = null
    fun current(): AuthSession? = current
    fun save(session: AuthSession) { current = session }
    fun clear() { current = null }
}
