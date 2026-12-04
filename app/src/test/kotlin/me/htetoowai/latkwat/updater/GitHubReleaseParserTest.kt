package me.htetoowai.latkwat.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubReleaseParserTest {

    private val proxyUrl = "https://latkwat-proxy.latkwat-proxy.workers.dev/"

    @Test
    fun `parses standard release JSON, prefers universal release apk, and builds proxy URL`() {
        val json = """
            {
              "tag_name": "v0.4.1",
              "name": "LatKwat v0.4.1",
              "draft": false,
              "prerelease": false,
              "body": "## What's New\r\n- Added updater & \"Romaji\" polish\u0021",
              "assets": [
                {
                  "name": "LatKwat-0.4.1-debug.apk",
                  "size": 12000000,
                  "browser_download_url": "https://github.com/htetoowai219/LatKwat/releases/download/v0.4.1/LatKwat-0.4.1-debug.apk"
                },
                {
                  "name": "LatKwat-0.4.1-universal-release.apk",
                  "size": 9500123,
                  "browser_download_url": "https://github.com/htetoowai219/LatKwat/releases/download/v0.4.1/LatKwat-0.4.1-universal-release.apk"
                }
              ]
            }
        """.trimIndent()

        val release = GitHubReleaseParser.parseLatestRelease(json)
        assertNotNull(release)

        val available = GitHubReleaseParser.toAvailableRelease(
            release = release!!,
            currentVersionName = "0.4.0",
            proxyBaseUrl = proxyUrl,
        )
        assertNotNull(available)
        assertEquals("v0.4.1", available!!.tagName)
        assertEquals(ReleaseVersion(0, 4, 1), available.version)
        assertEquals("LatKwat-0.4.1-universal-release.apk", available.apkAssetName)
        assertEquals(9500123L, available.apkSizeBytes)
        assertEquals(
            "https://latkwat-proxy.latkwat-proxy.workers.dev/download/v0.4.1/LatKwat-0.4.1-universal-release.apk",
            available.downloadUrl,
        )
        assertEquals("## What's New\r\n- Added updater & \"Romaji\" polish!", available.releaseNotes)
    }

    @Test
    fun `supports worker web fallback payload where asset size is omitted`() {
        val json = """
            {
              "tag_name": "v0.10.0",
              "name": "v0.10.0",
              "draft": false,
              "prerelease": false,
              "body": null,
              "assets": [
                {
                  "name": "LatKwat-v0.10.0.apk",
                  "browser_download_url": "https://github.com/htetoowai219/LatKwat/releases/download/v0.10.0/LatKwat-v0.10.0.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseParser.parseLatestRelease(json)!!
        val available = GitHubReleaseParser.toAvailableRelease(
            release = parsed,
            currentVersionName = "0.4.0",
            proxyBaseUrl = proxyUrl,
        )
        assertNotNull(available)
        assertNull(available!!.apkSizeBytes)
        assertEquals(
            "https://latkwat-proxy.latkwat-proxy.workers.dev/download/v0.10.0/LatKwat-v0.10.0.apk",
            available.downloadUrl,
        )
    }

    @Test
    fun `filters drafts, prereleases, dict-ja-v1 tags, equal versions, and releases without apk assets`() {
        val cases = listOf(
            """{"tag_name":"v0.4.1","draft":true,"prerelease":false,"assets":[{"name":"LatKwat.apk"}]}""",
            """{"tag_name":"v0.4.1","draft":false,"prerelease":true,"assets":[{"name":"LatKwat.apk"}]}""",
            """{"tag_name":"dict-ja-v1","draft":false,"prerelease":false,"assets":[{"name":"ja_kanji_v1.db.gz"},{"name":"app.apk"}]}""",
            """{"tag_name":"v0.4.0","draft":false,"prerelease":false,"assets":[{"name":"LatKwat.apk"}]}""",
            """{"tag_name":"v0.4.1","draft":false,"prerelease":false,"assets":[{"name":"LatKwat-symbols.zip"}]}""",
            """{"tag_name":"v0.4.1","draft":false,"prerelease":false,"assets":[{"name":"../evil.apk"}]}""",
            """{"tag_name":"v0.4.1","draft":false,"prerelease":false,"assets":[{"name":"app..apk"}]}""",
            """{"tag_name":".","draft":false,"prerelease":false,"assets":[{"name":"LatKwat.apk"}]}""",
        )

        for (raw in cases) {
            val parsed = GitHubReleaseParser.parseLatestRelease(raw)!!
            val available = GitHubReleaseParser.toAvailableRelease(
                release = parsed,
                currentVersionName = "0.4.0",
                proxyBaseUrl = proxyUrl,
            )
            assertNull("Expected release to be filtered out: $raw", available)
        }
    }

    @Test
    fun `returns null on malformed JSON`() {
        assertNull(GitHubReleaseParser.parseLatestRelease("{broken"))
        assertNull(GitHubReleaseParser.parseLatestRelease("[]"))
    }
}
