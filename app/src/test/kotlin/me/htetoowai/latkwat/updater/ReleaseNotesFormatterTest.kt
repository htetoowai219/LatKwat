package me.htetoowai.latkwat.updater

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseNotesFormatterTest {

    @Test
    fun `blank or whitespace markdown returns empty list`() {
        assertEquals(emptyList<ReleaseNoteBlock>(), ReleaseNotesFormatter.parse(""))
        assertEquals(emptyList<ReleaseNoteBlock>(), ReleaseNotesFormatter.parse("   \n\t\r\n  "))
    }

    @Test
    fun `parses headings bullets bold and inline code`() {
        val raw = """
            ## LatKwat v0.6.0

            Korean (`2-Bulsik` / `두벌식`) Hangul
            typing and **3D keycap** depth.

            ### Highlights
            - Added **Korean** (`ko_KR`) support
            * Offline `LKTHEME1:` theme sharing
        """.trimIndent()

        val blocks = ReleaseNotesFormatter.parse(raw)
        assertEquals(5, blocks.size)

        assertEquals(
            ReleaseNoteBlock.Heading(
                level = 2,
                spans = listOf(ReleaseNoteSpan.Plain("LatKwat v0.6.0")),
            ),
            blocks[0],
        )
        assertEquals(
            ReleaseNoteBlock.Paragraph(
                spans = listOf(
                    ReleaseNoteSpan.Plain("Korean ("),
                    ReleaseNoteSpan.Code("2-Bulsik"),
                    ReleaseNoteSpan.Plain(" / "),
                    ReleaseNoteSpan.Code("두벌식"),
                    ReleaseNoteSpan.Plain(") Hangul typing and "),
                    ReleaseNoteSpan.Bold("3D keycap"),
                    ReleaseNoteSpan.Plain(" depth."),
                ),
            ),
            blocks[1],
        )
        assertEquals(
            ReleaseNoteBlock.Heading(
                level = 3,
                spans = listOf(ReleaseNoteSpan.Plain("Highlights")),
            ),
            blocks[2],
        )
        assertEquals(
            ReleaseNoteBlock.Bullet(
                spans = listOf(
                    ReleaseNoteSpan.Plain("Added "),
                    ReleaseNoteSpan.Bold("Korean"),
                    ReleaseNoteSpan.Plain(" ("),
                    ReleaseNoteSpan.Code("ko_KR"),
                    ReleaseNoteSpan.Plain(") support"),
                ),
            ),
            blocks[3],
        )
        assertEquals(
            ReleaseNoteBlock.Bullet(
                spans = listOf(
                    ReleaseNoteSpan.Plain("Offline "),
                    ReleaseNoteSpan.Code("LKTHEME1:"),
                    ReleaseNoteSpan.Plain(" theme sharing"),
                ),
            ),
            blocks[4],
        )
    }

    @Test
    fun `unclosed bold and code delimiters fall back to plain text safely`() {
        val raw = "Keep `unclosed code and **unclosed bold intact"
        val blocks = ReleaseNotesFormatter.parse(raw)

        assertEquals(
            listOf(
                ReleaseNoteBlock.Paragraph(
                    spans = listOf(ReleaseNoteSpan.Plain(raw)),
                ),
            ),
            blocks,
        )
    }

    @Test
    fun `empty delimiters and hash without space degrade to plain text`() {
        val raw = "#tag with `` and **** stays readable"
        val blocks = ReleaseNotesFormatter.parse(raw)

        assertEquals(
            listOf(
                ReleaseNoteBlock.Paragraph(
                    spans = listOf(ReleaseNoteSpan.Plain(raw)),
                ),
            ),
            blocks,
        )
    }
}
