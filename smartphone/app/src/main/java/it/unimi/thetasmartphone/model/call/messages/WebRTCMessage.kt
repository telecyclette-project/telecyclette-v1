package it.unimi.thetacamera.call.messages

import org.json.JSONException
import org.json.JSONObject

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




