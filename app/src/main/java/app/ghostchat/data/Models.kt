package app.ghostchat.data

data class ChatMessage(val id: String, val text: String, val self: Boolean, val createdAt: Long = System.currentTimeMillis())
data class RoomCreateResponse(val code: String?, val creatorToken: String?, val createdAt: Long?)
data class RoomLookupResponse(val peerId: String?, val online: Boolean?, val createdAt: Long?)
data class NativeChatState(
    val status: String = "Create a room or join using an invite code.",
    val roomCode: String? = null,
    val connected: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val error: String? = null
)
