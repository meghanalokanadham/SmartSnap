package com.smartsnap.app.ai

import android.graphics.Bitmap
import kotlin.math.roundToInt

/**
 * Prepares an Android [Bitmap] for MobileCLIP-S0 image encoder input:
 * - Resize shorter side to 256 px (preserving aspect ratio)
 * - Center crop to 256 x 256
 * - Convert to RGB, NCHW layout, Float32 scaled to [0, 1] (no mean/std normalization)
 */
object ImagePreprocessor {
    const val INPUT_SIZE: Int = 256
    const val CHANNELS: Int = 3
    private const val CHANNEL_STRIDE: Int = INPUT_SIZE * INPUT_SIZE
    const val TENSOR_SIZE: Int = CHANNELS * CHANNEL_STRIDE

    val INPUT_SHAPE: LongArray = longArrayOf(
        1L,
        CHANNELS.toLong(),
        INPUT_SIZE.toLong(),
        INPUT_SIZE.toLong(),
    )

    fun preprocess(bitmap: Bitmap): FloatArray {
        val argbBitmap = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }

        val scaledBitmap = resizeShorterSide(argbBitmap, INPUT_SIZE)
        val croppedBitmap = centerCrop(scaledBitmap, INPUT_SIZE)

        return try {
            val pixels = IntArray(CHANNEL_STRIDE)
            croppedBitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
            argbPixelsToNchwFloat(pixels)
        } finally {
            if (croppedBitmap !== scaledBitmap && croppedBitmap !== argbBitmap && croppedBitmap !== bitmap) {
                croppedBitmap.recycle()
            }
            if (scaledBitmap !== argbBitmap && scaledBitmap !== bitmap) {
                scaledBitmap.recycle()
            }
            if (argbBitmap !== bitmap) {
                argbBitmap.recycle()
            }
        }
    }

    /**
     * Converts 256 x 256 ARGB pixels into a flat NCHW [1, 3, 256, 256] Float32 array in [0, 1].
     */
    internal fun argbPixelsToNchwFloat(pixels: IntArray): FloatArray {
        require(pixels.size == CHANNEL_STRIDE) {
            "Expected $CHANNEL_STRIDE pixels, got ${pixels.size}"
        }
        val output = FloatArray(TENSOR_SIZE)
        val greenOffset = CHANNEL_STRIDE
        val blueOffset = CHANNEL_STRIDE * 2

        for (i in 0 until CHANNEL_STRIDE) {
            val pixel = pixels[i]
            output[i] = ((pixel shr 16) and 0xFF) / 255f
            output[greenOffset + i] = ((pixel shr 8) and 0xFF) / 255f
            output[blueOffset + i] = (pixel and 0xFF) / 255f
        }
        return output
    }

    private fun resizeShorterSide(bitmap: Bitmap, targetSize: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val shorterSide = minOf(width, height)
        if (shorterSide == targetSize) return bitmap

        val scale = targetSize.toFloat() / shorterSide.toFloat()
        val newWidth = maxOf(targetSize, (width * scale).roundToInt())
        val newHeight = maxOf(targetSize, (height * scale).roundToInt())

        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    private fun centerCrop(bitmap: Bitmap, cropSize: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width == cropSize && height == cropSize) return bitmap

        val startX = (width - cropSize) / 2
        val startY = (height - cropSize) / 2
        return Bitmap.createBitmap(bitmap, startX, startY, cropSize, cropSize)
    }
}
