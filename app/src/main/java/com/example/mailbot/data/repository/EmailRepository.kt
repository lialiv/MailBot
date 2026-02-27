package com.example.mailbot.data.repository

import com.example.mailbot.classification.RuleBasedClassifier
import com.example.mailbot.data.local.dao.ActionLogDao
import com.example.mailbot.data.local.dao.CategoryCount
import com.example.mailbot.data.local.dao.EmailDao
import com.example.mailbot.data.local.dao.SenderCount
import com.example.mailbot.data.local.entity.ActionLogEntity
import com.example.mailbot.data.local.entity.EmailMetadataEntity
import com.example.mailbot.data.remote.gmail.BatchModifyRequest
import com.example.mailbot.data.remote.gmail.GmailApi
import com.example.mailbot.data.remote.gmail.GmailMessage
import com.example.mailbot.domain.model.CleanupAction
import com.example.mailbot.domain.model.EmailCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EmailRepository @Inject constructor(
    private val emailDao: EmailDao,
    private val actionLogDao: ActionLogDao,
    private val gmailApi: GmailApi,
    private val classifier: RuleBasedClassifier,
) {
    private val json = Json { ignoreUnknownKeys = true }

    // ---- Observing local data (UI reads from Room via Flow) ----

    fun observeCategoryCounts(accountId: String): Flow<List<CategoryCount>> =
        emailDao.observeCategoryCounts(accountId)

    fun observeTotalCount(accountId: String): Flow<Int> =
        emailDao.observeTotalCount(accountId)

    fun getEmailsForCleanup(category: EmailCategory, beforeMillis: Long): Flow<List<EmailMetadataEntity>> =
        emailDao.getEmailsForCleanup(category.name, beforeMillis)

    fun getLargeEmails(minBytes: Long): Flow<List<EmailMetadataEntity>> =
        emailDao.getLargeEmails(minBytes)

    fun getUnsubscribableEmails(accountId: String): Flow<List<EmailMetadataEntity>> =
        emailDao.getUnsubscribableEmails(accountId)

    fun getTopSenders(accountId: String): Flow<List<SenderCount>> =
        emailDao.getTopSenders(accountId)

    fun getRecentActions(accountId: String): Flow<List<ActionLogEntity>> =
        actionLogDao.getRecentActions(accountId)

    // ---- Sync: fetch from Gmail API → classify → store in Room ----

    /**
     * Sync email metadata from Gmail. Called by EmailSyncWorker.
     * Fetches only messages newer than the last sync.
     */
    suspend fun syncEmails(accountId: String): SyncResult {
        var fetched = 0
        var classified = 0
        var pageToken: String? = null

        val lastTimestamp = emailDao.getLastEmailTimestamp(accountId)
        // Gmail `after:` uses epoch seconds; receivedAt is stored as epoch millis
        val query = if (lastTimestamp != null) {
            "after:${lastTimestamp / 1000}"
        } else {
            null // first sync: fetch recent emails
        }

        do {
            // Step 1: List message IDs
            val listResponse = gmailApi.listMessages(
                query = query,
                maxResults = 100,
                pageToken = pageToken,
            )

            val messageRefs = listResponse.messages ?: break

            // Step 2: Fetch metadata for each message
            for (ref in messageRefs) {
                val message = gmailApi.getMessage(ref.id)
                val entity = mapToEntity(message, accountId)

                // Step 3: Classify
                val result = classifier.classify(entity)
                val classifiedEntity = entity.copy(
                    category = result.category.name,
                    categoryConfidence = result.confidence,
                    classifiedBy = "rules",
                )

                // Step 4: Store
                emailDao.upsert(classifiedEntity)
                classified++
            }

            fetched += messageRefs.size
            pageToken = listResponse.nextPageToken
        } while (pageToken != null && fetched < 500) // Safety cap per sync

        return SyncResult(fetched = fetched, classified = classified)
    }

    // ---- Actions: trash, archive, modify (with logging) ----

    suspend fun executeAction(action: CleanupAction, accountId: String): Long {
        val description: String
        val actionType: String

        when (action) {
            is CleanupAction.Trash -> {
                actionType = "TRASH"
                description = "Trashed ${action.messageIds.size} emails"
                for (id in action.messageIds) {
                    gmailApi.trashMessage(id)
                }
            }
            is CleanupAction.Archive -> {
                actionType = "ARCHIVE"
                description = "Archived ${action.messageIds.size} emails"
                gmailApi.batchModify(
                    BatchModifyRequest(
                        ids = action.messageIds,
                        removeLabelIds = listOf("INBOX"),
                    )
                )
            }
            is CleanupAction.AddLabel -> {
                actionType = "LABEL_ADD"
                description = "Added label to ${action.messageIds.size} emails"
                gmailApi.batchModify(
                    BatchModifyRequest(
                        ids = action.messageIds,
                        addLabelIds = listOf(action.labelId),
                    )
                )
            }
            is CleanupAction.RemoveLabel -> {
                actionType = "LABEL_REMOVE"
                description = "Removed label from ${action.messageIds.size} emails"
                gmailApi.batchModify(
                    BatchModifyRequest(
                        ids = action.messageIds,
                        removeLabelIds = listOf(action.labelId),
                    )
                )
            }
            is CleanupAction.MarkRead -> {
                actionType = "MARK_READ"
                description = "Marked ${action.messageIds.size} emails as read"
                gmailApi.batchModify(
                    BatchModifyRequest(
                        ids = action.messageIds,
                        removeLabelIds = listOf("UNREAD"),
                    )
                )
            }
        }

        // Log the action
        val logEntry = ActionLogEntity(
            accountId = accountId,
            actionType = actionType,
            messageIds = json.encodeToString(action.allMessageIds),
            messageCount = action.messageCount,
            description = description,
            performedAt = System.currentTimeMillis(),
        )
        return actionLogDao.insert(logEntry)
    }

    /**
     * Undo a previously logged action.
     */
    suspend fun undoAction(actionId: Long): Boolean {
        val log = actionLogDao.getById(actionId) ?: return false
        if (log.isReverted) return false

        val messageIds: List<String> = json.decodeFromString(log.messageIds)

        when (log.actionType) {
            "TRASH" -> {
                for (id in messageIds) {
                    gmailApi.untrashMessage(id)
                }
            }
            "ARCHIVE" -> {
                gmailApi.batchModify(
                    BatchModifyRequest(
                        ids = messageIds,
                        addLabelIds = listOf("INBOX"),
                    )
                )
            }
            "MARK_READ" -> {
                gmailApi.batchModify(
                    BatchModifyRequest(
                        ids = messageIds,
                        addLabelIds = listOf("UNREAD"),
                    )
                )
            }
            else -> return false // Label changes: more complex undo — skip for MVP
        }

        actionLogDao.markReverted(actionId, System.currentTimeMillis())
        return true
    }

    // ---- Mapping helpers ----

    private fun mapToEntity(message: GmailMessage, accountId: String): EmailMetadataEntity {
        val headers = message.payload?.headers ?: emptyList()
        fun header(name: String): String = headers
            .firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?.value ?: ""

        val fromFull = header("From")
        val senderEmail = extractEmail(fromFull)
        val senderName = extractName(fromFull)
        val labelList = message.labelIds ?: emptyList()

        return EmailMetadataEntity(
            id = message.id,
            accountId = accountId,
            threadId = message.threadId,
            senderEmail = senderEmail,
            senderName = senderName,
            toRecipients = header("To"),
            subject = header("Subject"),
            snippet = message.snippet?.take(200) ?: "",
            receivedAt = parseDate(header("Date")),
            sizeBytes = message.sizeEstimate ?: 0,
            hasAttachments = false, // Determined from Content-Type in full implementation
            labelIds = json.encodeToString(labelList),
            isRead = "UNREAD" !in labelList,
            isStarred = "STARRED" in labelList,
            category = EmailCategory.UNKNOWN.name,
            categoryConfidence = 0f,
            classifiedBy = "pending",
            listUnsubscribe = header("List-Unsubscribe").ifBlank { null },
            lastSyncedAt = System.currentTimeMillis(),
        )
    }

    private fun extractEmail(from: String): String {
        val match = Regex("<(.+?)>").find(from)
        return match?.groupValues?.get(1) ?: from
    }

    private fun extractName(from: String): String {
        val idx = from.indexOf('<')
        return if (idx > 0) from.substring(0, idx).trim().trim('"') else from
    }

    private fun parseDate(dateStr: String): Long {
        return try {
            java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", java.util.Locale.US)
                .parse(dateStr)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }
}

data class SyncResult(
    val fetched: Int,
    val classified: Int,
)
