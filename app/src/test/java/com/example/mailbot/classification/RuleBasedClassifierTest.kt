package com.example.mailbot.classification

import com.example.mailbot.data.local.entity.EmailMetadataEntity
import com.example.mailbot.domain.model.EmailCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RuleBasedClassifierTest {

    private lateinit var classifier: RuleBasedClassifier

    @Before
    fun setup() {
        classifier = RuleBasedClassifier()
    }

    /**
     * Helper to create test email entities.
     * labelIds must be valid JSON arrays (e.g. `["INBOX","UNREAD"]`)
     * since the classifier parses them.
     */
    private fun makeEmail(
        senderEmail: String = "test@example.com",
        subject: String = "Hello",
        labelIds: String = """["INBOX"]""",
        listUnsubscribe: String? = null,
        sizeBytes: Long = 1000,
    ) = EmailMetadataEntity(
        id = "msg_1",
        accountId = "user@gmail.com",
        threadId = "thread_1",
        senderEmail = senderEmail,
        senderName = "Test Sender",
        toRecipients = "user@gmail.com",
        subject = subject,
        snippet = "Email snippet...",
        receivedAt = System.currentTimeMillis(),
        sizeBytes = sizeBytes,
        hasAttachments = false,
        labelIds = labelIds,
        isRead = true,
        isStarred = false,
        category = EmailCategory.UNKNOWN.name,
        categoryConfidence = 0f,
        classifiedBy = "pending",
        listUnsubscribe = listUnsubscribe,
        lastSyncedAt = System.currentTimeMillis(),
    )

    @Test
    fun `email with List-Unsubscribe header classified as NEWSLETTER`() {
        val email = makeEmail(listUnsubscribe = "<mailto:unsubscribe@example.com>")
        val result = classifier.classify(email)
        assertEquals(EmailCategory.NEWSLETTER, result.category)
        assertTrue(result.confidence >= 0.9f)
    }

    @Test
    fun `email with CATEGORY_PROMOTIONS label classified as PROMOTION`() {
        val email = makeEmail(labelIds = """["INBOX","CATEGORY_PROMOTIONS"]""")
        val result = classifier.classify(email)
        assertEquals(EmailCategory.PROMOTION, result.category)
        assertEquals(0.85f, result.confidence)
    }

    @Test
    fun `email with CATEGORY_SOCIAL label classified as SOCIAL`() {
        val email = makeEmail(labelIds = """["INBOX","CATEGORY_SOCIAL"]""")
        val result = classifier.classify(email)
        assertEquals(EmailCategory.SOCIAL, result.category)
    }

    @Test
    fun `email with CATEGORY_UPDATES label classified as UPDATE`() {
        val email = makeEmail(labelIds = """["INBOX","CATEGORY_UPDATES"]""")
        val result = classifier.classify(email)
        assertEquals(EmailCategory.UPDATE, result.category)
    }

    @Test
    fun `email with receipt subject classified as RECEIPT`() {
        val email = makeEmail(subject = "Your order confirmed - Order #12345")
        val result = classifier.classify(email)
        assertEquals(EmailCategory.RECEIPT, result.category)
    }

    @Test
    fun `email with invoice subject classified as RECEIPT`() {
        val email = makeEmail(subject = "Invoice for January 2026")
        val result = classifier.classify(email)
        assertEquals(EmailCategory.RECEIPT, result.category)
    }

    @Test
    fun `email with SPAM label classified as SPAM_LIKELY`() {
        val email = makeEmail(labelIds = """["SPAM"]""")
        val result = classifier.classify(email)
        assertEquals(EmailCategory.SPAM_LIKELY, result.category)
    }

    @Test
    fun `generic email classified as UNKNOWN`() {
        val email = makeEmail(
            senderEmail = "friend@personal.com",
            subject = "Hey, how are you?",
        )
        val result = classifier.classify(email)
        assertEquals(EmailCategory.UNKNOWN, result.category)
        assertEquals(0.0f, result.confidence)
    }

    @Test
    fun `List-Unsubscribe takes priority over promotion label`() {
        val email = makeEmail(
            labelIds = """["INBOX","CATEGORY_PROMOTIONS"]""",
            listUnsubscribe = "<https://example.com/unsub>",
        )
        val result = classifier.classify(email)
        // List-Unsubscribe is checked first → NEWSLETTER wins
        assertEquals(EmailCategory.NEWSLETTER, result.category)
    }

    @Test
    fun `batch classification processes all emails`() {
        val emails = listOf(
            makeEmail(listUnsubscribe = "<mailto:unsub@test.com>"),
            makeEmail(subject = "Your receipt from Store"),
            makeEmail(),
        )
        val results = classifier.classifyBatch(emails)
        assertEquals(3, results.size)
        assertEquals(EmailCategory.NEWSLETTER, results[0].second.category)
        assertEquals(EmailCategory.RECEIPT, results[1].second.category)
        assertEquals(EmailCategory.UNKNOWN, results[2].second.category)
    }

    @Test
    fun `invalid JSON labelIds does not crash`() {
        val email = makeEmail(labelIds = "not valid json")
        val result = classifier.classify(email)
        // Should gracefully handle bad JSON and not crash
        // Since no label rules match, it will fall through to other rules
        assertEquals(EmailCategory.UNKNOWN, result.category)
    }

    @Test
    fun `empty labelIds JSON array does not crash`() {
        val email = makeEmail(labelIds = "[]")
        val result = classifier.classify(email)
        assertEquals(EmailCategory.UNKNOWN, result.category)
    }
}
