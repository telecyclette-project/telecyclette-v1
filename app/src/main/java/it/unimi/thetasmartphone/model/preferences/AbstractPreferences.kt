package it.unimi.thetasmartphone.model.preferences

import android.content.Context

abstract class AbstractPreferences(context: Context) {
    protected abstract val prefsName: String

    protected data class Key(val key: String, val defaultValue: Any)

    private val sharedPreferences = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    protected fun contains(key: Key): Boolean {
        return sharedPreferences.contains(key.key)
    }
    
    protected fun <T> get(key: Key): T? {
        return when (key.defaultValue) {
            is String -> { sharedPreferences.getString(key.key, key.defaultValue) }
            is Boolean -> sharedPreferences.getBoolean(key.key, key.defaultValue)
            is Int -> sharedPreferences.getInt(key.key, key.defaultValue)
            is Float -> sharedPreferences.getFloat(key.key, key.defaultValue)
            is Long -> sharedPreferences.getLong(key.key, key.defaultValue)
            else -> null
        } as T?
    }

    protected fun <T> set(key: Key, value: T) {
        with(sharedPreferences.edit()) {
            when (value) {
                is String -> putString(key.key, value)
                is Boolean -> putBoolean(key.key, value)
                is Int -> putInt(key.key, value)
                is Float -> putFloat(key.key, value)
                is Long -> putLong(key.key, value)
            }
            apply()
        }
    }

    protected fun remove(key: Key) {
        with(sharedPreferences.edit()) {
            remove(key.key)
            apply()
        }
    }

    open fun clear() {
        with(sharedPreferences.edit()) {
            clear()
            apply()
        }
    }
}