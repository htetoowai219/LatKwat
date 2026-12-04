package me.htetoowai.latkwat.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackPayloadBuilderTest {

    @Test
    fun `builds standardized subject and body with trimmed message and device context`() {
        val payload = FeedbackPayloadBuilder.build(
            category = FeedbackCategory.BUG_REPORT,
            message = "  Candidate strip clipped on split screen.  \n",
            versionName = "0.3.1",
            versionCode = 4,
            androidRelease = "15",
            apiLevel = 35,
            manufacturer = "Google",
            model = "Pixel 8",
        )

        assertEquals("mailto:contact@htetoowai.me", payload.recipientUri)
        assertEquals("[LatKwat v0.3.1] Bug Report", payload.subject)
        assertTrue(payload.body.startsWith("Candidate strip clipped on split screen.\n\n---\n"))
        assertTrue(payload.body.contains("App: LatKwat v0.3.1 (4)"))
        assertTrue(payload.body.contains("Android: 15 (API 35)"))
        assertTrue(payload.body.contains("Device: Google Pixel 8"))
    }

    @Test
    fun `formats subjects for all feedback categories`() {
        assertEquals(
            "[LatKwat v0.3.0] General Feedback",
            FeedbackPayloadBuilder.build(
                FeedbackCategory.GENERAL_FEEDBACK, "Nice keyboard!", "0.3.0", 3, "14", 34, "Samsung", "S24",
            ).subject,
        )
        assertEquals(
            "[LatKwat v0.3.0] Feature Request",
            FeedbackPayloadBuilder.build(
                FeedbackCategory.FEATURE_REQUEST, "Add swipe typing.", "0.3.0", 3, "14", 34, "Samsung", "S24",
            ).subject,
        )
        assertEquals(
            "[LatKwat v0.3.1] Typing & Layout",
            FeedbackPayloadBuilder.build(
                FeedbackCategory.TYPING_AND_LAYOUT, "Adjust punctuation row.", "0.3.1", 4, "15", 35, "Google", "Pixel 8",
            ).subject,
        )
    }

    @Test
    fun `rejects blank messages and accepts non-blank messages`() {
        assertFalse(FeedbackPayloadBuilder.isMessageValid(""))
        assertFalse(FeedbackPayloadBuilder.isMessageValid("   \n\t  "))
        assertTrue(FeedbackPayloadBuilder.isMessageValid("Great Burmese layout"))
    }

    @Test
    fun `buildMailtoUriString encodes subject and body with percent-20 spaces for strict mailto clients`() {
        val payload = FeedbackPayloadBuilder.build(
            category = FeedbackCategory.GENERAL_FEEDBACK,
            message = "Line 1\nLine 2 & more",
            versionName = "0.3.0",
            versionCode = 3,
            androidRelease = "15",
            apiLevel = 35,
            manufacturer = "Google",
            model = "Pixel 8",
        )

        val uri = FeedbackPayloadBuilder.buildMailtoUriString(payload)
        assertTrue(uri.startsWith("mailto:contact@htetoowai.me?subject="))
        assertTrue(uri.contains("subject=%5BLatKwat%20v0.3.0%5D%20General%20Feedback"))
        assertTrue(uri.contains("&body=Line%201%0ALine%202%20%26%20more"))
        assertFalse(uri.contains("+"))
    }

    @Test
    fun `formatAuthorCreditPrefix always separates prefix from portfolio domain with a single space`() {
        val base = "Crafted by Htet Oo Wai — explore more projects at"
        assertEquals(
            "Crafted by Htet Oo Wai — explore more projects at htetoowai.me",
            FeedbackPayloadBuilder.formatAuthorCreditPrefix(base) + "htetoowai.me",
        )
        assertEquals(
            "Crafted by Htet Oo Wai — explore more projects at htetoowai.me",
            FeedbackPayloadBuilder.formatAuthorCreditPrefix("$base   \n") + "htetoowai.me",
        )
    }
}
