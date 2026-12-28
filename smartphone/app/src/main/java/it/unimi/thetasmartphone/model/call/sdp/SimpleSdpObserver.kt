package it.unimi.thetasmartphone.model.call.sdp

import org.webrtc.SdpObserver
import org.webrtc.SessionDescription

internal open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(sessionDescription: SessionDescription) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(err: String) {}
    override fun onSetFailure(err: String) {}
}