package it.unimi.thetasmartphone.utils

import android.content.Context
import android.util.Log
import it.unimi.thetasmartphone.model.FileManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object Logger {
    private const val IN_PRODUCTION = false

    private var fileManager: FileManager? = null

    fun init(context: Context) {
        fileManager = FileManager(context.applicationContext)
    }

    fun logError(tag: String?, message: String) {
        if (IN_PRODUCTION) return
        Log.e(tag, message)
        saveLog(tag, message)
    }

    fun log(tag: String?, message: String) {
        if (IN_PRODUCTION) return
        Log.d(tag, message)
        saveLog(tag, message)
    }

    private fun saveLog(tag: String?, message: String) {
        fileManager?.let {
            val date = System.currentTimeMillis().toReadableDate()
            val today = date.split(" ")[0]
            val data = "$date $tag: $message\n"
            CoroutineScope(Dispatchers.IO).launch {
                it.writeToFile(data, "logs_${today}.txt", true)
            }
        }
    }
}