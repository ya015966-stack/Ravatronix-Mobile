package com.ravatronix.mobile.provisioning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbProvisioningProtocolTest {
    private val uid = "RAVA-0123456789ABCDEF0123456789ABCDEF"
    private val key = "0123456789abcdef".repeat(4)

    @Test
    fun createsHelloCommand() {
        assertEquals("RAVA_USB:HELLO?\n", UsbProvisioningProtocol.HELLO_COMMAND)
    }

    @Test
    fun createsSetKeyCommandWithNormalizedKey() {
        assertEquals(
            "RAVA_USB:SET_KEY|$uid|$key\n",
            UsbProvisioningProtocol.setKeyCommand(uid, key.uppercase())
        )
    }

    @Test
    fun rejectsMalformedDeviceKey() {
        try {
            UsbProvisioningProtocol.setKeyCommand(uid, "not-a-key")
            throw AssertionError("Expected invalid key to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }

    @Test
    fun parsesHelloReply() {
        assertEquals(
            ProvisioningReply.Hello(uid, "7670ecc", true),
            UsbProvisioningProtocol.parseReply("RAVA_USB:HELLO|$uid|7670ecc|1\r\n")
        )
    }

    @Test
    fun rejectsMalformedHelloReply() {
        assertNull(UsbProvisioningProtocol.parseReply("RAVA_USB:HELLO|$uid|7670ecc|yes"))
    }

    @Test
    fun parsesProvisioningAcknowledgementsAndErrors() {
        assertEquals(ProvisioningReply.KeyStored, UsbProvisioningProtocol.parseReply("RAVA_USB:KEY_STORED"))
        assertEquals(ProvisioningReply.Activated, UsbProvisioningProtocol.parseReply("RAVA_USB:ACTIVATED"))
        assertEquals(ProvisioningReply.Error("key_store_failed"), UsbProvisioningProtocol.parseReply("RAVA_USB:ERROR|key_store_failed"))
    }

    @Test
    fun doesNotAcceptUnknownOrMalformedReplies() {
        assertNull(UsbProvisioningProtocol.parseReply("OK"))
        assertNull(UsbProvisioningProtocol.parseReply("RAVA_USB:ERROR|"))
        assertNull(UsbProvisioningProtocol.parseReply("RAVA_USB:HELLO|$uid|x|1|extra"))
    }
}
