package it.unimi.thetasmartphone.model.call.callback

import it.unimi.thetacamera.call.messages.WebRTCMessage
import org.webrtc.PeerConnection

interface WebRTCEventHandler {
    fun onMessageToSend(message: WebRTCMessage)

    fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState?)

    fun onCyclingSpeed(speed: Double)
}