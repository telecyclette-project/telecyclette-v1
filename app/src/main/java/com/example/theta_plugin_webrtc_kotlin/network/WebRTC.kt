package com.example.theta_plugin_webrtc_kotlin.network

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.Nullable
import com.example.theta_plugin_webrtc_kotlin.callback.MyCallback
import com.example.theta_plugin_webrtc_kotlin.network.WebRTCLibExtends.ThetaEnumerator
import com.example.theta_plugin_webrtc_kotlin.observer.SimpleSdpObserver
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.json.JSONException
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.NetworkPreference
import org.webrtc.PeerConnection
import org.webrtc.PeerConnection.IceConnectionState
import org.webrtc.PeerConnection.IceGatheringState
import org.webrtc.PeerConnection.IceServer
import org.webrtc.PeerConnection.SignalingState
import org.webrtc.PeerConnectionFactory
import org.webrtc.PeerConnectionFactory.InitializationOptions
import org.webrtc.RTCStatsCollectorCallback
import org.webrtc.RTCStatsReport
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.lang.Double
import java.nio.ByteBuffer
import java.util.Arrays
import java.util.regex.Matcher
import java.util.regex.Pattern


/**
 * WerRTC class
 */
class WebRTC(private val room : String, private val applicationContext : Context, private val mActivity: Activity, private val myCallback: MyCallback) {
    private val tag = "com.example.theta_plugin_webrtc_kotlin." + this.javaClass.simpleName

    private val size = 2  //2 for 4K and 1 for 2K
    private val codec = "H264"  //VP8, AV1, VP9, H264
    private val parameter = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION

    private val captureWidth = 1920
    private val captureHeight = 960
    private val captureFps = 30

    private lateinit var eglBase: EglBase

    private lateinit var mFactory: PeerConnectionFactory

    private lateinit var mVideoCapturer: VideoCapturer
    private lateinit var localVideoTrack: VideoTrack
    private val videoTrackID = "android_local_videotrack"
    private lateinit var localVideoSource: VideoSource
    private lateinit var surfaceTextureHelper: SurfaceTextureHelper

    private lateinit var mPeerConnection: PeerConnection

    private var mWebRTCConnected = false

    // Dichiarazione di una variabile globale per il metodo di stop
    private var stopGettingStats: (() -> Unit)? = null


    /**
     * Setup peer connection and local stream.
     */
    fun connect() {
        eglBase = EglBase.create()
        initializePeerConnectionFactory()
        createVideoTrackFromCamera()
        initializePeerConnections()
    }

    /**
     * initialization of PeerConnectionFactory, this is useful for creating a PeerConnection having a base called Factory
     */
    private fun initializePeerConnectionFactory() {

        InitializationOptions.builder(
            applicationContext
        ).createInitializationOptions().also { initializationOptions ->
            PeerConnectionFactory.initialize(initializationOptions)
        }

        val defaultVideoEncoderFactory = DefaultVideoEncoderFactory( eglBase.eglBaseContext, true, true)
        val defaultVideoDecoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

        mFactory = PeerConnectionFactory
            .builder()
            .setVideoEncoderFactory(defaultVideoEncoderFactory)
            .setVideoDecoderFactory(defaultVideoDecoderFactory)
            .createPeerConnectionFactory()
    }

    /**
     * function for taking the video from camera
     */
    private fun createVideoTrackFromCamera() {
        val capturer = createCameraCapturer(ThetaEnumerator(true))
        if (capturer != null) {
            mVideoCapturer = capturer
            // videoTrack
            localVideoSource = mFactory.createVideoSource(mVideoCapturer.isScreencast)
            surfaceTextureHelper =
                SurfaceTextureHelper.create("VideoCapturerThread", eglBase.eglBaseContext)
            mVideoCapturer.initialize(
                surfaceTextureHelper,
                applicationContext,
                localVideoSource.capturerObserver
            )
            (mActivity.getSystemService(Context.AUDIO_SERVICE) as AudioManager).setParameters("RicUseBFormat=false")

            mVideoCapturer.startCapture(captureWidth*size, captureHeight*size, captureFps)
            localVideoTrack = mFactory.createVideoTrack(videoTrackID, localVideoSource)
            localVideoTrack.setEnabled(true)
        }
    }

    /**
     * function for create a camera capturer
     */
    private fun createCameraCapturer(enumerator: ThetaEnumerator): VideoCapturer? {
        val deviceNames = enumerator.getDeviceNames()
        for (deviceName in deviceNames) {
            if (enumerator.isBackFacing(deviceName)) {
                val videoCapturer: VideoCapturer? = enumerator.createCapturer(deviceName, null)
                if (videoCapturer != null) {
                    return videoCapturer
                }
            }
        }
        return null
    }

    /**
     * initialization of a PeerConnection using custom function and PeerConnectionFactory
     */
    private fun initializePeerConnections() {
        val connection = createPeerConnection()
        if (connection != null){
            mPeerConnection = connection
            mWebRTCConnected = true
        }
    }

    /**
     * creation of a PeerConnection using an observer
     */
    private fun createPeerConnection(): PeerConnection? {
        val pcObserver: PeerConnection.Observer = object : PeerConnection.Observer {
            override fun onSignalingChange(signalingState: SignalingState) {
                Log.d(tag, "onSignalingChange: $signalingState")
            }

            override fun onIceConnectionChange(iceConnectionState: IceConnectionState) {
                Log.d(tag, "onIceConnectionChange: $iceConnectionState")
                if (iceConnectionState == IceConnectionState.CONNECTED) {
                    //startGettingStats() todo da rimuovere?
                }
            }

            override fun onIceConnectionReceivingChange(b: Boolean) {
                Log.d(tag, "onIceConnectionReceivingChange: $b")
            }

            override fun onIceGatheringChange(iceGatheringState: IceGatheringState) {
                Log.d(tag, "onIceGatheringChange: $iceGatheringState")
            }

            override fun onIceCandidate(iceCandidate: IceCandidate) {
                val message = JSONObject()
                try {
                    message.put("type", "candidate")
                    message.put("room", room)
                    message.put("sender", "Camera")
                    message.put("receiver", "VR Headset")
                    message.put("id", iceCandidate.sdpMid)
                    message.put("label", iceCandidate.sdpMLineIndex)
                    message.put("candidate", iceCandidate.sdp)
                    Log.d(tag, "onIceCandidate: sending candidate: $message")
                    myCallback.sendMessage(message)
                } catch (e: JSONException) {
                    e.printStackTrace()
                    Log.e(tag, e.toString())
                }
            }

            override fun onIceCandidatesRemoved(iceCandidates: Array<IceCandidate>) {
                Log.d(tag, "onIceCandidatesRemoved: " + iceCandidates.contentToString())
            }

            override fun onAddStream(mediaStream: MediaStream) {
                // Handle add stream
            }

            override fun onTrack(transceiver: RtpTransceiver) {
                Log.d(tag, "onTrack: ")
            }

            override fun onRemoveStream(mediaStream: MediaStream) {
                Log.d(tag, "onRemoveStream: ")
            }

            override fun onDataChannel(dc: DataChannel) {
                Log.d(tag, "onDataChannel: $dc")
            }

            override fun onRenegotiationNeeded() {
                Log.d(tag, "onRenegotiationNeeded: ")
            }

            override fun onAddTrack(p0: RtpReceiver, mediaStreams: Array<MediaStream>) {
                Log.d(tag, "onAddTrack: ")
            }
        }

        // rtcConfig contains STUN and TURN servers list
        val rtcConfig = PeerConnection.RTCConfiguration(
            arrayListOf(
                IceServer.builder("stun:turn.ewlab.di.unimi.it:3478").createIceServer(),
                IceServer.builder("turn:turn.ewlab.di.unimi.it:3478").setUsername("test").setPassword("test123").createIceServer(),
                IceServer.builder("turn:turn.ewlab.di.unimi.it:3478?transport=tcp").setUsername("test").setPassword("test123").createIceServer(),
                IceServer.builder("turn:turn.ewlab.di.unimi.it:5349").setUsername("test").setPassword("test123").createIceServer(),
                IceServer.builder("turn:turn.ewlab.di.unimi.it:5349?transport=tcp").setUsername("test").setPassword("test123").createIceServer())
        ).apply {
            // it's very important to use new unified sdp semantics PLAN_B is deprecated
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        return mFactory.createPeerConnection(rtcConfig, pcObserver)
    }

    /**
     * start the streaming
     */
    fun startStreamingVideo(): Boolean {
        mPeerConnection.addTrack(localVideoTrack) // Add the video track

        createOffer()

        return true
    }

    /**
     * Function for change the codec video
     */
    private fun preferCodec(sdp: String, codec: String, isAudio: Boolean): String {
        val lines = sdp.split("\r\n".toRegex()).dropLastWhile { it.isEmpty() }
            .toTypedArray()
        val mLineIndex: Int = findMediaDescriptionLine(isAudio, lines)
        if (mLineIndex == -1) {
            Log.w(tag, "No mediaDescription line, so can't prefer $codec")
            return sdp
        }
        // A list with all the payload types with name `codec`. The payload types are integers in the
        // range 96-127, but they are stored as strings here.
        val codecPayloadTypes: MutableList<String> = ArrayList()
        // a=rtpmap:<payload type> <encoding name>/<clock rate> [/<encoding parameters>]
        val codecPattern: Pattern = Pattern.compile("^a=rtpmap:(\\d+) $codec(/\\d+)+[\r]?$")
        for (line in lines) {
            val codecMatcher: Matcher = codecPattern.matcher(line)
            if (codecMatcher.matches()) {
                codecPayloadTypes.add(codecMatcher.group(1))
            }
        }
        if (codecPayloadTypes.isEmpty()) {
            Log.w(tag, "No payload types with name $codec")
            return sdp
        }
        val newMLine: String = movePayloadTypesToFront(codecPayloadTypes, lines[mLineIndex])
            ?: return sdp
        Log.d(tag, "Change media description from: " + lines[mLineIndex] + " to " + newMLine)
        lines[mLineIndex] = newMLine
        return joinString(Arrays.asList(*lines), "\r\n", true /* delimiterAtEnd */)
    }

    /**
     *  Returns the line number containing "m=audio|video", or -1 if no such line exists.
     */
    private fun findMediaDescriptionLine(isAudio: Boolean, sdpLines: Array<String>): Int {
        val mediaDescription = if (isAudio) "m=audio " else "m=video "
        for (i in sdpLines.indices) {
            if (sdpLines[i].startsWith(mediaDescription)) {
                return i
            }
        }
        return -1
    }

    /**
     * Function for changing the order of the codecs in the sdp
     */
    @Nullable
    private fun movePayloadTypesToFront(
        preferredPayloadTypes: List<String>, mLine: String
    ): String? {
        // The format of the media description line should be: m=<media> <port> <proto> <fmt> ...
        val origLineParts = Arrays.asList(*mLine.split(" ".toRegex()).dropLastWhile { it.isEmpty() }
            .toTypedArray())
        if (origLineParts.size <= 3) {
            Log.e(tag, "Wrong SDP media description format: $mLine")
            return null
        }
        val header: List<String> = origLineParts.subList(0, 3)
        val unpreferredPayloadTypes: MutableList<String> =
            ArrayList(origLineParts.subList(3, origLineParts.size))
        unpreferredPayloadTypes.removeAll(preferredPayloadTypes)
        // Reconstruct the line with `preferredPayloadTypes` moved to the beginning of the payload
        // types.
        val newLineParts: MutableList<String> = ArrayList()
        newLineParts.addAll(header)
        newLineParts.addAll(preferredPayloadTypes)
        newLineParts.addAll(unpreferredPayloadTypes)
        return joinString(newLineParts, " ", false /* delimiterAtEnd */)
    }

    /**
     * Function for joining two strings with a delimiter
     */
    private fun joinString(
        s: Iterable<CharSequence?>, delimiter: String, delimiterAtEnd: Boolean
    ): String {
        val iter = s.iterator()
        if (!iter.hasNext()) {
            return ""
        }
        val buffer = StringBuilder(iter.next())
        while (iter.hasNext()) {
            buffer.append(delimiter).append(iter.next())
        }
        if (delimiterAtEnd) {
            buffer.append(delimiter)
        }
        return buffer.toString()
    }

    /**
     * Create Session Description Protocol to offer
     */
    private fun createOffer() {
        changeParameters()
        mPeerConnection.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sessionDescription: SessionDescription) {
                Log.d(tag, "onCreateSuccess: ")
                var sdp = sessionDescription.description
                sdp = preferCodec(sdp, codec, false)
                val newDesc = SessionDescription(sessionDescription.type, sdp)
                mPeerConnection.setLocalDescription(SimpleSdpObserver(), newDesc)
                //val desc = setMediaBitrate(new_desc.description, "video", 1000000)
                //Log.d(tag, "sdp: $desc")
                val message = JSONObject()
                try {
                    message.put("type", "offer")
                    message.put("room", room)
                    message.put("sender", "Camera")
                    message.put("receiver", "VR Headset")
                    message.put("sdp", newDesc.description)

                    myCallback.sendMessage(message)
                } catch (e: JSONException) {
                    e.printStackTrace()
                    Log.e(tag, e.toString())
                }
            }
        }, MediaConstraints())
    }

    private fun setMediaBitrate(sdp: String, media: String, bitrateKbps: Int): String {
        val lines = sdp.split("\n").toMutableList()

        var line = -1
        for (i in lines.indices) {
            if (lines[i].startsWith("m=$media")) {
                line = i
                break
            }
        }
        if (line == -1) {
            Log.d(tag, "Could not find the m line for $media")
            return sdp
        }
        Log.d(tag, "Found the m line for $media at line $line")

        // Pass the m line
        line++

        // Skip i and c lines
        while (lines[line].startsWith("i=") || lines[line].startsWith("c=")) {
            line++
        }

        // If we're on a b line, replace it
        var res = ""
        if (lines[line].startsWith("b")) {
            Log.d(tag, "Replaced b line at line $line")
            lines[line] = "b=AS:$bitrateKbps"
            res = lines.joinToString("\n")
        } else {
            // Add a new b line
            Log.d(tag, "Adding new b line before line $line")
            val newLines = lines.subList(0, line).toMutableList()
            newLines.add("b=AS:$bitrateKbps")
            newLines.addAll(lines.subList(line, lines.size))
            res = newLines.joinToString("\n")
        }

        return res
    }

    /**
     * Function for setting the MAINTAIN_FRAMERATE parameter
     */
    private fun changeParameters() {
        val senders = mPeerConnection.senders
        for (sender in senders){
            val parameters = sender.parameters
            parameters.degradationPreference = parameter
            for (encode in parameters.encodings){
                encode.maxBitrateBps
            }

            for (encode in parameters.encodings){
                encode.maxBitrateBps = 987654321
                encode.maxFramerate = captureFps
                encode.minBitrateBps = null
                encode.networkPriority = 4
            }
            sender.setParameters(parameters)
        }
    }

    /**
     * Function for starting the handler for getting the bitrate
     */
    fun startGettingStats() {
        Log.d(tag, "startGettingStats()")
        val handler = Handler(Looper.getMainLooper())
        val interval: Long = 2000  // 2 second
        previousBytesSent = 0

        val runnable = object : Runnable {
            override fun run() {
                getStats()
                handler.postDelayed(this, interval)
            }
        }
        handler.post(runnable)

        // Aggiungi il metodo per fermare l'handler
        stopGettingStats = {
            handler.removeCallbacks(runnable)
        }
    }

    // Funzione per fermare l'handler
    fun stopGettingStats() {
        stopGettingStats?.invoke()
    }

    /**
     * Function for getting the bitrate of the video
     */
    private var previousBytesSent = 0
    private var previousTimestamp = 0L

    fun getStats() {
        mPeerConnection.getStats { rtcStatsReport ->
            for (report in rtcStatsReport.statsMap.values) {
                if (report.type == "outbound-rtp") {
                    Log.d(tag, "Report: ${report.members}")
                    if (report.members["targetBitrate"] != null){
                        val target = report.members["targetBitrate"].toString()
                        Log.d(tag, "targetBitrate: ${target.toDouble() / 1000} Kbps")
                        val bytesSent = report.members["bytesSent"].toString()
                        val fps = report.members["framesPerSecond"].toString()

                        val timestamp = System.currentTimeMillis()

                        if(previousBytesSent != 0){
                            val timeDif = (timestamp - previousTimestamp) / 1000
                            val bitrate = 8 * (bytesSent.toInt() - previousBytesSent) /  timeDif
                            Log.d(tag, "Actual Bitrate: ${bitrate.toDouble() / 1000} Kbps")
                            myCallback.onBitrateUpdate(bitrate.toDouble() / 1000, target.toDouble() / 1000, fps)
                        }
                        previousBytesSent = bytesSent.toInt()
                        previousTimestamp = timestamp
                    }
                }
            }
        }
    }

    /**
     * Store the received answer SDP.
     */
    fun answerReceived(message: JSONObject) {
        for (receiver in mPeerConnection.receivers){
            for (encoding in receiver.parameters.encodings){
                Log.e(tag, "maxBitrate peer: ${encoding.maxBitrateBps.toString()}")
            }
        }
        mPeerConnection.setRemoteDescription(
            SimpleSdpObserver(),
            SessionDescription(
                SessionDescription.Type.ANSWER,
                message.getString("sdp")
            )
        )

        mPeerConnection.getStats(object : RTCStatsCollectorCallback {
            override fun onStatsDelivered(p0: RTCStatsReport?) {
                Log.d(tag, "stats : ${p0.toString()}")
            }
        })

    }

    /**
     * Store the received answer SDP.
     */
    fun peerReceived(candidate : IceCandidate) {
        mPeerConnection.addIceCandidate(candidate)
    }

    /**
     * Stop video and audio capture
     */
    private fun stopCapture() {
        try {
            mVideoCapturer.stopCapture()
        } catch (e: InterruptedException) {
            Log.e(tag, "Stop Capture error.")
        }
        (mActivity.getSystemService(Context.AUDIO_SERVICE) as AudioManager).setParameters("RicUseBFormat=true")
    }

    /**
     * function for restarting the WEBRTC call
     */
    fun restartCall() {
        Log.d(tag, "restartCall()")
        mPeerConnection.dispose()
        initializePeerConnections()
    }

    /**
     * Dispose local stream and peer connection
     */
    fun stopWebRTC() {
        if (!mWebRTCConnected) {
            return
        }
        stopPreview()
        mPeerConnection.dispose()
        localVideoTrack.dispose()
        surfaceTextureHelper.dispose()
        localVideoSource.dispose()
        mVideoCapturer.dispose()
        mFactory.dispose()
        mWebRTCConnected = false
        myCallback.cameraOpen()
    }


    /**
     * Start preview
     */
    fun startPreview() {
        myCallback.cameraClose()
        sleep(500)
    }

    /**
     * Start preview
     */
    private fun stopPreview(){
        stopCapture()
    }

    /**
     * Sleep for the specified time
     */
    private fun sleep(milisec: Int) {
        try {
            Thread.sleep(milisec.toLong())
        } catch (e: InterruptedException) {
            e.printStackTrace()
            throw RuntimeException(e)
        }
    }
}