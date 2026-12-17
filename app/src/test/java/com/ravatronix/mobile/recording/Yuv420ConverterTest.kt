package com.ravatronix.mobile.recording

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class Yuv420ConverterTest {
    @Test
    fun convertsSolidRedFrameToPlanarYuv420() {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.RED)
        val yuv = Yuv420Converter.fromBitmap(bitmap)
        assertEquals(6, yuv.size)
        assertEquals(82, yuv[0].toInt() and 0xFF)
        assertEquals(90, yuv[4].toInt() and 0xFF)
        assertEquals(240, yuv[5].toInt() and 0xFF)
    }

    @Test
    fun rejectsOddFrameDimensions() {
        val bitmap = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888)
        assertThrows(IllegalArgumentException::class.java) {
            Yuv420Converter.fromBitmap(bitmap)
        }
    }
}
