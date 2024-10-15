package it.unimi.thetasmartphone.callback

import org.json.JSONObject
import org.webrtc.IceCandidate

interface ServiceCallback {

    fun startStreamingVideo() : Boolean

    fun sendMessage(message : JSONObject)

    fun offerReceived(message: JSONObject)

    fun answerReceived(message: JSONObject)

    fun peerReceived(candidate: IceCandidate)

    fun restartCall()
}