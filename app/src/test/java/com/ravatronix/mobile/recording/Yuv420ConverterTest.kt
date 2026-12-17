package com.ravatronix.mobile.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class Yuv420ConverterTest {
    @Test
    fun convertsSolidRedFrameToPlanarYuv420() {
        val yuv = Yuv420Converter.fromArgbPixels(IntArray(4) { 0xFFFF0000.toInt() }, 2, 2)
        assertEquals(6, yuv.size)
        assertEquals(82, yuv[0].toInt() and 0xFF)
        assertEquals(90, yuv[4].toInt() and 0xFF)
        assertEquals(240, yuv[5].toInt() and 0xFF)
    }

    @Test
    fun convertsBlackAndWhiteLumaCorrectly() {
        val yuv = Yuv420Converter.fromArgbPixels(
            intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt()),
            2, 2
        )
        assertEquals(16, yuv[0].toInt() and 0xFF)
        assertEquals(235, yuv[1].toInt() and 0xFF)
    }

    @Test
    fun rejectsOddFrameDimensions() {
        assertThrows(IllegalArgumentException::class.java) {
            Yuv420Converter.fromArgbPixels(IntArray(6), 3, 2)
        }
    }
}
