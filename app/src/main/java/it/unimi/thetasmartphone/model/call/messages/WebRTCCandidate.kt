package it.unimi.thetacamera.call.messages

import org.json.JSONObject
import org.webrtc.IceCandidate

class WebRTCCandidate(
    room: String,
    sender: Role?,
    receiver: Role,
    val id: String,
    val label: Int,
    val candidate: String,
    local_timestamp: Long? = null,
    server_timestamp: Long? = null
) :
    WebRTCMessage(Type.Candidate, room, sender, receiver, local_timestamp, server_timestamp) {

    init {
        fields["id"] = id
        fields["label"] = label
        fields["candidate"] = candidate
    }

    fun getCandidate(): IceCandidate {
        return IceCandidate(id, label, candidate)
    }

    companion object {
        fun fromJSON(json: JSONObject): WebRTCCandidate {
            val sender = if (json.has("sender")) Role.fromString(json.getString("sender")) else null
            val local_timestamp = if (json.has("local_timestamp")) json.getLong("local_timestamp") else null
            val server_timestamp = if (json.has("server_timestamp")) json.getLong("server_timestamp") else null

            return WebRTCCandidate(
                json.getString("room"),
                sender,
                Role.fromString(json.getString("receiver")),
                json.getString("id"),
                json.getInt("label"),
                json.getString("candidate"),
                local_timestamp,
                server_timestamp
            )
        }

        fun fromCandidate(
            room: String,
            sender: Role,
            receiver: Role,
            candidate: IceCandidate
        ): WebRTCCandidate {
            return WebRTCCandidate(
                room,
                sender,
                receiver,
                candidate.sdpMid,
                candidate.sdpMLineIndex,
                candidate.sdp,
                System.currentTimeMillis()
            )
        }
    }
}