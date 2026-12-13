package com.example.proyecto_ubicasure.live

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RendererCommon
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

internal class RemoteLivePreview(
    private val context: EglBase.Context,
    private val track: VideoTrack,
) {
    private var renderer: SurfaceViewRenderer? = null
    private var closed = false

    fun attach(view: SurfaceViewRenderer) {
        if (closed) return
        renderer?.let(::detach)
        view.init(context, null)
        view.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
        renderer = view
        track.addSink(view)
    }

    fun detach(view: SurfaceViewRenderer) {
        if (renderer !== view) return
        renderer = null
        track.removeSink(view)
        view.release()
    }

    fun close() {
        closed = true
        renderer?.let(::detach)
    }
}

internal class WebRtcViewerResources private constructor(
    val factory: PeerConnectionFactory,
    private val egl: EglBase,
) {
    val eglContext: EglBase.Context get() = egl.eglBaseContext

    fun close() {
        try { factory.dispose() } finally { egl.release() }
    }

    companion object {
        private val initializationLock = Any()
        private var initialized = false

        fun open(context: Context): WebRtcViewerResources {
            synchronized(initializationLock) {
                if (!initialized) {
                    PeerConnectionFactory.initialize(
                        PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
                    )
                    initialized = true
                }
            }
            val egl = EglBase.create()
            try {
                val factory = PeerConnectionFactory.builder()
                    .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
                    .createPeerConnectionFactory()
                return WebRtcViewerResources(factory, egl)
            } catch (error: Throwable) {
                egl.release()
                throw error
            }
        }
    }
}

internal class WebRtcReceivePeer(
    private val resources: WebRtcViewerResources,
    iceServers: List<PeerConnection.IceServer>,
    private val sendAnswer: (String) -> Unit,
    private val sendIce: (IceCandidate) -> Unit,
    private val onVideo: (RemoteLivePreview) -> Unit,
    private val onState: (PeerConnection.PeerConnectionState) -> Unit,
    private val onError: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var closed = false
    private var offerReceived = false
    private var offerApplied = false
    private var answerSent = false
    private var preview: RemoteLivePreview? = null
    private val pendingLocal = mutableListOf<IceCandidate>()
    private val pendingRemote = mutableListOf<IceCandidate>()
    private val config = PeerConnection.RTCConfiguration(iceServers).apply {
        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
    }
    private val observer = object : PeerConnection.Observer {
        override fun onIceCandidate(candidate: IceCandidate) = dispatch {
            if (answerSent) sendIce(candidate) else pendingLocal.add(candidate)
        }
        override fun onConnectionChange(state: PeerConnection.PeerConnectionState) = dispatch { onState(state) }
        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
        override fun onAddStream(stream: MediaStream) = Unit
        override fun onRemoveStream(stream: MediaStream) = Unit
        override fun onDataChannel(channel: DataChannel) = Unit
        override fun onRenegotiationNeeded() = Unit
    }
    private val peer = requireNotNull(resources.factory.createPeerConnection(config, observer))

    fun acceptOffer(sdp: String) {
        if (offerReceived) return
        offerReceived = true
        val media = sdp.lineSequence().filter { it.startsWith("m=") }.singleOrNull()
        if (media?.startsWith("m=video ") != true) {
            onError()
            return
        }
        peer.setRemoteDescription(sdpObserver(applied = ::answerOffer), SessionDescription(SessionDescription.Type.OFFER, sdp))
    }

    fun addRemoteIce(candidate: IceCandidate) {
        if (offerApplied) peer.addIceCandidate(candidate)
        else if (pendingRemote.size < 128) pendingRemote.add(candidate)
    }

    fun close() {
        if (closed) return
        closed = true
        preview?.close()
        peer.dispose()
    }

    private fun answerOffer() {
        val video = peer.transceivers.singleOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO }
        val track = video?.receiver?.track() as? VideoTrack
        if (video == null || track == null ||
            (video.direction != RtpTransceiver.RtpTransceiverDirection.RECV_ONLY &&
                !video.setDirection(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY))) {
            onError()
            return
        }
        offerApplied = true
        pendingRemote.forEach { peer.addIceCandidate(it) }
        pendingRemote.clear()
        preview = RemoteLivePreview(resources.eglContext, track).also(onVideo)
        peer.createAnswer(sdpObserver(created = { answer ->
            peer.setLocalDescription(sdpObserver(applied = {
                sendAnswer(answer.description)
                answerSent = true
                pendingLocal.forEach(sendIce)
                pendingLocal.clear()
            }), answer)
        }), MediaConstraints())
    }

    private fun dispatch(action: () -> Unit) {
        main.post {
            if (!closed) {
                try { action() } catch (_: Exception) { onError() }
            }
        }
    }

    private fun sdpObserver(
        created: (SessionDescription) -> Unit = {},
        applied: () -> Unit = {},
    ) = object : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription) = dispatch { created(description) }
        override fun onSetSuccess() = dispatch(applied)
        override fun onCreateFailure(error: String) = dispatch(onError)
        override fun onSetFailure(error: String) = dispatch(onError)
    }
}
