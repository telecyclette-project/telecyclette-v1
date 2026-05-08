package it.unimi.thetacamera.network

import org.json.JSONException
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription

abstract class WebRTCMessage(
    val type: Type,
    val room: String,
    val sender: Role?,
    val receiver: Role,
    val local_timestamp: Long? = null,
    val server_timestamp: Long? = null
) {

    enum class Type(val value: String) {
        Offer("offer"),
        Answer("answer"),
        Candidate("candidate");

        companion object {
            fun fromString(value: String): Type {
                return entries.firstOrNull { it.value == value } ?: throw IllegalArgumentException("Unknown type: $value")
            }
        }
    }

    enum class Role(val value: String) {
        Smartphone("Smartphone"),
        VR("VR Headset"),
        Camera("Camera");

        companion object {
            fun fromString(value: String): Role {
                return entries.firstOrNull { it.value == value } ?: throw IllegalArgumentException("Unknown role: $value")
            }
        }
    }

    protected val fields = mutableMapOf<String, Any>()

    fun toJSON(): JSONObject? {
        return try {
            val json = JSONObject()
            json.put("type", type.value)
            json.put("room", room)
            sender?.let { json.put("sender", it.value) }
            json.put("receiver", receiver.value)
            json.put("local_timestamp", local_timestamp)
            json.put("server_timestamp", server_timestamp)

            for ((key, value) in fields) {
                json.put(key, value)
            }

            json
        } catch (_: JSONException) {
            null
        }
    }

    companion object {
        fun fromJSON(json: JSONObject): WebRTCMessage? {
            try {
                val type = Type.fromString(json.getString("type"))
                return when (type) {
                    Type.Offer -> WebRTCOffer.fromJSON(json)
                    Type.Answer -> WebRTCAnswer.fromJSON(json)
                    Type.Candidate -> WebRTCCandidate.fromJSON(json)
                }
            } catch (e: JSONException) {
                return null
            } catch (e: IllegalArgumentException) {
                return null
            }
        }
    }
}

class WebRTCAnswer(
    room: String,
    sender: Role?,
    receiver: Role,
    val sdp: String,
    local_timestamp: Long? = null,
    server_timestamp: Long? = null
) : WebRTCMessage(Type.Answer, room, sender, receiver, local_timestamp, server_timestamp) {
    init {
        fields["sdp"] = sdp
    }

    fun getSessionDescription(): SessionDescription {
        return SessionDescription(SessionDescription.Type.ANSWER, sdp)
    }

    companion object {
        fun fromJSON(json: JSONObject): WebRTCAnswer {
            val sender = if (json.has("sender")) Role.fromString(json.getString("sender")) else null
            val local_timestamp = if (json.has("local_timestamp")) json.getLong("local_timestamp") else null
            val server_timestamp = if (json.has("server_timestamp")) json.getLong("server_timestamp") else null

            return WebRTCAnswer(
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
        ): WebRTCAnswer {
            return WebRTCAnswer(room, sender, receiver, sessionDescription.description, System.currentTimeMillis())
        }
    }
}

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

class WebRTCCandidate(
    room: String,
    sender: Role?,
    receiver: Role,
    val id: String,
    val label: Int,
    val candidate: String,
    local_timestamp: Long? = null,
    server_timestamp: Long? = null,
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