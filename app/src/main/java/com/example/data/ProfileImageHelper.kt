package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream

/**
 * Encodes a Photo Picker image URI into a compact square JPEG Base64 thumbnail
 * (max 220x220px, <= 120KB) for lightweight profile syncing without storage permissions.
 */
object ProfileImageHelper {

    private const val MAX_DIMENSION = 220
    private const val JPEG_QUALITY = 72
    private const val MAX_BASE64_LENGTH = 140_000

    fun encodeUriToBase64(context: Context, uri: Uri): String? {
        return runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > MAX_DIMENSION * 2 ||
                bounds.outHeight / sampleSize > MAX_DIMENSION * 2
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            // Center-crop square and scale down cleanly
            val side = minOf(decoded.width, decoded.height)
            val xOffset = (decoded.width - side) / 2
            val yOffset = (decoded.height - side) / 2
            val square = Bitmap.createBitmap(decoded, xOffset, yOffset, side, side)
            val scaled = if (side > MAX_DIMENSION) {
                Bitmap.createScaledBitmap(square, MAX_DIMENSION, MAX_DIMENSION, true)
            } else {
                square
            }

            val output = ByteArrayOutputStream()
            var quality = JPEG_QUALITY
            var encoded: String
            do {
                output.reset()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
                encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                quality -= 12
            } while (encoded.length > MAX_BASE64_LENGTH && quality >= 30)

            if (scaled !== square) scaled.recycle()
            if (square !== decoded) square.recycle()
            decoded.recycle()

            if (encoded.length <= MAX_BASE64_LENGTH) encoded else null
        }.getOrNull()
    }

    fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
}
