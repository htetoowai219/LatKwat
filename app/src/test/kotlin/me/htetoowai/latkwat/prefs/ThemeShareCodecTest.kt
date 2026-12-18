package me.htetoowai.latkwat.prefs

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeShareCodecTest {

    private val samplePayload = SharedThemePayload(
        schemaVersion = ThemeShareCodec.SCHEMA_VERSION,
        colors = CustomThemeColors(
            background = 0xFF12161C.toInt(),
            candidateStripBackground = 0xFF1A2029.toInt(),
            keyColor = 0xFF28303D.toInt(),
            modifierKeyColor = 0xFF1F2630.toInt(),
            keyText = 0xFFF2F6FC.toInt(),
            hintText = 0xFF8C97A8.toInt(),
            actionKeyAccent = 0xFF3B82F6.toInt(),
            keyPressHighlight = 0xFF60A5FA.toInt(),
            keyBorder = 0xFF475569.toInt(),
        ),
        keyCornerRadiusDp = 10,
        keySpacing = KeySpacingPreset.SPACIOUS,
        keyDepthEnabled = true,
        showKeyBorders = false,
        blurEnabled = true,
        imageDimPercent = 55,
        blurOpacityPercent = 80,
    )

    @Test
    fun `encodeShareCode and decodeShareCode round-trip complete SharedThemePayload`() {
        val code = ThemeShareCodec.encodeShareCode(samplePayload)
        assertTrue(code.startsWith(ThemeShareCodec.SHARE_CODE_PREFIX))
        assertTrue(code.length < 600)

        val result = ThemeShareCodec.decodeShareCode("  $code\n")
        assertTrue(result is ThemeImportResult.Success)
        assertEquals(samplePayload, (result as ThemeImportResult.Success).payload)
    }

    @Test
    fun `encodeJson and decodeJson round-trip pretty JSON with schemaVersion 1`() {
        val json = ThemeShareCodec.encodeJson(samplePayload, pretty = true)
        assertTrue(json.contains("\"schemaVersion\": 1"))
        assertTrue(json.contains("\"candidateStripBackground\": \"#1A2029\""))
        assertTrue(json.contains("\"actionKeyAccent\": \"#3B82F6\""))
        assertTrue(json.contains("\"keyPressHighlight\": \"#60A5FA\""))

        val result = ThemeShareCodec.decodeJson(json)
        assertTrue(result is ThemeImportResult.Success)
        assertEquals(samplePayload, (result as ThemeImportResult.Success).payload)
    }

    @Test
    fun `encode and decode round-trip optional name and spacebarText in schemaVersion 1`() {
        val namedPayload = samplePayload.copy(
            name = "Slate \"Dark\" 1",
            spacebarText = "လက်ကွက် Space",
        )
        val json = ThemeShareCodec.encodeJson(namedPayload, pretty = true)
        assertTrue(json.contains("\"schemaVersion\": 1"))
        assertTrue(json.contains("\"name\":"))
        assertTrue(json.contains("\"spacebarText\":"))

        val jsonDecoded = ThemeShareCodec.decodeJson(json)
        assertTrue(jsonDecoded is ThemeImportResult.Success)
        assertEquals(namedPayload, (jsonDecoded as ThemeImportResult.Success).payload)

        val code = ThemeShareCodec.encodeShareCode(namedPayload)
        val codeDecoded = ThemeShareCodec.decodeShareCode(code)
        assertTrue(codeDecoded is ThemeImportResult.Success)
        assertEquals(namedPayload, (codeDecoded as ThemeImportResult.Success).payload)
    }

    @Test
    fun `decodeJson stays backward-compatible with v060 payloads lacking name or spacebarText and rejects non-strings`() {
        val v060Json = """
            {
              "schemaVersion": 1,
              "colors": {
                "background": "#12161C",
                "candidateStripBackground": "#1A2029",
                "keyColor": "#28303D",
                "modifierKeyColor": "#1F2630",
                "keyBorder": "#475569",
                "keyText": "#F2F6FC",
                "hintText": "#8C97A8",
                "actionKeyAccent": "#3B82F6",
                "keyPressHighlight": "#60A5FA"
              },
              "keyCornerRadiusDp": 10,
              "keySpacing": "SPACIOUS",
              "keyDepthEnabled": true,
              "showKeyBorders": false,
              "blurEnabled": true,
              "imageDimPercent": 55,
              "blurOpacityPercent": 80
            }
        """.trimIndent()
        val ok = ThemeShareCodec.decodeJson(v060Json)
        assertTrue(ok is ThemeImportResult.Success)
        val decoded = (ok as ThemeImportResult.Success).payload
        assertNull(decoded.name)
        assertEquals("", decoded.spacebarText)

        val badName = v060Json.replace("\"schemaVersion\": 1,", "\"schemaVersion\": 1, \"name\": 123,")
        assertEquals(
            ThemeImportError.MALFORMED_JSON,
            (ThemeShareCodec.decodeJson(badName) as ThemeImportResult.Error).reason,
        )

        val badSpacebar = v060Json.replace("\"schemaVersion\": 1,", "\"schemaVersion\": 1, \"spacebarText\": true,")
        assertEquals(
            ThemeImportError.MALFORMED_JSON,
            (ThemeShareCodec.decodeJson(badSpacebar) as ThemeImportResult.Error).reason,
        )
    }

    @Test
    fun `detectShareCode accepts valid LKTHEME1 codes and ignores invalid or unrelated clipboard text`() {
        val validCode = ThemeShareCodec.encodeShareCode(samplePayload)
        assertEquals(validCode, ThemeShareCodec.detectShareCode("  $validCode  "))
        assertNull(ThemeShareCodec.detectShareCode(null))
        assertNull(ThemeShareCodec.detectShareCode(""))
        assertNull(ThemeShareCodec.detectShareCode("https://example.com"))
        assertNull(ThemeShareCodec.detectShareCode("LKTHEME1:not-valid-gzip"))
    }

    @Test
    fun `decodeJson rejects unsupported schemaVersion, invalid colors, invalid enums, and missing fields`() {
        val baseJson = ThemeShareCodec.encodeJson(samplePayload, pretty = false)

        val wrongVersion = baseJson.replace("\"schemaVersion\":1", "\"schemaVersion\":2")
        val wrongVersionResult = ThemeShareCodec.decodeJson(wrongVersion)
        assertEquals(
            ThemeImportError.UNSUPPORTED_SCHEMA_VERSION,
            (wrongVersionResult as ThemeImportResult.Error).reason,
        )

        val missingVersion = baseJson.replace("\"schemaVersion\":1,", "")
        val missingVersionResult = ThemeShareCodec.decodeJson(missingVersion)
        assertEquals(
            ThemeImportError.MISSING_REQUIRED_FIELD,
            (missingVersionResult as ThemeImportResult.Error).reason,
        )

        val badColor = baseJson.replace("#3B82F6", "#GGGGGG")
        val badColorResult = ThemeShareCodec.decodeJson(badColor)
        assertEquals(
            ThemeImportError.INVALID_COLOR,
            (badColorResult as ThemeImportResult.Error).reason,
        )

        val unprefixedColor = baseJson.replace("#3B82F6", "3B82F6")
        val unprefixedResult = ThemeShareCodec.decodeJson(unprefixedColor)
        assertEquals(
            ThemeImportError.INVALID_COLOR,
            (unprefixedResult as ThemeImportResult.Error).reason,
        )

        val badEnum = baseJson.replace("\"SPACIOUS\"", "\"EXTRA_WIDE\"")
        val badEnumResult = ThemeShareCodec.decodeJson(badEnum)
        assertEquals(
            ThemeImportError.INVALID_ENUM,
            (badEnumResult as ThemeImportResult.Error).reason,
        )

        val malformed = "{not valid json"
        assertEquals(
            ThemeImportError.MALFORMED_JSON,
            (ThemeShareCodec.decodeJson(malformed) as ThemeImportResult.Error).reason,
        )
    }

    @Test
    fun `decodeJson clamps numeric scalars inside valid schema bounds`() {
        val outOfRangeJson = """
            {
              "schemaVersion": 1,
              "colors": {
                "background": "#1C1F24",
                "candidateStripBackground": "#1C1F24",
                "keyColor": "#2E333B",
                "modifierKeyColor": "#24282F",
                "keyBorder": "#4E5664",
                "keyText": "#F5F7FA",
                "hintText": "#9AA2AE",
                "actionKeyAccent": "#5E81AC",
                "keyPressHighlight": "#5E81AC"
              },
              "keyCornerRadiusDp": 99,
              "keySpacing": "TIGHT",
              "keyDepthEnabled": true,
              "showKeyBorders": true,
              "blurEnabled": false,
              "imageDimPercent": 150,
              "blurOpacityPercent": 5
            }
        """.trimIndent()
        val result = ThemeShareCodec.decodeJson(outOfRangeJson) as ThemeImportResult.Success
        assertEquals(KeyCornerRadius.MAX_DP, result.payload.keyCornerRadiusDp)
        assertEquals(CustomThemeBackdropConfig.MAX_IMAGE_DIM_PERCENT, result.payload.imageDimPercent)
        assertEquals(CustomThemeBackdropConfig.MIN_BLUR_OPACITY_PERCENT, result.payload.blurOpacityPercent)
    }

    @Test
    fun `decodeShareCode enforces prefix, corrupt archive, and 16 KB decompression bomb ceiling`() {
        val wrongPrefix = ThemeShareCodec.decodeShareCode("BADPREFIX:abc")
        assertEquals(
            ThemeImportError.INVALID_PREFIX_OR_ENCODING,
            (wrongPrefix as ThemeImportResult.Error).reason,
        )

        val badArchive = ThemeShareCodec.decodeShareCode("LKTHEME1:AQIDBA")
        assertEquals(
            ThemeImportError.CORRUPT_ARCHIVE,
            (badArchive as ThemeImportResult.Error).reason,
        )

        // Compress > 16 KB of repetitive JSON-like text into a small LKTHEME1: token
        val giantPayload = ("{\"padding\":\"" + "A".repeat(20_000) + "\"}")
            .toByteArray(StandardCharsets.UTF_8)
        val gzipBytes = ByteArrayOutputStream().use { out ->
            GZIPOutputStream(out).use { it.write(giantPayload) }
            out.toByteArray()
        }
        val bombCode = ThemeShareCodec.SHARE_CODE_PREFIX +
            Base64.getUrlEncoder().withoutPadding().encodeToString(gzipBytes)
        assertTrue(bombCode.length < ThemeShareCodec.MAX_SHARE_CODE_CHARS)

        val bombResult = ThemeShareCodec.decodeShareCode(bombCode)
        assertTrue(bombResult is ThemeImportResult.Error)
        assertEquals(ThemeImportError.PAYLOAD_TOO_LARGE, (bombResult as ThemeImportResult.Error).reason)
    }

    @Test
    fun `decodeJson and decodeShareCode reject deeply nested JSON without StackOverflowError`() {
        val deepArray = "{\"a\":".repeat(2_000) + "1" + "}".repeat(2_000)
        val jsonResult = ThemeShareCodec.decodeJson(deepArray)
        assertTrue(jsonResult is ThemeImportResult.Error)
        assertEquals(ThemeImportError.MALFORMED_JSON, (jsonResult as ThemeImportResult.Error).reason)

        val compressed = ByteArrayOutputStream().use { out ->
            GZIPOutputStream(out).use { it.write(deepArray.toByteArray(StandardCharsets.UTF_8)) }
            out.toByteArray()
        }
        val deepCode = ThemeShareCodec.SHARE_CODE_PREFIX +
            Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
        val codeResult = ThemeShareCodec.decodeShareCode(deepCode)
        assertTrue(codeResult is ThemeImportResult.Error)
        assertEquals(ThemeImportError.MALFORMED_JSON, (codeResult as ThemeImportResult.Error).reason)
    }

    @Test
    fun `decodeJson clamps 64-bit integers monotonically and rejects non-finite doubles`() {
        val overflowJson = """
            {
              "schemaVersion": 1,
              "colors": {
                "background": "#1C1F24",
                "candidateStripBackground": "#1C1F24",
                "keyColor": "#2E333B",
                "modifierKeyColor": "#24282F",
                "keyBorder": "#4E5664",
                "keyText": "#F5F7FA",
                "hintText": "#9AA2AE",
                "actionKeyAccent": "#5E81AC",
                "keyPressHighlight": "#5E81AC"
              },
              "keyCornerRadiusDp": 4294967296,
              "keySpacing": "NORMAL",
              "keyDepthEnabled": false,
              "showKeyBorders": true,
              "blurEnabled": false,
              "imageDimPercent": -4294967296,
              "blurOpacityPercent": 4294967296
            }
        """.trimIndent()
        val clamped = ThemeShareCodec.decodeJson(overflowJson) as ThemeImportResult.Success
        assertEquals(KeyCornerRadius.MAX_DP, clamped.payload.keyCornerRadiusDp)
        assertEquals(CustomThemeBackdropConfig.MIN_IMAGE_DIM_PERCENT, clamped.payload.imageDimPercent)
        assertEquals(CustomThemeBackdropConfig.MAX_BLUR_OPACITY_PERCENT, clamped.payload.blurOpacityPercent)

        val infJson = overflowJson.replace("4294967296", "1e400")
        val infResult = ThemeShareCodec.decodeJson(infJson)
        assertTrue(infResult is ThemeImportResult.Error)
        assertEquals(ThemeImportError.MALFORMED_JSON, (infResult as ThemeImportResult.Error).reason)
    }
}
