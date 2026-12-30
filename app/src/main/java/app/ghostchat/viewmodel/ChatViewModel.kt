package app.ghostchat.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.ghostchat.data.*
import app.ghostchat.network.CloudflareApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val api = CloudflareApi()
    private val _state = MutableStateFlow(NativeChatState())
    val state: StateFlow<NativeChatState> = _state.asStateFlow()
    private val peerId = UUID.randomUUID().toString().replace("-", "").take(24)
    private var ownedRoom: Pair<String, String>? = null

    private var roomJob: Job? = null

    fun createRoom() {
        endOwnedRoom()
        roomJob = viewModelScope.launch {
            _state.value = _state.value.copy(status = "Creating room…", roomCode = null, error = null)
            try {
                val result = api.createRoom(peerId)
                val code = result.code ?: error("Server sent no room code")
                val token = result.creatorToken ?: error("Server sent no creator token")
                ownedRoom = code to token
                _state.value = _state.value.copy(roomCode = code, status = "Room created. Peer connection is not implemented yet.")
                // The server marks a room offline after 45 s without a heartbeat.
                while (true) {
                    delay(20_000)
                    try {
                        api.registerRoom(code, peerId, token)
                    } catch (e: IOException) {
                        // Network blip: retry on the next beat.
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(status = "Room creation failed: ${e.message}", error = e.message)
            }
        }
    }

    fun joinRoom(code: String) {
        if (code.isBlank()) return
        endOwnedRoom()
        roomJob = viewModelScope.launch {
            _state.value = _state.value.copy(status = "Looking up room…", roomCode = null, error = null)
            try {
                val room = api.lookupRoom(code)
                _state.value = _state.value.copy(roomCode = code, status = if (room.online == true)
                    "Room found. Peer connection is not implemented yet." else "Room exists; peer is currently offline.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(status = "Could not join room: ${e.message}", error = e.message)
            }
        }
    }

    private fun endOwnedRoom() {
        roomJob?.cancel()
        val (code, token) = ownedRoom ?: return
        ownedRoom = null
        viewModelScope.launch {
            // Best effort: the room shows offline anyway once heartbeats stop.
            runCatching { api.deleteRoom(code, token) }
        }
    }

    fun sendMessage(text: String) {
        if (text.isBlank()) return
        // In-memory display only until the DataChannel transport is wired to this VM.
        _state.value = _state.value.copy(messages = _state.value.messages + ChatMessage(UUID.randomUUID().toString(), text, true))
    }
    fun clearSession() {
        endOwnedRoom()
        _state.value = NativeChatState(status = "Session cleared from app state.")
    }
}
