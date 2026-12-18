package me.htetoowai.latkwat.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Normalized crop rectangle in `[0f, 1f]` coordinates relative to the oriented source image. */
data class NormalizedCropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun normalized(): NormalizedCropRect {
        val l = left.coerceIn(0f, 1f)
        val t = top.coerceIn(0f, 1f)
        val r = right.coerceIn(l, 1f)
        val b = bottom.coerceIn(t, 1f)
        return NormalizedCropRect(l, t, r, b)
    }
}

/** Integer pixel crop bounds validated against image dimensions. */
data class PixelCropRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

/**
 * Manages internal app storage (`filesDir/themes/`) for custom keyboard background images
 * and pure-Kotlin downscaled StackBlur processing across API 26+.
 */
object CustomBackgroundImageStore {

    private const val THEMES_DIR_NAME = "themes"
    private const val FILE_PREFIX = "custom_bg_"
    private const val FILE_EXTENSION = ".jpg"
    private const val MAX_STORED_EDGE_PX = 1440
    private const val MAX_CROP_PREVIEW_EDGE_PX = 2048
    private const val MAX_CROP_SOURCE_EDGE_PX = 2880
    private const val MAX_BLUR_INPUT_EDGE_PX = 320
    private const val BLUR_RADIUS = 16
    private const val JPEG_QUALITY = 88

    internal fun normalizeQuarterTurns(turns: Int): Int = ((turns % 4) + 4) % 4

    internal fun computePixelCropRect(
        imageWidth: Int,
        imageHeight: Int,
        crop: NormalizedCropRect,
    ): PixelCropRect {
        require(imageWidth > 0 && imageHeight > 0) { "Image dimensions must be positive" }
        val n = crop.normalized()
        val leftPx = (n.left * imageWidth).roundToInt().coerceIn(0, imageWidth - 1)
        val topPx = (n.top * imageHeight).roundToInt().coerceIn(0, imageHeight - 1)
        val rightPx = (n.right * imageWidth).roundToInt().coerceIn(leftPx + 1, imageWidth)
        val bottomPx = (n.bottom * imageHeight).roundToInt().coerceIn(topPx + 1, imageHeight)
        return PixelCropRect(
            left = leftPx,
            top = topPx,
            width = rightPx - leftPx,
            height = bottomPx - topPx,
        )
    }

    /** Loads an EXIF-oriented, bounded-resolution [Bitmap] suitable for interactive cropping. */
    fun loadCropPreviewBitmap(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = MAX_CROP_PREVIEW_EDGE_PX,
    ): Bitmap? {
        val oriented = decodeExifOrientedBitmap(context, uri, maxEdgePx) ?: return null
        val scaled = scaleDownIfNeeded(oriented, maxEdgePx)
        if (scaled !== oriented) {
            oriented.recycle()
        }
        return scaled
    }

    /** Returns a new [Bitmap] rotated clockwise by `quarterTurns * 90` degrees, or [bitmap] if 0. */
    fun rotateClockwise(bitmap: Bitmap, quarterTurns: Int): Bitmap {
        val turns = normalizeQuarterTurns(quarterTurns)
        if (turns == 0) return bitmap
        val matrix = Matrix().apply { postRotate(turns * 90f) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Decodes, EXIF-orients, optionally rotates/crops, downscales (`<= 1440px`), and writes [uri]
     * into app-internal `filesDir/themes/` as a new timestamped JPEG, returning its path or `null`.
     * Old images are left intact until the caller persists the new path via [cleanupOtherImages].
     */
    fun importFromUri(
        context: Context,
        uri: Uri,
        cropRect: NormalizedCropRect? = null,
        rotationQuarterTurns: Int = 0,
    ): String? {
        var oriented: Bitmap? = null
        var rotated: Bitmap? = null
        var cropped: Bitmap? = null
        var finalBitmap: Bitmap? = null
        var tempFile: File? = null
        return try {
            val decodeTargetEdge = if (cropRect != null) {
                val n = cropRect.normalized()
                val maxFraction = max(n.right - n.left, n.bottom - n.top).coerceAtLeast(0.25f)
                (MAX_STORED_EDGE_PX / maxFraction).roundToInt()
                    .coerceIn(MAX_STORED_EDGE_PX, MAX_CROP_SOURCE_EDGE_PX)
            } else {
                MAX_STORED_EDGE_PX
            }

            oriented = decodeExifOrientedBitmap(context, uri, decodeTargetEdge) ?: return null

            rotated = rotateClockwise(oriented, rotationQuarterTurns)
            if (rotated !== oriented) {
                oriented.recycle()
                oriented = null
            }

            cropped = if (cropRect != null) {
                val rect = computePixelCropRect(rotated.width, rotated.height, cropRect)
                Bitmap.createBitmap(rotated, rect.left, rect.top, rect.width, rect.height)
            } else {
                rotated
            }
            if (cropped !== rotated) {
                rotated.recycle()
                rotated = null
            }

            finalBitmap = scaleDownIfNeeded(cropped, MAX_STORED_EDGE_PX)
            if (finalBitmap !== cropped) {
                cropped.recycle()
                cropped = null
            }

            val themesDir = File(context.filesDir, THEMES_DIR_NAME).apply { mkdirs() }
            val timestamp = System.currentTimeMillis()
            val targetFile = File(themesDir, "$FILE_PREFIX$timestamp$FILE_EXTENSION")
            tempFile = File(themesDir, ".tmp_$FILE_PREFIX$timestamp$FILE_EXTENSION")
            val activeTempFile = tempFile
            FileOutputStream(activeTempFile).use { out ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    activeTempFile.delete()
                    return null
                }
            }
            if (!activeTempFile.renameTo(targetFile)) {
                activeTempFile.copyTo(targetFile, overwrite = true)
                activeTempFile.delete()
            }
            targetFile.absolutePath
        } catch (_: Exception) {
            tempFile?.delete()
            null
        } finally {
            finalBitmap?.takeIf { !it.isRecycled }?.recycle()
            cropped?.takeIf { !it.isRecycled }?.recycle()
            rotated?.takeIf { !it.isRecycled }?.recycle()
            oriented?.takeIf { !it.isRecycled }?.recycle()
        }
    }

    private fun decodeExifOrientedBitmap(
        context: Context,
        uri: Uri,
        targetMaxEdgePx: Int,
    ): Bitmap? {
        var decoded: Bitmap? = null
        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            // decodeStream with inJustDecodeBounds=true always returns null, so check openInputStream itself.
            val boundsStream = resolver.openInputStream(uri) ?: return null
            boundsStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }

            val srcWidth = bounds.outWidth
            val srcHeight = bounds.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) return null

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(srcWidth, srcHeight, targetMaxEdgePx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val orientation = resolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val oriented = applyExifOrientation(decoded, orientation)
            if (oriented !== decoded) {
                decoded.recycle()
                decoded = null
            }
            oriented
        } catch (_: Exception) {
            decoded?.takeIf { !it.isRecycled }?.recycle()
            null
        }
    }

    /** Deletes previously stored custom background files in `filesDir/themes/`, preserving [keepPath]. */
    fun cleanupOtherImages(context: Context, keepPath: String?) {
        cleanupOtherImages(context, setOfNotNull(keepPath))
    }

    /** Deletes previously stored custom background files in `filesDir/themes/`, preserving all [keepPaths]. */
    fun cleanupOtherImages(context: Context, keepPaths: Set<String>) {
        runCatching {
            val themesDir = File(context.filesDir, THEMES_DIR_NAME)
            if (!themesDir.exists()) return
            val keepAbsolutePaths = keepPaths
                .mapNotNull { it.trim().takeIf(String::isNotEmpty)?.let { path -> File(path).absolutePath } }
                .toSet()
            deleteOtherBackgroundFiles(themesDir, keepAbsolutePaths = keepAbsolutePaths)
        }
    }

    fun deleteImageFile(imagePath: String?) {
        if (imagePath.isNullOrBlank()) return
        runCatching {
            val file = File(imagePath)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun clearAllImages(context: Context) {
        runCatching {
            val themesDir = File(context.filesDir, THEMES_DIR_NAME)
            if (!themesDir.exists()) return
            deleteOtherBackgroundFiles(themesDir, keepAbsolutePaths = emptySet())
        }
    }

    fun loadBitmap(
        imagePath: String?,
        blur: Boolean,
        maxEdgePx: Int = MAX_STORED_EDGE_PX,
    ): Bitmap? {
        if (imagePath.isNullOrBlank()) return null
        var decoded: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            val file = File(imagePath)
            if (!file.exists() || !file.isFile) return null

            val targetMaxEdge = if (blur) min(maxEdgePx, MAX_BLUR_INPUT_EDGE_PX) else maxEdgePx
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, targetMaxEdge)
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = blur
            }
            decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            scaled = scaleDownIfNeeded(decoded, targetMaxEdge)
            if (scaled !== decoded) {
                decoded.recycle()
                decoded = null
            }
            val result = if (!blur) scaled else stackBlur(scaled, BLUR_RADIUS)
            scaled = null
            decoded = null
            result
        } catch (_: Exception) {
            scaled?.takeIf { !it.isRecycled }?.recycle()
            decoded?.takeIf { !it.isRecycled }?.recycle()
            null
        }
    }

    internal fun deleteOtherBackgroundFiles(dir: File, keepAbsolutePaths: Set<String>) {
        dir.listFiles()?.forEach { child ->
            if (child.isFile &&
                child.name.startsWith(FILE_PREFIX) &&
                child.absolutePath !in keepAbsolutePaths
            ) {
                child.delete()
            }
        }
    }

    private fun computeSampleSize(width: Int, height: Int, maxEdgePx: Int): Int {
        var sample = 1
        while (max(width / sample, height / sample) > maxEdgePx * 2) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val maxDim = max(bitmap.width, bitmap.height)
        if (maxDim <= maxEdgePx) return bitmap
        val ratio = maxEdgePx.toFloat() / maxDim.toFloat()
        val dstW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val dstH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, dstW, dstH, true)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /** Fast pure-Kotlin Mario Klingemann integer StackBlur (works uniformly on API 26+). */
    private fun stackBlur(source: Bitmap, radius: Int): Bitmap {
        if (radius < 1) return source
        val bitmap = if (source.isMutable && source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)?.also {
                if (it !== source) source.recycle()
            } ?: return source
        }

        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1

        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vmin = IntArray(max(w, h))

        var divSum = (div + 1) shr 1
        divSum *= divSum
        val dv = IntArray(256 * divSum)
        for (i in dv.indices) {
            dv[i] = i / divSum
        }

        val stack = Array(div) { IntArray(3) }
        val r1 = radius + 1

        var yw = 0
        var yi = 0
        for (y in 0 until h) {
            var rInSum = 0
            var gInSum = 0
            var bInSum = 0
            var rOutSum = 0
            var gOutSum = 0
            var bOutSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0

            for (i in -radius..radius) {
                val p = pixels[yi + min(wm, max(i, 0))]
                val sir = stack[i + radius]
                sir[0] = (p and 0xFF0000) shr 16
                sir[1] = (p and 0x00FF00) shr 8
                sir[2] = p and 0x0000FF
                val rbs = r1 - kotlin.math.abs(i)
                rSum += sir[0] * rbs
                gSum += sir[1] * rbs
                bSum += sir[2] * rbs
                if (i > 0) {
                    rInSum += sir[0]
                    gInSum += sir[1]
                    bInSum += sir[2]
                } else {
                    rOutSum += sir[0]
                    gOutSum += sir[1]
                    bOutSum += sir[2]
                }
            }
            var stackPointer = radius
            for (x in 0 until w) {
                r[yi] = dv[rSum]
                g[yi] = dv[gSum]
                b[yi] = dv[bSum]

                rSum -= rOutSum
                gSum -= gOutSum
                bSum -= bOutSum

                val stackStart = (stackPointer - radius + div) % div
                val sir = stack[stackStart]
                rOutSum -= sir[0]
                gOutSum -= sir[1]
                bOutSum -= sir[2]

                if (y == 0) {
                    vmin[x] = min(x + radius + 1, wm)
                }
                val p = pixels[yw + vmin[x]]
                sir[0] = (p and 0xFF0000) shr 16
                sir[1] = (p and 0x00FF00) shr 8
                sir[2] = p and 0x0000FF

                rInSum += sir[0]
                gInSum += sir[1]
                bInSum += sir[2]

                rSum += rInSum
                gSum += gInSum
                bSum += bInSum

                stackPointer = (stackPointer + 1) % div
                val nextSir = stack[stackPointer]

                rOutSum += nextSir[0]
                gOutSum += nextSir[1]
                bOutSum += nextSir[2]

                rInSum -= nextSir[0]
                gInSum -= nextSir[1]
                bInSum -= nextSir[2]

                yi++
            }
            yw += w
        }

        for (x in 0 until w) {
            var rInSum = 0
            var gInSum = 0
            var bInSum = 0
            var rOutSum = 0
            var gOutSum = 0
            var bOutSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            var yp = -radius * w
            for (i in -radius..radius) {
                val idx = max(0, yp) + x
                val sir = stack[i + radius]
                sir[0] = r[idx]
                sir[1] = g[idx]
                sir[2] = b[idx]
                val rbs = r1 - kotlin.math.abs(i)
                rSum += sir[0] * rbs
                gSum += sir[1] * rbs
                bSum += sir[2] * rbs
                if (i > 0) {
                    rInSum += sir[0]
                    gInSum += sir[1]
                    bInSum += sir[2]
                } else {
                    rOutSum += sir[0]
                    gOutSum += sir[1]
                    bOutSum += sir[2]
                }
                if (i < hm) {
                    yp += w
                }
            }
            var yiCol = x
            var stackPointer = radius
            for (y in 0 until h) {
                pixels[yiCol] = (0xFF shl 24) or (dv[rSum] shl 16) or (dv[gSum] shl 8) or dv[bSum]

                rSum -= rOutSum
                gSum -= gOutSum
                bSum -= bOutSum

                val stackStart = (stackPointer - radius + div) % div
                val sir = stack[stackStart]
                rOutSum -= sir[0]
                gOutSum -= sir[1]
                bOutSum -= sir[2]

                if (x == 0) {
                    vmin[y] = min(y + r1, hm) * w
                }
                val pIdx = x + vmin[y]
                sir[0] = r[pIdx]
                sir[1] = g[pIdx]
                sir[2] = b[pIdx]

                rInSum += sir[0]
                gInSum += sir[1]
                bInSum += sir[2]

                rSum += rInSum
                gSum += gInSum
                bSum += bInSum

                stackPointer = (stackPointer + 1) % div
                val nextSir = stack[stackPointer]

                rOutSum += nextSir[0]
                gOutSum += nextSir[1]
                bOutSum += nextSir[2]

                rInSum -= nextSir[0]
                gInSum -= nextSir[1]
                bInSum -= nextSir[2]

                yiCol += w
            }
        }

        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        return bitmap
    }
}
