package app.daystride.food

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.oned.MultiFormatOneDReader
import com.google.zxing.oned.UPCEReader

/** Runs on one analysis thread. Only luminance is needed, in either sensor orientation. */
class BarcodeDecoder {
    private val hints = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(
            BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E
        )
    )
    private val reader = MultiFormatOneDReader(hints)
    private var rotated = ByteArray(0)

    fun decode(pixels: ByteArray, width: Int, height: Int): String? {
        if (width < 32 || height < 32 || pixels.size < width * height) return null
        scan(pixels, width, height)?.let { return it }
        if (rotated.size != width * height) rotated = ByteArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) rotated[x * height + height - y - 1] = pixels[y * width + x]
        }
        return scan(rotated, height, width)
    }

    private fun scan(pixels: ByteArray, width: Int, height: Int): String? {
        val image = PlanarYUVLuminanceSource(pixels, width, height, 0, 0, width, height, false)
        return try {
            val result = reader.decode(BinaryBitmap(HybridBinarizer(image)), hints)
            val text = if (result.barcodeFormat == BarcodeFormat.UPC_E) {
                UPCEReader.convertUPCEtoUPCA(result.text)
            } else result.text
            text.takeIf(::validBarcode)
        } catch (_: ReaderException) {
            null
        } finally {
            reader.reset()
        }
    }
}
