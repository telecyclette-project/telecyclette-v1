package it.unimi.thetacamera.model

import com.google.gson.Gson
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonSyntaxException
import java.lang.reflect.Type


data class ConnectionParams(
    val default_target_bitrate_mbps: Double = 15.0,
    val target_resolution: Resolution = Resolution._2K,
    val target_fps: Int = 24,
    val preferred_codec: Codec = Codec.H264,
    val fps_queue_length: Double = 10.0,
    val adjustments_delay: Double = 30.0,
    val adjust_interval: Double = 5.0,
    val fps_super_low: Double = 10.0,
    val fps_low: Double = 15.0,
    val fps_high: Double = 20.0,
    val target_bitrate_min_mbps: Double = 5.0,
    val target_bitrate_max_mbps: Double = 40.0,
    val reduce_drastic_factor: Double = 0.5,
    val reduce_moderate_factor: Double = 0.8,
    val increase_moderate_factor: Double = 1.2,
    val exclude_fps_outliers: Boolean = false
) {
    companion object {
        private val gsonDeserializer = Gson().newBuilder()
            .registerTypeAdapter(Resolution::class.java, ResolutionDeserializer())
            .registerTypeAdapter(Codec::class.java, CodecDeserializer())
            .create()

        fun fromJson(json: String): ConnectionParams? {
            return try {
                gsonDeserializer.fromJson(json, ConnectionParams::class.java)
            } catch (e: JsonSyntaxException) {
                null
            }
        }
    }
}

enum class Resolution(val width: Int, val height: Int) {
    _2K(1920, 960),
    _4K(3840, 1920);

    companion object {
        fun fromString(value: String): Resolution {
            return when (value) {
                "2K" -> _2K
                "4K" -> _4K
                else -> throw IllegalArgumentException("Invalid resolution value")
            }
        }
    }
}

enum class Codec {
    VP8,
    AV1,
    VP9,
    H264
}

class ResolutionDeserializer : JsonDeserializer<Resolution> {
    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): Resolution {
        return Resolution.fromString(json.asString)
    }
}

class CodecDeserializer : JsonDeserializer<Codec> {
    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): Codec {
        return Codec.valueOf(json.asString)
    }
}