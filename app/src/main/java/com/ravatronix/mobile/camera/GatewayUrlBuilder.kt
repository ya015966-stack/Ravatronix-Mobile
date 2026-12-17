package com.ravatronix.mobile.camera

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

object GatewayUrlBuilder {
    fun viewerUrl(baseUrl: String, deviceUid: String): HttpUrl {
        require(deviceUid.isNotBlank()) { "شناسه دستگاه خالی است." }
        val base = baseUrl.toHttpUrl()
        require(base.isHttps) { "اتصال دوربین فقط از طریق TLS مجاز است." }
        return base.newBuilder().scheme("wss")
            .addPathSegments("v1/camera/watch")
            .addPathSegment(deviceUid)
            .build()
    }
}
