package it.unimi.thetacamera.call.messages

import org.json.JSONObject
import org.webrtc.SessionDescription

class WebRTCOffer(
    room: String,
    sender: Role?,
    receiver: Role,
    val sdp: String,
    local_timestamp: Long? = null,
    server_timestamp: Long? = null
) : WebRTCMessage(Type.Offer, room, sender, receiver, local_timestamp, server_timestamp) {
    init {
        fields["sdp"] = sdp
    }

    fun getSessionDescription(): SessionDescription {
        return SessionDescription(SessionDescription.Type.OFFER, sdp)
    }

    companion object {
        fun fromJSON(json: JSONObject): WebRTCOffer {
            val sender = if (json.has("sender")) Role.fromString(json.getString("sender")) else null
            val local_timestamp = if (json.has("local_timestamp")) json.getLong("local_timestamp") else null
            val server_timestamp = if (json.has("server_timestamp")) json.getLong("server_timestamp") else null

            return WebRTCOffer(
                json.getString("room"),
                sender,
                Role.fromString(json.getString("receiver")),
                json.getString("sdp"),
                local_timestamp,
                server_timestamp
            )
        }

        fun fromSessionDescription(
            room: String,
            sender: Role,
            receiver: Role,
            sessionDescription: SessionDescription
        ): WebRTCOffer {
            return WebRTCOffer(room, sender, receiver, sessionDescription.description, System.currentTimeMillis())
        }
    }
}