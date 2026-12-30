package app.ghostchat.webrtc

import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.webrtc.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One data-channel connection. SDP is exchanged after ICE gathering, so no trickle messages. */
class PeerLink(
    context: Context,
    private val onText: (String) -> Unit,
    private val onConnected: (Boolean) -> Unit
) {
    @Volatile private var closed = false
    private var channel: DataChannel? = null
    private val peer: PeerConnection

    init {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext).createInitializationOptions()
        )
        if (factory == null) factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
        val ice = listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(s: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}
            override fun onIceCandidate(candidate: IceCandidate) {}
            override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) {}
            override fun onAddStream(stream: MediaStream) {}
            override fun onRemoveStream(stream: MediaStream) {}
            override fun onDataChannel(dc: DataChannel) { bind(dc) }
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver, streams: Array<MediaStream>) {}
            override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {
                if (!closed && state != PeerConnection.PeerConnectionState.CONNECTING &&
                    state != PeerConnection.PeerConnectionState.NEW) {
                    onConnected(state == PeerConnection.PeerConnectionState.CONNECTED &&
                        channel?.state() == DataChannel.State.OPEN)
                }
            }
        }
        peer = factory!!.createPeerConnection(ice, observer) ?: error("WebRTC unavailable")
    }

    private fun bind(dc: DataChannel) {
        channel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previous: Long) {}
            override fun onStateChange() {
                if (!closed) onConnected(dc.state() == DataChannel.State.OPEN)
            }
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (closed || buffer.binary) return
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                onText(String(bytes, Charsets.UTF_8))
            }
        })
    }

    suspend fun offer(): String {
        bind(peer.createDataChannel("ghostchat", DataChannel.Init()))
        return setLocal(create { peer.createOffer(it, MediaConstraints()) })
    }

    suspend fun answer(offer: String): String {
        setRemote(SessionDescription(SessionDescription.Type.OFFER, offer))
        return setLocal(create { peer.createAnswer(it, MediaConstraints()) })
    }

    suspend fun accept(answer: String) = setRemote(SessionDescription(SessionDescription.Type.ANSWER, answer))

    private suspend fun setLocal(sdp: SessionDescription): String {
        set { peer.setLocalDescription(it, sdp) }
        withTimeoutOrNull(5_000) {
            while (peer.iceGatheringState() != PeerConnection.IceGatheringState.COMPLETE) delay(100)
        }
        return peer.localDescription.description
    }

    private suspend fun setRemote(sdp: SessionDescription) { set { peer.setRemoteDescription(it, sdp) } }

    private suspend fun create(call: (SdpObserver) -> Unit): SessionDescription = suspendCancellableCoroutine { c ->
        call(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) = c.resume(sdp)
            override fun onCreateFailure(error: String) = c.resumeWithException(IllegalStateException(error))
            override fun onSetSuccess() {}
            override fun onSetFailure(error: String) {}
        })
    }

    private suspend fun set(call: (SdpObserver) -> Unit): Unit = suspendCancellableCoroutine { c ->
        call(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) {}
            override fun onCreateFailure(error: String) {}
            override fun onSetSuccess() = c.resume(Unit)
            override fun onSetFailure(error: String) = c.resumeWithException(IllegalStateException(error))
        })
    }

    fun send(text: String): Boolean =
        channel?.send(DataChannel.Buffer(java.nio.ByteBuffer.wrap(text.toByteArray()), false)) ?: false

    fun close() {
        if (closed) return
        closed = true
        channel?.unregisterObserver(); channel?.close(); channel?.dispose()
        peer.dispose()
        channel = null
    }

    private companion object { var factory: PeerConnectionFactory? = null }
}
