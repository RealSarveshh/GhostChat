package app.ghostchat.webrtc

import org.webrtc.*

/**
 * Native WebRTC wrapper foundation.
 * Signaling adapter must exchange SDP and ICE messages with the existing
 * Cloudflare / browser signaling protocol before this can connect peers.
 */
class WebRTCManager(
    private val onText: (String) -> Unit,
    private val onState: (PeerConnection.PeerConnectionState) -> Unit
) {
    private var factory: PeerConnectionFactory? = null
    private var peer: PeerConnection? = null
    private var channel: DataChannel? = null

    fun initialize(context: android.content.Context) {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
        )
        // Data channel only: no video codecs or EGL context needed.
        factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
    }

    fun createPeer(iceServers: List<PeerConnection.IceServer>, initiator: Boolean) {
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(s: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}
            override fun onIceCandidate(candidate: IceCandidate) { /* forward to signaling */ }
            override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) {}
            override fun onAddStream(stream: MediaStream) {}
            override fun onRemoveStream(stream: MediaStream) {}
            override fun onDataChannel(dc: DataChannel) { bindChannel(dc) }
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver, streams: Array<MediaStream>) {}
            override fun onConnectionChange(state: PeerConnection.PeerConnectionState) { onState(state) }
        }
        peer = factory?.createPeerConnection(iceServers, observer)
        if (initiator) bindChannel(peer?.createDataChannel("ghostchat", DataChannel.Init()))
    }

    private fun bindChannel(dc: DataChannel?) {
        channel = dc ?: return
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previous: Long) {}
            override fun onStateChange() {}
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (buffer.binary) return
                // WebRTC gives a direct buffer, so array() would throw.
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                onText(String(bytes, Charsets.UTF_8))
            }
        })
    }

    fun send(text: String): Boolean {
        val bytes = java.nio.ByteBuffer.wrap(text.toByteArray(Charsets.UTF_8))
        return channel?.send(DataChannel.Buffer(bytes, false)) ?: false
    }
    fun close() {
        channel?.unregisterObserver(); channel?.close(); channel?.dispose()
        peer?.dispose()
        channel = null; peer = null
    }
}
