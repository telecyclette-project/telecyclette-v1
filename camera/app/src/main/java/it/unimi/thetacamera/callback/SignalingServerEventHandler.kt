package it.unimi.thetacamera.callback

import it.unimi.thetacamera.network.WebRTCAnswer
import org.webrtc.IceCandidate

interface SignalingServerEventHandler {
    fun onPeerConnected(peer: Peer)

    fun onPeerDisconnected(peer: Peer)

    fun onCallStatusUpdate(callStatus: CallStatus)

    fun startStreaming()

    fun onAnswerReceived(message: WebRTCAnswer)

    fun onIceCandidateReceived(candidate: IceCandidate)

    fun stopStreaming()

    fun onUploadingStatsToServer()

    fun onStatsUploadedToServer()

    fun onFailedToUploadStatsToServer()

    fun onAvailableBandwidthUpdate(bandMbps: Double)

    fun onStartGettingStats()

    fun onStopGettingStats()

    enum class Peer(val role: String) {
        Headset("headset"),
        Camera("camera"),
        Smartphone("smartphone");

        companion object {
            fun fromRole(role: String): Peer {
                return entries.firstOrNull { it.role == role } ?: throw IllegalArgumentException("Unknown role: $role")
            }
        }
    }

    /**
     * Enum class that represents the status of the call
     */
    enum class CallStatus {
        // The client is connecting to the signaling server
        ConnectingToServer,
        // The client is waiting for the other peers to connect. If a peer disconnects, the client will return to this state
        WaitingPeers,
        // The client is ready to start the call and is waiting for the smartphone to start it
        CanStart,
        // The call has started
        Started,
        // The client disconnected from the signaling server and could not reconnect
        ConnectionFailed,
        // The client disconnected from the signaling server
        Disconnected
    }
}