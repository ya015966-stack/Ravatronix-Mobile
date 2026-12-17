package com.ravatronix.mobile.camera

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

class CameraGatewayClient(
    private val baseUrl: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS).build()
) {
    interface Listener {
        fun onConnected()
        fun onJpegFrame(frame: ByteArray)
        fun onClosed()
        fun onFailure(message: String)
    }

    fun connect(deviceUid: String, accessToken: String, listener: Listener): WebSocket {
        require(accessToken.isNotBlank()) { "نشست ورود منقضی شده است." }
        val request = Request.Builder()
            .url(GatewayUrlBuilder.viewerUrl(baseUrl, deviceUid))
            .header("Authorization", "Bearer $accessToken").build()
        return client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = listener.onConnected()
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val frame = bytes.toByteArray()
                val valid = frame.size in MIN_FRAME_BYTES..MAX_FRAME_BYTES &&
                    frame[0] == 0xFF.toByte() && frame[1] == 0xD8.toByte() &&
                    frame[frame.lastIndex - 1] == 0xFF.toByte() &&
                    frame[frame.lastIndex] == 0xD9.toByte()
                if (valid) listener.onJpegFrame(frame)
                else listener.onFailure("فریم دریافتی JPEG معتبر نیست.")
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = listener.onClosed()
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val message = when (response?.code) {
                    401, 403 -> "دسترسی دوربین تأیید نشد؛ دوباره وارد شوید."
                    409 -> "دوربین اکنون توسط نمایشگر دیگری استفاده می‌شود."
                    else -> "ارتباط دوربین قطع شد. اتصال اینترنت را بررسی کنید."
                }
                listener.onFailure(message)
            }
        })
    }

    companion object {
        const val MIN_FRAME_BYTES = 4
        const val MAX_FRAME_BYTES = 98_304
    }
}
