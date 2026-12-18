package me.htetoowai.latkwat.prefs

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipException
import me.htetoowai.latkwat.updater.PureJsonReader

/** Portable custom theme payload serialized by [ThemeShareCodec] (`schemaVersion = 1`). */
data class SharedThemePayload(
    val schemaVersion: Int = ThemeShareCodec.SCHEMA_VERSION,
    val colors: CustomThemeColors = CustomThemeColors.Default,
    val keyCornerRadiusDp: Int = KeyCornerRadius.DEFAULT_DP,
    val keySpacing: KeySpacingPreset = KeySpacingPreset.NORMAL,
    val keyDepthEnabled: Boolean = false,
    val showKeyBorders: Boolean = true,
    val blurEnabled: Boolean = false,
    val imageDimPercent: Int = CustomThemeBackdropConfig.DEFAULT_IMAGE_DIM_PERCENT,
    val blurOpacityPercent: Int = CustomThemeBackdropConfig.DEFAULT_BLUR_OPACITY_PERCENT,
    val name: String? = null,
    val spacebarText: String = "",
)

/** Structured failure codes for malformed, unsupported, or oversized shared theme payloads. */
enum class ThemeImportError {
    EMPTY_INPUT,
    PAYLOAD_TOO_LARGE,
    INVALID_PREFIX_OR_ENCODING,
    CORRUPT_ARCHIVE,
    MALFORMED_JSON,
    UNSUPPORTED_SCHEMA_VERSION,
    INVALID_COLOR,
    INVALID_ENUM,
    MISSING_REQUIRED_FIELD,
}

/** Result of parsing and validating an `LKTHEME1:` share code or `.json` theme backup. */
sealed interface ThemeImportResult {
    data class Success(val payload: SharedThemePayload) : ThemeImportResult
    data class Error(val reason: ThemeImportError, val detail: String) : ThemeImportResult
}

/**
 * Pure-Kotlin offline encoder/decoder for `LKTHEME1:` share codes (`GZIP` + URL-safe `Base64`)
 * and `.json` theme backups (`schemaVersion == 1`).
 */
object ThemeShareCodec {
    const val SHARE_CODE_PREFIX = "LKTHEME1:"
    const val SCHEMA_VERSION = 1
    const val MAX_SHARE_CODE_CHARS = 8 * 1024
    const val MAX_DECOMPRESSED_BYTES = 16 * 1024
    const val MAX_JSON_CHARS = 32 * 1024

    fun encodeShareCode(payload: SharedThemePayload): String {
        val compactJson = encodeJson(payload, pretty = false)
        val compressed = gzipCompress(compactJson.toByteArray(StandardCharsets.UTF_8))
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
        return SHARE_CODE_PREFIX + encoded
    }

    fun decodeShareCode(raw: String): ThemeImportResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ThemeImportResult.Error(ThemeImportError.EMPTY_INPUT, "Theme code is empty")
        }
        if (trimmed.length > MAX_SHARE_CODE_CHARS) {
            return ThemeImportResult.Error(
                ThemeImportError.PAYLOAD_TOO_LARGE,
                "Theme code exceeds $MAX_SHARE_CODE_CHARS characters",
            )
        }
        if (!trimmed.startsWith(SHARE_CODE_PREFIX)) {
            return ThemeImportResult.Error(
                ThemeImportError.INVALID_PREFIX_OR_ENCODING,
                "Theme code must start with $SHARE_CODE_PREFIX",
            )
        }
        val encodedBody = trimmed.removePrefix(SHARE_CODE_PREFIX).trim()
        if (encodedBody.isEmpty()) {
            return ThemeImportResult.Error(
                ThemeImportError.INVALID_PREFIX_OR_ENCODING,
                "Theme code payload is empty",
            )
        }
        val compressedBytes = try {
            Base64.getUrlDecoder().decode(encodedBody)
        } catch (_: IllegalArgumentException) {
            return ThemeImportResult.Error(
                ThemeImportError.INVALID_PREFIX_OR_ENCODING,
                "Theme code contains invalid Base64 characters",
            )
        }
        val jsonBytes = when (val decompressed = gzipDecompressBounded(compressedBytes)) {
            is DecompressResult.Ok -> decompressed.bytes
            is DecompressResult.TooLarge -> return ThemeImportResult.Error(
                ThemeImportError.PAYLOAD_TOO_LARGE,
                "Decompressed payload exceeds $MAX_DECOMPRESSED_BYTES bytes",
            )
            is DecompressResult.Corrupt -> return ThemeImportResult.Error(
                ThemeImportError.CORRUPT_ARCHIVE,
                "Theme code GZIP data is corrupt",
            )
        }
        val json = jsonBytes.toString(StandardCharsets.UTF_8)
        return decodeJson(json)
    }

    fun encodeJson(payload: SharedThemePayload, pretty: Boolean = true): String {
        val normalizedCornerRadius = KeyCornerRadius.clampDp(payload.keyCornerRadiusDp)
        val normalizedDim = CustomThemeBackdropConfig.clampImageDimPercent(payload.imageDimPercent)
        val normalizedBlurOpacity =
            CustomThemeBackdropConfig.clampBlurOpacityPercent(payload.blurOpacityPercent)
        val sanitizedName = CustomThemeSlotsState.sanitizeOptionalSlotName(payload.name)
        val sanitizedSpacebarText = CustomThemeSlotsState.sanitizeSpacebarText(payload.spacebarText)
        val nl = if (pretty) "\n" else ""
        val i1 = if (pretty) "  " else ""
        val i2 = if (pretty) "    " else ""
        val sp = if (pretty) " " else ""

        return buildString {
            append("{").append(nl)
            append(i1).append("\"schemaVersion\":").append(sp).append(SCHEMA_VERSION).append(",").append(nl)
            if (sanitizedName != null) {
                append(i1).append("\"name\":").append(sp)
                    .append("\"").append(CustomThemeSlotsCodec.escapeJsonString(sanitizedName)).append("\",")
                    .append(nl)
            }
            if (sanitizedSpacebarText.isNotEmpty()) {
                append(i1).append("\"spacebarText\":").append(sp)
                    .append("\"").append(CustomThemeSlotsCodec.escapeJsonString(sanitizedSpacebarText)).append("\",")
                    .append(nl)
            }
            append(i1).append("\"colors\":").append(sp).append("{").append(nl)
            appendColorEntry(i2, sp, "background", payload.colors.background, trailingComma = true, nl = nl)
            appendColorEntry(
                i2,
                sp,
                "candidateStripBackground",
                payload.colors.candidateStripBackground,
                trailingComma = true,
                nl = nl,
            )
            appendColorEntry(i2, sp, "keyColor", payload.colors.keyColor, trailingComma = true, nl = nl)
            appendColorEntry(
                i2,
                sp,
                "modifierKeyColor",
                payload.colors.modifierKeyColor,
                trailingComma = true,
                nl = nl,
            )
            appendColorEntry(i2, sp, "keyBorder", payload.colors.keyBorder, trailingComma = true, nl = nl)
            appendColorEntry(i2, sp, "keyText", payload.colors.keyText, trailingComma = true, nl = nl)
            appendColorEntry(i2, sp, "hintText", payload.colors.hintText, trailingComma = true, nl = nl)
            appendColorEntry(
                i2,
                sp,
                "actionKeyAccent",
                payload.colors.actionKeyAccent,
                trailingComma = true,
                nl = nl,
            )
            appendColorEntry(
                i2,
                sp,
                "keyPressHighlight",
                payload.colors.keyPressHighlight,
                trailingComma = false,
                nl = nl,
            )
            append(i1).append("},").append(nl)
            append(i1).append("\"keyCornerRadiusDp\":").append(sp).append(normalizedCornerRadius).append(",").append(nl)
            append(i1).append("\"keySpacing\":").append(sp).append("\"").append(payload.keySpacing.name).append("\",")
                .append(nl)
            append(i1).append("\"keyDepthEnabled\":").append(sp).append(payload.keyDepthEnabled).append(",").append(nl)
            append(i1).append("\"showKeyBorders\":").append(sp).append(payload.showKeyBorders).append(",").append(nl)
            append(i1).append("\"blurEnabled\":").append(sp).append(payload.blurEnabled).append(",").append(nl)
            append(i1).append("\"imageDimPercent\":").append(sp).append(normalizedDim).append(",").append(nl)
            append(i1).append("\"blurOpacityPercent\":").append(sp).append(normalizedBlurOpacity).append(nl)
            append("}")
        }
    }

    fun decodeJson(rawJson: String): ThemeImportResult {
        if (rawJson.length > MAX_JSON_CHARS) {
            return ThemeImportResult.Error(
                ThemeImportError.PAYLOAD_TOO_LARGE,
                "Theme JSON exceeds $MAX_JSON_CHARS characters",
            )
        }
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return ThemeImportResult.Error(ThemeImportError.EMPTY_INPUT, "Theme JSON is empty")
        }
        val root = PureJsonReader(trimmed).readRootObject()
            ?: return ThemeImportResult.Error(ThemeImportError.MALFORMED_JSON, "Invalid JSON syntax")

        if (!root.containsKey("schemaVersion")) {
            return ThemeImportResult.Error(
                ThemeImportError.MISSING_REQUIRED_FIELD,
                "Missing required field: schemaVersion",
            )
        }
        val rawVersion = root["schemaVersion"]
        if (rawVersion !is Long || rawVersion != SCHEMA_VERSION.toLong()) {
            return ThemeImportResult.Error(
                ThemeImportError.UNSUPPORTED_SCHEMA_VERSION,
                "Unsupported schemaVersion: $rawVersion",
            )
        }

        val rawColors = root["colors"]
            ?: return ThemeImportResult.Error(
                ThemeImportError.MISSING_REQUIRED_FIELD,
                "Missing required field: colors",
            )
        @Suppress("UNCHECKED_CAST")
        val colorsMap = rawColors as? Map<String, Any?>
            ?: return ThemeImportResult.Error(ThemeImportError.MALFORMED_JSON, "colors must be a JSON object")

        val colors = parseColors(colorsMap) ?: return parseColorsError(colorsMap)

        val rawSpacing = root["keySpacing"]
            ?: return ThemeImportResult.Error(
                ThemeImportError.MISSING_REQUIRED_FIELD,
                "Missing required field: keySpacing",
            )
        val spacingStr = rawSpacing as? String
            ?: return ThemeImportResult.Error(ThemeImportError.INVALID_ENUM, "keySpacing must be a string")
        val keySpacing = KeySpacingPreset.parseStrict(spacingStr)
            ?: return ThemeImportResult.Error(
                ThemeImportError.INVALID_ENUM,
                "Unknown keySpacing preset: $spacingStr",
            )

        val keyCornerRadiusDp = readClampedInt(
            root = root,
            key = "keyCornerRadiusDp",
            defaultValue = KeyCornerRadius.DEFAULT_DP,
            clamp = KeyCornerRadius::clampDp,
        ) ?: return ThemeImportResult.Error(
            ThemeImportError.MALFORMED_JSON,
            "keyCornerRadiusDp must be a number",
        )

        val keyDepthEnabled = readBoolean(root, "keyDepthEnabled", false)
            ?: return ThemeImportResult.Error(
                ThemeImportError.MALFORMED_JSON,
                "keyDepthEnabled must be a boolean",
            )

        val showKeyBorders = readBoolean(root, "showKeyBorders", true)
            ?: return ThemeImportResult.Error(
                ThemeImportError.MALFORMED_JSON,
                "showKeyBorders must be a boolean",
            )

        val blurEnabled = readBoolean(root, "blurEnabled", false)
            ?: return ThemeImportResult.Error(
                ThemeImportError.MALFORMED_JSON,
                "blurEnabled must be a boolean",
            )

        val imageDimPercent = readClampedInt(
            root = root,
            key = "imageDimPercent",
            defaultValue = CustomThemeBackdropConfig.DEFAULT_IMAGE_DIM_PERCENT,
            clamp = CustomThemeBackdropConfig::clampImageDimPercent,
        ) ?: return ThemeImportResult.Error(
            ThemeImportError.MALFORMED_JSON,
            "imageDimPercent must be a number",
        )

        val blurOpacityPercent = readClampedInt(
            root = root,
            key = "blurOpacityPercent",
            defaultValue = CustomThemeBackdropConfig.DEFAULT_BLUR_OPACITY_PERCENT,
            clamp = CustomThemeBackdropConfig::clampBlurOpacityPercent,
        ) ?: return ThemeImportResult.Error(
            ThemeImportError.MALFORMED_JSON,
            "blurOpacityPercent must be a number",
        )

        val name = when {
            !root.containsKey("name") || root["name"] == null -> null
            root["name"] is String -> CustomThemeSlotsState.sanitizeOptionalSlotName(root["name"] as String)
            else -> return ThemeImportResult.Error(
                ThemeImportError.MALFORMED_JSON,
                "name must be a string",
            )
        }

        val spacebarText = when {
            !root.containsKey("spacebarText") || root["spacebarText"] == null -> ""
            root["spacebarText"] is String -> CustomThemeSlotsState.sanitizeSpacebarText(root["spacebarText"] as String)
            else -> return ThemeImportResult.Error(
                ThemeImportError.MALFORMED_JSON,
                "spacebarText must be a string",
            )
        }

        return ThemeImportResult.Success(
            SharedThemePayload(
                schemaVersion = SCHEMA_VERSION,
                colors = colors,
                keyCornerRadiusDp = keyCornerRadiusDp,
                keySpacing = keySpacing,
                keyDepthEnabled = keyDepthEnabled,
                showKeyBorders = showKeyBorders,
                blurEnabled = blurEnabled,
                imageDimPercent = imageDimPercent,
                blurOpacityPercent = blurOpacityPercent,
                name = name,
                spacebarText = spacebarText,
            ),
        )
    }

    /** Returns a trimmed valid `LKTHEME1:` string from clipboard text, or `null` otherwise. */
    fun detectShareCode(clipboardText: String?): String? {
        val candidate = clipboardText?.trim()?.takeIf { it.startsWith(SHARE_CODE_PREFIX) } ?: return null
        return if (decodeShareCode(candidate) is ThemeImportResult.Success) candidate else null
    }

    private fun StringBuilder.appendColorEntry(
        indent: String,
        space: String,
        key: String,
        argb: Int,
        trailingComma: Boolean,
        nl: String,
    ) {
        append(indent)
            .append("\"").append(key).append("\":").append(space)
            .append("\"").append(HexColorCodec.format(argb)).append("\"")
        if (trailingComma) append(",")
        append(nl)
    }

    private fun parseColors(colorsMap: Map<String, Any?>): CustomThemeColors? {
        val background = parseStrictHex(colorsMap["background"]) ?: return null
        val candidateStripBackground = parseStrictHex(colorsMap["candidateStripBackground"]) ?: return null
        val keyColor = parseStrictHex(colorsMap["keyColor"]) ?: return null
        val modifierKeyColor = parseStrictHex(colorsMap["modifierKeyColor"]) ?: return null
        val keyBorder = parseStrictHex(colorsMap["keyBorder"]) ?: return null
        val keyText = parseStrictHex(colorsMap["keyText"]) ?: return null
        val hintText = parseStrictHex(colorsMap["hintText"]) ?: return null
        val actionKeyAccent = parseStrictHex(colorsMap["actionKeyAccent"]) ?: return null
        val keyPressHighlight = parseStrictHex(colorsMap["keyPressHighlight"]) ?: return null
        return CustomThemeColors(
            background = background,
            candidateStripBackground = candidateStripBackground,
            keyColor = keyColor,
            modifierKeyColor = modifierKeyColor,
            keyText = keyText,
            hintText = hintText,
            actionKeyAccent = actionKeyAccent,
            keyPressHighlight = keyPressHighlight,
            keyBorder = keyBorder,
        )
    }

    private fun parseColorsError(colorsMap: Map<String, Any?>): ThemeImportResult.Error {
        for (key in REQUIRED_COLOR_KEYS) {
            if (!colorsMap.containsKey(key)) {
                return ThemeImportResult.Error(
                    ThemeImportError.MISSING_REQUIRED_FIELD,
                    "Missing color field: colors.$key",
                )
            }
            if (parseStrictHex(colorsMap[key]) == null) {
                return ThemeImportResult.Error(
                    ThemeImportError.INVALID_COLOR,
                    "Invalid #RRGGBB color at colors.$key",
                )
            }
        }
        return ThemeImportResult.Error(ThemeImportError.INVALID_COLOR, "Invalid color map")
    }

    private fun parseStrictHex(raw: Any?): Int? {
        val text = (raw as? String)?.trim() ?: return null
        if (!text.startsWith("#")) return null
        return HexColorCodec.parse(text)
    }

    private fun readClampedInt(
        root: Map<String, Any?>,
        key: String,
        defaultValue: Int,
        clamp: (Int) -> Int,
    ): Int? {
        if (!root.containsKey(key)) return defaultValue
        val num = root[key] as? Number ?: return null
        val bounded = when (num) {
            is Long -> num.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
            is Int -> num
            is Double -> {
                if (!num.isFinite()) return null
                num.coerceIn(Int.MIN_VALUE.toDouble(), Int.MAX_VALUE.toDouble()).toInt()
            }
            else -> num.toInt()
        }
        return clamp(bounded)
    }

    private fun readBoolean(
        root: Map<String, Any?>,
        key: String,
        defaultValue: Boolean,
    ): Boolean? {
        if (!root.containsKey(key)) return defaultValue
        return root[key] as? Boolean
    }

    private fun gzipCompress(rawBytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { gzip ->
            gzip.write(rawBytes)
        }
        return out.toByteArray()
    }

    private sealed interface DecompressResult {
        data class Ok(val bytes: ByteArray) : DecompressResult
        data object TooLarge : DecompressResult
        data object Corrupt : DecompressResult
    }

    private fun gzipDecompressBounded(compressed: ByteArray): DecompressResult {
        return try {
            GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
                val buffer = ByteArray(1024)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = gzip.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > MAX_DECOMPRESSED_BYTES) {
                        return DecompressResult.TooLarge
                    }
                    out.write(buffer, 0, read)
                }
                DecompressResult.Ok(out.toByteArray())
            }
        } catch (_: ZipException) {
            DecompressResult.Corrupt
        } catch (_: IllegalArgumentException) {
            DecompressResult.Corrupt
        } catch (_: java.io.IOException) {
            DecompressResult.Corrupt
        }
    }

    private val REQUIRED_COLOR_KEYS = listOf(
        "background",
        "candidateStripBackground",
        "keyColor",
        "modifierKeyColor",
        "keyBorder",
        "keyText",
        "hintText",
        "actionKeyAccent",
        "keyPressHighlight",
    )
}
