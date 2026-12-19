package com.ravatronix.mobile.provisioning

sealed interface ProvisioningReply {
    data object Ready : ProvisioningReply
    data class Hello(
        val deviceUid: String,
        val firmwareVersion: String,
        val active: Boolean
    ) : ProvisioningReply
    data object KeyStored : ProvisioningReply
    data object Activated : ProvisioningReply
    data object ResetDone : ProvisioningReply
    data class Error(val code: String) : ProvisioningReply
}

object UsbProvisioningProtocol {
    private val uidPattern = Regex("^RAVA-[0-9A-Fa-f]{32}$")
    private val keyPattern = Regex("^[0-9A-Fa-f]{64}$")

    const val HELLO_COMMAND = "RAVA_USB:HELLO?\n"

    fun setKeyCommand(deviceUid: String, deviceKeyHex: String): String {
        require(uidPattern.matches(deviceUid)) { "شناسه دستگاه معتبر نیست." }
        require(keyPattern.matches(deviceKeyHex)) { "کلید دستگاه باید ۶۴ رقم هگزادسیمال باشد." }
        return "RAVA_USB:SET_KEY|$deviceUid|${deviceKeyHex.lowercase()}\n"
    }

    fun activateCommand(deviceUid: String): String {
        require(uidPattern.matches(deviceUid)) { "شناسه دستگاه معتبر نیست." }
        return "RAVA_USB:ACTIVATE|$deviceUid\n"
    }

    fun resetCommand(deviceUid: String): String {
        require(uidPattern.matches(deviceUid)) { "شناسه دستگاه معتبر نیست." }
        return "RAVA_USB:RESET|$deviceUid\n"
    }

    fun parseReply(rawLine: String): ProvisioningReply? {
        val line = rawLine.trimEnd('\r', '\n').trim()
        return when {
            line == "RAVA_USB:READY" -> ProvisioningReply.Ready
            line == "RAVA_USB:KEY_STORED" -> ProvisioningReply.KeyStored
            line == "RAVA_USB:ACTIVATED" -> ProvisioningReply.Activated
            line == "RAVA_USB:RESET_DONE" -> ProvisioningReply.ResetDone
            line.startsWith("RAVA_USB:ERROR|") -> {
                val code = line.substringAfter("RAVA_USB:ERROR|")
                if (code.isBlank() || '|' in code) null else ProvisioningReply.Error(code)
            }
            line.startsWith("RAVA_USB:HELLO|") -> parseHello(line)
            else -> null
        }
    }

    private fun parseHello(line: String): ProvisioningReply.Hello? {
        val fields = line.split('|')
        if (fields.size != 4 || fields[0] != "RAVA_USB:HELLO") return null
        val uid = fields[1]
        val version = fields[2]
        val active = when (fields[3]) {
            "0" -> false
            "1" -> true
            else -> return null
        }
        if (!uidPattern.matches(uid) || version.isBlank() || version.length > 64 || '|' in version) {
            return null
        }
        return ProvisioningReply.Hello(uid, version, active)
    }
}
