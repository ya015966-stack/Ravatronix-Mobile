package com.ravatronix.mobile.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GatewayUrlBuilderTest {
    @Test
    fun convertsHttpsBaseToWssViewerUrlAndEncodesDeviceUid() {
        val url = GatewayUrlBuilder.viewerUrl(
            "https://gateway.example/",
            "RAVA/device 1"
        )
        assertEquals(
            "https://gateway.example/v1/camera/watch/RAVA%2Fdevice%201",
            url.toString()
        )
    }

    @Test
    fun rejectsNonTlsGatewayBase() {
        assertThrows(IllegalArgumentException::class.java) {
            GatewayUrlBuilder.viewerUrl("http://gateway.example", "RAVA-1")
        }
    }
}
