package it.unimi.thetacamera.preferences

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
    }

    // Used to save whether the stats data has been sent to the server
    // And the filename of the file that contains the stats data
    var statsDataSent
        get() = get(statsDataSentKey) ?: statsDataSentKey.defaultValue as Boolean
        set(value) = set(statsDataSentKey, value)

    var filename
        get() = get(filenameKey) ?: filenameKey.defaultValue as String
        set(value) = set(filenameKey, value)
}