package it.unimi.thetasmartphone.model.call.callback

import it.unimi.thetacamera.call.messages.WebRTCOffer
import org.webrtc.IceCandidate

interface SignalingServerEventHandler {
    fun onStartStreaming() : Boolean

    fun onReinitializeConnection()

    fun onOfferReceived(message: WebRTCOffer)

    fun onIceCandidateReceived(candidate: IceCandidate)

    fun onStartGettingStats()

    fun onStopGettingStats()
}