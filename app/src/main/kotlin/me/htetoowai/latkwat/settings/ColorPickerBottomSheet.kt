package me.htetoowai.latkwat.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.prefs.HexColorCodec

private val PickerCuratedSwatches: List<Int> = listOf(
    0xFF1C1F24.toInt(),
    0xFF2E333B.toInt(),
    0xFF24282F.toInt(),
    0xFF4E5664.toInt(),
    0xFFF3F5F8.toInt(),
    0xFFFFFFFF.toInt(),
    0xFF141619.toInt(),
    0xFF3B5B78.toInt(),
    0xFF9BB5CE.toInt(),
    0xFF5E81AC.toInt(),
    0xFF0D9488.toInt(),
    0xFFF59E0B.toInt(),
    0xFFEF4444.toInt(),
    0xFFEC4899.toInt(),
    0xFF8B5CF6.toInt(),
    0xFF9AA2AE.toInt(),
)

private val HueSpectrumColors: List<Color> = listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000),
)

/**
 * Flat `ModalBottomSheet` color picker containing a 2D Saturation/Brightness field,
 * Hue slider, curated flat swatch row, and bidirectionally synced `#RRGGBB` input.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorPickerBottomSheet(
    slotLabel: String,
    initialColor: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit,
) {
    val initialHsv = remember(initialColor) { rgbToHsv(initialColor) }
    var hue by rememberSaveable(initialColor) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by rememberSaveable(initialColor) { mutableFloatStateOf(initialHsv[1]) }
    var brightness by rememberSaveable(initialColor) { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by rememberSaveable(initialColor) { mutableStateOf(HexColorCodec.format(initialColor)) }

    val parsedColor = HexColorCodec.parse(hexInput)
    val previewArgb = parsedColor ?: hsvToArgb(hue, saturation, brightness)

    val syncFromHsv: (Float, Float, Float) -> Unit = { nextH, nextS, nextV ->
        val clampedH = nextH.coerceIn(0f, 360f)
        val clampedS = nextS.coerceIn(0f, 1f)
        val clampedV = nextV.coerceIn(0f, 1f)
        hue = clampedH
        saturation = clampedS
        brightness = clampedV
        hexInput = HexColorCodec.format(hsvToArgb(clampedH, clampedS, clampedV))
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.custom_theme_dialog_title, slotLabel),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(previewArgb))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(8.dp),
                            ),
                    )
                    Text(
                        text = HexColorCodec.format(previewArgb),
                        style = LatKwatMonoSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SaturationBrightnessPanel(
                hue = hue,
                saturation = saturation,
                brightness = brightness,
                onSaturationBrightnessChanged = { s, v -> syncFromHsv(hue, s, v) },
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.color_picker_hue_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HueSliderBar(
                    hue = hue,
                    onHueChanged = { nextH -> syncFromHsv(nextH, saturation, brightness) },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.color_picker_swatches_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PickerCuratedSwatches.forEach { swatchArgb ->
                        val selected = parsedColor == swatchArgb
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(swatchArgb))
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                    shape = CircleShape,
                                )
                                .clickable {
                                    val hsv = rgbToHsv(swatchArgb)
                                    hue = hsv[0]
                                    saturation = hsv[1]
                                    brightness = hsv[2]
                                    hexInput = HexColorCodec.format(swatchArgb)
                                },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    val normalized = raw.trim()
                    if (normalized.length <= 10) {
                        hexInput = normalized
                        HexColorCodec.parse(normalized)?.let { validArgb ->
                            val hsv = rgbToHsv(validArgb)
                            hue = hsv[0]
                            saturation = hsv[1]
                            brightness = hsv[2]
                        }
                    }
                },
                singleLine = true,
                label = { Text(text = stringResource(R.string.custom_theme_hex_label)) },
                isError = parsedColor == null,
                supportingText = if (parsedColor == null) {
                    { Text(text = stringResource(R.string.custom_theme_hex_error)) }
                } else {
                    null
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { parsedColor?.let(onApply) },
                    enabled = parsedColor != null,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(start = 8.dp),
                ) {
                    Text(text = stringResource(R.string.action_apply))
                }
            }
        }
    }
}

@Composable
private fun SaturationBrightnessPanel(
    hue: Float,
    saturation: Float,
    brightness: Float,
    onSaturationBrightnessChanged: (Float, Float) -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val pureHueColor = remember(hue) { Color(hsvToArgb(hue, 1f, 1f)) }
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val latestOnChanged by rememberUpdatedState(onSaturationBrightnessChanged)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(shape)
            .border(1.dp, borderColor, shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val updateAt: (Offset) -> Unit = { pos ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val s = (pos.x / w).coerceIn(0f, 1f)
                        val v = (1f - (pos.y / h)).coerceIn(0f, 1f)
                        latestOnChanged(s, v)
                    }
                    updateAt(down.position)
                    down.consume()
                    drag(down.id) { change ->
                        updateAt(change.position)
                        change.consume()
                    }
                }
            },
    ) {
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.White, pureHueColor),
            ),
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black),
            ),
        )

        val cx = (saturation.coerceIn(0f, 1f) * size.width).coerceIn(0f, size.width)
        val cy = ((1f - brightness.coerceIn(0f, 1f)) * size.height).coerceIn(0f, size.height)
        val center = Offset(cx, cy)
        val radius = 7.dp.toPx()
        drawCircle(
            color = Color.Black.copy(alpha = 0.65f),
            radius = radius + 1.dp.toPx(),
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(
            color = Color.White,
            radius = radius,
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

@Composable
private fun HueSliderBar(
    hue: Float,
    onHueChanged: (Float) -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val latestOnChanged by rememberUpdatedState(onHueChanged)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .clip(shape)
            .border(1.dp, borderColor, shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val updateAt: (Offset) -> Unit = { pos ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val nextHue = ((pos.x / w).coerceIn(0f, 1f)) * 360f
                        latestOnChanged(nextHue)
                    }
                    updateAt(down.position)
                    down.consume()
                    drag(down.id) { change ->
                        updateAt(change.position)
                        change.consume()
                    }
                }
            },
    ) {
        drawRect(
            brush = Brush.horizontalGradient(colors = HueSpectrumColors),
        )
        val markerX = ((hue.coerceIn(0f, 360f) / 360f) * size.width)
            .coerceIn(3.dp.toPx(), (size.width - 3.dp.toPx()).coerceAtLeast(3.dp.toPx()))
        val markerWidth = 6.dp.toPx()
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(markerX - markerWidth / 2f, 1.dp.toPx()),
            size = Size(markerWidth, (size.height - 2.dp.toPx()).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

private fun rgbToHsv(argb: Int): FloatArray {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val maxChannel = max(r, max(g, b))
    val minChannel = min(r, min(g, b))
    val delta = maxChannel - minChannel

    val h = when {
        delta == 0f -> 0f
        maxChannel == r -> 60f * (((g - b) / delta) % 6f)
        maxChannel == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { raw -> if (raw < 0f) raw + 360f else raw }

    val s = if (maxChannel == 0f) 0f else delta / maxChannel
    return floatArrayOf(h, s, maxChannel)
}

private fun hsvToArgb(h: Float, s: Float, v: Float): Int {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val value = v.coerceIn(0f, 1f)

    val c = value * sat
    val x = c * (1f - abs(((hue / 60f) % 2f) - 1f))
    val m = value - c

    val (r1, g1, b1) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }

    val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
