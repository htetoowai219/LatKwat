package me.htetoowai.latkwat.settings

/** Single user-facing changelog bullet shown inside [WhatsNewDialog]. */
data class ReleaseHighlight(
    val title: String,
    val detail: String,
)

/** Offline release notes entry for a specific app version. */
data class ReleaseNote(
    val version: String,
    val highlights: List<ReleaseHighlight>,
)

/** Hardcoded offline Kotlin release notes registry (strictly end-user features only). */
object ReleaseNotes {

    private val entries: Map<String, ReleaseNote> = mapOf(
        "0.6.1" to ReleaseNote(
            version = "0.6.1",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Multi-Slot Custom Themes & Spacebar Text",
                    detail = "Save up to 3 named custom themes with independent colors, backgrounds, and custom spacebar labels that also travel in shared theme codes and JSON backups.",
                ),
                ReleaseHighlight(
                    title = "Offline Korean Handwriting",
                    detail = "Download the optional offline Korean handwriting pack in Languages to draw Hangul directly from the Korean keyboard toolbar.",
                ),
                ReleaseHighlight(
                    title = "Cleaner Quick-Switch, Key Spacing & Update Dialog",
                    detail = "Pick Quick-Switch languages in a unified 2-column grid, tune Key Spacing with a discrete slider, and read formatted release notes in the Update popup.",
                ),
            ),
        ),
        "0.6.0" to ReleaseNote(
            version = "0.6.0",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Korean 2-Bulsik Support",
                    detail = "Enable standard Korean (두벌식) Hangul typing in Languages with smart syllable splitting and quick-switch support.",
                ),
                ReleaseHighlight(
                    title = "Offline Clipboard Manager & Quick-Paste",
                    detail = "Access recent and pinned clips from the toolbar, paste sensitive-filtered history locally for 1 hour, or tap the Quick-Paste chip.",
                ),
                ReleaseHighlight(
                    title = "3D Keycap Style & Visual Theme Sharing",
                    detail = "Add flat 3D keycap bevels, dial in custom colors with the visual HSV picker, adjust spacing and corners, and share themes via codes or JSON.",
                ),
            ),
        ),
        "0.5.1" to ReleaseNote(
            version = "0.5.1",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Custom Background Images & Blur",
                    detail = "Add your own photo background to Custom Themes, dial in image dimming and soft blur, and customize key border colors.",
                ),
                ReleaseHighlight(
                    title = "Normal & Small Key Sizing",
                    detail = "Switch between Normal and Small key button sizes in Themes to slightly widen gaps between keys.",
                ),
                ReleaseHighlight(
                    title = "Cleaner Strip & Shift-Style Number Bar",
                    detail = "Borderless candidates separated by |, no bottom strip divider, one-tap temporary numbers, and double-tap sticky number lock.",
                ),
                ReleaseHighlight(
                    title = "Consistent Row Action & Language Teasers",
                    detail = "Unified idle styling for layout buttons beside Settings plus upcoming Korean and Chinese language previews.",
                ),
            ),
        ),
        "0.5.0" to ReleaseNote(
            version = "0.5.0",
            highlights = listOf(
                ReleaseHighlight(
                    title = "Japanese 12-Key Flick Layout",
                    detail = "Type Japanese faster using directional kana flicks, modifier cycling, and quick Undo.",
                ),
                ReleaseHighlight(
                    title = "New Burmese Monogram Icon",
                    detail = "Updated the app icon with the geometric Burmese monogram and Material You monochrome styling.",
                ),
                ReleaseHighlight(
                    title = "Frosted Backdrop Opacity & Preview Toggle",
                    detail = "Fine-tune Frosted Dark and Frosted Light opacity from 40% to 90% and switch preview contrast between light and dark.",
                ),
                ReleaseHighlight(
                    title = "Unified Sizing Sliders",
                    detail = "Adjust Keyboard Height, Key Font Size (80%–130%), and Bottom Padding with discrete sliders and quick Reset.",
                ),
                ReleaseHighlight(
                    title = "English Settings & Auto-Capitalize",
                    detail = "Dedicated English sub-screen with Double-Space Period and automatic sentence capitalization.",
                ),
            ),
        ),
    )

    fun forVersion(versionName: String): ReleaseNote? =
        entries[LaunchModalPolicy.normalizeVersionKey(versionName)]

    fun allVersions(): List<String> = entries.keys.toList()
}
