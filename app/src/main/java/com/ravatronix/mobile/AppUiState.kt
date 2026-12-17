package com.ravatronix.mobile

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class AppUiState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val isRecording: Boolean = false
) {
    companion object {
        fun initial() = AppUiState()
    }
}
