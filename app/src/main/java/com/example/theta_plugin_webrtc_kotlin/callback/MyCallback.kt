package com.example.theta_plugin_webrtc_kotlin.callback

import com.example.theta_plugin_webrtc_kotlin.MainActivity
import org.json.JSONObject
import org.webrtc.IceCandidate

interface MyCallback {
    fun connectPeer(foundHeadset : Boolean, foundCamera : Boolean, foundSmartphone: Boolean)

    fun disconnectPeer(foundHeadset : Boolean, foundCamera : Boolean, foundSmartphone: Boolean)

    fun changeState(state: MainActivity.SigState)

    fun startStreamingVideo() : Boolean

    fun sendMessage(message : JSONObject)

    fun answerReceived(message: JSONObject)

    fun peerReceived(candidate: IceCandidate)

    fun restartCall()

    fun cameraOpen()

    fun cameraClose()

    fun waitServerResponse()

    fun serverDataReceived()

    fun onBitrateUpdate(bitrateKbps: Double = 0.0, targetKbps: Double = 0.0, fps : String = "", band : Double = 0.0)

    fun startGettingStats()
}