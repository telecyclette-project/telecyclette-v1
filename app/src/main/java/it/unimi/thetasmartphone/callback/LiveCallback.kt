package it.unimi.thetasmartphone.callback

import it.unimi.thetasmartphone.activity.LiveActivity
import org.json.JSONObject
import org.webrtc.IceCandidate

interface LiveCallback {
    fun connectPeer(foundHeadset : Boolean, foundCamera : Boolean, foundSmartphone: Boolean)

    fun disconnectPeer(foundHeadset : Boolean, foundCamera : Boolean, foundSmartphone: Boolean)

    fun changeState(state: LiveActivity.SigState)

    fun playAlertSound(mediaPlayer : String)

    fun callReady()

    fun serverDataReceived()

    fun waitServerResponse()

    fun fileSaved()
}