package me.htetoowai.latkwat.updater

/** Structured block parsed from GitHub Release markdown notes. */
sealed interface ReleaseNoteBlock {
    data class Heading(val level: Int, val spans: List<ReleaseNoteSpan>) : ReleaseNoteBlock
    data class Bullet(val spans: List<ReleaseNoteSpan>) : ReleaseNoteBlock
    data class Paragraph(val spans: List<ReleaseNoteSpan>) : ReleaseNoteBlock
}

/** Inline styled text span within a [ReleaseNoteBlock]. */
sealed interface ReleaseNoteSpan {
    data class Plain(val text: String) : ReleaseNoteSpan
    data class Bold(val text: String) : ReleaseNoteSpan
    data class Code(val text: String) : ReleaseNoteSpan
}

/**
 * Lightweight pure-Kotlin parser for the common GitHub Release markdown subset:
 * headings (`#`, `##`, `###`), bullet items (`-`, `*`), `**bold**`, and inline `` `code` ``.
 * Unrecognized or malformed markdown degrades cleanly to plain readable text.
 */
object ReleaseNotesFormatter {

    fun parse(rawMarkdown: String): List<ReleaseNoteBlock> {
        if (rawMarkdown.isBlank()) return emptyList()

        val blocks = mutableListOf<ReleaseNoteBlock>()
        val paragraphLines = mutableListOf<String>()

        fun flushParagraph() {
            if (paragraphLines.isNotEmpty()) {
                val joined = paragraphLines.joinToString(separator = " ")
                blocks += ReleaseNoteBlock.Paragraph(parseInline(joined))
                paragraphLines.clear()
            }
        }

        val lines = rawMarkdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                flushParagraph()
                continue
            }

            val heading = parseHeading(trimmed)
            if (heading != null) {
                flushParagraph()
                blocks += heading
                continue
            }

            val bullet = parseBullet(trimmed)
            if (bullet != null) {
                flushParagraph()
                blocks += bullet
                continue
            }

            paragraphLines += trimmed
        }
        flushParagraph()
        return blocks
    }

    private fun parseHeading(trimmedLine: String): ReleaseNoteBlock.Heading? {
        var hashes = 0
        while (hashes < trimmedLine.length && trimmedLine[hashes] == '#') {
            hashes++
        }
        if (hashes == 0 || hashes > 6) return null
        if (hashes >= trimmedLine.length || trimmedLine[hashes] != ' ') return null
        val content = trimmedLine.substring(hashes + 1).trim()
        if (content.isEmpty()) return null
        return ReleaseNoteBlock.Heading(level = hashes, spans = parseInline(content))
    }

    private fun parseBullet(trimmedLine: String): ReleaseNoteBlock.Bullet? {
        if (trimmedLine.length < 3) return null
        val marker = trimmedLine[0]
        if ((marker == '-' || marker == '*') && trimmedLine[1] == ' ') {
            val content = trimmedLine.substring(2).trim()
            if (content.isNotEmpty()) {
                return ReleaseNoteBlock.Bullet(spans = parseInline(content))
            }
        }
        return null
    }

    internal fun parseInline(text: String): List<ReleaseNoteSpan> {
        if (text.isEmpty()) return emptyList()

        val spans = mutableListOf<ReleaseNoteSpan>()
        val plainBuffer = StringBuilder()

        fun flushPlain() {
            if (plainBuffer.isNotEmpty()) {
                spans += ReleaseNoteSpan.Plain(plainBuffer.toString())
                plainBuffer.setLength(0)
            }
        }

        var i = 0
        while (i < text.length) {
            if (text[i] == '`') {
                val closeIndex = text.indexOf('`', startIndex = i + 1)
                if (closeIndex > i + 1) {
                    flushPlain()
                    spans += ReleaseNoteSpan.Code(text.substring(i + 1, closeIndex))
                    i = closeIndex + 1
                    continue
                }
            } else if (i + 1 < text.length && text[i] == '*' && text[i + 1] == '*') {
                val closeIndex = text.indexOf("**", startIndex = i + 2)
                if (closeIndex > i + 2) {
                    flushPlain()
                    spans += ReleaseNoteSpan.Bold(text.substring(i + 2, closeIndex))
                    i = closeIndex + 2
                    continue
                }
            }

            plainBuffer.append(text[i])
            i++
        }
        flushPlain()
        return spans
    }
}
