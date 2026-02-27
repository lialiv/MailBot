package com.example.mailbot.domain.model

sealed class CleanupAction(val displayName: String) {
    data class Trash(val messageIds: List<String>) : CleanupAction("Move to Trash")
    data class Archive(val messageIds: List<String>) : CleanupAction("Archive")
    data class AddLabel(val messageIds: List<String>, val labelId: String) : CleanupAction("Add Label")
    data class RemoveLabel(val messageIds: List<String>, val labelId: String) : CleanupAction("Remove Label")
    data class MarkRead(val messageIds: List<String>) : CleanupAction("Mark as Read")

    val messageCount: Int
        get() = when (this) {
            is Trash -> messageIds.size
            is Archive -> messageIds.size
            is AddLabel -> messageIds.size
            is RemoveLabel -> messageIds.size
            is MarkRead -> messageIds.size
        }

    val allMessageIds: List<String>
        get() = when (this) {
            is Trash -> messageIds
            is Archive -> messageIds
            is AddLabel -> messageIds
            is RemoveLabel -> messageIds
            is MarkRead -> messageIds
        }
}
