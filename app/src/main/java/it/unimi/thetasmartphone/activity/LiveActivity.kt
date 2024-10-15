package it.unimi.thetasmartphone.activity

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.AsyncTask
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import it.unimi.thetasmartphone.CallService
import it.unimi.thetasmartphone.R
import it.unimi.thetasmartphone.callback.LiveCallback
import it.unimi.thetasmartphone.databinding.ActivityLiveBinding
import java.net.HttpURLConnection
import java.net.URL
import java.util.Timer
import java.util.TimerTask


@Suppress("DEPRECATION")
class LiveActivity : AppCompatActivity(), LiveCallback {

    private val tag = "it.unimi.thetasmartphone.LiveActivity"

    private val versionNumber = 0.2 //todo

    private val requestCode = 111

    private lateinit var sharedPreferences : SharedPreferences
    private lateinit var editor : SharedPreferences.Editor

    private lateinit var binding: ActivityLiveBinding

    private lateinit var audioManager: AudioManager
    private var mode = AudioManager.MODE_NORMAL
    /*
    AudioManager.MODE_NORMAL,
    AudioManager.MODE_RINGTONE,
    AudioManager.MODE_IN_CALL,
    AudioManager.MODE_IN_COMMUNICATION,
    AudioManager.MODE_CALL_SCREENING,
    AudioManager.MODE_CALL_REDIRECT,
    AudioManager.MODE_COMMUNICATION_REDIRECT
     */
    private val mode_volume = AudioManager.STREAM_MUSIC
    private var volume : Int = 0

    //shared preferences data
    private lateinit var username  :String
    private lateinit var room : String
    private var muted = false
    private var audio = true
    private var callStarted = false

    private lateinit var tvCamera : TextView
    private lateinit var tvHeadset : TextView
    private lateinit var imgCamera : ImageView
    private lateinit var imgHeadset : ImageView
    private lateinit var btnMic : ImageView
    private lateinit var btnVolume : ImageView
    private lateinit var btnStart : Button

    private lateinit var timerReconnection: Timer

    private lateinit var mediaPlayerReconnecting: MediaPlayer
    private lateinit var mediaPlayerConnected: MediaPlayer
    private lateinit var mediaPlayerDisconnected: MediaPlayer

    private lateinit var loadingDialog : AlertDialog

    private var mState = SigState.Wait

    private val ACTION_START_SERVICE = "StartService"
    private val ACTION_STOP_CALL = "StopCall"
    private val ACTION_START_CALL = "StartCall"

    //enum for signaling state
    enum class SigState {
        Connected,
        Started,
        Wait
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action
            if (BluetoothDevice.ACTION_ACL_CONNECTED == action) {
                // Dispositivo Bluetooth connesso
                val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                if (device != null && device.bluetoothClass.deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE) {
                    // Dispositivo audio connesso, configuralo
                    Log.d(tag, "Cuffie Bluetooth collegate: ${device.name}")
                    useBluetoothMicrophone()
                }
            } else if (BluetoothDevice.ACTION_ACL_DISCONNECTED == action) {
                // Dispositivo Bluetooth disconnesso
                Log.d(tag, "Cuffie Bluetooth scollegate")
                useDeviceMicrophone()
            }
        }
    }

    private fun registerBluetoothReceiver() {
        val intentFilter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        registerReceiver(bluetoothReceiver, intentFilter)
    }

    private fun unregisterBluetoothReceiver() {
        unregisterReceiver(bluetoothReceiver)
    }

    private fun useBluetoothMicrophone() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.startBluetoothSco()  // Avvia SCO per le chiamate con audio Bluetooth
        audioManager.isBluetoothScoOn = true
        audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION)  // Imposta la modalità di comunicazione
        Log.d(tag, "Microfono Bluetooth attivato")
    }

    private fun useDeviceMicrophone() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.stopBluetoothSco()  // Ferma SCO se usato in precedenza
        audioManager.isBluetoothScoOn = false
        audioManager.setMode(AudioManager.MODE_NORMAL)  // Torna alla modalità normale
        Log.d(tag, "Microfono del dispositivo attivato")
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLiveBinding.inflate(layoutInflater)
        val view = binding.root
        setContentView(view)

        //get data from UsernameActivity
        // Recupera la stringa dall'intent
        val usernameFromActivity = intent.getStringExtra("username")

        sharedPreferences = getSharedPreferences("Preferences", Context.MODE_PRIVATE)
        editor = sharedPreferences.edit()
        username = sharedPreferences.getString("username", "test")!!
        if (usernameFromActivity != username){  //if old username is different from new username then remove old shared preferences data
            Log.d(tag, "username cambiato")
            editor.remove("username")
            editor.remove("Muted")
            editor.remove("Audio")
            editor.remove("dataSent")
            editor.remove("CallStartedButton")
            editor.remove("fileName")
            editor.putString("username", usernameFromActivity)
            editor.apply()
        }


        //get data from shared preferences
        room = sharedPreferences.getString("room", "STANZA")!!
        muted = sharedPreferences.getBoolean("Muted", false)
        audio = sharedPreferences.getBoolean("Audio", true)
        callStarted = sharedPreferences.getBoolean("CallStartedButton", false)

        val dialogView = LayoutInflater.from(this).inflate(R.layout.loading_dialog, null)
        loadingDialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        btnStart = binding.startStopChiamata
        btnMic = binding.mic
        btnVolume = binding.volume
        tvCamera = binding.TVCameraConnection
        tvHeadset = binding.TVHeadsetConnection
        imgCamera = binding.cameraImage
        imgHeadset = binding.HeadsetImage

        //Set the status text in wait mode. we wait until all clients are connected
        changeState(SigState.Wait)

        //register the bluetooth receiver
        registerBluetoothReceiver()

        //setup all audio sounds and stream audio
        setupAudio()

        //setup for the reconnection sound when connection is not available
        reconnectionSound()

        //variable for storing the actual value of the device's volume
        //setting of the audioManager letting device use the speakers
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.mode = mode
        volume = audioManager.getStreamVolume(mode)
        if (volume == 0){
            volume = 80
        }
        audioManager.isMicrophoneMute = false
        audioManager.setStreamVolume(mode, volume, AudioManager.FLAG_SHOW_UI)
        audioManager.isSpeakerphoneOn = false


        //check at the start if the mic was already muted
        if(!muted){
            //un-mute the mic
            audioManager.isMicrophoneMute = false
            btnMic.setImageResource(R.drawable.mic_on)
        }else{
            //mute the mic
            audioManager.isMicrophoneMute = true
            btnMic.setImageResource(R.drawable.mic_off)
        }
        //check at the start if the audio was already muted
        if(!audio){
            //variable for storing the actual value of the device's volume
            volume = audioManager.getStreamVolume(mode)
            audioManager.setStreamVolume(mode, 0, AudioManager.FLAG_SHOW_UI)
            btnVolume.setImageResource(R.drawable.volume_off)
        }else{
            audioManager.setStreamVolume(mode, volume, AudioManager.FLAG_SHOW_UI)
            btnVolume.setImageResource(R.drawable.volume_up)
        }
        //check at the start if the call was already started
        if (callStarted){
            btnStart.text = resources.getString(R.string.stop)
        }else{
            btnStart.text = resources.getString(R.string.start)
        }

        btnStart.setOnClickListener {
            if(btnStart.text == resources.getString(R.string.stop)){
                val serviceIntent = Intent(this, CallService::class.java).apply {
                    action = ACTION_STOP_CALL
                }
                ContextCompat.startForegroundService(this, serviceIntent)
                stopCall()
            }else{
                val serviceIntent = Intent(this, CallService::class.java).apply {
                    action = ACTION_START_CALL
                }
                ContextCompat.startForegroundService(this, serviceIntent)
                startCall()
            }
        }

        btnMic.setOnClickListener {
            if(muted){
                //un-mute the mic
                audioManager.isMicrophoneMute = false
                btnMic.setImageResource(R.drawable.mic_on)
                muted = false
            }else{
                //mute the mic
                audioManager.isMicrophoneMute = true
                btnMic.setImageResource(R.drawable.mic_off)
                muted = true
            }
            editor.putBoolean("Muted", muted)
            editor.apply()
        }

        btnVolume.setOnClickListener {
            if(audio){
                //variable for storing the actual value of the device's volume
                volume = audioManager.getStreamVolume(mode_volume)
                audioManager.setStreamVolume(mode_volume, 0, AudioManager.FLAG_SHOW_UI)
                btnVolume.setImageResource(R.drawable.volume_off)
                audio = false
            }else{
                audioManager.setStreamVolume(mode_volume, volume, AudioManager.FLAG_SHOW_UI)
                btnVolume.setImageResource(R.drawable.volume_up)
                audio = true
            }
            editor.putBoolean("Audio", audio)
            editor.apply()
        }
        //start the process
        start()
    }

    /**
     * setup of the stream audio and the play sounds
     */
    private fun setupAudio(){
        //attributes for play sounds
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        //definition of Reconnecting sound
        val rawResIdReconnecting = R.raw.reconnecting
        mediaPlayerReconnecting = MediaPlayer()
        mediaPlayerReconnecting.setDataSource(this, Uri.parse("android.resource://${this.packageName}/$rawResIdReconnecting"))
        mediaPlayerReconnecting.setAudioAttributes(audioAttributes)
        mediaPlayerReconnecting.prepare()

        //definition of Connect sound
        val rawResIdConnect = R.raw.connect
        mediaPlayerConnected = MediaPlayer()
        mediaPlayerConnected.setDataSource(this, Uri.parse("android.resource://${this.packageName}/$rawResIdConnect"))
        mediaPlayerConnected.setAudioAttributes(audioAttributes)
        mediaPlayerConnected.prepare()

        //definition of Disconnecting sound
        val rawResIdDisconnect = R.raw.disconnect
        mediaPlayerDisconnected = MediaPlayer()
        mediaPlayerDisconnected.setDataSource(this, Uri.parse("android.resource://${this.packageName}/$rawResIdDisconnect"))
        mediaPlayerDisconnected.setAudioAttributes(audioAttributes)
        mediaPlayerDisconnected.prepare()


    }

    /**
     * setup of the reconnection sound after 10 seconds if the connection is not available
     */
    private fun reconnectionSound(){
        // Initialize the timer for controlling the connection every 10 seconds
        timerReconnection = Timer()
        timerReconnection.schedule(object : TimerTask() {
            override fun run() {
                checkConnectionAndPlaySound()
            }
        }, 0, 10 * 1000) // 10 seconds in milliseconds
    }

    /**
     * check the connection and call the playSound if not connected
     */
    private fun checkConnectionAndPlaySound() {
        AsyncTask.execute {
            if (!checkRealInternetConnection()) {
                playAlertSound("Reconnecting")
            }
        }
    }

    /**
     * check if the phone is connected to the internet calling google.com
     */
    private fun checkRealInternetConnection(): Boolean {
        if (isInternetAvailable()) {
            return try {
                val url = URL("https://www.google.com")
                val urlc = url.openConnection() as HttpURLConnection
                urlc.connectTimeout = 5000
                urlc.connect()
                urlc.responseCode == 200
            } catch (e: Exception) {
                false
            }
        } else {
            return false
        }
    }

    /**
     * check if the phone is connected to the internet transport
     */
    private fun isInternetAvailable(): Boolean {
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val activeNetwork = connectivityManager.getNetworkCapabilities(network) ?: return false
        return when {
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> true
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> true
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> true
            else -> false
        }
    }

    /**
     * play a sound
     */
    override fun playAlertSound(mediaPlayer : String) {
        val player = when (mediaPlayer) {
            "Connected" -> mediaPlayerConnected
            "Disconnected" -> mediaPlayerDisconnected
            else -> { // Note the block
                mediaPlayerReconnecting
            }
        }
        if (!player.isPlaying) {
            player.start()
        }
    }

    /**
     * function called by the view -> ImageView Info -> OnClick, this function show an alert dialog with Camera code and the version number
     * @param view useless param but needed for calling this function
     */
    fun showAlertDialog(view : View) {
        val alertDialogBuilder = AlertDialog.Builder(this)
        alertDialogBuilder.setTitle("Alert Dialog")
        alertDialogBuilder.setMessage("Camera code: $room\nVersion: $versionNumber")
        alertDialogBuilder.setPositiveButton("OK") { dialog, _ ->
            dialog.dismiss()
        }
        val alertDialog = alertDialogBuilder.create()
        alertDialog.show()
    }

    /**
     * function for starting the process of webrtc + signaling server
     */
    private fun start() {
        //if camera has mic and video permission start the process
        if(hasPermissions()){
            // Avvia il servizio per WebRTC in background
            CallService.CallbackHandler.callback = this

            val serviceIntent = Intent(this, CallService::class.java).apply {
                action = ACTION_START_SERVICE
            }
            ContextCompat.startForegroundService(this, serviceIntent)
        }else{
            requestPermissions()
        }
    }

    private fun stop() {
        // Ferma il servizio
        // Rilascia il callback quando l'Activity viene distrutta
        CallService.CallbackHandler.callback = null
        val serviceIntent = Intent(this, CallService::class.java)
        stopService(serviceIntent)
    }

    /**
     * function for setting the connecting image respect of who is connecting
     */
    override fun connectPeer(foundHeadset: Boolean, foundCamera: Boolean, foundSmartphone: Boolean) {
        runOnUiThread {
            if (foundHeadset) {
                tvHeadset.setText(R.string.connected)
                tvHeadset.setTextColor(getResources().getColor(R.color.green))
                imgHeadset.setImageResource(R.drawable.vr_headset)
            }
            if (foundCamera) {
                tvCamera.setText(R.string.connected)
                tvCamera.setTextColor(getResources().getColor(R.color.green))
                imgCamera.setImageResource(R.drawable.videocam)
            }
            if (foundSmartphone){
                Log.d(tag, "smartphone in")
            }
        }
    }

    /**
     * function for setting the disconnecting image respect of who is disconnecting
     */
    override fun disconnectPeer(foundHeadset: Boolean, foundCamera: Boolean, foundSmartphone: Boolean) {
        runOnUiThread {
            btnStart.isEnabled = false
            if (foundHeadset) {
                tvHeadset.setText(R.string.not_connected)
                tvHeadset.setTextColor(getResources().getColor(R.color.red))
                imgHeadset.setImageResource(R.drawable.not_vr_heaset)
            }
            if (foundCamera) {
                tvCamera.setText(R.string.not_connected)
                tvCamera.setTextColor(getResources().getColor(R.color.red))
                imgCamera.setImageResource(R.drawable.videocam_off)
            }
            if (foundSmartphone){
                Log.d(tag, "smartphone out")
            }
        }
    }

    /**
     * function for setting the start button to "stop call" when call is started
     */
    private fun startCall(){
        runOnUiThread {
            btnStart.text = resources.getString(R.string.stop)
        }
    }

    /**
     * function for setting the start button to "start call" when call is stopped
     */
    private fun stopCall(){
        runOnUiThread {
            btnStart.text = resources.getString(R.string.start)
        }
    }

    /**
     * function for enabling the start button when all are in the room
     */
    override fun callReady(){
        runOnUiThread {
            btnStart.isEnabled = true
        }
    }

    /**
     * function for showing the toast when data are stored in the device
     */
    override fun fileSaved() {
        runOnUiThread {
            Toast.makeText(this, "File saved", Toast.LENGTH_SHORT).show()
        }
    }
    /**
     * function for showing the dialog until data are received from headset
     */
    override fun waitServerResponse() {
        runOnUiThread {
            loadingDialog.show()
        }
    }

    /**
     * function for dismiss the dialog when data are received from headset
     */
    override fun serverDataReceived() {
        runOnUiThread {
            loadingDialog.dismiss()
        }
    }
    /**
     * function for checking the permissions of the app
     */
    private fun hasPermissions(): Boolean {
        val cameraPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        )
        val audioPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        )
        val fineLocation = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        )
        val coarseLocation = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val bluetoothPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.BLUETOOTH_CONNECT
        )

        // Return true only if both permissions are granted
        return cameraPermission == PackageManager.PERMISSION_GRANTED &&
                audioPermission == PackageManager.PERMISSION_GRANTED &&
                fineLocation == PackageManager.PERMISSION_GRANTED &&
                coarseLocation == PackageManager.PERMISSION_GRANTED &&
                bluetoothPermission == PackageManager.PERMISSION_GRANTED
    }

    /**
     * function for requesting the permissions of the app
     */
    private fun requestPermissions() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.BLUETOOTH_CONNECT
            ),
            requestCode
        )
    }

    /**
     * function for handling the request of permissions of the app
     */
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == this.requestCode) {
            for (i in permissions.indices) {
                val permission = permissions[i]
                val grantResult = grantResults[i]

                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    // Permission granted
                    Log.d(tag, "Permission granted: $permission")

                } else {
                    // Permission denied
                    Log.d(tag, "Permission denied: $permission")
                    // Handle the denied permission (e.g., show a message to the user)
                    Toast.makeText(this, "Permission are required" , Toast.LENGTH_SHORT).show()
                }
            }
        }
        if(!grantResults.contains(PackageManager.PERMISSION_DENIED)){
            //permission granted
            start()
        }else{
            //permission denied
            Toast.makeText(this, "Permission are required" , Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * function for changing the status text based on Signaling State
     */
    override fun changeState(state: SigState) {
        mState = state
        runOnUiThread {
            val stat = when (state) {
                SigState.Connected -> resources.getString(R.string.connected)
                SigState.Wait -> resources.getString(R.string.wait)
                SigState.Started -> ""
            }
            setStatusText(stat)
        }
    }

    /**
     * function for displaying the Signaling State
     */
    private fun setStatusText(stateText: String) {
        val statusText = binding.statusLabel
        statusText.text = stateText
    }

    override fun onDestroy() {
        super.onDestroy()
        /*
         * Connection with the signaling server terminated
         */
        // Ferma il servizio quando l'attività viene distrutta
        stop()
        timerReconnection.cancel()
        mediaPlayerReconnecting.release()
        mediaPlayerConnected.release()
        mediaPlayerDisconnected.release()
        unregisterBluetoothReceiver()
    }
}