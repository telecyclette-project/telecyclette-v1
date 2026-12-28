package it.unimi.thetasmartphone.model.api

import com.google.gson.Gson
import com.google.gson.JsonSyntaxException

data class CallParameters(
    val speed_queue_length: Double = 20.0,
    val feedback_delay: Double = 30.0,
    val feedback_interval: Double = 10.0,
    val stop_below: Double = 20.0,
    val change_factor: Double = 0.2,
    val exclude_speed_outliers: Boolean = false
) {
    companion object {
        private val gsonDeserializer = Gson().newBuilder().create()

        fun fromJson(json: String): CallParameters? {
            return try {
                gsonDeserializer.fromJson(json, CallParameters::class.java)
            } catch (e: JsonSyntaxException) {
                null
            }
        }
    }
}
