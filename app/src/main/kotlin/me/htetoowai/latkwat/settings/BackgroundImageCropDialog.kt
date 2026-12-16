package me.htetoowai.latkwat.settings

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.ui.CustomBackgroundImageStore
import me.htetoowai.latkwat.ui.KeyboardView
import me.htetoowai.latkwat.ui.NormalizedCropRect

private const val KEYBOARD_TOP_STRIP_HEIGHT_DP = 42f
private const val MAX_CROP_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.2f

internal fun computeKeyboardTotalHeightDp(
    keyboardHeightPreset: KeyboardHeightPreset,
    keyboardBottomPaddingDp: Int,
): Float =
    KEYBOARD_TOP_STRIP_HEIGHT_DP +
        KeyboardView.DEFAULT_ROW_COUNT * keyboardHeightPreset.portraitRowHeightDp +
        KeyboardView.TOP_BOTTOM_PADDING_DP * 2f +
        ImePreferences.clampBottomPaddingDp(keyboardBottomPaddingDp).toFloat()

internal fun computeKeyboardCropAspectRatio(
    screenWidthDp: Int,
    screenHeightDp: Int,
    keyboardHeightPreset: KeyboardHeightPreset,
    keyboardBottomPaddingDp: Int,
): Float {
    val portraitWidthDp = min(screenWidthDp, screenHeightDp).coerceAtLeast(320).toFloat()
    val totalHeightDp = computeKeyboardTotalHeightDp(keyboardHeightPreset, keyboardBottomPaddingDp)
    return (portraitWidthDp / totalHeightDp).coerceIn(0.8f, 2.5f)
}

/** Pure viewport geometry linking stage bounds, keyboard crop frame, pan offset, and normalized crop rect. */
internal data class CropViewportGeometry(
    val stageWidth: Float,
    val stageHeight: Float,
    val cropWidth: Float,
    val cropHeight: Float,
    val cropLeft: Float,
    val cropTop: Float,
    val baseScale: Float,
) {
    val cropRight: Float get() = cropLeft + cropWidth
    val cropBottom: Float get() = cropTop + cropHeight

    fun drawnSize(imageWidth: Float, imageHeight: Float, userZoom: Float): Size {
        val scale = baseScale * userZoom
        return Size(imageWidth * scale, imageHeight * scale)
    }

    fun clampOffset(
        offset: Offset,
        imageWidth: Float,
        imageHeight: Float,
        userZoom: Float,
    ): Offset {
        val drawn = drawnSize(imageWidth, imageHeight, userZoom)
        val maxX = ((drawn.width - cropWidth) * 0.5f).coerceAtLeast(0f)
        val maxY = ((drawn.height - cropHeight) * 0.5f).coerceAtLeast(0f)
        return Offset(
            x = offset.x.coerceIn(-maxX, maxX),
            y = offset.y.coerceIn(-maxY, maxY),
        )
    }

    fun zoomAround(
        currentOffset: Offset,
        currentZoom: Float,
        zoomFactor: Float,
        pan: Offset,
        centroidInStage: Offset,
        imageWidth: Float,
        imageHeight: Float,
    ): Pair<Float, Offset> {
        val nextZoom = (currentZoom * zoomFactor).coerceIn(1f, MAX_CROP_ZOOM)
        val appliedFactor = if (currentZoom > 0f) nextZoom / currentZoom else 1f
        val relCentroid = Offset(
            x = centroidInStage.x - stageWidth * 0.5f,
            y = centroidInStage.y - stageHeight * 0.5f,
        )
        val rawOffset = (currentOffset - relCentroid) * appliedFactor + relCentroid + pan
        val clamped = clampOffset(rawOffset, imageWidth, imageHeight, nextZoom)
        return nextZoom to clamped
    }

    fun toNormalizedCropRect(
        offset: Offset,
        imageWidth: Float,
        imageHeight: Float,
        userZoom: Float,
    ): NormalizedCropRect {
        val clamped = clampOffset(offset, imageWidth, imageHeight, userZoom)
        val drawn = drawnSize(imageWidth, imageHeight, userZoom)
        if (drawn.width <= 0f || drawn.height <= 0f) {
            return NormalizedCropRect(0f, 0f, 1f, 1f)
        }
        val imgLeftRel = clamped.x - drawn.width * 0.5f
        val imgTopRel = clamped.y - drawn.height * 0.5f
        val cropLeftRel = -cropWidth * 0.5f
        val cropTopRel = -cropHeight * 0.5f
        val cropRightRel = cropWidth * 0.5f
        val cropBottomRel = cropHeight * 0.5f
        return NormalizedCropRect(
            left = ((cropLeftRel - imgLeftRel) / drawn.width).coerceIn(0f, 1f),
            top = ((cropTopRel - imgTopRel) / drawn.height).coerceIn(0f, 1f),
            right = ((cropRightRel - imgLeftRel) / drawn.width).coerceIn(0f, 1f),
            bottom = ((cropBottomRel - imgTopRel) / drawn.height).coerceIn(0f, 1f),
        ).normalized()
    }

    companion object {
        fun compute(
            stageWidth: Float,
            stageHeight: Float,
            marginPx: Float,
            targetAspectRatio: Float,
            imageWidth: Float,
            imageHeight: Float,
        ): CropViewportGeometry? {
            if (stageWidth <= 0f || stageHeight <= 0f || imageWidth <= 0f || imageHeight <= 0f) {
                return null
            }
            val availW = (stageWidth - marginPx * 2f).coerceAtLeast(1f)
            val availH = (stageHeight - marginPx * 2f).coerceAtLeast(1f)
            val cropW: Float
            val cropH: Float
            if (availW / availH > targetAspectRatio) {
                cropH = availH
                cropW = cropH * targetAspectRatio
            } else {
                cropW = availW
                cropH = cropW / targetAspectRatio
            }
            val baseScale = max(cropW / imageWidth, cropH / imageHeight)
            return CropViewportGeometry(
                stageWidth = stageWidth,
                stageHeight = stageHeight,
                cropWidth = cropW,
                cropHeight = cropH,
                cropLeft = (stageWidth - cropW) * 0.5f,
                cropTop = (stageHeight - cropH) * 0.5f,
                baseScale = baseScale,
            )
        }
    }
}

/**
 * Full-screen interactive cropper locked to the user's portrait keyboard aspect ratio so
 * the selected area matches what [ImeContainerView] displays behind keys.
 */
@Composable
fun BackgroundImageCropDialog(
    sourceUri: Uri,
    keyboardHeightPreset: KeyboardHeightPreset,
    keyboardBottomPaddingDp: Int,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onLoadFailed: () -> Unit,
    onConfirmCrop: (cropRect: NormalizedCropRect, rotationQuarterTurns: Int) -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current

    val targetAspectRatio = remember(
        configuration.screenWidthDp,
        configuration.screenHeightDp,
        keyboardHeightPreset,
        keyboardBottomPaddingDp,
    ) {
        computeKeyboardCropAspectRatio(
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
            keyboardHeightPreset = keyboardHeightPreset,
            keyboardBottomPaddingDp = keyboardBottomPaddingDp,
        )
    }
    val stripHeightFraction = remember(keyboardHeightPreset, keyboardBottomPaddingDp) {
        val total = computeKeyboardTotalHeightDp(keyboardHeightPreset, keyboardBottomPaddingDp)
        (KEYBOARD_TOP_STRIP_HEIGHT_DP / total).coerceIn(0.05f, 0.35f)
    }

    var basePreviewBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(sourceUri) { mutableStateOf(true) }

    LaunchedEffect(sourceUri) {
        isLoading = true
        val loaded = withContext(Dispatchers.IO) {
            CustomBackgroundImageStore.loadCropPreviewBitmap(context, sourceUri)
        }
        if (loaded == null) {
            onLoadFailed()
        } else {
            basePreviewBitmap = loaded
            isLoading = false
        }
    }

    var rotationQuarterTurns by remember(sourceUri) { mutableIntStateOf(0) }
    var userZoom by remember(sourceUri) { mutableFloatStateOf(1f) }
    var panOffset by remember(sourceUri) { mutableStateOf(Offset.Zero) }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }

    val activeBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = basePreviewBitmap,
        key2 = rotationQuarterTurns,
    ) {
        val base = basePreviewBitmap
        value = when {
            base == null -> null
            rotationQuarterTurns == 0 -> base
            else -> withContext(Dispatchers.Default) {
                CustomBackgroundImageStore.rotateClockwise(base, rotationQuarterTurns)
            }
        }
    }
    val activeImageBitmap = remember(activeBitmap) { activeBitmap?.asImageBitmap() }

    val marginPx = with(density) { 24.dp.toPx() }
    val geometry = remember(stageSize, activeImageBitmap, targetAspectRatio, marginPx) {
        val img = activeImageBitmap ?: return@remember null
        CropViewportGeometry.compute(
            stageWidth = stageSize.width.toFloat(),
            stageHeight = stageSize.height.toFloat(),
            marginPx = marginPx,
            targetAspectRatio = targetAspectRatio,
            imageWidth = img.width.toFloat(),
            imageHeight = img.height.toFloat(),
        )
    }

    val latestGeometry by rememberUpdatedState(geometry)
    val latestImage by rememberUpdatedState(activeImageBitmap)
    val latestZoom by rememberUpdatedState(userZoom)
    val latestOffset by rememberUpdatedState(panOffset)
    val latestIsSaving by rememberUpdatedState(isSaving)
    val view = LocalView.current

    BackHandler(enabled = true) {
        if (!isSaving) onDismiss()
    }

    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        val prevLightNav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (prevLightStatus != null) controller.isAppearanceLightStatusBars = prevLightStatus
            if (prevLightNav != null) controller.isAppearanceLightNavigationBars = prevLightNav
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {},
        color = Color(0xFF0B0E14),
        contentColor = Color.White,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                    ) {
                        Text(
                            text = stringResource(R.string.custom_theme_crop_cancel),
                            color = Color.White.copy(alpha = if (isSaving) 0.4f else 0.9f),
                        )
                    }
                    Text(
                        text = stringResource(R.string.custom_theme_crop_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Button(
                        onClick = {
                            val g = geometry ?: return@Button
                            val img = activeImageBitmap ?: return@Button
                            val cropRect = g.toNormalizedCropRect(
                                offset = panOffset,
                                imageWidth = img.width.toFloat(),
                                imageHeight = img.height.toFloat(),
                                userZoom = userZoom,
                            )
                            onConfirmCrop(cropRect, rotationQuarterTurns)
                        },
                        enabled = !isLoading && !isSaving && geometry != null && activeImageBitmap != null,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Text(text = stringResource(R.string.custom_theme_crop_saving))
                        } else {
                            Text(text = stringResource(R.string.custom_theme_crop_apply))
                        }
                    }
                }

                // Crop stage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onSizeChanged { stageSize = it }
                        .pointerInput(sourceUri) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                if (latestIsSaving) return@detectTransformGestures
                                val g = latestGeometry ?: return@detectTransformGestures
                                val img = latestImage ?: return@detectTransformGestures
                                val (nextZoom, nextOffset) = g.zoomAround(
                                    currentOffset = latestOffset,
                                    currentZoom = latestZoom,
                                    zoomFactor = zoom,
                                    pan = pan,
                                    centroidInStage = centroid,
                                    imageWidth = img.width.toFloat(),
                                    imageHeight = img.height.toFloat(),
                                )
                                userZoom = nextZoom
                                panOffset = nextOffset
                            }
                        }
                        .pointerInput(sourceUri) {
                            detectTapGestures(
                                onDoubleTap = { tapPos ->
                                    if (latestIsSaving) return@detectTapGestures
                                    val g = latestGeometry ?: return@detectTapGestures
                                    val img = latestImage ?: return@detectTapGestures
                                    if (latestZoom > 1.05f) {
                                        userZoom = 1f
                                        panOffset = Offset.Zero
                                    } else {
                                        val (nextZoom, nextOffset) = g.zoomAround(
                                            currentOffset = latestOffset,
                                            currentZoom = latestZoom,
                                            zoomFactor = DOUBLE_TAP_ZOOM / latestZoom,
                                            pan = Offset.Zero,
                                            centroidInStage = tapPos,
                                            imageWidth = img.width.toFloat(),
                                            imageHeight = img.height.toFloat(),
                                        )
                                        userZoom = nextZoom
                                        panOffset = nextOffset
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val img = activeImageBitmap
                    val g = geometry
                    if (isLoading || img == null || g == null) {
                        CircularProgressIndicator(color = Color.White)
                    } else {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val clamped = g.clampOffset(
                                offset = panOffset,
                                imageWidth = img.width.toFloat(),
                                imageHeight = img.height.toFloat(),
                                userZoom = userZoom,
                            )
                            val drawn = g.drawnSize(
                                imageWidth = img.width.toFloat(),
                                imageHeight = img.height.toFloat(),
                                userZoom = userZoom,
                            )
                            val dstLeft = (size.width * 0.5f + clamped.x - drawn.width * 0.5f).roundToInt()
                            val dstTop = (size.height * 0.5f + clamped.y - drawn.height * 0.5f).roundToInt()
                            val dstW = drawn.width.roundToInt().coerceAtLeast(1)
                            val dstH = drawn.height.roundToInt().coerceAtLeast(1)

                            clipRect {
                                drawImage(
                                    image = img,
                                    dstOffset = IntOffset(dstLeft, dstTop),
                                    dstSize = IntSize(dstW, dstH),
                                )
                            }

                            drawCropOverlay(
                                geometry = g,
                                stripHeightFraction = stripHeightFraction,
                                borderStrokePx = 1.5.dp.toPx(),
                                cornerStrokePx = 3.dp.toPx(),
                                cornerLenPx = 18.dp.toPx(),
                                gridStrokePx = 1.dp.toPx(),
                            )
                        }
                    }
                }

                // Bottom controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF12161F))
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.custom_theme_crop_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                rotationQuarterTurns = (rotationQuarterTurns + 1) % 4
                                userZoom = 1f
                                panOffset = Offset.Zero
                            },
                            enabled = !isLoading && !isSaving,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.custom_theme_crop_rotate),
                                color = Color.White,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                rotationQuarterTurns = 0
                                userZoom = 1f
                                panOffset = Offset.Zero
                            },
                            enabled = !isLoading && !isSaving,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.custom_theme_crop_reset),
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }

private fun DrawScope.drawCropOverlay(
    geometry: CropViewportGeometry,
    stripHeightFraction: Float,
    borderStrokePx: Float,
    cornerStrokePx: Float,
    cornerLenPx: Float,
    gridStrokePx: Float,
) {
    val left = geometry.cropLeft
    val top = geometry.cropTop
    val right = geometry.cropRight
    val bottom = geometry.cropBottom
    val w = geometry.cropWidth
    val h = geometry.cropHeight

    // Dim area outside the crop frame
    clipRect(left = left, top = top, right = right, bottom = bottom, clipOp = ClipOp.Difference) {
        drawRect(color = Color.Black.copy(alpha = 0.62f))
    }

    // Rule-of-thirds grid inside crop frame
    val gridColor = Color.White.copy(alpha = 0.24f)
    for (i in 1..2) {
        val x = left + w * (i / 3f)
        drawLine(gridColor, Offset(x, top), Offset(x, bottom), strokeWidth = gridStrokePx)
        val y = top + h * (i / 3f)
        drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = gridStrokePx)
    }

    // Subtle dashed line marking where the top candidate strip meets the keys
    val stripDividerY = top + h * stripHeightFraction
    drawLine(
        color = Color.White.copy(alpha = 0.40f),
        start = Offset(left, stripDividerY),
        end = Offset(right, stripDividerY),
        strokeWidth = gridStrokePx,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
    )

    // Outer frame border
    drawRect(
        color = Color.White.copy(alpha = 0.9f),
        topLeft = Offset(left, top),
        size = Size(w, h),
        style = Stroke(width = borderStrokePx),
    )

    // Crisp corner L-brackets
    val cLen = min(cornerLenPx, min(w, h) * 0.3f)
    val cColor = Color.White
    // Top-left
    drawLine(cColor, Offset(left, top), Offset(left + cLen, top), strokeWidth = cornerStrokePx)
    drawLine(cColor, Offset(left, top), Offset(left, top + cLen), strokeWidth = cornerStrokePx)
    // Top-right
    drawLine(cColor, Offset(right - cLen, top), Offset(right, top), strokeWidth = cornerStrokePx)
    drawLine(cColor, Offset(right, top), Offset(right, top + cLen), strokeWidth = cornerStrokePx)
    // Bottom-left
    drawLine(cColor, Offset(left, bottom - cLen), Offset(left, bottom), strokeWidth = cornerStrokePx)
    drawLine(cColor, Offset(left, bottom), Offset(left + cLen, bottom), strokeWidth = cornerStrokePx)
    // Bottom-right
    drawLine(cColor, Offset(right - cLen, bottom), Offset(right, bottom), strokeWidth = cornerStrokePx)
    drawLine(cColor, Offset(right, bottom - cLen), Offset(right, bottom), strokeWidth = cornerStrokePx)
}
