package it.unimi.thetasmartphone.network

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import it.unimi.thetasmartphone.callback.ServiceCallback
import it.unimi.thetasmartphone.observer.SimpleSdpObserver
import org.json.JSONException
import org.json.JSONObject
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
import org.webrtc.RtpTransceiver
import org.webrtc.SessionDescription

class WebRTC (private val applicationContext : Context, private val serviceCallback: ServiceCallback){

    private val tag = "it.unimi.thetasmartphone.activity.network.WebRTC"

    private lateinit var eglBase: EglBase

    private lateinit var factory : PeerConnectionFactory

    private lateinit var audioConstraints: MediaConstraints
    private lateinit var audioSource: AudioSource
    private lateinit var localAudioTrack: AudioTrack
    private val audioTrackID = "android_local_audiotrack"

    private lateinit var peerConnection: PeerConnection

    private var mWebRTCConnected = false

    private var sharedPreferences : SharedPreferences
    private var editor : SharedPreferences.Editor

    //shared preferences data
    private val room : String

    init {
        //get data from shared preferences
        sharedPreferences = applicationContext.getSharedPreferences("Preferences", Context.MODE_PRIVATE)
        editor = sharedPreferences.edit()
        room = sharedPreferences.getString("room", "STANZA")!!
    }
    /**
     * Setup peer connection and local stream.
     */
    fun connect() {
        eglBase = EglBase.create()
        initializePeerConnectionFactory()
        createAudioTrack()
        initializePeerConnections()
    }

    /**
     * initialization of PeerConnectionFactory, this is useful for creating a PeerConnection having a base called Factory
     */
    private fun initializePeerConnectionFactory() {

        PeerConnectionFactory.InitializationOptions.builder(
            applicationContext
        ).createInitializationOptions().also { initializationOptions ->
            PeerConnectionFactory.initialize(initializationOptions)
        }

        val defaultAudioEncoderFactoryFactory = BuiltinAudioEncoderFactoryFactory()
        val defaultAudioDecoderFactoryFactory = BuiltinAudioDecoderFactoryFactory()

        factory = PeerConnectionFactory.builder()
            .setAudioDecoderFactoryFactory(defaultAudioDecoderFactoryFactory)
            .setAudioEncoderFactoryFactory(defaultAudioEncoderFactoryFactory)
            .createPeerConnectionFactory()
    }

    /**
     * initialization of an AudioTrack, this is used for getting the audio Source
     */
    private fun createAudioTrack() {
        audioConstraints = MediaConstraints()

        // Create an AudioSource instance
        audioSource = factory.createAudioSource(audioConstraints)
        localAudioTrack = factory.createAudioTrack(audioTrackID, audioSource)
        localAudioTrack.setEnabled(true)
    }

    /**
     * initialization of a PeerConnection using custom function and PeerConnectionFactory
     */
    private fun initializePeerConnections() {
        val connection = createPeerConnection()
        if (connection != null){
            peerConnection = connection
            mWebRTCConnected = true
        }
    }

    /**
     * creation of a PeerConnection using an observer
     */
    private fun createPeerConnection(): PeerConnection? {
        val pcObserver: PeerConnection.Observer =
            object : PeerConnection.Observer {
                override fun onSignalingChange(signalingState: PeerConnection.SignalingState) {
                    Log.d(tag, "onSignalingChange: $signalingState")
                }

                override fun onIceConnectionChange(iceConnectionState: PeerConnection.IceConnectionState) {
                    Log.d(tag, "onIceConnectionChange: $iceConnectionState")
                    if (iceConnectionState == PeerConnection.IceConnectionState.CONNECTED) {
                        startGettingStats()
                    }
                }

                override fun onIceConnectionReceivingChange(b: Boolean) {
                    Log.d(tag, "onIceConnectionReceivingChange: $b")
                }

                override fun onIceGatheringChange(iceGatheringState: PeerConnection.IceGatheringState) {
                    Log.d(tag, "onIceGatheringChange: $iceGatheringState")
                }

                override fun onIceCandidate(iceCandidate: IceCandidate) {
                    val message = JSONObject()
                    try {
                        message.put("type", "candidate")
                        message.put("room", room)
                        message.put("sender", "Smartphone")
                        message.put("receiver", "VR Headset")
                        message.put("id", iceCandidate.sdpMid)
                        message.put("label", iceCandidate.sdpMLineIndex)
                        message.put("candidate", iceCandidate.sdp)
                        Log.d(
                            tag,
                            "onIceCandidate: sending candidate $message"
                        )
                        serviceCallback.sendMessage(message)
                    } catch (e: JSONException) {
                        e.printStackTrace()
                        Log.e(tag, e.toString())
                    }
                }

                override fun onIceCandidatesRemoved(iceCandidates: Array<IceCandidate>) {
                    Log.d(tag, "onIceCandidatesRemoved: $iceCandidates")
                }

                override fun onAddStream(mediaStream: MediaStream?) {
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

                override fun onAddTrack(p0: RtpReceiver, p1: Array<out MediaStream>) {
                    Log.d(tag, "onAddTrack: ")
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    Log.d(tag, "onTrack: ")
                    if (transceiver != null && transceiver.receiver != null && transceiver.receiver.track() != null) {
                        val track = transceiver.receiver.track()
                        if (track is AudioTrack) {
                            // Handle incoming audio track
                            Log.d(tag, "track audio ricevuta")
                            handleIncomingAudioTrack(track)
                        }
                    }
                }

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                    Log.d(tag, "onConnectionChange: $newState")
                }
            }
        // rtcConfig contains STUN and TURN servers list
        val rtcConfig = PeerConnection.RTCConfiguration(
            arrayListOf(
                PeerConnection.IceServer.builder("stun:turn.ewlab.di.unimi.it:3478").createIceServer(),
                PeerConnection.IceServer.builder("turn:turn.ewlab.di.unimi.it:3478").setUsername("test").setPassword("test123").createIceServer(),
                PeerConnection.IceServer.builder("turn:turn.ewlab.di.unimi.it:3478?transport=tcp").setUsername("test").setPassword("test123").createIceServer(),
                PeerConnection.IceServer.builder("turn:turn.ewlab.di.unimi.it:5349").setUsername("test").setPassword("test123").createIceServer(),
                PeerConnection.IceServer.builder("turn:turn.ewlab.di.unimi.it:5349?transport=tcp").setUsername("test").setPassword("test123").createIceServer())
        ).apply {
            // it's very important to use new unified sdp semantics PLAN_B is deprecated
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        return factory.createPeerConnection(rtcConfig, pcObserver)
    }

    /**
     * enable the audioTrack for listen it
     */
    private fun handleIncomingAudioTrack(audioTrack: AudioTrack) {
        audioTrack.setEnabled(true)
    }

    /**
     * start the streaming
     */
    fun startStreamingVideo() : Boolean{
        peerConnection.addTrack(localAudioTrack) // Add the audio track

        return true
    }

    /**
     * Function for starting the handler for getting the bitrate
     */
    fun startGettingStats() {
        val handler = Handler(Looper.getMainLooper())
        val interval: Long = 2000  // 2 second
        previousBitrate = 0

        val runnable = object : Runnable {
            override fun run() {
                getStats()
                handler.postDelayed(this, interval)
            }
        }

        handler.post(runnable)
    }

    /**
     * Function for getting the bitrate of the video
     */
    private var previousBitrate = 0
    fun getStats() {
        peerConnection.getStats { rtcStatsReport ->
            for (report in rtcStatsReport.statsMap.values) {
                if (report.type == "outbound-rtp") {
                    val bitrate = report.members["bytesSent"].toString()
                    Log.d(tag, "Bitrate: ${bitrate.toInt() - previousBitrate}")
                    previousBitrate = bitrate.toInt()
                }
            }
        }
    }

    /**
     * function for setting the remoteDescription from offer
     */
    fun offerReceived(message : JSONObject){
        peerConnection.setRemoteDescription(
            object : SimpleSdpObserver() {

                override fun onSetFailure(s: String) {
                    Log.d(tag, "onSetFailure: $s")
                }

                override fun onSetSuccess() {
                    doAnswer()
                }
            },
            SessionDescription(
                SessionDescription.Type.OFFER,
                message.getString("sdp")
            )
        )
    }
    /**
     * function for creating an answer and emit that
     */
    private fun doAnswer() {
        //set the local description and send the answer to the sender
        val sdpMediaConstraints = MediaConstraints()
        peerConnection.createAnswer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sessionDescription: SessionDescription) {
                peerConnection.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        val message = JSONObject()
                        try {
                            message.put("type", "answer")
                            message.put("room", room)
                            message.put("sender", "Smartphone")
                            message.put("receiver", "VR Headset")
                            message.put("sdp", sessionDescription.description)
                            Log.d(tag, "answer sent: $message")
                            serviceCallback.sendMessage(message)
                        } catch (e: JSONException) {
                            e.printStackTrace()
                            Log.e(tag, e.toString())
                        }
                    }
                }, sessionDescription)
            }
        }, sdpMediaConstraints)
    }

    /**
     * function for setting the remoteDescription from answer
     */
    fun answerReceived(message: JSONObject) {
        peerConnection.setRemoteDescription(
            SimpleSdpObserver(),
            SessionDescription(
                SessionDescription.Type.ANSWER,
                message.getString("sdp")
            )
        )
    }

    /**
     * function for setting the candidate
     */
    fun peerReceived(candidate: IceCandidate) {
        peerConnection.addIceCandidate(candidate)
    }

    /**
     * function for restarting the WEBRTC call
     */
    fun restartCall() {
        peerConnection.dispose()
        initializePeerConnections()
    }

    /**
     * function for stopping the WEBRTC call
     */
    fun stopWebrtc(){
        Log.d(tag,"stopWebRTC")
        if (!mWebRTCConnected) {
            // If you have finished already, I will not do anything
            return
        }
        peerConnection.dispose()
        localAudioTrack.dispose()
        factory.dispose()
        mWebRTCConnected = false
    }


}