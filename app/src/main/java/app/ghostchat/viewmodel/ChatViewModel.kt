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
import kotlinx.coroutines.flow.update
import app.ghostchat.webrtc.PeerLink
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val api = CloudflareApi()
    private val _state = MutableStateFlow(NativeChatState())
    val state: StateFlow<NativeChatState> = _state.asStateFlow()
    private var peerId = newId()
    private var link: PeerLink? = null
    private fun newId() = UUID.randomUUID().toString().replace("-", "").take(24)
    private var ownedRoom: Pair<String, String>? = null

    private var roomJob: Job? = null

    private val prefs = application.getSharedPreferences("rooms", 0)
    val inviteBase = api.inviteBase

    private val gson = com.google.gson.Gson()

    init {
        _state.value = home()
        // Removes self-deleting messages when their time is up.
        viewModelScope.launch {
            while (true) {
                delay(1_000)
                val now = System.currentTimeMillis()
                _state.update { s -> s.copy(messages = s.messages.filter { it.expiresAt == null || it.expiresAt > now }) }
            }
        }
    }

    /** Set by the host, saved per room code. 0 turns self-delete off. */
    fun setDeleteAfter(seconds: Int) {
        val code = _state.value.roomCode ?: return
        if (_state.value.screen != Screen.HOST) return
        prefs.edit().putInt("ttl_$code", seconds).apply()
        _state.update { it.copy(deleteAfter = seconds) }
        sendTimer()
    }

    private fun sendTimer() {
        link?.send(gson.toJson(Wire("timer", seconds = _state.value.deleteAfter)))
    }

    private fun receive(raw: String) {
        val wire = runCatching { gson.fromJson(raw, Wire::class.java) }.getOrNull() ?: return
        val host = _state.value.screen == Screen.HOST
        if (wire.type == "couple") wire.text?.let { text -> _state.value.roomCode?.let { app.ghostchat.Couple.receive(it, text, host) } }
        if (wire.type == "msg") wire.text?.let { addMessage(it, false) }
        if (wire.type == "timer" && _state.value.screen == Screen.GUEST) {
            _state.update { it.copy(deleteAfter = (wire.seconds ?: 0).coerceAtLeast(0)) }
        }
    }

    fun refreshSaved() {
        if (_state.value.screen == Screen.HOME && !_state.value.busy) _state.value = home()
    }
    private fun home(): NativeChatState {
        // Move the single room saved by older versions into the list.
        val old = prefs.getString("code", null)
        val token = prefs.getString("token", null)
        if (old != null && token != null) prefs.edit().putString("token_$old", token).remove("code").remove("token").apply()
        return NativeChatState(savedRooms = prefs.all.keys.filter { it.startsWith("token_") }.map { it.removePrefix("token_") }.sorted())
    }

    private fun forget(code: String) = app.ghostchat.Couple.forget(code).also { prefs.edit().remove("token_$code").remove("ttl_$code").apply() }

    /** ttlHours 0 creates a permanent room, saved on this phone. */
    fun createRoom(ttlHours: Int) = startHosting("Creating room…") {
        val result = api.createRoom(peerId, ttlHours)
        val code = result.code ?: error("Server sent no room code")
        val token = result.creatorToken ?: error("Server sent no creator token")
        if (ttlHours == 0) prefs.edit().putString("token_$code", token).apply()
        Triple(code, token, result.expiresAt)
    }

    fun openSavedRoom(code: String) = startHosting("Opening your room…") {
        val token = prefs.getString("token_$code", null) ?: error("No saved room")
        when (val status = api.registerRoom(code, peerId, token)) {
            200 -> Triple(code, token, null)
            403, 404 -> { forget(code); error("That room no longer exists") }
            else -> error("Server error ($status)")
        }
    }

    private fun startHosting(message: String, open: suspend () -> Triple<String, String, Long?>) {
        if (_state.value.busy || _state.value.screen != Screen.HOME) return
        _state.value = home().copy(busy = true, status = message)
        peerId = newId()
        roomJob = viewModelScope.launch {
            try {
                val (code, token, expiresAt) = open()
                val permanent = prefs.contains("token_$code")
                // Only temporary rooms are deleted when the host leaves.
                ownedRoom = if (permanent) null else code to token
                _state.value = NativeChatState(screen = Screen.HOST, roomCode = code, permanent = permanent,
                    deleteAfter = prefs.getInt("ttl_$code", 0),
                    status = "Share the invite. Waiting for your friend…")
                launch { acceptOffers() }
                // The server marks a room offline after 45 s without a heartbeat.
                while (expiresAt == null || System.currentTimeMillis() < expiresAt) {
                    delay(20_000)
                    try {
                        api.registerRoom(code, peerId, token)
                    } catch (e: IOException) {
                        // Network blip: retry on the next beat.
                    }
                }
                leaveRoom()
                _state.update { it.copy(status = "The temporary room expired.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail("Could not open room: ${e.message}")
            }
        }
    }

    fun deleteSavedRoom(code: String) {
        val token = prefs.getString("token_$code", null) ?: return
        if (_state.value.busy) return
        leaveRoom()
        _state.update { it.copy(busy = true, status = "Deleting room…") }
        viewModelScope.launch {
            val deleted = runCatching { api.deleteRoom(code, token) }.getOrDefault(false)
            if (deleted) forget(code)
            _state.value = home().copy(status = if (deleted) "Permanent room deleted." else "Delete failed. Try again.")
        }
    }

    fun openInvite(code: String) {
        if (_state.value.screen == Screen.HOME) joinRoom(code)
        else _state.update { it.copy(status = "Leave this room first, then open the invite.") }
    }

    fun joinRoom(input: String) {
        // Accepts a bare code or a full invite link.
        val code = input.trim().trimEnd('/').substringAfterLast('/')
        if (code.isEmpty() || _state.value.busy || _state.value.screen != Screen.HOME) return
        _state.value = home().copy(busy = true, status = "Looking up room…")
        peerId = newId()
        roomJob = viewModelScope.launch {
            var joined = false
            var after = 0L
            var offeredAt = 0L
            while (true) {
                try {
                    val room = api.lookupRoom(code)
                    val online = room.online == true
                    val host = room.peerId ?: error("Room has no host")
                    joined = true
                    _state.update {
                        it.copy(screen = Screen.GUEST, busy = false, roomCode = code, peerOnline = online, error = null,
                            status = if (it.connected) "Connected." else if (online) "Connecting…"
                            else "Host is offline. Checking again automatically…")
                    }
                    if (online && !_state.value.connected) {
                        if (System.currentTimeMillis() - offeredAt > 30_000) {
                            val next = newLink()
                            api.sendSignal(host, Signal("offer", peerId, next.offer()))
                            offeredAt = System.currentTimeMillis()
                        }
                        val (last, signals) = api.poll(peerId, after)
                        after = last
                        signals.lastOrNull { it.type == "answer" && it.from == host }?.sdp?.let {
                            // A late answer to an older offer is rejected; the next retry covers it.
                            runCatching { link?.accept(it) }
                        }
                        delay(1_000)
                        continue
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!joined) return@launch fail("Could not join room: ${e.message}")
                    if (e.message?.contains("(404)") == true) {
                        link?.close()
                        return@launch fail("The host closed the room.")
                    }
                    _state.update { it.copy(status = "Connection problem. Retrying…") }
                }
                delay(10_000)
            }
        }
    }

    private suspend fun acceptOffers() {
        var after = 0L
        while (true) {
            try {
                val (last, signals) = api.poll(peerId, after)
                after = last
                for (signal in signals) {
                    val from = signal.from ?: continue
                    val sdp = signal.sdp ?: continue
                    // One friend at a time.
                    if (signal.type != "offer" || _state.value.connected) continue
                    api.sendSignal(from, Signal("answer", peerId, newLink().answer(sdp)))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                delay(3_000)
            }
            delay(1_000)
        }
    }

    private fun newLink(): PeerLink {
        link?.close()
        app.ghostchat.Couple.reset()
        app.ghostchat.Couple.send = { link?.send(gson.toJson(Wire("couple", it))) == true }
        return PeerLink(getApplication(), { receive(it) }, { up ->
            if (up && _state.value.screen == Screen.HOST) viewModelScope.launch { sendTimer() }
            if (!up) app.ghostchat.Couple.reset()
            else _state.value.roomCode?.let { app.ghostchat.Couple.connected(it, _state.value.screen == Screen.HOST) }
            _state.update {
                it.copy(connected = up, status = if (up) "Connected." else "Disconnected. Waiting to reconnect…")
            }
        }).also { link = it }
    }

    private fun addMessage(text: String, self: Boolean) {
        _state.update { it.copy(messages = it.messages + ChatMessage(UUID.randomUUID().toString(), text, self,
            expiresAt = if (it.deleteAfter > 0) System.currentTimeMillis() + it.deleteAfter * 1000L else null)) }
    }

    private fun fail(message: String) {
        _state.value = home().copy(status = message, error = message)
    }

    fun leaveRoom() {
        endOwnedRoom()
        _state.value = home()
    }

    private fun endOwnedRoom() {
        roomJob?.cancel()
        link?.close()
        link = null
        val (code, token) = ownedRoom ?: return
        ownedRoom = null
        viewModelScope.launch {
            // Best effort: the room shows offline anyway once heartbeats stop.
            runCatching { api.deleteRoom(code, token) }
        }
    }

    fun sendMessage(text: String) {
        if (text.isNotBlank() && link?.send(gson.toJson(Wire("msg", text))) == true) addMessage(text, true)
    }

    override fun onCleared() { link?.close() }
}
