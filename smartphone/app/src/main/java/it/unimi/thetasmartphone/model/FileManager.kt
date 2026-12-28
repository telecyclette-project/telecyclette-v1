package it.unimi.thetasmartphone.model

import android.content.Context
import it.unimi.thetasmartphone.utils.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class FileManager(context: Context) {

    companion object {
        private val TAG = FileManager::class.simpleName
        private const val DUMMY_FILENAME = "DUMMY_FILE.txt"
    }

    private val fileDirectory = context.applicationContext.getExternalFilesDir(null)

    /**
     * Write data to a file in the app's external files directory.
     * If the file does not exist, create it.
     * If append is true, append the data to the file; otherwise, overwrite it.
     * Return the file if successful, null otherwise.
     */
    suspend fun writeToFile(
        data: String, filename: String, append: Boolean = false
    ): File? = withContext(Dispatchers.IO) {
        val file = File(fileDirectory, filename)

        try {
            FileOutputStream(file, append).use { fos ->
                fos.write(data.toByteArray())
            }
            file // Return the file
        } catch (e: Exception) {
            Logger.logError(TAG, "Error writing data to file: ${e.message}")
            null // Return null
        }
    }

    /**
     * Get a reference to a file in the app's external files directory.
     * If the file does not exist, return null.
     */
    fun getFile(filename: String): File? {
        return File(fileDirectory, filename).takeIf { it.exists() }
    }

    fun getAllFilesByName(regex: Regex): List<File> {
        return fileDirectory?.listFiles()?.filter { it.name.matches(regex) } ?: emptyList()
    }

    /**
     * Get a reference to a dummy file of the specified size in MB.
     * If the file already exists, return it.
     */
    suspend fun getDummyFile(sizeInMb: Int): File? = withContext(Dispatchers.IO) {
        val sizeInBytes = sizeInMb * 1024 * 1024L
        val file = File(fileDirectory, DUMMY_FILENAME)

        if (file.exists()) {
            if (file.length() == sizeInBytes) {
                Logger.log(TAG, "Dummy file already exists")
                return@withContext file
            }

            if (!file.delete()) {
                Logger.logError(TAG, "Error deleting old dummy file")
                return@withContext null
            }
        }

        try {
            file.createNewFile()
            val buffer = "A".repeat(8192).toByteArray()

            FileOutputStream(file).use { fos ->
                var bytesWritten = 0
                while (bytesWritten < sizeInBytes) {
                    val bytesLeft = sizeInBytes - bytesWritten
                    val bytesToWriteThisTime = if (bytesLeft < buffer.size) bytesLeft.toInt() else buffer.size

                    fos.write(buffer, 0, bytesToWriteThisTime)
                    bytesWritten += bytesToWriteThisTime
                }
                Logger.log(TAG, "Dummy file created")
            }

            return@withContext file
        } catch (e: IOException) {
            Logger.logError(TAG, "Error creating dummy file: ${e.message}")
            return@withContext null
        }
    }

    /**
     * Rename a file in the app's external files directory.
     * Return the new file if successful, null otherwise.
     */
    fun rename(file: File, newName: String, override: Boolean = true): File? {
        val newFile = File(fileDirectory, newName)

        if (newFile.exists()) {
            if (override)
                delete(newFile)
            else {
                Logger.logError(TAG, "File $newName already exists")
                return null
            }
        }

        if (file.renameTo(newFile)) {
            Logger.log(TAG, "File ${file.name} renamed to $newName")
            return newFile
        } else {
            Logger.logError(TAG, "Error renaming file ${file.name} to $newName")
            return null
        }
    }

    /**
     * Delete a file in the app's external files directory.
     * Return true if successful, false otherwise.
     */
    fun delete(filename: String): Boolean {
        val file = getFile(filename) ?: return false
        return delete(file)
    }

    /**
     * Delete a file in the app's external files directory.
     * Return true if successful, false otherwise.
     */
    fun delete(file: File): Boolean {
        if (!file.exists() || file.delete()) {
            Logger.log(TAG, "File ${file.name} deleted")
            return true
        } else {
            Logger.logError(TAG, "Error deleting file ${file.name}")
            return false
        }
    }

    /**
     * Check if a file exists in the app's external files directory.
     */
    fun exists(filename: String): Boolean {
        return getFile(filename) != null
    }
}