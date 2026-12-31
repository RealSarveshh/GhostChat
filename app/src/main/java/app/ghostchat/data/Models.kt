package app.ghostchat.data

data class ChatMessage(val id: String, val text: String, val self: Boolean, val createdAt: Long = System.currentTimeMillis(), val expiresAt: Long? = null)
data class Wire(val type: String?, val text: String? = null, val seconds: Int? = null)
data class RoomCreateResponse(val code: String?, val creatorToken: String?, val createdAt: Long?, val expiresAt: Long?)
data class RoomLookupResponse(val peerId: String?, val online: Boolean?, val createdAt: Long?)
enum class Screen { HOME, HOST, GUEST }

data class NativeChatState(
    val screen: Screen = Screen.HOME,
    val permanent: Boolean = false,
    val savedRooms: List<String> = emptyList(),
    val busy: Boolean = false,
    val deleteAfter: Int = 0,
    val peerOnline: Boolean = false,
    val status: String = "Create a room or join using an invite code.",
    val roomCode: String? = null,
    val connected: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val error: String? = null
)
data class Signal(val type: String?, val from: String?, val sdp: String?)
data class PollResponse(val last: Long, val messages: List<String>)
