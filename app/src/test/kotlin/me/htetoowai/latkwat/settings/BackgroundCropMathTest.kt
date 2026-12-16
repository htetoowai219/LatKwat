package me.htetoowai.latkwat.settings

import androidx.compose.ui.geometry.Offset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.ui.CustomBackgroundImageStore
import me.htetoowai.latkwat.ui.NormalizedCropRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundCropMathTest {

    @Test
    fun `keyboard crop aspect ratio reflects height preset and bottom padding`() {
        val compactRatio = computeKeyboardCropAspectRatio(
            screenWidthDp = 400,
            screenHeightDp = 860,
            keyboardHeightPreset = KeyboardHeightPreset.COMPACT,
            keyboardBottomPaddingDp = 0,
        )
        val normalRatio = computeKeyboardCropAspectRatio(
            screenWidthDp = 400,
            screenHeightDp = 860,
            keyboardHeightPreset = KeyboardHeightPreset.NORMAL,
            keyboardBottomPaddingDp = 0,
        )
        val tallWithPaddingRatio = computeKeyboardCropAspectRatio(
            screenWidthDp = 400,
            screenHeightDp = 860,
            keyboardHeightPreset = KeyboardHeightPreset.TALL,
            keyboardBottomPaddingDp = 24,
        )

        assertTrue(compactRatio > normalRatio)
        assertTrue(normalRatio > tallWithPaddingRatio)

        // Landscape screen dimensions still use portrait width so crop matches portrait keyboard.
        val landscapeSameAsPortrait = computeKeyboardCropAspectRatio(
            screenWidthDp = 860,
            screenHeightDp = 400,
            keyboardHeightPreset = KeyboardHeightPreset.NORMAL,
            keyboardBottomPaddingDp = 0,
        )
        assertEquals(normalRatio, landscapeSameAsPortrait, 0.0001f)
    }

    @Test
    fun `crop viewport geometry centers, clamps pan, zooms around centroid, and maps normalized rect`() {
        val geometry = CropViewportGeometry.compute(
            stageWidth = 1000f,
            stageHeight = 1400f,
            marginPx = 50f,
            targetAspectRatio = 1.5f,
            imageWidth = 3000f,
            imageHeight = 1000f,
        )
        assertNotNull(geometry)
        requireNotNull(geometry)

        // Crop box: availW = 900, availH = 1300 -> 900 x 600
        assertEquals(900f, geometry.cropWidth, 0.01f)
        assertEquals(600f, geometry.cropHeight, 0.01f)

        // Image is 3:1, crop is 1.5:1 -> at zoom 1x, drawn is 1800 x 600, middle 50% horizontally
        val centered = geometry.toNormalizedCropRect(
            offset = Offset.Zero,
            imageWidth = 3000f,
            imageHeight = 1000f,
            userZoom = 1f,
        )
        assertEquals(0.25f, centered.left, 0.001f)
        assertEquals(0.75f, centered.right, 0.001f)
        assertEquals(0f, centered.top, 0.001f)
        assertEquals(1f, centered.bottom, 0.001f)

        // Panning beyond edge clamps cleanly so image never uncovers crop frame
        val pannedFarLeft = geometry.toNormalizedCropRect(
            offset = Offset(5000f, 5000f),
            imageWidth = 3000f,
            imageHeight = 1000f,
            userZoom = 1f,
        )
        assertEquals(0f, pannedFarLeft.left, 0.001f)
        assertEquals(0.5f, pannedFarLeft.right, 0.001f)

        // Zooming 2x doubles coverage precision and allows vertical panning
        val (zoom2, offset2) = geometry.zoomAround(
            currentOffset = Offset.Zero,
            currentZoom = 1f,
            zoomFactor = 2f,
            pan = Offset(0f, -150f),
            centroidInStage = Offset(500f, 700f),
            imageWidth = 3000f,
            imageHeight = 1000f,
        )
        assertEquals(2f, zoom2, 0.001f)
        assertEquals(-150f, offset2.y, 0.01f)
        val zoomedRect = geometry.toNormalizedCropRect(
            offset = offset2,
            imageWidth = 3000f,
            imageHeight = 1000f,
            userZoom = zoom2,
        )
        assertEquals(0.25f, zoomedRect.right - zoomedRect.left, 0.001f)
        assertEquals(0.5f, zoomedRect.bottom - zoomedRect.top, 0.001f)
        assertEquals(0.375f, zoomedRect.top, 0.001f)
        assertEquals(0.875f, zoomedRect.bottom, 0.001f)
    }

    @Test
    fun `computePixelCropRect and normalizeQuarterTurns clamp safely`() {
        assertEquals(0, CustomBackgroundImageStore.normalizeQuarterTurns(4))
        assertEquals(3, CustomBackgroundImageStore.normalizeQuarterTurns(-1))
        assertEquals(1, CustomBackgroundImageStore.normalizeQuarterTurns(5))

        val pixel = CustomBackgroundImageStore.computePixelCropRect(
            imageWidth = 2000,
            imageHeight = 1000,
            crop = NormalizedCropRect(0.25f, 0.1f, 0.75f, 0.9f),
        )
        assertEquals(500, pixel.left)
        assertEquals(100, pixel.top)
        assertEquals(1000, pixel.width)
        assertEquals(800, pixel.height)

        val clamped = CustomBackgroundImageStore.computePixelCropRect(
            imageWidth = 100,
            imageHeight = 100,
            crop = NormalizedCropRect(1.5f, -0.5f, 2f, 0f),
        )
        assertTrue(clamped.left in 0 until 100)
        assertTrue(clamped.top in 0 until 100)
        assertTrue(clamped.width >= 1 && clamped.left + clamped.width <= 100)
        assertTrue(clamped.height >= 1 && clamped.top + clamped.height <= 100)
    }
}
