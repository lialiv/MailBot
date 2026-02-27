package com.example.mailbot.data.repository

import com.example.mailbot.classification.RuleBasedClassifier
import com.example.mailbot.data.local.dao.ActionLogDao
import com.example.mailbot.data.local.dao.EmailDao
import com.example.mailbot.data.local.entity.ActionLogEntity
import com.example.mailbot.data.local.entity.EmailMetadataEntity
import com.example.mailbot.data.remote.gmail.GmailApi
import com.example.mailbot.data.remote.gmail.GmailMessage
import com.example.mailbot.domain.model.CleanupAction
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EmailRepositoryTest {

    private lateinit var repository: EmailRepository
    private val emailDao: EmailDao = mockk(relaxed = true)
    private val actionLogDao: ActionLogDao = mockk(relaxed = true)
    private val gmailApi: GmailApi = mockk(relaxed = true)
    private val classifier = RuleBasedClassifier()

    @Before
    fun setup() {
        repository = EmailRepository(emailDao, actionLogDao, gmailApi, classifier)
    }

    @Test
    fun `executeAction Trash calls trashMessage for each ID and logs action`() = runTest {
        val messageIds = listOf("msg_1", "msg_2", "msg_3")
        val action = CleanupAction.Trash(messageIds)

        coEvery { gmailApi.trashMessage(any()) } returns GmailMessage(
            id = "", threadId = ""
        )
        coEvery { actionLogDao.insert(any()) } returns 1L

        repository.executeAction(action, "user@gmail.com")

        // Verify each message was trashed
        for (id in messageIds) {
            coVerify { gmailApi.trashMessage(id) }
        }

        // Verify action was logged
        val logSlot = slot<ActionLogEntity>()
        coVerify { actionLogDao.insert(capture(logSlot)) }
        assertEquals("TRASH", logSlot.captured.actionType)
        assertEquals(3, logSlot.captured.messageCount)
        assertTrue(logSlot.captured.description.contains("3"))
    }

    @Test
    fun `undoAction calls untrashMessage and marks log as reverted`() = runTest {
        val logEntry = ActionLogEntity(
            id = 42,
            accountId = "user@gmail.com",
            actionType = "TRASH",
            messageIds = """["msg_1","msg_2"]""",
            messageCount = 2,
            description = "Trashed 2 emails",
            performedAt = System.currentTimeMillis(),
        )

        coEvery { actionLogDao.getById(42) } returns logEntry
        coEvery { gmailApi.untrashMessage(any()) } returns GmailMessage(id = "", threadId = "")

        val result = repository.undoAction(42)

        assertTrue(result)
        coVerify { gmailApi.untrashMessage("msg_1") }
        coVerify { gmailApi.untrashMessage("msg_2") }
        coVerify { actionLogDao.markReverted(42, any()) }
    }

    @Test
    fun `undoAction returns false for already reverted action`() = runTest {
        val logEntry = ActionLogEntity(
            id = 42,
            accountId = "user@gmail.com",
            actionType = "TRASH",
            messageIds = """["msg_1"]""",
            messageCount = 1,
            description = "Trashed 1 email",
            performedAt = System.currentTimeMillis(),
            isReverted = true,
            revertedAt = System.currentTimeMillis(),
        )

        coEvery { actionLogDao.getById(42) } returns logEntry

        val result = repository.undoAction(42)

        assertEquals(false, result)
    }
}
