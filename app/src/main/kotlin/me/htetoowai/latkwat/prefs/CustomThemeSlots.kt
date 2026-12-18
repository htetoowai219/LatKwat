package me.htetoowai.latkwat.prefs

import androidx.datastore.preferences.core.Preferences
import java.util.Locale
import me.htetoowai.latkwat.updater.PureJsonReader

/** Single user-saved custom keyboard theme slot (1..3 slots supported). */
data class CustomThemeSlot(
    val id: String,
    val name: String,
    val colors: CustomThemeColors = CustomThemeColors.Default,
    val backdrop: CustomThemeBackdropConfig = CustomThemeBackdropConfig.Default,
    val spacebarText: String = "",
)

/** Multi-slot custom theme state containing 1..3 saved slots and the currently active slot ID. */
data class CustomThemeSlotsState(
    val slots: List<CustomThemeSlot>,
    val activeSlotId: String,
) {
    val activeSlot: CustomThemeSlot
        get() = slots.firstOrNull { it.id == activeSlotId } ?: slots.first()

    val canAddSlot: Boolean
        get() = slots.size < MAX_SLOTS

    val canDeleteSlot: Boolean
        get() = slots.size > MIN_SLOTS

    val allImagePaths: Set<String>
        get() = slots.mapNotNull { it.backdrop.imagePath?.trim()?.takeIf(String::isNotEmpty) }.toSet()

    companion object {
        const val MIN_SLOTS = 1
        const val MAX_SLOTS = 3
        const val MAX_NAME_LENGTH = 24
        const val MAX_SPACEBAR_TEXT_LENGTH = 24
        const val DEFAULT_SLOT_ID = "slot-1"
        const val DEFAULT_SLOT_NAME = "Custom 1"

        val Default = CustomThemeSlotsState(
            slots = listOf(
                CustomThemeSlot(
                    id = DEFAULT_SLOT_ID,
                    name = DEFAULT_SLOT_NAME,
                ),
            ),
            activeSlotId = DEFAULT_SLOT_ID,
        )

        fun truncateSingleLine(raw: String, maxLength: Int): String {
            val sliced = stripLineBreaks(raw).take(maxLength)
            return if (sliced.isNotEmpty() && sliced.last().isHighSurrogate()) {
                sliced.dropLast(1)
            } else {
                sliced
            }
        }

        fun sanitizeSlotName(raw: String, fallback: String = DEFAULT_SLOT_NAME): String {
            val cleaned = truncateSingleLine(stripLineBreaks(raw).trim(), MAX_NAME_LENGTH).trim()
            return cleaned.ifEmpty { fallback }
        }

        fun sanitizeOptionalSlotName(raw: String?): String? {
            if (raw == null) return null
            return truncateSingleLine(stripLineBreaks(raw).trim(), MAX_NAME_LENGTH).trim().ifEmpty { null }
        }

        fun sanitizeSpacebarText(raw: String): String =
            truncateSingleLine(stripLineBreaks(raw).trim(), MAX_SPACEBAR_TEXT_LENGTH).trim()

        fun nextDefaultSlotName(existing: List<CustomThemeSlot>): String {
            val used = existing.map { it.name.trim().lowercase() }.toSet()
            for (n in 1..MAX_SLOTS) {
                val candidate = "Custom $n"
                if (candidate.lowercase() !in used) return candidate
            }
            return "Custom ${existing.size + 1}"
        }

        fun nextSlotId(existing: List<CustomThemeSlot>): String {
            val used = existing.map { it.id }.toSet()
            var n = 1
            while ("slot-$n" in used) {
                n++
            }
            return "slot-$n"
        }

        private fun stripLineBreaks(raw: String): String =
            raw.replace('\r', ' ').replace('\n', ' ')
    }
}

/** Pure-Kotlin JSON serializer/deserializer and v0.6.0 legacy migrator for [CustomThemeSlotsState]. */
object CustomThemeSlotsCodec {

    fun encode(slots: List<CustomThemeSlot>): String {
        val bounded = slots.take(CustomThemeSlotsState.MAX_SLOTS)
        return buildString {
            append("{\"slots\":[")
            bounded.forEachIndexed { index, slot ->
                if (index > 0) append(",")
                append("{")
                append("\"id\":\"").append(escapeJsonString(slot.id)).append("\",")
                append("\"name\":\"").append(escapeJsonString(slot.name)).append("\",")
                append("\"spacebarText\":\"").append(escapeJsonString(slot.spacebarText)).append("\",")
                append("\"colors\":{")
                append("\"background\":\"").append(HexColorCodec.format(slot.colors.background)).append("\",")
                append("\"candidateStripBackground\":\"")
                    .append(HexColorCodec.format(slot.colors.candidateStripBackground)).append("\",")
                append("\"keyColor\":\"").append(HexColorCodec.format(slot.colors.keyColor)).append("\",")
                append("\"modifierKeyColor\":\"")
                    .append(HexColorCodec.format(slot.colors.modifierKeyColor)).append("\",")
                append("\"keyBorder\":\"").append(HexColorCodec.format(slot.colors.keyBorder)).append("\",")
                append("\"keyText\":\"").append(HexColorCodec.format(slot.colors.keyText)).append("\",")
                append("\"hintText\":\"").append(HexColorCodec.format(slot.colors.hintText)).append("\",")
                append("\"actionKeyAccent\":\"")
                    .append(HexColorCodec.format(slot.colors.actionKeyAccent)).append("\",")
                append("\"keyPressHighlight\":\"")
                    .append(HexColorCodec.format(slot.colors.keyPressHighlight)).append("\"")
                append("},")
                append("\"backdrop\":{")
                val imagePath = slot.backdrop.imagePath?.trim()?.takeIf(String::isNotEmpty)
                if (imagePath != null) {
                    append("\"imagePath\":\"").append(escapeJsonString(imagePath)).append("\",")
                } else {
                    append("\"imagePath\":null,")
                }
                append("\"blurEnabled\":").append(slot.backdrop.blurEnabled).append(",")
                append("\"imageDimPercent\":")
                    .append(CustomThemeBackdropConfig.clampImageDimPercent(slot.backdrop.imageDimPercent))
                    .append(",")
                append("\"blurOpacityPercent\":")
                    .append(CustomThemeBackdropConfig.clampBlurOpacityPercent(slot.backdrop.blurOpacityPercent))
                append("}")
                append("}")
            }
            append("]}")
        }
    }

    fun decode(rawJson: String?): List<CustomThemeSlot>? {
        val trimmed = rawJson?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val root = PureJsonReader(trimmed).readRootObject() ?: return null
        val rawSlots = root["slots"] as? List<*> ?: return null
        if (rawSlots.isEmpty()) return null

        val result = mutableListOf<CustomThemeSlot>()
        val seenIds = mutableSetOf<String>()
        for (entry in rawSlots) {
            if (result.size >= CustomThemeSlotsState.MAX_SLOTS) break
            @Suppress("UNCHECKED_CAST")
            val obj = entry as? Map<String, Any?> ?: continue
            val fallbackId = "slot-${result.size + 1}"
            val rawId = (obj["id"] as? String)?.trim()?.takeIf(String::isNotEmpty) ?: fallbackId
            val uniqueId = if (rawId in seenIds) {
                CustomThemeSlotsState.nextSlotId(result)
            } else {
                rawId
            }
            seenIds += uniqueId

            val fallbackName = "Custom ${result.size + 1}"
            val name = CustomThemeSlotsState.sanitizeSlotName(
                raw = (obj["name"] as? String).orEmpty(),
                fallback = fallbackName,
            )
            val spacebarText = CustomThemeSlotsState.sanitizeSpacebarText(
                (obj["spacebarText"] as? String).orEmpty(),
            )
            @Suppress("UNCHECKED_CAST")
            val colorsMap = obj["colors"] as? Map<String, Any?>
            val colors = parseColors(colorsMap)
            @Suppress("UNCHECKED_CAST")
            val backdropMap = obj["backdrop"] as? Map<String, Any?>
            val backdrop = parseBackdrop(backdropMap)

            result += CustomThemeSlot(
                id = uniqueId,
                name = name,
                colors = colors,
                backdrop = backdrop,
                spacebarText = spacebarText,
            )
        }
        return result.takeIf { it.isNotEmpty() }
    }

    /**
     * Resolves multi-slot state from DataStore [prefs], transparently migrating `v0.6.0`
     * single-slot keys into Slot 1 (`"Custom 1"`) whenever `custom_theme_slots_json` is absent
     * or unreadable.
     */
    fun resolveFromPreferences(prefs: Preferences): CustomThemeSlotsState {
        val decoded = decode(prefs[DataStoreCustomThemeRepository.KEY_CUSTOM_SLOTS_JSON])
        if (decoded != null) {
            val storedActive = prefs[DataStoreCustomThemeRepository.KEY_ACTIVE_SLOT_ID]
            val activeId = decoded.firstOrNull { it.id == storedActive }?.id ?: decoded.first().id
            return CustomThemeSlotsState(slots = decoded, activeSlotId = activeId)
        }
        val migratedSlot = migrateLegacySingleSlot(prefs)
        return CustomThemeSlotsState(
            slots = listOf(migratedSlot),
            activeSlotId = migratedSlot.id,
        )
    }

    internal fun migrateLegacySingleSlot(prefs: Preferences): CustomThemeSlot {
        val legacyAccent = prefs[DataStoreCustomThemeRepository.KEY_ACCENT_COLOR]
        val colors = CustomThemeColors(
            background = prefs[DataStoreCustomThemeRepository.KEY_BACKGROUND]
                ?: CustomThemeColors.DEFAULT_BACKGROUND,
            candidateStripBackground = prefs[DataStoreCustomThemeRepository.KEY_CANDIDATE_STRIP_BACKGROUND]
                ?: CustomThemeColors.DEFAULT_CANDIDATE_STRIP_BACKGROUND,
            keyColor = prefs[DataStoreCustomThemeRepository.KEY_KEY_COLOR]
                ?: CustomThemeColors.DEFAULT_KEY_COLOR,
            modifierKeyColor = prefs[DataStoreCustomThemeRepository.KEY_MODIFIER_KEY_COLOR]
                ?: CustomThemeColors.DEFAULT_MODIFIER_KEY_COLOR,
            keyText = prefs[DataStoreCustomThemeRepository.KEY_KEY_TEXT]
                ?: CustomThemeColors.DEFAULT_KEY_TEXT,
            hintText = prefs[DataStoreCustomThemeRepository.KEY_HINT_TEXT]
                ?: CustomThemeColors.DEFAULT_HINT_TEXT,
            actionKeyAccent = prefs[DataStoreCustomThemeRepository.KEY_ACTION_KEY_ACCENT]
                ?: legacyAccent
                ?: CustomThemeColors.DEFAULT_ACTION_KEY_ACCENT,
            keyPressHighlight = prefs[DataStoreCustomThemeRepository.KEY_KEY_PRESS_HIGHLIGHT]
                ?: legacyAccent
                ?: CustomThemeColors.DEFAULT_KEY_PRESS_HIGHLIGHT,
            keyBorder = prefs[DataStoreCustomThemeRepository.KEY_KEY_BORDER]
                ?: CustomThemeColors.DEFAULT_KEY_BORDER,
        )
        val backdrop = CustomThemeBackdropConfig(
            imagePath = prefs[DataStoreCustomThemeRepository.KEY_BG_IMAGE_PATH]
                ?.trim()
                ?.takeIf(String::isNotEmpty),
            blurEnabled = prefs[DataStoreCustomThemeRepository.KEY_CUSTOM_BLUR_ENABLED] ?: false,
            imageDimPercent = CustomThemeBackdropConfig.clampImageDimPercent(
                prefs[DataStoreCustomThemeRepository.KEY_BG_DIM_PERCENT]
                    ?: CustomThemeBackdropConfig.DEFAULT_IMAGE_DIM_PERCENT,
            ),
            blurOpacityPercent = CustomThemeBackdropConfig.clampBlurOpacityPercent(
                prefs[DataStoreCustomThemeRepository.KEY_BLUR_OPACITY_PERCENT]
                    ?: CustomThemeBackdropConfig.DEFAULT_BLUR_OPACITY_PERCENT,
            ),
        )
        return CustomThemeSlot(
            id = CustomThemeSlotsState.DEFAULT_SLOT_ID,
            name = CustomThemeSlotsState.DEFAULT_SLOT_NAME,
            colors = colors,
            backdrop = backdrop,
            spacebarText = "",
        )
    }

    internal fun escapeJsonString(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append(String.format(Locale.ROOT, "\\u%04x", ch.code))
                } else {
                    append(ch)
                }
            }
        }
    }

    private fun parseColors(map: Map<String, Any?>?): CustomThemeColors {
        if (map == null) return CustomThemeColors.Default
        return CustomThemeColors(
            background = parseColorOrDefault(map["background"], CustomThemeColors.DEFAULT_BACKGROUND),
            candidateStripBackground = parseColorOrDefault(
                map["candidateStripBackground"],
                CustomThemeColors.DEFAULT_CANDIDATE_STRIP_BACKGROUND,
            ),
            keyColor = parseColorOrDefault(map["keyColor"], CustomThemeColors.DEFAULT_KEY_COLOR),
            modifierKeyColor = parseColorOrDefault(
                map["modifierKeyColor"],
                CustomThemeColors.DEFAULT_MODIFIER_KEY_COLOR,
            ),
            keyText = parseColorOrDefault(map["keyText"], CustomThemeColors.DEFAULT_KEY_TEXT),
            hintText = parseColorOrDefault(map["hintText"], CustomThemeColors.DEFAULT_HINT_TEXT),
            actionKeyAccent = parseColorOrDefault(
                map["actionKeyAccent"],
                CustomThemeColors.DEFAULT_ACTION_KEY_ACCENT,
            ),
            keyPressHighlight = parseColorOrDefault(
                map["keyPressHighlight"],
                CustomThemeColors.DEFAULT_KEY_PRESS_HIGHLIGHT,
            ),
            keyBorder = parseColorOrDefault(map["keyBorder"], CustomThemeColors.DEFAULT_KEY_BORDER),
        )
    }

    private fun parseColorOrDefault(raw: Any?, defaultValue: Int): Int {
        return when (raw) {
            is String -> HexColorCodec.parse(raw) ?: defaultValue
            is Number -> raw.toInt() or 0xFF000000.toInt()
            else -> defaultValue
        }
    }

    private fun parseBackdrop(map: Map<String, Any?>?): CustomThemeBackdropConfig {
        if (map == null) return CustomThemeBackdropConfig.Default
        val imagePath = (map["imagePath"] as? String)?.trim()?.takeIf(String::isNotEmpty)
        val blurEnabled = map["blurEnabled"] as? Boolean ?: false
        val imageDimPercent = CustomThemeBackdropConfig.clampImageDimPercent(
            (map["imageDimPercent"] as? Number)?.toInt()
                ?: CustomThemeBackdropConfig.DEFAULT_IMAGE_DIM_PERCENT,
        )
        val blurOpacityPercent = CustomThemeBackdropConfig.clampBlurOpacityPercent(
            (map["blurOpacityPercent"] as? Number)?.toInt()
                ?: CustomThemeBackdropConfig.DEFAULT_BLUR_OPACITY_PERCENT,
        )
        return CustomThemeBackdropConfig(
            imagePath = imagePath,
            blurEnabled = blurEnabled,
            imageDimPercent = imageDimPercent,
            blurOpacityPercent = blurOpacityPercent,
        )
    }
}
