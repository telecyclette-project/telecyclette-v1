package it.unimi.thetacamera.callback

import it.unimi.thetacamera.network.WebRTCMessage
import org.webrtc.PeerConnection

interface WebRTCEventHandler {
    fun sendMessage(message: WebRTCMessage)

    fun releaseCameraControl()

    fun getCameraControl()

    fun onUsedBandwidthUpdate(bitrateMbps: Double, targetMbps: Double, fps : String)

    fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState?)
}