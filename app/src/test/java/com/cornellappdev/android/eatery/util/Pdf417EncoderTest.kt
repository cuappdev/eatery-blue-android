package com.cornellappdev.android.eatery.util

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.pdf417.PDF417Reader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Pdf417EncoderTest {
    private val sampleBarcode =
        BarcodeGenerator.generateBarcode("0123456789abcdef", "12345", 1_700_000_000)

    @Test
    fun decodesBackToTheBarcodeDigits() {
        assertEquals(sampleBarcode, decode(Pdf417Encoder.encode(sampleBarcode)))
    }

    @Test
    fun symbolIsWiderThanTall() {
        val matrix = Pdf417Encoder.encode(sampleBarcode)
        assertTrue(matrix.width > matrix.height)
    }

    /** Scales [matrix] up and pads it with a white quiet zone, as the UI does, then decodes it. */
    private fun decode(matrix: BitMatrix): String {
        val scale = 4
        val margin = 10 * scale
        val width = matrix.width * scale + margin * 2
        val height = matrix.height * scale + margin * 2
        val pixels = IntArray(width * height) { index ->
            val x = (index % width - margin)
            val y = (index / width - margin)
            val inside = x in 0 until matrix.width * scale && y in 0 until matrix.height * scale
            if (inside && matrix.get(x / scale, y / scale)) BLACK else WHITE
        }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels)))
        return PDF417Reader().decode(bitmap).text
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
