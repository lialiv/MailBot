package com.example.mailbot.classification

import com.example.mailbot.data.local.entity.EmailMetadataEntity
import com.example.mailbot.domain.model.EmailCategory
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

data class ClassificationResult(
    val category: EmailCategory,
    val confidence: Float,
    val reason: String,
)

@Singleton
class RuleBasedClassifier @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true }

    fun classify(email: EmailMetadataEntity): ClassificationResult {
        val labels = parseLabels(email.labelIds)

        // Rules are applied in priority order; first match wins.

        // Rule 1: Has List-Unsubscribe header → Newsletter
        if (!email.listUnsubscribe.isNullOrBlank()) {
            return ClassificationResult(
                category = EmailCategory.NEWSLETTER,
                confidence = 0.95f,
                reason = "Has List-Unsubscribe header"
            )
        }

        // Rule 2: Gmail already categorized as PROMOTIONS
        if ("CATEGORY_PROMOTIONS" in labels) {
            return ClassificationResult(
                category = EmailCategory.PROMOTION,
                confidence = 0.85f,
                reason = "Gmail labeled as Promotions"
            )
        }

        // Rule 3: Gmail categorized as SOCIAL
        if ("CATEGORY_SOCIAL" in labels) {
            return ClassificationResult(
                category = EmailCategory.SOCIAL,
                confidence = 0.85f,
                reason = "Gmail labeled as Social"
            )
        }

        // Rule 4: Gmail categorized as UPDATES
        if ("CATEGORY_UPDATES" in labels) {
            return ClassificationResult(
                category = EmailCategory.UPDATE,
                confidence = 0.80f,
                reason = "Gmail labeled as Updates"
            )
        }

        // Rule 5: Subject matches receipt/invoice patterns
        if (matchesReceiptPattern(email.subject)) {
            return ClassificationResult(
                category = EmailCategory.RECEIPT,
                confidence = 0.85f,
                reason = "Subject matches receipt pattern"
            )
        }

        // Rule 6: Sender domain matches known promotion senders
        val domain = extractDomain(email.senderEmail)
        if (domain in KNOWN_PROMOTION_DOMAINS) {
            return ClassificationResult(
                category = EmailCategory.PROMOTION,
                confidence = 0.80f,
                reason = "Sender domain is a known promotion source"
            )
        }

        // Rule 7: Gmail SPAM label
        if ("SPAM" in labels) {
            return ClassificationResult(
                category = EmailCategory.SPAM_LIKELY,
                confidence = 0.90f,
                reason = "Gmail marked as spam"
            )
        }

        // No rules matched
        return ClassificationResult(
            category = EmailCategory.UNKNOWN,
            confidence = 0.0f,
            reason = "No classification rules matched"
        )
    }

    fun classifyBatch(emails: List<EmailMetadataEntity>): List<Pair<EmailMetadataEntity, ClassificationResult>> =
        emails.map { it to classify(it) }

    /**
     * Parse the JSON-encoded label IDs string into a Set for O(1) lookups.
     * labelIds is stored as e.g. `["INBOX","UNREAD","CATEGORY_PROMOTIONS"]`
     */
    private fun parseLabels(labelIds: String): Set<String> {
        return try {
            json.decodeFromString<List<String>>(labelIds).toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun matchesReceiptPattern(subject: String): Boolean {
        val lower = subject.lowercase()
        return RECEIPT_PATTERNS.any { it in lower }
    }

    private fun extractDomain(email: String): String =
        email.substringAfter("@").lowercase()

    companion object {
        private val RECEIPT_PATTERNS = listOf(
            "order confirmed",
            "order confirmation",
            "your receipt",
            "payment receipt",
            "invoice",
            "purchase confirmation",
            "shipping confirmation",
            "delivery notification",
            "your order",
            "billing statement",
        )

        // Expandable list — this would grow over time or be loaded from a bundled asset
        private val KNOWN_PROMOTION_DOMAINS = setOf(
            "marketing.linkedin.com",
            "email.groupon.com",
            "promo.uber.com",
            "deals.aliexpress.com",
            "email.wish.com",
        )
    }
}
