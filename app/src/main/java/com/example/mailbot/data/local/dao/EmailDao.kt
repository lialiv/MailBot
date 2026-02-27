package com.example.mailbot.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.mailbot.data.local.entity.EmailMetadataEntity
import kotlinx.coroutines.flow.Flow

data class CategoryCount(
    val category: String,
    val count: Int,
    val totalSize: Long,
)

data class SenderCount(
    val senderEmail: String,
    val senderName: String,
    val count: Int,
)

@Dao
interface EmailDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(emails: List<EmailMetadataEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(email: EmailMetadataEntity)

    @Query("SELECT * FROM email_metadata WHERE id = :id")
    suspend fun getById(id: String): EmailMetadataEntity?

    @Query(
        """
        SELECT category, COUNT(*) as count, SUM(sizeBytes) as totalSize
        FROM email_metadata
        WHERE accountId = :accountId AND isProtected = 0
        GROUP BY category
        """
    )
    fun observeCategoryCounts(accountId: String): Flow<List<CategoryCount>>

    @Query(
        """
        SELECT * FROM email_metadata
        WHERE category = :category
          AND receivedAt < :beforeMillis
          AND isStarred = 0
          AND isProtected = 0
        ORDER BY receivedAt ASC
        """
    )
    fun getEmailsForCleanup(category: String, beforeMillis: Long): Flow<List<EmailMetadataEntity>>

    @Query(
        """
        SELECT * FROM email_metadata
        WHERE sizeBytes > :minBytes
          AND isStarred = 0
          AND isProtected = 0
        ORDER BY sizeBytes DESC
        """
    )
    fun getLargeEmails(minBytes: Long): Flow<List<EmailMetadataEntity>>

    @Query(
        """
        SELECT * FROM email_metadata
        WHERE listUnsubscribe IS NOT NULL
          AND listUnsubscribe != ''
          AND accountId = :accountId
        ORDER BY senderEmail
        """
    )
    fun getUnsubscribableEmails(accountId: String): Flow<List<EmailMetadataEntity>>

    @Query(
        """
        SELECT senderEmail, senderName, COUNT(*) as count
        FROM email_metadata
        WHERE accountId = :accountId
        GROUP BY senderEmail
        ORDER BY count DESC
        LIMIT :limit
        """
    )
    fun getTopSenders(accountId: String, limit: Int = 20): Flow<List<SenderCount>>

    @Query(
        """
        SELECT * FROM email_metadata
        WHERE accountId = :accountId
        ORDER BY receivedAt DESC
        LIMIT :limit
        """
    )
    fun getRecentEmails(accountId: String, limit: Int = 50): Flow<List<EmailMetadataEntity>>

    @Query("SELECT MAX(receivedAt) FROM email_metadata WHERE accountId = :accountId")
    suspend fun getLastEmailTimestamp(accountId: String): Long?

    @Query("SELECT COUNT(*) FROM email_metadata WHERE accountId = :accountId")
    fun observeTotalCount(accountId: String): Flow<Int>

    @Query("UPDATE email_metadata SET category = :category, categoryConfidence = :confidence, classifiedBy = :classifiedBy WHERE id = :id")
    suspend fun updateCategory(id: String, category: String, confidence: Float, classifiedBy: String)

    @Query("UPDATE email_metadata SET isProtected = :isProtected WHERE id = :id")
    suspend fun setProtected(id: String, isProtected: Boolean)

    @Query("UPDATE email_metadata SET labelIds = :labelIds WHERE id = :id")
    suspend fun updateLabels(id: String, labelIds: String)

    @Query("DELETE FROM email_metadata WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)
}
