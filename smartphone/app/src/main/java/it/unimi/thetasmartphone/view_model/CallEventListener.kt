package it.unimi.thetasmartphone.view_model

interface CallEventListener {
    fun onPeerConnected(peer: Peer)

    fun onPeerDisconnected(peer: Peer)

    fun onCallStatusUpdate(callStatus: CallStatus)

    fun onStatsUploadedToServer()

    fun onUploadingStatsToServer()

    fun onFailedToUploadStatsToServer()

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
    enum class CallStatus(val isConnected: Boolean) {
        // The client is connecting to the signaling server
        ConnectingToServer(true),
        // The client is waiting for the other peers to connect. If a peer disconnects, the client will return to this state
        WaitingPeers(true),
        // The client is ready to start the call and is waiting for the smartphone to start it
        CanStart(true),
        // The call has started
        Started(true),
        // The client disconnected from the signaling server and could not reconnect
        ConnectionFailed(false),
        // The client disconnected from the signaling server
        Disconnected(false);
    }
}