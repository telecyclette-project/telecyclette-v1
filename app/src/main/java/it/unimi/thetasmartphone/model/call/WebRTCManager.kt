package it.unimi.thetasmartphone.model.call

import android.content.Context
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import it.unimi.thetacamera.call.messages.WebRTCAnswer
import it.unimi.thetacamera.call.messages.WebRTCCandidate
import it.unimi.thetacamera.call.messages.WebRTCMessage
import it.unimi.thetacamera.call.messages.WebRTCOffer
import it.unimi.thetasmartphone.model.call.callback.WebRTCEventHandler
import it.unimi.thetasmartphone.model.call.sdp.SimpleSdpObserver
import it.unimi.thetasmartphone.model.preferences.ConfigPreferences
import it.unimi.thetasmartphone.utils.Logger
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.BuiltinAudioDecoderFactoryFactory
import org.webrtc.BuiltinAudioEncoderFactoryFactory
import org.webrtc.DataChannel
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

private fun getIceServer(
    address: String, username: String? = null, password: String? = null
): PeerConnection.IceServer {
    return PeerConnection.IceServer.builder(address).run {
        if (username != null) setUsername(username)
        if (password != null) setPassword(password)
        createIceServer()
    }
}

class WebRTCManager (
    applicationContext : Context,
    private val eventHandler: WebRTCEventHandler
) {
    companion object {
        private val TAG = WebRTCManager::class.simpleName

        private const val USE_NOISE_SUPPRESSION = true

        private const val AUDIO_TRACK_ID = "android_local_audiotrack"
        private const val BITRATE_ACQUISITION_PERIOD = 1000L
        private const val CYCLING_SPEED_DATA_CHANNEL = "cycling_speed"

        private val iceServers = arrayListOf(
            getIceServer("stun:turn.ewlab.di.unimi.it:3478"),
            getIceServer("turn:turn.ewlab.di.unimi.it:3478", "test", "test123"),
            getIceServer("turn:turn.ewlab.di.unimi.it:3478?transport=tcp", "test", "test123"),
            getIceServer("turn:turn.ewlab.di.unimi.it:5349", "test", "test123"),
            getIceServer("turn:turn.ewlab.di.unimi.it:5349?transport=tcp", "test", "test123"),
            getIceServer("stun:stun.l.google.com:19302")
        )
    }

    // Peer Connection initialization options
    private lateinit var eglBase: EglBase
    private lateinit var peerConnectionFactory: PeerConnectionFactory
    private val peerConnectionInitOptions = PeerConnectionFactory.InitializationOptions.builder(
        applicationContext
    ).createInitializationOptions()
    private val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
        // Use new unified sdp semantics as PLAN_B is deprecated
        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
    }
    private val audioDeviceModuleBuilder = JavaAudioDeviceModule.builder(applicationContext).apply {
        setUseLowLatency(true)

        // This should disabled noise suppression and echo cancellation
        setUseHardwareNoiseSuppressor(USE_NOISE_SUPPRESSION)
        setUseHardwareAcousticEchoCanceler(USE_NOISE_SUPPRESSION)
        if (USE_NOISE_SUPPRESSION)
            setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
        else
            setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
    }

    // Peer Connection
    private var peerConnectionWithVR: PeerConnection? = null
    private val isInitialized
        get() = peerConnectionWithVR != null

    // Track
    private lateinit var audioSource: AudioSource
    private lateinit var audioTrack: AudioTrack
    private var trackSender: RtpSender? = null

    // Incoming data
    private var incomingAudioEnabled = true
    private var cyclingSpeedDataChannel: DataChannel? = null


    // Stats acquisition
    private var bitrateHandler: Handler? = null
    private val isAcquiringBitrate
        get() = bitrateHandler != null
    private val room = ConfigPreferences(applicationContext).room!!
    private var previousBytesSent = 0L
    private var previousTimestamp = 0L

    /**
     * Connect to the WebRTC call
     * If already connected, do nothing
     */
    fun initCall() {
        if (isInitialized)
            return

        Logger.log(TAG, "WebRTC initialization")

        eglBase = EglBase.create()
        initializePeerConnectionFactory()
        createAudioTrack()
        initializePeerConnection()
    }

    /**
     * Initialize the PeerConnectionFactory to create PeerConnections
     */
    private fun initializePeerConnectionFactory() {
        PeerConnectionFactory.initialize(peerConnectionInitOptions)

        val defaultAudioEncoderFactoryFactory = BuiltinAudioEncoderFactoryFactory()
        val defaultAudioDecoderFactoryFactory = BuiltinAudioDecoderFactoryFactory()

        val audioDeviceModule = audioDeviceModuleBuilder.createAudioDeviceModule()

        peerConnectionFactory = PeerConnectionFactory.builder().run {
            setAudioDeviceModule(audioDeviceModule)
            setAudioDecoderFactoryFactory(defaultAudioDecoderFactoryFactory)
            setAudioEncoderFactoryFactory(defaultAudioEncoderFactoryFactory)
            createPeerConnectionFactory()
        }
    }

    /**
     * Initialize AudioTrack to get the audio source
     */
    private fun createAudioTrack() {
        Logger.log(TAG, "Creating audio track")
        val audioConstraints = MediaConstraints().apply {
            val value = if (USE_NOISE_SUPPRESSION) "true" else "false"
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", value))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression2", value))
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", value))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", value))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", value))
        }

        audioSource = peerConnectionFactory.createAudioSource(audioConstraints)
        audioTrack = peerConnectionFactory.createAudioTrack(AUDIO_TRACK_ID, audioSource).apply {
            setEnabled(true)
        }
        Logger.log(TAG, "Audio track created")
    }

    /**
     * Initialize the PeerConnection
     */
    private fun initializePeerConnection() {
        createPeerConnection()?.let { connection ->
            peerConnectionWithVR = connection
        }
    }

    /**
     * Create a PeerConnection and set an observer for its events
     */
    private fun createPeerConnection(): PeerConnection? {
        val observer: PeerConnection.Observer =
            object : BasePeerConnectionObserver() {
                override fun onIceCandidate(iceCandidate: IceCandidate) {
                    super.onIceCandidate(iceCandidate)
                    sendIceCandidate(iceCandidate)
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    super.onTrack(transceiver)

                    transceiver?.receiver?.track()?.let { track ->
                        if (track is AudioTrack)
                            handleIncomingAudioTrack(track)
                    }
                }

                override fun onDataChannel(dataChannel: DataChannel) {
                    super.onDataChannel(dataChannel)

                    if (dataChannel.label() == CYCLING_SPEED_DATA_CHANNEL)
                        handleCyclingSpeedDataChannel(dataChannel)
                }

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                    super.onConnectionChange(newState)

                    eventHandler.onConnectionStateChanged(newState)
                }
            }

        return peerConnectionFactory.createPeerConnection(rtcConfig, observer)
    }

    /**
     * Handle the data channel for the cycling speed
     */
    private fun handleCyclingSpeedDataChannel(dataChannel: DataChannel) {
        cyclingSpeedDataChannel = dataChannel.apply {
            registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) {}
                override fun onStateChange() {}

                override fun onMessage(buffer: DataChannel.Buffer) {
                    val data = buffer.data
                    val bytes = ByteArray(data.remaining())
                    data.get(bytes)

                    val msg = String(bytes, Charsets.UTF_8)

                    val cyclingSpeed = try {
                        msg.toDouble()
                    } catch (e: NumberFormatException) {
                        Logger.logError(TAG, "Error parsing cycling speed from VR: $msg")
                        return
                    }

                    eventHandler.onCyclingSpeed(cyclingSpeed)
                }
            })
        }
    }

    /**
     * Start the bitrate stats acquisition
     */
    fun startBitrateStatsAcquisition() {
        if (isAcquiringBitrate) return
        Logger.log(TAG, "Starting bitrate acquisition")

        bitrateHandler = Handler(Looper.getMainLooper())
        previousBytesSent = 0L

        val runnable = object : Runnable {
            override fun run() {
                saveBitrateStats()
                // Call this runnable again after a certain period
                if (isAcquiringBitrate)
                    bitrateHandler?.postDelayed(this, BITRATE_ACQUISITION_PERIOD)
            }
        }

        bitrateHandler!!.post(runnable)
    }

    /**
     * Stop the bitrate stats acquisition
     */
    fun stopBitrateStatsAcquisition() {
        bitrateHandler?.removeCallbacksAndMessages(null)
        bitrateHandler = null
    }

    /**
     * Save the bitrate of the current call
     */
    private fun saveBitrateStats() {
        peerConnectionWithVR?.getStats { rtcStatsReport ->
            for (report in rtcStatsReport.statsMap.values) {
                if (report.type == "outbound-rtp") {
                    // Logger.log(TAG, "Report: ${report.members}")

                    report.members["bytesSent"]?.let {
                        val bytesSent = it.toString().toLong()
                        val fps = report.members["framesPerSecond"]?.toString() ?: "0.0"
                        val currentTimestamp = System.currentTimeMillis()

                        val targetBps = report.members["targetBitrate"]?.toString()?.toDouble() ?: 0.0
                        val targetMbps = targetBps / 1_000_000
                        //Logger.log(TAG, "Target bitrate: $targetMbps Mbps")

                        if (previousBytesSent != 0L) {
                            val timeDifferenceSec = (currentTimestamp - previousTimestamp) / 1000.0
                            var actualBitrateMbps = (8 * (bytesSent - previousBytesSent) / timeDifferenceSec) / 1000_000
                            if (actualBitrateMbps < 0)
                                actualBitrateMbps = 0.0

                            //Logger.log(TAG, "Actual Bitrate: $actualBitrateMbps Mbps")
                        }

                        previousBytesSent = bytesSent
                        previousTimestamp = currentTimestamp
                    }
                }
            }
        }
    }

    /**
     * Send the IceCandidate to the VR
     */
    private fun sendIceCandidate(iceCandidate: IceCandidate) {
        val message = WebRTCCandidate.fromCandidate(
            room,
            WebRTCMessage.Role.Smartphone,
            WebRTCMessage.Role.VR,
            iceCandidate
        )

        Logger.log(TAG, "Sending ice candidate to server")
        eventHandler.onMessageToSend(message)
    }

    /**
     * Enable an incoming audio track to start streaming
     */
    private fun handleIncomingAudioTrack(audioTrack: AudioTrack) {
        audioTrack.setEnabled(incomingAudioEnabled)
    }

    /**
     * Start the audio streaming
     */
    fun startStreaming(): Boolean {
        Logger.log(TAG, "Starting streaming")

        // if the trackSender is null, it means that the track has not been added to the peerConnection yet -> no streaming
        if (trackSender == null)
            trackSender = peerConnectionWithVR?.addTrack(audioTrack)

        return true
    }

    /**
     * Set the SDP remoteDescription from offer
     * The smartphone should receive an offer from the VR and answer back
     */
    fun onOfferReceived(msg: WebRTCOffer) {
        Logger.log(TAG, "Offer received from VR")
        peerConnectionWithVR?.setRemoteDescription(
            object : SimpleSdpObserver() {
                override fun onSetFailure(err: String) {
                    Logger.log(TAG, "Could not set remote description from offer: $err")
                }

                override fun onSetSuccess() {
                    answerToOffer(msg)
                }
            },
            msg.getSessionDescription()
        )
    }

    /**
     * Create an answer to an offer: set the SDP local description and send it as answer
     * The smartphone should receive an offer from the VR and answer back
     */
    private fun answerToOffer(offer: WebRTCOffer) {
        val answerCreationObserver = object : SimpleSdpObserver() {
            override fun onCreateSuccess(sessionDescription: SessionDescription) {
                peerConnectionWithVR?.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        val message = WebRTCAnswer.fromSessionDescription(
                            room,
                            WebRTCMessage.Role.Smartphone,
                            offer.sender ?: WebRTCMessage.Role.VR,
                            sessionDescription
                        )

                        eventHandler.onMessageToSend(message)
                    }
                }, sessionDescription)
            }
        }

        Logger.log(TAG, "Creating answer to VR offer")
        peerConnectionWithVR?.createAnswer(answerCreationObserver, MediaConstraints())
    }

    /**
     * Set a new IceCandidate to the PeerConnection
     */
    fun addIceCandidate(candidate: IceCandidate) {
        peerConnectionWithVR?.addIceCandidate(candidate)
    }

    /**
     * Restart the call by disconnecting and reconnecting
     * This requires the VR to send a new offer
     */
    fun resetConnection() {
        Logger.log(TAG, "Reinitializing WebRTC connection")

        if (!isInitialized) {
            Logger.logError(TAG, "WebRTC not initialized")
            return
        }

        // First destroy the current peerConnection
        peerConnectionWithVR?.close()
        peerConnectionWithVR = null

        cyclingSpeedDataChannel?.close()
        cyclingSpeedDataChannel = null

        // Needed to allow re-adding the track to the peerConnection
        trackSender = null

        // Reinitialize the peerConnection
        initializePeerConnection()
    }

    /**
     * Enable the volume of the incoming audio track
     */
    fun enableVolume() {
        incomingAudioEnabled = true
        peerConnectionWithVR?.receivers?.forEach {
            if (it.track() is AudioTrack)
                it.track()?.setEnabled(true)
        }
    }

    /**
     * Disable the volume of the incoming audio track
     */
    fun disableVolume() {
        incomingAudioEnabled = false
        peerConnectionWithVR?.receivers?.forEach {
            if (it.track() is AudioTrack)
                it.track()?.setEnabled(false)
        }
    }

    /**
     * Disconnect from the WebRTC call
     */
    fun stopCall() {
        if (!isInitialized) return
        Logger.log(TAG, "Stopping call")

        stopBitrateStatsAcquisition()

        audioTrack.setEnabled(false)

        peerConnectionWithVR?.close()
        peerConnectionWithVR = null

        cyclingSpeedDataChannel?.close()
        cyclingSpeedDataChannel = null

        trackSender = null

        peerConnectionFactory.dispose()
    }

    private open class BasePeerConnectionObserver : PeerConnection.Observer {
        override fun onSignalingChange(signalingState: PeerConnection.SignalingState) {
            Logger.log(TAG, "Signaling state: $signalingState")
        }

        override fun onIceConnectionChange(iceConnectionState: PeerConnection.IceConnectionState) {
            Logger.log(TAG, "Ice connection state: $iceConnectionState")
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) {
            Logger.log(TAG, "Ice connection receiving: $receiving")
        }

        override fun onIceGatheringChange(iceGatheringState: PeerConnection.IceGatheringState) {
            Logger.log(TAG, "Ice gathering state: $iceGatheringState")
        }

        override fun onIceCandidate(iceCandidate: IceCandidate) {
            Logger.log(TAG, "New Ice candidate: $iceCandidate")
        }

        override fun onIceCandidatesRemoved(iceCandidates: Array<IceCandidate>) {
            Logger.log(TAG, "${iceCandidates.size} Ice candidates removed: $iceCandidates")
        }

        override fun onAddStream(mediaStream: MediaStream?) {
            Logger.log(TAG, "Stream added: $mediaStream")
        }

        override fun onRemoveStream(mediaStream: MediaStream) {
            Logger.log(TAG, "Stream stopped: $mediaStream")
        }

        override fun onDataChannel(dataChannel: DataChannel) {
            Logger.log(TAG, "Data channel opened: ${dataChannel.label()}")
        }

        override fun onRenegotiationNeeded() {
            Logger.log(TAG, "Renegotiation needed")
        }

        override fun onAddTrack(receiver: RtpReceiver, mediaStreams: Array<out MediaStream>) {
            Logger.log(TAG, "On add track")
        }

        override fun onTrack(transceiver: RtpTransceiver?) {
            Logger.log(TAG, "Track added")
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
            Logger.log(TAG, "Peer connection state changed: $newState")
        }
    }
}