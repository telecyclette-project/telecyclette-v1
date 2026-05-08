package it.unimi.thetasmartphone.model.preferences

import android.content.Context

/**
 * Data class that stores the configuration data of the application.
 */
class ConfigPreferences(context: Context): AbstractPreferences(context) {
    override val prefsName
        get() = "ConfigPreferences"

    companion object {
        private val usernameKey = Key("username", "test")
        private val roomKey = Key("room", "STANZA")
    }

    var username
        get() = if (contains(usernameKey)) get<String>(usernameKey) else null
        set(value) = set(usernameKey, value)

    var room
        get() = if (contains(roomKey)) get<String>(roomKey) else null
        set(value) = set(roomKey, value)
}