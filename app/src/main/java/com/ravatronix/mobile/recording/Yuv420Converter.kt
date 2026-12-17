package com.ravatronix.mobile.recording

import android.graphics.Bitmap

object Yuv420Converter {
    fun fromBitmap(bitmap: Bitmap): ByteArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return fromArgbPixels(pixels, bitmap.width, bitmap.height)
    }

    /** Returns tightly packed I420 (Y plane, then U, then V). */
    fun fromArgbPixels(pixels: IntArray, width: Int, height: Int): ByteArray {
        require(width > 0 && height > 0 && width % 2 == 0 && height % 2 == 0) {
            "ابعاد فریم باید مثبت و زوج باشند."
        }
        require(pixels.size == width * height) { "تعداد پیکسل‌ها با ابعاد فریم سازگار نیست." }

        val frameSize = width * height
        val output = ByteArray(frameSize + frameSize / 2)
        var yIndex = 0
        var uIndex = frameSize
        var vIndex = frameSize + frameSize / 4

        for (row in 0 until height) {
            for (column in 0 until width) {
                val color = pixels[row * width + column]
                val red = (color shr 16) and 0xFF
                val green = (color shr 8) and 0xFF
                val blue = color and 0xFF

                val y = ((66 * red + 129 * green + 25 * blue + 128) shr 8) + 16
                output[yIndex++] = y.coerceIn(0, 255).toByte()

                if (row % 2 == 0 && column % 2 == 0) {
                    val u = ((-38 * red - 74 * green + 112 * blue + 128) shr 8) + 128
                    val v = ((112 * red - 94 * green - 18 * blue + 128) shr 8) + 128
                    output[uIndex++] = u.coerceIn(0, 255).toByte()
                    output[vIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return output
    }
}
