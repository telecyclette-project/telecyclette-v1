package it.unimi.thetasmartphone.network

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.lyft.kronos.AndroidClockFactory
import com.lyft.kronos.KronosClock
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import it.unimi.thetasmartphone.activity.LiveActivity
import it.unimi.thetasmartphone.callback.LiveCallback
import it.unimi.thetasmartphone.callback.ServiceCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.Timer
import kotlin.concurrent.timer


class SignallingServer (private val applicationContext: Context, private val liveCallback: LiveCallback, private val serviceCallback : ServiceCallback){

    private val tag = "it.unimi.thetasmartphone.activity.network.SignallingServer"

    private lateinit var options : IO.Options
    private val url = ""
    private val authCode = ""    //todo
    private val peerID = Build.MODEL //todo
    private lateinit var socket: Socket
    private lateinit var jsonArray : JSONArray

    private var systemTime: Long = 0
    private var APITime: Long = 0
    private var deltaTime: Long = 0

    private lateinit var timerSensor: Timer
    private var latitude : Double = 0.0
    private var longitude : Double = 0.0
    private var arrTimestamp : MutableList<Long> = mutableListOf()
    private var arrPosition : MutableList<Array<Double>> = mutableListOf()
    private var sensorDataStarted = false
    private var streamingStarted = false

    private lateinit var file : File

    //shared preferences data
    private val room : String
    private var dataSent : Boolean
    private var username : String
    private var callStarted : Boolean
    private var fileName : String

    private var sharedPreferences : SharedPreferences
    private var editor : SharedPreferences.Editor
    lateinit var kronosClock: KronosClock

    init {
        //get data from shared preferences
        sharedPreferences = applicationContext.getSharedPreferences("Preferences", Context.MODE_PRIVATE)
        editor = sharedPreferences.edit()
        room = sharedPreferences.getString("room", "STANZA")!!
        dataSent = sharedPreferences.getBoolean("dataSent", true)
        username = sharedPreferences.getString("username", "test")!!
        callStarted = sharedPreferences.getBoolean("CallStartedButton", false)
        fileName = sharedPreferences.getString("fileName", "testFileName")!!
        arrTimestamp = getTimestamp()
        arrPosition = getPosition()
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
     * function for obtain a list of array of Double by sharedPreferences
     */
    private fun getPosition(): MutableList<Array<Double>> {
        val gson = Gson()
        val json = sharedPreferences.getString("position", null)
        val type = object : TypeToken<MutableList<Array<Double>>>() {}.type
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
                .setQuery("peerID=$peerID&role=smartphone")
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
                            liveCallback.connectPeer(foundHeadset,foundCamera,foundSmartphone)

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
                liveCallback.playAlertSound("Connected")
                liveCallback.changeState(LiveActivity.SigState.Connected)
                liveCallback.callReady()
                //if the call is started, start the call when all are connected, this is the case when someone crash
                if (callStarted){
                    startCall()
                }

            }.on("join") { args ->

                val role = args[0] as String
                Log.d(tag,"client $role connected")
                Log.d(tag,"connectToSignallingServer: join")
                if (role == "headset"){
                    liveCallback.connectPeer(
                        foundHeadset = true,
                        foundCamera = false,
                        foundSmartphone = false
                    )
                }else if(role == "camera"){
                    liveCallback.connectPeer(
                        foundHeadset = false,
                        foundCamera = true,
                        foundSmartphone = false
                    )
                }

            }.on("message") { args: Array<Any> ->

                try {
                    val message = args[0] as JSONObject
                    if (message.getString("type") == "offer") {
                        if(message.getString("receiver") == "Smartphone"){
                            serviceCallback.offerReceived(message)
                        }
                    } else if (message.getString("type") == "answer") {
                        if(message.getString("receiver") == "Smartphone"){
                            serviceCallback.answerReceived(message)
                        }
                    } else if (message.getString("type") == "candidate") {
                        if (message.getString("receiver") == "Smartphone"){
                            //received a candidate, add the candidate to the peerConnection
                            Log.d(tag,"connectToSignallingServer: receiving candidates from ${message.getString("sender")} to ${message.getString("receiver")}")
                            val candidate = IceCandidate(
                                message.getString("id"),
                                message.getInt("label"),
                                message.getString("candidate")
                            )
                            serviceCallback.peerReceived(candidate)
                        }
                    }
                } catch (e: JSONException) {
                    e.printStackTrace()
                    Log.e(tag, e.toString())
                }

            }.on("peer disconnection") {args ->

                if (streamingStarted){
                    serviceCallback.restartCall()
                    streamingStarted = false
                    liveCallback.playAlertSound("Disconnected")
                }
                val role = args[0] as String
                Log.d(tag,"client $role disconnected")

                if (role == "headset"){
                    liveCallback.disconnectPeer(
                        foundHeadset = true,
                        foundCamera = false,
                        foundSmartphone = false
                    )
                }else if(role == "camera"){
                    liveCallback.disconnectPeer(
                        foundHeadset = false,
                        foundCamera = true,
                        foundSmartphone = false
                    )
                }
                liveCallback.changeState(LiveActivity.SigState.Wait)

            }.on("start call") {

                Log.d(tag,"connectToSignallingServer: start call")
                sendUsername()
                if (!streamingStarted){
                    callStarted = true
                    editor.putBoolean("CallStartedButton", true)
                    editor.apply()
                    streamingStarted = serviceCallback.startStreamingVideo()
                    startSensorData()
                    liveCallback.changeState(LiveActivity.SigState.Started)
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
     * function for emit "username" via socket
     */
    private fun sendUsername() {
        socket.emit("username", room, username)
    }

    /**
     * function for emit "start call" via socket
     */
    fun startCall(){
        socket.emit("start call", room)
        Log.d(tag, "start call emitted")
    }

    /**
     * function for emit "stop call" via socket
     */
    fun stopCall(){
        socket.emit("stop call", room)
        Log.d(tag, "stop call emitted")
    }

    /**
     * function for emit the message via socket
     */
    fun sendMessage(message: Any) {
        socket.emit("message", message)
    }

    /**
     * function for save the GPS data each 100ms
     */
    private fun startSensorData(){
        sensorDataStarted = true
        dataSent = false
        editor.putBoolean("dataSent", false)
        editor.apply()
        var elapsedTime = 0
        var timestamp : Long
        var position: Array<Double>
        timerSensor = timer(period = 100) {
            elapsedTime+=100
            timestamp = System.currentTimeMillis() - deltaTime
            position = arrayOf(latitude, longitude)
            arrTimestamp.add(timestamp)
            saveTimestamp(arrTimestamp)
            arrPosition.add(position)
            savePosition(arrPosition)

        }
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

    /**
     * function for save position data in shared preferences
     */
    private fun savePosition(list: MutableList<Array<Double>>) {
        val copyList: List<Array<Double>> = ArrayList(list) // Crea una copia della lista
        val editor = sharedPreferences.edit()
        val gson = Gson()
        val json = gson.toJson(copyList)
        editor.putString("position", json)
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
            liveCallback.waitServerResponse()
            callAPI()
        }
    }

    private fun callAPI(){
        // Crea un client OkHttp
        val client = OkHttpClient()

        // Crea il request body multipart
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file", // Il nome del parametro del file nel body
                file.name,
                RequestBody.create("text/plain".toMediaTypeOrNull(), file)
            )
            .build()

        // Crea la richiesta
        val request = Request.Builder()
            .url("https://develop.ewlab.di.unimi.it/telecyclette/api/session-data")
            .post(requestBody)
            .build()

        // Esegui la richiesta in un thread separato per evitare blocchi nel thread principale
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                e.printStackTrace()
            }

            override fun onResponse(call: Call, response: Response) {
                if (response.isSuccessful) {
                    Log.d(tag, "Response: ${response.body?.string()}")
                    liveCallback.serverDataReceived()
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
        editor.remove("position")
        editor.apply()
        liveCallback.fileSaved()
    }

    /**
     * function for create and write the file in the external storage
     */
    private fun createAndWriteFile() {

        val content = StringBuilder()

        var copyTimestamps : List<Long>
        var copyPositions : List<Array<Double>>

        synchronized(arrTimestamp) {
            copyTimestamps = ArrayList(arrTimestamp)
        }
        synchronized(arrPosition) {
            copyPositions = ArrayList(arrPosition)
        }

        val minLength = minOf(copyTimestamps.size, copyPositions.size)
        for (i in 0 until minLength) {
            val ts = copyTimestamps[i]
            val posValues = copyPositions[i].joinToString(separator = ", ")
            content.append("$ts; $posValues\n")
        }

        // Scrivere il contenuto in un file
        writeInFile(content.toString())
    }

    /**
     * function for generate the file
     */
    private fun writeInFile(data: String) {
        val fileExtension = ".txt"
        val completeFileName = "${fileName}_smartphone$fileExtension"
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
    fun setGPS(latitude : Double, longitude : Double){
        this.latitude = latitude
        this.longitude = longitude
    }

    /**
     * function for stopping the signalling server
     */
    fun stopSignalling() {
        socket.disconnect()
    }

}