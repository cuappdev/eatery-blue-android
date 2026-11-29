package com.cornellappdev.android.eatery.util

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.pdf417.PDF417Writer

/**
 * Draws the GET barcode as a PDF417 symbol, the format the dining scanners read. iOS draws the
 * same symbol with `CIPDF417BarcodeGenerator`.
 */
object Pdf417Encoder {
    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    /**
     * Encodes [contents] at its natural size with no quiet zone: one pixel per module across, a
     * few pixels per row down. Requesting a wider-than-tall size keeps the symbol horizontal; a
     * size this small is never scaled up. The caller must leave a white margin around the drawn
     * symbol so scanners can find its edges.
     *
     * @throws com.google.zxing.WriterException if [contents] can't be encoded
     */
    fun encode(contents: String): BitMatrix = PDF417Writer().encode(
        contents,
        BarcodeFormat.PDF_417,
        /* width = */ 2,
        /* height = */ 1,
        mapOf(EncodeHintType.MARGIN to 0)
    )

    /**
     * Returns [contents] as a black-on-white PDF417 image at its natural size. Draw it with
     * `FilterQuality.None` so scaling it up keeps the edges sharp.
     */
    fun encodeToImageBitmap(contents: String): ImageBitmap =
        encode(contents).toBitmap().asImageBitmap()

    private fun BitMatrix.toBitmap(): Bitmap {
        val pixels = IntArray(width * height) { index ->
            if (get(index % width, index / width)) BLACK else WHITE
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }
}
