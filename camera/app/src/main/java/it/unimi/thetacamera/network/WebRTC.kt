package it.unimi.thetacamera.network

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import it.unimi.thetacamera.callback.WebRTCEventHandler
import it.unimi.thetacamera.model.CommunicationController
import it.unimi.thetacamera.model.ConnectionParams
import it.unimi.thetacamera.network.WebRTCLibExtends.ThetaEnumerator
import it.unimi.thetacamera.network.bitrate_policy.BitratePolicyManager
import it.unimi.thetacamera.network.bitrate_policy.DiscreteBitratePolicy
import it.unimi.thetacamera.observer.SimpleSdpObserver
import it.unimi.thetacamera.utils.Logger
import it.unimi.thetacamera.utils.changeCodec
import it.unimi.thetacamera.utils.setMediaBitrate
import it.unimi.thetacamera.utils.toReadableDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.Logging.Severity
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.Priority
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.io.File

private fun getIceServer(
    address: String, username: String? = null, password: String? = null
): PeerConnection.IceServer {
    return PeerConnection.IceServer.builder(address).run {
        if (username != null) setUsername(username)
        if (password != null) setPassword(password)
        createIceServer()
    }
}

class WebRTC(
    private val roomCode : String,
    private val applicationContext : Context,
    private val audioManager: AudioManager,
    private val eventHandler: WebRTCEventHandler
) {
    companion object {
        private val TAG = WebRTC::class.simpleName
        private const val LIB_TAG = "WebRTC_Library"
        private const val VIDEO_TRACK_ID = "android_local_videotrack"
        private const val BITRATE_ACQUISITION_PERIOD = 1000L
        private val degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION
        private const val WEBRTC_LOGS_FILENAME = "webrtc_logs.txt"
        private const val RECEIVED_FPS_DATA_CHANNEL_LABEL = "received_fps"
        private const val RECEIVED_BITRATE_DATA_CHANNEL_LABEL = "received_bitrate"
        private val DEFAULT_CONNECTION_PARAMS = ConnectionParams()
        private val DATA_CHANNEL_OPTIONS = DataChannel.Init().apply {
            ordered = true
            maxRetransmitTimeMs = 2000
        }

        private val iceServers = arrayListOf(
            getIceServer("stun:turn.ewlab.di.unimi.it:3478"),
            getIceServer("turn:turn.ewlab.di.unimi.it:3478", "test", "test123"),
            getIceServer("turn:turn.ewlab.di.unimi.it:3478?transport=tcp", "test", "test123"),
            getIceServer("turn:turn.ewlab.di.unimi.it:5349", "test", "test123"),
            getIceServer("turn:turn.ewlab.di.unimi.it:5349?transport=tcp", "test", "test123"),
            getIceServer("stun:stun.l.google.com:19302")
        )
    }

    // Peer Connection initialization
    private lateinit var eglBase: EglBase
    private lateinit var peerConnectionFactory: PeerConnectionFactory
    private val peerConnectionInitOptions = PeerConnectionFactory.InitializationOptions.builder(
        applicationContext
    ).run {
        setInjectableLogger({ log, _, sourceFile -> Log.d(LIB_TAG, "$log ($sourceFile)") }, Severity.LS_VERBOSE)
        createInitializationOptions()
    }
    private val rtcConfig =  PeerConnection.RTCConfiguration(iceServers).apply {
        // it's very important to use new unified sdp semantics PLAN_B is deprecated
        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
    }

    // Peer Connection
    private var peerConnectionWithVR: PeerConnection? = null
    private val isInitialized
        get() = peerConnectionWithVR != null
    private lateinit var connectionParams: ConnectionParams

    // Video streaming
    private var videoCapturer: VideoCapturer? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var trackSender: RtpSender? = null
    private var bitratePolicyManager : BitratePolicyManager? = null
    private var currentTargetBitrateMbps: Int = 0

    // Incoming data channels
    private var receivedFpsDataChannel: DataChannel? = null
    private var receivedBitrateDataChannel: DataChannel? = null

    // Stats acquisition
    private var bitrateHandler: Handler? = null
    private val isAcquiringBitrate
        get() = bitrateHandler != null
    private var previousBytesSent = 0L
    private var previousTimestamp = 0L

    init {
        storeOldLogs()
    }

    /**
     * Setup peer connection and local stream
     */
    fun initCall() {
        if (isInitialized)
            return

        Logger.log(TAG, "WebRTC initialization")

        acquireCamera()
        eglBase = EglBase.create()
        initializePeerConnectionFactory()
        initializePeerConnection()
    }

    /**
     * Initialize the PeerConnectionFactory to create PeerConnections
     */
    private fun initializePeerConnectionFactory() {
        PeerConnectionFactory.initialize(peerConnectionInitOptions)

        val defaultVideoEncoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val defaultVideoDecoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

        peerConnectionFactory = PeerConnectionFactory.builder().run {
            setVideoEncoderFactory(defaultVideoEncoderFactory)
            setVideoDecoderFactory(defaultVideoDecoderFactory)
            createPeerConnectionFactory()
        }
    }

    /**
     * Initialize VideoTrack to get the video source from camera
     * This method should be called only when the connection configuration is received
     */
    private fun createVideoTrack() {
        if (videoTrack != null)
            return

        videoCapturer = createCameraCapturer(ThetaEnumerator(true)) ?: return
        Logger.log(TAG, "Camera capturer created")

        videoSource = peerConnectionFactory.createVideoSource(videoCapturer!!.isScreencast)
        surfaceTextureHelper = SurfaceTextureHelper.create("VideoCapturerThread", eglBase.eglBaseContext)
        videoCapturer?.initialize(surfaceTextureHelper, applicationContext, videoSource!!.capturerObserver)

        // Disable B-Format
        audioManager.setParameters("RicUseBFormat=false")

        // Start capture and create video track
        videoCapturer!!.startCapture(connectionParams.target_resolution.width, connectionParams.target_resolution.height, connectionParams.target_fps)
        videoTrack = peerConnectionFactory.createVideoTrack(VIDEO_TRACK_ID, videoSource).apply {
            setEnabled(true)
        }

        Logger.log(TAG, "Video track created")
    }

    /**
     * Create a camera capturer
     */
    private fun createCameraCapturer(enumerator: ThetaEnumerator): VideoCapturer? {
        return enumerator.getDeviceNames()
            .filter { enumerator.isBackFacing(it) }
            .firstNotNullOfOrNull { enumerator.createCapturer(it, null) }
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

                override fun onIceConnectionChange(iceConnectionState: PeerConnection.IceConnectionState) {
                    super.onIceConnectionChange(iceConnectionState)

                    if (iceConnectionState == PeerConnection.IceConnectionState.DISCONNECTED || iceConnectionState == PeerConnection.IceConnectionState.FAILED)
                        peerConnectionWithVR?.restartIce()
                }

                override fun onRenegotiationNeeded() {
                    super.onRenegotiationNeeded()

                    sendSdpOfferToVR()
                }

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                    super.onConnectionChange(newState)

                    eventHandler.onConnectionStateChanged(newState)
                }
            }

        return peerConnectionFactory.createPeerConnection(rtcConfig, observer)
    }

    /**
     * Send the IceCandidate to the VR
     */
    private fun sendIceCandidate(iceCandidate: IceCandidate) {
        val message = WebRTCCandidate.fromCandidate(
            roomCode,
            WebRTCMessage.Role.Camera,
            WebRTCMessage.Role.VR,
            iceCandidate
        )

        Logger.log(TAG, "Sending ice candidate to server")
        eventHandler.sendMessage(message)
    }

    /**
     * Function for starting the handler for getting the bitrate
     */
    fun startBitrateStatsAcquisition() {
        if (isAcquiringBitrate)
            return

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
        if (!isAcquiringBitrate) return
        Logger.log(TAG, "Stopping bitrate acquisition")

        bitrateHandler?.removeCallbacksAndMessages(null)
        bitrateHandler = null
    }

    /**
     * Save the bitrate of the current call
     */
    fun saveBitrateStats() {
        if (!isAcquiringBitrate) return

        peerConnectionWithVR?.getStats { rtcStatsReport ->
            for (report in rtcStatsReport.statsMap.values) {
                if (report.type == "outbound-rtp") {
                    Logger.log(TAG, "Report: ${report.members}")

                    report.members["bytesSent"]?.let {
                        val bytesSent = it.toString().toLong()
                        val fps = report.members["framesPerSecond"]?.toString() ?: "0.0"
                        val currentTimestamp = System.currentTimeMillis()

                        val targetBps = report.members["targetBitrate"]?.toString()?.toDouble() ?: 0.0
                        val targetMbps = targetBps / 1_000_000
                        Logger.log(TAG, "Target bitrate: $targetMbps Mbps")

                        if (previousBytesSent != 0L) {
                            val timeDifferenceSec = (currentTimestamp - previousTimestamp) / 1000.0
                            var actualBitrateMbps = (8 * (bytesSent - previousBytesSent) / timeDifferenceSec) / 1000_000
                            if (actualBitrateMbps < 0)
                                actualBitrateMbps = 0.0

                            Logger.log(TAG, "Actual Bitrate: $actualBitrateMbps Mbps")
                            eventHandler.onUsedBandwidthUpdate(actualBitrateMbps, currentTargetBitrateMbps.toDouble(), fps)
                        }

                        previousBytesSent = bytesSent
                        previousTimestamp = currentTimestamp
                    }
                }
            }
        } ?: run {
            eventHandler.onUsedBandwidthUpdate(0.0, 0.0, "0.0")
        }
    }

    /**
     * Start the video streaming
     */
    fun startStreaming() {
        Logger.log(TAG, "Starting streaming")

        CoroutineScope(Dispatchers.IO).launch {
            connectionParams = CommunicationController.getConnectionParams() ?: DEFAULT_CONNECTION_PARAMS
            createBitratePolicyManager()

            // if the trackSender is null, it means that the track has not been added to the peerConnection yet -> no streaming
            if (trackSender == null) {
                createVideoTrack()
                trackSender = peerConnectionWithVR?.addTrack(videoTrack)
            }

            createDataChannels()
            sendSdpOfferToVR()
        }
    }

    private fun createBitratePolicyManager() {
        bitratePolicyManager?.stopAdjustments()

        bitratePolicyManager = BitratePolicyManager(
            DiscreteBitratePolicy.Builder().run {
                setTargetFps(connectionParams.target_fps.toDouble())
                setFpsQueueLength(connectionParams.fps_queue_length)
                setExcludeFpsOutliers(connectionParams.exclude_fps_outliers)
                setAdjustInterval(connectionParams.adjust_interval)
                setStartDelay(connectionParams.adjustments_delay)
                setDefaultTargetBitrate(connectionParams.default_target_bitrate_mbps)
                setTargetBitrateMin(connectionParams.target_bitrate_min_mbps)
                setTargetBitrateMax(connectionParams.target_bitrate_max_mbps)
                setFpsSuperLow(connectionParams.fps_super_low)
                setFpsLow(connectionParams.fps_low)
                setFpsHigh(connectionParams.fps_high)
                setReduceDrasticFactor(connectionParams.reduce_drastic_factor)
                setReduceModerateFactor(connectionParams.reduce_moderate_factor)
                setIncreaseModerateFactor(connectionParams.increase_moderate_factor)
                build()
            },
            this::setConnectionParameters
        ).apply { startAdjustments() }
    }

    /**
     * Create the data channels for receiving the bitrate and the FPS from the VR
     *
     * TODO: the bitrate channel has not been implemented yet
     */
    private fun createDataChannels() {
        Logger.log(TAG, "Creating data channels")
        if (receivedFpsDataChannel != null)
            receivedFpsDataChannel?.close()

        receivedFpsDataChannel = peerConnectionWithVR?.createDataChannel(RECEIVED_FPS_DATA_CHANNEL_LABEL, DATA_CHANNEL_OPTIONS)?.apply {
            registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) {}
                override fun onStateChange() {}

                override fun onMessage(buffer: DataChannel.Buffer) {
                    val data = buffer.data

                    val bytes = ByteArray(data.remaining())
                    data.get(bytes)
                    val msg = String(bytes, Charsets.UTF_8)

                    val fps = try {
                        msg.toDouble()
                    } catch (e: NumberFormatException) {
                        Logger.logError(TAG, "Error parsing FPS from VR: $msg")
                        return
                    }

                    bitratePolicyManager?.onFpsUpdate(fps)
                }
            })
        }
    }

    /**
     * Send an SDP offer to the VR and set the local description
     */
    private fun sendSdpOfferToVR() {
        if (peerConnectionWithVR?.signalingState() != PeerConnection.SignalingState.STABLE)
            return

        peerConnectionWithVR?.restartIce()
        setConnectionParameters()

        val offerCreationObserver = object : SimpleSdpObserver() {
            override fun onCreateSuccess(sessionDescription: SessionDescription) {
                val newSdp = sessionDescription
                                .changeCodec(connectionParams.preferred_codec.toString(), false)
                                .setMediaBitrate(0, false)

                peerConnectionWithVR?.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        val message = WebRTCOffer.fromSessionDescription(
                            roomCode,
                            WebRTCMessage.Role.Camera,
                            WebRTCMessage.Role.VR,
                            newSdp
                        )

                        eventHandler.sendMessage(message)
                    }
                }, newSdp)
            }
        }

        Logger.log(TAG, "Sending offer to VR")
        peerConnectionWithVR?.createOffer(offerCreationObserver, MediaConstraints())
    }

    /**
     * Set the SDP remoteDescription from an answer
     * The camera should receive an answer from the VR after sending the offer
     */
    fun onAnswerReceived(message: WebRTCAnswer) {
        peerConnectionWithVR?.let { peerConnectionWithVR ->
            for (receiver in peerConnectionWithVR.receivers) {
                for (encoding in receiver.parameters.encodings) {
                    Logger.log(TAG, "Peer max bitrate: ${encoding.maxBitrateBps.toString()} Bps")
                }
            }

            Logger.log(TAG, "Received answer from VR")
            peerConnectionWithVR.setRemoteDescription(
                SimpleSdpObserver(),
                message.getSessionDescription()
            )

            peerConnectionWithVR.getStats { stats -> Logger.log(TAG, "Connection stats : $stats") }
        }
    }

    /**
     * Set the connection parameters to maximize the quality of the video
     *
     * @param bitrateMbps the bitrate in Mbps to set. If null, the default bitrate will be used
     */
    private fun setConnectionParameters(bitrateMbps: Double? = null) {
        currentTargetBitrateMbps = (bitrateMbps ?: connectionParams.default_target_bitrate_mbps).toInt()

        peerConnectionWithVR?.let { peerConnectionWithVR ->
            for (sender in peerConnectionWithVR.senders) {
                val parameters = sender.parameters
                parameters.degradationPreference = degradationPreference

                for (encode in parameters.encodings){
                    encode.maxBitrateBps = null
                    encode.minBitrateBps = currentTargetBitrateMbps * 1_000_000
                    encode.maxFramerate = connectionParams.target_fps
                    encode.networkPriority = Priority.HIGH
                }

                sender.setParameters(parameters)
            }
        }
    }

    /**
     * Set a new IceCandidate to the PeerConnection
     */
    fun addIceCandidate(candidate : IceCandidate) {
        peerConnectionWithVR?.addIceCandidate(candidate)
    }

    /**
     * Restart the call by disconnecting and reconnecting
     */
    fun resetConnection() {
        Logger.log(TAG, "Reinitializing WebRTC connection")

        if (!isInitialized) {
            Logger.logError(TAG, "WebRTC not initialized")
            return
        }

        bitratePolicyManager?.stopAdjustments()

        // First destroy the current peerConnection
        peerConnectionWithVR?.close()
        peerConnectionWithVR = null

        // Needed to allow re-adding the track to the peerConnection
        trackSender = null

        // Reinitialize the peerConnection
        initializePeerConnection()
    }

    /**
     * Disconnect from the WebRTC call and release the resources
     */
    fun stopCall() {
        if (!isInitialized) return
        Logger.log(TAG, "Stopping call")

        releaseCamera()
        stopBitrateStatsAcquisition()

        videoTrack?.setEnabled(false)
        videoCapturer?.stopCapture()

        bitratePolicyManager?.stopAdjustments()

        peerConnectionWithVR?.close()
        peerConnectionWithVR = null

        trackSender = null

        peerConnectionFactory.dispose()
    }

    /**
     * Acquire the camera to start video capture
     */
    private fun acquireCamera() {
        eventHandler.getCameraControl()
    }

    /**
     * Stop video capture and release the camera
     */
    private fun releaseCamera() {
        try {
            videoCapturer?.stopCapture()
        } catch (e: InterruptedException) {
            Logger.logError(TAG, "Error stopping video capture ${e.message}")
        }

        audioManager.setParameters("RicUseBFormat=true")
        eventHandler.releaseCameraControl()
    }

    /**
     * Store the old logs to a file
     */
    private fun storeOldLogs() {
        val dir = applicationContext.getExternalFilesDir(null)
        val logsFile = File(dir, WEBRTC_LOGS_FILENAME)
        if (logsFile.exists()) {
            val newFile = File(dir, "${logsFile.lastModified().toReadableDate()}_${WEBRTC_LOGS_FILENAME}")
            logsFile.renameTo(newFile)
        }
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
            Logger.log(TAG, "Data channel opened: $dataChannel")
        }

        override fun onRenegotiationNeeded() {
            Logger.log(TAG, "Renegotiation needed")
        }

        override fun onAddTrack(receiver: RtpReceiver, mediaStreams: Array<out MediaStream>) {
            Logger.log(TAG, "New track is being added")
        }

        override fun onTrack(transceiver: RtpTransceiver?) {
            Logger.log(TAG, "Track added")
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
            Logger.log(TAG, "Peer connection state changed: $newState")
        }
    }
}