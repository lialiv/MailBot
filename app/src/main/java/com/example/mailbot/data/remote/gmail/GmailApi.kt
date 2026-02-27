package com.example.mailbot.data.remote.gmail

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

// --- Response models ---

@Serializable
data class MessageListResponse(
    val messages: List<MessageRef>? = null,
    val nextPageToken: String? = null,
    val resultSizeEstimate: Int? = null,
)

@Serializable
data class MessageRef(
    val id: String,
    val threadId: String,
)

@Serializable
data class GmailMessage(
    val id: String,
    val threadId: String,
    val labelIds: List<String>? = null,
    val snippet: String? = null,
    val sizeEstimate: Long? = null,
    val payload: MessagePayload? = null,
)

@Serializable
data class MessagePayload(
    val headers: List<MessageHeader>? = null,
)

@Serializable
data class MessageHeader(
    val name: String,
    val value: String,
)

@Serializable
data class BatchModifyRequest(
    val ids: List<String>,
    val addLabelIds: List<String>? = null,
    val removeLabelIds: List<String>? = null,
)

@Serializable
data class ModifyRequest(
    val addLabelIds: List<String>? = null,
    val removeLabelIds: List<String>? = null,
)

@Serializable
data class GmailLabel(
    val id: String,
    val name: String,
    val type: String? = null,
    @SerialName("messagesTotal") val messageCount: Int? = null,
)

@Serializable
data class LabelListResponse(
    val labels: List<GmailLabel>? = null,
)

// --- Retrofit interface ---

interface GmailApi {

    @GET("gmail/v1/users/me/messages")
    suspend fun listMessages(
        @Query("q") query: String? = null,
        @Query("maxResults") maxResults: Int = 100,
        @Query("pageToken") pageToken: String? = null,
    ): MessageListResponse

    @GET("gmail/v1/users/me/messages/{id}")
    suspend fun getMessage(
        @Path("id") messageId: String,
        @Query("format") format: String = "metadata",
        @Query("metadataHeaders") metadataHeaders: List<String> = listOf(
            "From", "To", "Subject", "Date", "List-Unsubscribe", "Content-Type"
        ),
    ): GmailMessage

    @POST("gmail/v1/users/me/messages/{id}/trash")
    suspend fun trashMessage(@Path("id") messageId: String): GmailMessage

    @POST("gmail/v1/users/me/messages/{id}/untrash")
    suspend fun untrashMessage(@Path("id") messageId: String): GmailMessage

    @POST("gmail/v1/users/me/messages/{id}/modify")
    suspend fun modifyMessage(
        @Path("id") messageId: String,
        @Body request: ModifyRequest,
    ): GmailMessage

    @POST("gmail/v1/users/me/messages/batchModify")
    suspend fun batchModify(@Body request: BatchModifyRequest)

    @GET("gmail/v1/users/me/labels")
    suspend fun listLabels(): LabelListResponse
}
