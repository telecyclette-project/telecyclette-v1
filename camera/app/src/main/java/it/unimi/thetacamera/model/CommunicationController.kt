package it.unimi.thetacamera.model

import it.unimi.thetacamera.utils.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

object CommunicationController {
    private val TAG = CommunicationController::class.simpleName
    private val BASE_URL = URI.create("https://develop.ewlab.di.unimi.it/telecyclette/api/")

    private val client = OkHttpClient.Builder().run {
        connectTimeout(10, TimeUnit.SECONDS)
        readTimeout(30, TimeUnit.SECONDS)
        writeTimeout(30, TimeUnit.SECONDS)
        build()
    }

    private enum class Endpoint(val value: String) {
        GET_CONFIG("./connection/config"),
        UPLOAD_FILE("./session-data")
    }

    /**
     * Fetch the connection configuration from the server.
     * Return the connection configuration if successful, null otherwise.
     */
    suspend fun getConnectionParams(): ConnectionParams? = withContext(Dispatchers.IO) {
        val url = BASE_URL.resolve(Endpoint.GET_CONFIG.value).toString()
        Logger.log(TAG, "Fetching connection params from server")

        val request = Request.Builder()
            .url(url)
            .get()
            .build()

        try {
            val response = client.newCall(request).execute() // Synchronous request
            response.use { // Ensures the response is closed properly
                if (!response.isSuccessful) {
                    Logger.logError(TAG, "Failed to fetch connection params with response code ${response.code}")
                    return@withContext null
                }

                val responseBody = response.body?.string()
                if (responseBody != null) {
                    val params = ConnectionParams.fromJson(responseBody) ?: run {
                        Logger.logError(TAG, "Failed to parse connection params from response body")
                        return@withContext null
                    }

                    Logger.log(TAG, "Connection params fetched successfully")
                    Logger.log(TAG, params.toString())

                    return@withContext params
                } else {
                    Logger.logError(TAG, "Invalid response body")
                    return@withContext null
                }
            }
        } catch (e: IOException) {
            Logger.logError(TAG, "Failed to fetch connection params due to exception: ${e.message}, ${e.cause}")
            return@withContext null
        }
    }

    /**
     * Upload a file to the server.
     * If filename is null, the file's original name is used.
     * Return true if the file was uploaded successfully, false otherwise.
     */
    suspend fun uploadFile(file: File, filename: String? = null): Boolean = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.canRead()) {
            Logger.logError(TAG, "File ${file.name} does not exist or cannot be read")
            return@withContext false
        }

        val url = BASE_URL.resolve(Endpoint.UPLOAD_FILE.value).toString()
        Logger.log(TAG, "Uploading file ${file.name} to server")

        // Add the file to the request body
        val requestBody = MultipartBody.Builder().run {
            setType(MultipartBody.FORM)
            addFormDataPart(
                "file", // Name of the request parameter
                filename ?: file.name,
                RequestBody.create("text/plain".toMediaTypeOrNull(), file)
            )
            build()
        }

        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .build()

        try {
            val response = client.newCall(request).execute() // Synchronous request
            response.use { // Ensures the response is closed properly
                Logger.log(TAG, "File ${file.name} uploaded to server with response code ${response.code}")
                return@withContext response.isSuccessful
            }
        } catch (e: IOException) {
            Logger.logError(TAG, "Failed to upload file ${file.name} due to exception: ${e.message}, ${e.cause}")
            return@withContext false
        }
    }
}
