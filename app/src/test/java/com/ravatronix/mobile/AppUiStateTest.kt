package com.ravatronix.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AppUiStateTest {
    @Test
    fun initialStateIsDisconnectedAndNotRecording() {
        val state = AppUiState.initial()
        assertEquals(ConnectionStatus.DISCONNECTED, state.connectionStatus)
        assertFalse(state.isRecording)
    }
}
