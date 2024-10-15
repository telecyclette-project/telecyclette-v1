package com.example.theta_plugin_webrtc_kotlin.network

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import com.example.theta_plugin_webrtc_kotlin.MainActivity
import com.example.theta_plugin_webrtc_kotlin.callback.MyCallback
import com.example.theta_plugin_webrtc_kotlin.sensors.AccelerationGraSensor
import com.example.theta_plugin_webrtc_kotlin.sensors.GyroscopeGraSensor
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.lyft.kronos.AndroidClockFactory
import com.lyft.kronos.KronosClock
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.webrtc.IceCandidate
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URISyntaxException
import java.util.Timer
import kotlin.concurrent.timer

class SignallingServer (private val room : String, private val applicationContext: Context, private val myCallback : MyCallback, private val activity: Activity){

    private val tag = "com.example.theta_plugin_webrtc_kotlin." + this::class.simpleName

    private lateinit var options : IO.Options
    private val url = ""
    private val authCode = ""
    private val peerID = Build.MODEL
    private lateinit var socket: Socket
    private lateinit var jsonArray : JSONArray

    private var systemTime: Long = 0
    private var APITime: Long = 0
    private var deltaTime: Long = 0

    private lateinit var timerSensor: Timer
    private var arrTimestamp : MutableList<Long>
    private var arrAcc : MutableList<Array<Float>>
    private var arrGyro : MutableList<Array<Float>>
    private var arrBitrate : MutableList<Double>
    private var arrFPS : MutableList<String>
    private var bitrate : Double = 0.0
    private var fps : String = "0"
    private var sensorDataStarted = false
    private var streamingStarted = false

    private lateinit var accelerationGraSensor : AccelerationGraSensor
    private lateinit var gyroscopeGraSensor :  GyroscopeGraSensor

    private lateinit var file : File

    //shared preferences data
    private var dataSent : Boolean
    private var callStarted : Boolean
    private var fileName : String

    private var sharedPreferences : SharedPreferences
    private var editor : SharedPreferences.Editor
    lateinit var kronosClock: KronosClock

    init {
        //get data from shared preferences
        sharedPreferences = applicationContext.getSharedPreferences("Preferences", Context.MODE_PRIVATE)
        editor = sharedPreferences.edit()
        dataSent = sharedPreferences.getBoolean("dataSent", true)
        callStarted = sharedPreferences.getBoolean("CallStartedButton", false)
        fileName = sharedPreferences.getString("fileName", "testFileName")!!
        arrTimestamp = getTimestamp()
        arrAcc = getAcc()
        arrGyro = getGyro()
        arrBitrate = getBitrate()
        arrFPS = getFPS()
        kronosClock = AndroidClockFactory.createKronosClock(applicationContext)
        kronosClock.syncInBackground()
        synchronizeTime()
    }

    private fun synchronizeTime() {

        systemTime = System.currentTimeMillis()
        APITime = kronosClock.getCurrentTimeMs()
        deltaTime = systemTime - APITime


        Log.d(tag, "System time: $systemTime")
        Log.d(tag, "API time: $APITime")
        Log.d(tag, "Delta time is: $deltaTime")
    }

    /**
     * function for obtain a list of Long by sharedPreferences
     */
    private fun getTimestamp(): MutableList<Long> {
        val gson = Gson()
        val json = sharedPreferences.getString("timestamp", null)
        val type = object : TypeToken<MutableList<Long>>() {}.type
        return if (json != null) {
            gson.fromJson(json, type)
        } else {
            mutableListOf()
        }
    }

    /**
     * function for obtain a list of Long by sharedPreferences
     */
    private fun getBitrate(): MutableList<Double> {
        val gson = Gson()
        val json = sharedPreferences.getString("bitrate", null)
        val type = object : TypeToken<MutableList<Double>>() {}.type
        return if (json != null) {
            gson.fromJson(json, type)
        } else {
            mutableListOf()
        }
    }

    /**
     * function for obtain a list of Long by sharedPreferences
     */
    private fun getFPS(): MutableList<String> {
        val gson = Gson()
        val json = sharedPreferences.getString("FPS", null)
        val type = object : TypeToken<MutableList<String>>() {}.type
        return if (json != null) {
            gson.fromJson(json, type)
        } else {
            mutableListOf()
        }
    }

    /**
     * function for obtain a list of array of Acceleration by sharedPreferences
     */
    private fun getAcc(): MutableList<Array<Float>> {
        val gson = Gson()
        val json = sharedPreferences.getString("acc", null)
        val type = object : TypeToken<MutableList<Array<Float>>>() {}.type
        return if (json != null) {
            gson.fromJson(json, type)
        } else {
            mutableListOf()
        }
    }

    /**
     * function for obtain a list of array of Acceleration by sharedPreferences
     */
    private fun getGyro(): MutableList<Array<Float>> {
        val gson = Gson()
        val json = sharedPreferences.getString("gyro", null)
        val type = object : TypeToken<MutableList<Array<Float>>>() {}.type
        return if (json != null) {
            gson.fromJson(json, type)
        } else {
            mutableListOf()
        }
    }

    /**
     * function for connecting the signalling server
     */
    fun connectToSignallingServer() {
        try {
            options = IO.Options.builder()
                .setPath("/telecyclette/socket.io/")
                .setReconnection(true)
                .setAuth(mapOf("token" to authCode))
                .setQuery("peerID=$peerID&role=camera")
                .build()
            socket = IO.socket(url, options)

            Log.e(tag, "IO Socket: $url")
            Log.d(tag, "peerID: $peerID")
            Log.d(tag, "Room: $room")

            socket.on(Socket.EVENT_CONNECT) {

                Log.d(tag,"connectToSignallingServer: connect")
                socket.emit("create or join", room)

                socket.emit("members", room,
                    Ack { args: Array<Any> ->
                        if (args.isNotEmpty()) {
                            jsonArray = args[0] as JSONArray
                            var foundHeadset = false
                            var foundCamera = false
                            var foundSmartphone = false

                            for (i in 0 until jsonArray.length()) {
                                val element = jsonArray.getString(i)
                                if (element == "headset") {
                                    foundHeadset = true
                                }
                                if (element == "camera") {
                                    foundCamera = true
                                }
                                if (element == "smartphone"){
                                    foundSmartphone = true
                                }
                            }
                            myCallback.connectPeer(foundHeadset,foundCamera,foundSmartphone)

                            //check at the start if the call was already started, if it was already started set the right button text
                            if(!callStarted){
                                if (!dataSent){   //if data are not sent yet save the data on file
                                    sendSensorData()
                                }
                            }
                        }
                    })

            }.on("created") {

                Log.d(tag,"connectToSignallingServer: created")

            }.on("full") {

                Log.d(tag,"connectToSignallingServer: full")

            }.on("ready") {
                Log.d(tag,"connectToSignallingServer: ready")
                myCallback.changeState(MainActivity.SigState.Connected)
            }.on("join") { args ->
                val role = args[0] as String
                Log.d(tag,"client $role connected")
                Log.d(tag,"connectToSignallingServer: join")
                if (role == "headset"){
                    myCallback.connectPeer(
                        foundHeadset = true,
                        foundCamera = false,
                        foundSmartphone = false
                    )
                }else if(role == "smartphone"){
                    myCallback.connectPeer(
                        foundHeadset = false,
                        foundCamera = false,
                        foundSmartphone = true
                    )
                }
            }.on("message") { args: Array<Any> ->

                try {
                    val message = args[0] as JSONObject

                    if (message.getString("type") == "answer") {
                        if (message.getString("receiver") == "Camera"){
                            Log.d(tag,"connectToSignallingServer: received an answer $message")
                            myCallback.answerReceived(message)
                        }
                    } else if (message.getString("type") == "candidate") {
                        if (message.getString("receiver") == "Camera"){
                            //received a candidate, add the candidate to the peerConnection
                            Log.d(tag,"connectToSignallingServer: receiving candidates from ${message.getString("sender")} to ${message.getString("receiver")}")
                            val candidate = IceCandidate(
                                message.getString("id"),
                                message.getInt("label"),
                                message.getString("candidate")
                            )
                            myCallback.peerReceived(candidate)
                        }
                    }
                } catch (e: JSONException) {
                    e.printStackTrace()
                    Log.e(tag, e.toString())
                }
            }.on("peer disconnection") {args ->
                if (streamingStarted){
                    myCallback.restartCall()
                    streamingStarted = false
                }
                val role = args[0] as String
                Log.d(tag,"client $role disconnected")

                if (role == "headset"){
                    myCallback.disconnectPeer(
                        foundHeadset = true,
                        foundCamera = false,
                        foundSmartphone = false
                    )
                }else if(role == "smartphone"){
                    myCallback.disconnectPeer(
                        foundHeadset = false,
                        foundCamera = false,
                        foundSmartphone = true
                    )
                }
                myCallback.changeState(MainActivity.SigState.Wait)
            }.on("start call") {

                Log.d(tag,"connectToSignallingServer: start call")
                myCallback.startGettingStats()
                if (!streamingStarted){
                    callStarted = true
                    editor.putBoolean("CallStartedButton", true)
                    editor.apply()
                    streamingStarted = myCallback.startStreamingVideo()
                    startSensorData()
                    myCallback.changeState(MainActivity.SigState.Started)
                }
            }.on("stop call") {

                Log.d(tag,"connectToSignallingServer: stop call")
                callStarted = false
                editor.putBoolean("CallStartedButton", false)
                editor.apply()
                sendSensorData()

            }.on("file name") {args ->

                Log.d(tag,"connectToSignallingServer: file name received : ${args[0]}")
                fileName = args[0] as String
                editor.putString("fileName", fileName)
                editor.apply()

            }.on(Socket.EVENT_DISCONNECT) {
                //this client is disconnecting...
                Log.d(tag,"connectToSignallingServer: disconnect")
            }
            socket.connect()
        } catch (e: URISyntaxException) {
            e.printStackTrace()
            Log.e(tag, e.toString())
        }
    }

    /**
     * function for emit the message via socket
     */
    fun sendMessage(message: Any) {
        socket.emit("message", message)
    }

    /**
     * function for save the acceleration and gyroscope data each 100ms
     */
    private fun startSensorData(){
        sensorDataStarted = true
        dataSent = false
        editor.putBoolean("dataSent", false)
        editor.apply()
        var elapsedTime = 0
        var timestamp : Long
        var acc : Array<Float>
        var gyro : Array<Float>
        timerSensor = timer(period = 100) {
            elapsedTime+=100
            timestamp = System.currentTimeMillis() - deltaTime
            acc = arrayOf(accelerationGraSensor.x, accelerationGraSensor.y, accelerationGraSensor.z)
            gyro = arrayOf(gyroscopeGraSensor.x, gyroscopeGraSensor.y, gyroscopeGraSensor.z)
            arrTimestamp.add(timestamp)
            saveTimestamp(arrTimestamp)
            arrAcc.add(acc)
            saveAcc(arrAcc)
            arrGyro.add(gyro)
            saveGyro(arrGyro)
            arrBitrate.add(bitrate)
            saveBitrate(arrBitrate)
            arrFPS.add(fps)
            saveFPS(arrFPS)
        }
    }

    fun updateBitrateFPS(bitrate : Double, fps : String){
        this.bitrate = bitrate
        this.fps = fps
    }

    /**
     * function for save timestamp data in shared preferences
     */
    private fun saveTimestamp(list: MutableList<Long>) {
        val copyList: List<Long> = ArrayList(list) // Crea una copia della lista
        val editor = sharedPreferences.edit()
        val gson = Gson()
        val json = gson.toJson(copyList)
        editor.putString("timestamp", json)
        editor.apply()
    }

    private fun saveBitrate(list: MutableList<Double>) {
        val copyList: List<Double> = ArrayList(list) // Crea una copia della lista
        val editor = sharedPreferences.edit()
        val gson = Gson()
        val json = gson.toJson(copyList)
        editor.putString("bitrate", json)
        editor.apply()
    }

    private fun saveFPS(list: MutableList<String>) {
        val copyList: List<String> = ArrayList(list) // Crea una copia della lista
        val editor = sharedPreferences.edit()
        val gson = Gson()
        val json = gson.toJson(copyList)
        editor.putString("FPS", json)
        editor.apply()
    }
    /**
     * function for save acceleration data in shared preferences
     */
    private fun saveAcc(list: MutableList<Array<Float>>) {
        val copyList: List<Array<Float>> = ArrayList(list) // Crea una copia della lista
        val editor = sharedPreferences.edit()
        val gson = Gson()
        val json = gson.toJson(copyList)
        editor.putString("acc", json)
        editor.apply()
    }

    /**
     * function for save gyroscope data in shared preferences
     */
    private fun saveGyro(list: MutableList<Array<Float>>) {
        val copyList: List<Array<Float>> = ArrayList(list) // Crea una copia della lista
        val editor = sharedPreferences.edit()
        val gson = Gson()
        val json = gson.toJson(copyList)
        editor.putString("gyro", json)
        editor.apply()
    }

    /**
     * function for send data via socket to headset
     */
    private fun sendSensorData(){
        if(!dataSent){
            if (sensorDataStarted){
                timerSensor.cancel()
                sensorDataStarted = false
            }
            saveDataOnFile()
            myCallback.waitServerResponse()
            callAPI()
        }
    }


    private fun callAPI(){

        //val testFIle = File(applicationContext.getExternalFilesDir(null), "TestFileName.txt")

        // Crea un client OkHttp
        val client = OkHttpClient()

        // Ottieni la dimensione del file in byte
        val fileSizeInBytes = file.length()

        // Crea il request body multipart
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file", // Il nome del parametro del file nel body
                file.name,
                RequestBody.create("text/plain".toMediaTypeOrNull(), file)
            )
            .build()

        Log.d(tag, "Filename send: ${file.name}")

        // Crea la richiesta
        val request = Request.Builder()
            .url("https://develop.ewlab.di.unimi.it/telecyclette/api/session-data")
            .post(requestBody)
            .build()

        // Registra il tempo di inizio
        val startTime = System.currentTimeMillis()


        // Esegui la richiesta in un thread separato per evitare blocchi nel thread principale
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                e.printStackTrace()
                Log.d(tag, "Error: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                val endTime = System.currentTimeMillis()
                Log.d(tag, "File size: $fileSizeInBytes bytes")
                Log.d(tag, "Start time: $startTime")
                Log.d(tag, "End time: $endTime")
                // Calcola il tempo impiegato in millisecondi
                val durationInMilliseconds = (endTime - startTime)
                val durationInSeconds = durationInMilliseconds / 1000.0
                if (response.isSuccessful) {
                    Log.d(tag, "Response: ${response.body?.string()}")
                    Log.d(tag, "Tempo impiegato: $durationInSeconds secondi")

                    val bandwidthInMbps = fileSizeInBytes * 8 / durationInSeconds * 1_000_000

                    Log.d(tag, "Larghezza di banda stimata: $bandwidthInMbps Mbps")
                    myCallback.restartCall()
                    myCallback.onBitrateUpdate( band = bandwidthInMbps)
                    myCallback.serverDataReceived()
                    streamingStarted = false
                    socket.emit("session data available", room)
                } else {
                    Log.d(tag, "Error: ${response.code}")
                }
            }
        })
    }

    /**
     * function for save data on file
     */
    private fun saveDataOnFile(){
        createAndWriteFile()
        dataSent = true
        editor.putBoolean("dataSent", true)
        editor.remove("timestamp")
        editor.remove("acc")
        editor.remove("gyro")
        editor.remove("bitrate")
        editor.remove("FPS")
        editor.apply()
    }

    /**
     * function for create and write the file in the external storage
     */
    private fun createAndWriteFile() {
        val content = StringBuilder()

        var copyTimestamps : List<Long>
        var copyAcc : List<Array<Float>>
        var copyGyro : List<Array<Float>>
        var copyBitrate : List<Double>
        var copyFPS : List<String>

        synchronized(arrTimestamp){
            copyTimestamps = ArrayList(arrTimestamp) // Crea una copia della lista timestamp
        }
        synchronized(arrAcc){
            copyAcc = ArrayList(arrAcc) // Crea una copia della lista position
        }
        synchronized(arrGyro){
            copyGyro = ArrayList(arrGyro) // Crea una copia della lista orientation
        }
        synchronized(arrBitrate){
            copyBitrate = ArrayList(arrBitrate) // Crea una copia della lista orientation
        }
        synchronized(arrFPS){
            copyFPS = ArrayList(arrFPS) // Crea una copia della lista orientation
        }

        val minLength = minOf(copyTimestamps.size, copyAcc.size, copyGyro.size, copyBitrate.size, copyFPS.size)

        for (i in 0 until minLength) {
            val ts = copyTimestamps[i]
            val accValues = copyAcc[i].joinToString(separator = ", ")
            val gyroValues = copyGyro[i].joinToString(separator = ", ")
            val bitrate = copyBitrate[i]
            val fps = copyFPS[i]
            content.append("$ts; $accValues; $gyroValues; $bitrate; $fps\n")
        }

        // Scrivere il contenuto in un file
        writeInFile(content.toString())
    }

    /**
     * function for generate the file
     */
    private fun writeInFile(data: String) {


        val fileExtension = ".txt"
        val completeFileName = "${fileName}_camera$fileExtension"
        val directory = applicationContext.getExternalFilesDir(null)

        file = File(directory, completeFileName)

        try {
            val fos = FileOutputStream(file)
            fos.write(data.toByteArray())
            fos.close()
            Log.d(tag, "File scritto con successo: ${file.absolutePath}")
        } catch (e: Exception) {
            e.printStackTrace()
            Log.e(tag, "Errore nella scrittura del file: ${e.message}")
        }
    }

    /**
     * function for setting langitude and latitude
     */
    fun setSensors(
        accelerationGraSensor: AccelerationGraSensor,
        gyroscopeGraSensor: GyroscopeGraSensor
    ) {
        this.accelerationGraSensor = accelerationGraSensor
        this.gyroscopeGraSensor = gyroscopeGraSensor
    }

    /**
     * function for stopping the signalling server
     */
    fun stopSignalling() {
        socket.disconnect()
    }
}