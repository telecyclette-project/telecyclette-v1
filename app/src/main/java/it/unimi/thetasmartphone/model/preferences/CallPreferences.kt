package it.unimi.thetasmartphone.model.preferences

import android.content.Context

/**
 * Data class that stores the data related to a single call.
 * These data are only useful for the call that is currently being recorded.
 */
class CallPreferences(context: Context): AbstractPreferences(context) {
    override val prefsName
        get() = "CallPreferences"

    companion object {
        private val statsDataSentKey = Key("dataSent", true)
        private val filenameKey = Key("filename", "testFilename")   // The extension is added when saving the file
        private val callStartedKey = Key("callStarted", false)
    }

    // Used to save whether the stats data has been sent to the server
    // And the filename of the file that contains the stats data
    var statsDataSent
        get() = get(statsDataSentKey) ?: statsDataSentKey.defaultValue as Boolean
        set(value) = set(statsDataSentKey, value)

    var filename
        get() = get(filenameKey) ?: filenameKey.defaultValue as String
        set(value) = set(filenameKey, value)

    // Used to save whether the call has started
    // Only used to easily check if the call has started. At the start of the app, this value is retrieved from the signaling server
    var isCallStarted
        get() = get(callStartedKey) ?: callStartedKey.defaultValue as Boolean
        set(value) = set(callStartedKey, value)

    fun clearStatsData() {
        remove(filenameKey)
        remove(statsDataSentKey)
    }
}