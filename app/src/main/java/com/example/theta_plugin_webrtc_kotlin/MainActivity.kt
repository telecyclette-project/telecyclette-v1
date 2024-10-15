package com.example.theta_plugin_webrtc_kotlin

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.theta_plugin_webrtc_kotlin.callback.MyCallback
import com.example.theta_plugin_webrtc_kotlin.network.SignallingServer
import com.example.theta_plugin_webrtc_kotlin.network.WebRTC
import com.example.theta_plugin_webrtc_kotlin.sensors.AccelerationGraSensor
import com.example.theta_plugin_webrtc_kotlin.sensors.GyroscopeGraSensor
import com.example.theta_plugin_webrtc_kotlin.databinding.ActivityMainBinding
import com.theta360.pluginlibrary.activity.PluginActivity
import com.theta360.pluginlibrary.callback.KeyCallback
import com.theta360.pluginlibrary.receiver.KeyReceiver
import org.json.JSONObject
import org.webrtc.EglBase
import org.webrtc.IceCandidate


/**
 * Plug-in main activity class
 */
class MainActivity : PluginActivity(), MyCallback {
    private val tag = "com.example.theta_plugin_webrtc_kotlin." + this::class.simpleName

    private val versionNumber = 0.2 //todo

    private val requestCode = 111

    private var room = "STANZA" //todo

    private val model = Build.MODEL
    private val serialNumber = Build.SERIAL

    private lateinit var binding: ActivityMainBinding

    // Instance of WebRTC
    private lateinit var mWebRTC: WebRTC
    private lateinit var signalling : SignallingServer

    private lateinit var tvSmartphone : TextView
    private lateinit var tvHeadset : TextView
    private lateinit var imgSmartphone : ImageView
    private lateinit var imgHeadset : ImageView

    private lateinit var  graSensorManager: SensorManager
    private lateinit var accelerationGraSensor: AccelerationGraSensor
    private lateinit var gyroscopeGraSensor: GyroscopeGraSensor

    private val noMessage = ""
    private var mFinishStatus = FinishStatus.Success
    private var mFinishMessage: String? = null

    // Array of permission to confirm
    private val requestPermission =
        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    private lateinit var loadingDialog : AlertDialog

    private var mState = SigState.Wait

    /**
     * Signaling status
     */
    enum class SigState {
        Connected,
        Started,
        Wait,
    }
    /**
     * Finish status
     */
    private enum class FinishStatus {
        Success,
        ModeKeyLongPress,
        Failure
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        val view = binding.root
        setContentView(view)

        val dialogView = LayoutInflater.from(this).inflate(R.layout.loading_dialog, null)
        loadingDialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        changeState(SigState.Wait)

        /**
         * Register button action
         */
        registerButtonAction()

        /**
         * Setup application View (for debug)
         */
        setupView()

        val words = model.split(" ")
        val modelNumber = words.last()
        room = when (modelNumber) {
            "X" -> {
                "YR$serialNumber"
            }

            "SC2" -> {
                "YP$serialNumber"
            }

            "Z1" -> {
                "YN$serialNumber"
            }

            "V" -> {
                "YL$serialNumber"
            }

            "SC" -> {
                "YJ$serialNumber"
            }

            "S" -> {
                "XS$serialNumber"
            }

            "m15" -> {
                "SN$serialNumber"
            }

            else -> {
                "XL$serialNumber"
            }
        }

        start()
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
     * Register button action
     */
    private fun registerButtonAction() {
        setKeyCallback(object : KeyCallback {
            /**
             * {@inheritDoc}
             */
            override fun onKeyDown(keyCode: Int, event: KeyEvent) {}

            /**
             * {@inheritDoc}
             */
            override fun onKeyUp(keyCode: Int, event: KeyEvent) {}

            /**
             * {@inheritDoc}
             */
            override fun onKeyLongPress(keyCode: Int, event: KeyEvent) {
                if (keyCode == KeyReceiver.KEYCODE_MEDIA_RECORD) {
                    if (event.flags and KeyEvent.FLAG_LONG_PRESS != 0) {
                        // When the mode key is pressed and held for a long time, the plug-in is finished
                        mFinishStatus = FinishStatus.ModeKeyLongPress
                        finishPlugin(mFinishStatus, noMessage)
                    }
                }
            }
        })
    }

    /**
     * Setup application View (for debug)
     */
    private fun setupView() {

        // Disable screen sleep
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Display IP address and port number
        tvSmartphone = binding.TVSmartphoneConnection
        tvHeadset = binding.TVHeadsetConnection
        imgSmartphone = binding.cameraImage
        imgHeadset = binding.HeadsetImage
    }

    /**
     * function for starting the process of webrtc + signaling server
     */
    private fun start(){
        /*
         * Check permission
         */
        if (hasPermissions()) {
            // Create and Start WebRTC
            mWebRTC = WebRTC(room, applicationContext, this, this)
            mWebRTC.startPreview()
            mWebRTC.connect()

            // Create and Start Signaling Server
            signalling = SignallingServer(room, applicationContext, this, this)
            signalling.connectToSignallingServer()
            //Setup accelerometer and gyroscope
            setupSensors()

        } else {
            requestPermissions()
        }
    }

    /**
     * setup of inertial data sensor.
     */
    private fun setupSensors() {

        graSensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerationGraSensor = AccelerationGraSensor(graSensorManager)
        gyroscopeGraSensor = GyroscopeGraSensor(graSensorManager)
        signalling.setSensors(
            accelerationGraSensor,
            gyroscopeGraSensor)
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
            if (foundSmartphone) {
                tvSmartphone.setText(R.string.connected)
                tvSmartphone.setTextColor(getResources().getColor(R.color.green))
                imgSmartphone.setImageResource(R.drawable.smartphone)
            }
            if (foundCamera){
                Log.d(tag, "camera in")
            }
        }

    }

    /**
     * function for setting the disconnecting image respect of who is disconnecting
     */
    override fun disconnectPeer(foundHeadset: Boolean, foundCamera: Boolean, foundSmartphone: Boolean) {
        runOnUiThread {
            if (foundHeadset) {
                tvHeadset.setText(R.string.not_connected)
                tvHeadset.setTextColor(getResources().getColor(R.color.red))
                imgHeadset.setImageResource(R.drawable.not_vr_heaset)
            }
            if (foundSmartphone) {
                tvSmartphone.setText(R.string.not_connected)
                tvSmartphone.setTextColor(getResources().getColor(R.color.red))
                imgSmartphone.setImageResource(R.drawable.smartphone_off)
            }
            if (foundCamera){
                Log.d(tag, "camera out")
            }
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
     * function for start the streaming video with WEBRTC
     */
    override fun startStreamingVideo() : Boolean{
        return mWebRTC.startStreamingVideo()
    }

    /**
     * function for emitting a message with SignalingServer
     */
    override fun sendMessage(message: JSONObject) {
        signalling.sendMessage(message)
    }

    /**
     * function for giving the answer to WEBRTC from Signaling Server
     */
    override fun answerReceived(message: JSONObject) {
        mWebRTC.answerReceived(message)
    }

    /**
     * function for giving the candidate to WEBRTC from Signaling Server
     */
    override fun peerReceived(candidate: IceCandidate) {
        mWebRTC.peerReceived(candidate)
    }

    /**
     * function for restarting the WEBRTC call
     */
    override fun restartCall() {
        mWebRTC.restartCall()
        mWebRTC.stopGettingStats()
    }

    /**
     * function for open the camera
     */
    override fun cameraOpen() {
        notificationCameraOpen()
    }

    /**
     * function for close the camera
     */
    override fun cameraClose() {
        notificationCameraClose()
    }

    override fun startGettingStats(){
        mWebRTC.startGettingStats()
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
        val writePermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
        val readPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_EXTERNAL_STORAGE
        )

        // Return true only if both permissions are granted
        return cameraPermission == PackageManager.PERMISSION_GRANTED &&
                audioPermission == PackageManager.PERMISSION_GRANTED &&
                writePermission == PackageManager.PERMISSION_GRANTED &&
                readPermission == PackageManager.PERMISSION_GRANTED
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
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                Manifest.permission.READ_EXTERNAL_STORAGE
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
            // Not have the required permissions.
            mFinishStatus = FinishStatus.Failure
            mFinishMessage = "Not have the required permissions."
            finishAndRemoveTask()
        }
    }

    /**
     * Manage the connection status of WebRTC
     */
    override fun changeState(state: SigState) {
        mState = state
        runOnUiThread {
            val stat :String
            when (state) {
                SigState.Connected -> {
                    stat = resources.getString(R.string.connected)
                    val oledIntentSet = Intent("com.theta360.plugin.ACTION_OLED_DISPLAY_SET")
                    oledIntentSet.putExtra("display", "plug-in")
                    sendBroadcast(oledIntentSet)

                    val oledIntent = Intent("com.theta360.plugin.ACTION_OLED_TEXT_SHOW")
                    oledIntent.putExtra("text-middle", "Connesso")
                    oledIntent.putExtra("text-bottom", " ")
                    sendBroadcast(oledIntent)
                }
                SigState.Wait -> {
                    stat =resources.getString(R.string.wait)

                    val oledIntentSet = Intent("com.theta360.plugin.ACTION_OLED_DISPLAY_SET")
                    oledIntentSet.putExtra("display", "plug-in")
                    sendBroadcast(oledIntentSet)

                    val oledIntent = Intent("com.theta360.plugin.ACTION_OLED_TEXT_SHOW")
                    oledIntent.putExtra("text-middle", "In Attesa...")
                    oledIntent.putExtra("text-bottom", " ")
                    sendBroadcast(oledIntent)
                }

                SigState.Started -> {
                    stat = ""
                    val oledIntentSet = Intent("com.theta360.plugin.ACTION_OLED_DISPLAY_SET")
                    oledIntentSet.putExtra("display", "plug-in")
                    sendBroadcast(oledIntentSet)

                    val oledIntent = Intent("com.theta360.plugin.ACTION_OLED_TEXT_SHOW")
                    oledIntent.putExtra("text-middle", "Call Started")
                    oledIntent.putExtra("text-bottom", " ")
                    sendBroadcast(oledIntent)
                }
            }
            // Display status (for debug)
            setStatusText(stat)
        }
    }

    /**
     * Display status to application View (for debug)
     */
    private fun setStatusText(stateText: String) {
        val statusText = binding.statusLabel
        statusText.text = stateText
    }

    /**
     * Sleep for the specified time
     */
    private fun sleep(milisec: Int) {
        try {
            Thread.sleep(milisec.toLong())
        } catch (e: InterruptedException) {
            e.printStackTrace()
            throw RuntimeException(e)
        }
    }

    /**
     * Plugin termination
     */
    private fun finishPlugin(exitStatus: FinishStatus, message: String?) {

        graSensorManager.unregisterListener(accelerationGraSensor)
        graSensorManager.unregisterListener(gyroscopeGraSensor)
        /*
         * Stop WebRTC, if not stopped.
         */
        mWebRTC.stopWebRTC()

        /*
         * Connection with the signaling server terminated
         */
        signalling.stopSignalling()



        when (exitStatus) {
            FinishStatus.Success -> notificationSuccess()
            FinishStatus.Failure -> if (message == null) {
                notificationError(noMessage)
            } else {
                notificationError(message)
            }
            FinishStatus.ModeKeyLongPress -> sleep(1000)
        }
    }

    override fun onBitrateUpdate(bitrateKbps: Double, targetKbps: Double, fps : String, band : Double) {
        signalling.updateBitrateFPS(bitrateKbps, fps)
        Log.d(tag, "bitrate: $bitrateKbps / $targetKbps Kbps")

        val oledIntentSet = Intent("com.theta360.plugin.ACTION_OLED_DISPLAY_SET")
        oledIntentSet.putExtra("display", "plug-in")
        sendBroadcast(oledIntentSet)

        val oledIntent = Intent("com.theta360.plugin.ACTION_OLED_TEXT_SHOW")
        if (band != 0.0){
            oledIntent.putExtra("text-bottom", "Band: ${band.toLong()} Mbps")
        }else{
            oledIntent.putExtra("text-bottom", "${(bitrateKbps/1000).toInt()} Mbps, fps: $fps")
        }
        sendBroadcast(oledIntent)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Plug-in terminate
        if (mFinishStatus != FinishStatus.ModeKeyLongPress) {
            finishPlugin(mFinishStatus, mFinishMessage)
        }
    }
}
