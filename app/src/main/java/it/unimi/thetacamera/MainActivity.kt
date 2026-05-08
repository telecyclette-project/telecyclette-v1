package it.unimi.thetacamera

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.theta360.pluginlibrary.activity.PluginActivity
import com.theta360.pluginlibrary.callback.KeyCallback
import com.theta360.pluginlibrary.receiver.KeyReceiver
import com.theta360.pluginlibrary.values.OledDisplay
import com.theta360.pluginlibrary.values.TextArea
import it.unimi.thetacamera.callback.SignalingServerEventHandler
import it.unimi.thetacamera.callback.SignalingServerEventHandler.CallStatus
import it.unimi.thetacamera.callback.WebRTCEventHandler
import it.unimi.thetacamera.databinding.ActivityMainBinding
import it.unimi.thetacamera.network.SignalingServer
import it.unimi.thetacamera.network.WebRTC
import it.unimi.thetacamera.network.WebRTCAnswer
import it.unimi.thetacamera.network.WebRTCMessage
import it.unimi.thetacamera.sensors.AccelerationSensor
import it.unimi.thetacamera.sensors.GyroscopeSensor
import it.unimi.thetacamera.utils.Logger
import it.unimi.thetacamera.utils.toReadableDate
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.util.EnumMap


/**
 * Plug-in main activity class
 */
class MainActivity : PluginActivity(), SignalingServerEventHandler, WebRTCEventHandler {

    companion object {
        private val TAG = MainActivity::class.simpleName

        private val model = Build.MODEL
        private val serialNumber = Build.SERIAL

        private val requiredPermissions = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
    }

    private val binding by lazy { ActivityMainBinding.inflate(layoutInflater) }

    private val webRTC by lazy { WebRTC(roomCode, applicationContext, getSystemService(AudioManager::class.java)!!, this) }
    private val signalingServer by lazy { SignalingServer(roomCode, applicationContext, this) }

    private var activeSensors = mutableListOf<SensorEventListener>()

    private var pluginExitStatus = PluginExitStatus.UnknownError

    private val roomCode by lazy { formatRoomCode() }

    /**
     * Exit mode
     * Used to determine the exit status of the plug-in
     */
    private enum class PluginExitStatus {
        ModeKeyLongPress,   // The plug-in was closed by pressing the mode key for a long time
        PermissionsMissing,    // The plug-in was closed due to missing permissions
        ConnectionLost,    // The plug-in was closed due to a connection loss
        UnknownError    // The plug-in was closed due to an unknown error
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Logger.init(this)
        super.onCreate(savedInstanceState)

        Logger.log(TAG, "Starting the plug-in")

        setContentView(binding.root)

        // Prevent the plug-in from automatically closing the plug-in by pressing buttons
        setAutoClose(false)
        // Set the display to show the plug-in text
        notificationOledDisplaySet(OledDisplay.DISPLAY_PLUGIN)

        Thread.setDefaultUncaughtExceptionHandler(crashLogger)

        onCallStatusUpdate(CallStatus.ConnectingToServer)

        registerCameraButtonActions()
        setupView()

        if (hasPermissions())
            startConnection()
        else exitDueToMissingPermissions()
    }

    /**
     * Register button actions for the camera
     * - Long press on the mode button to close the plug-in
     */
    private fun registerCameraButtonActions() {
        setKeyCallback(object : KeyCallback {
            override fun onKeyDown(keyCode: Int, event: KeyEvent) {}
            override fun onKeyUp(keyCode: Int, event: KeyEvent) {}

            override fun onKeyLongPress(keyCode: Int, event: KeyEvent) {
                if (keyCode == KeyReceiver.KEYCODE_MEDIA_RECORD) {
                    if (event.flags and KeyEvent.FLAG_LONG_PRESS != 0)
                        exitWithStatus(PluginExitStatus.ModeKeyLongPress)
                }
            }
        })
    }

    /**
     * Setup application View for debugging purposes
     */
    private fun setupView() {
        // Disable screen sleep
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // When pressed, show an alert dialog with info about the app and the room code
        binding.info.setOnClickListener {
            val alertDialog = AlertDialog.Builder(this).apply {
                setTitle(R.string.camera_code_alert_title)
                setMessage(resources.getString(R.string.camera_code_alert_message, roomCode, BuildConfig.VERSION_NAME))
                setPositiveButton(android.R.string.ok) { dialog, _ ->
                    dialog.dismiss()
                }
                create()
            }

            alertDialog.show()
        }
    }

    /**
     * Connect to the signaling server and starts the WebRTC process
     */
    private fun startConnection() {
        webRTC.initCall()
        signalingServer.connect()

        registerSensorsToServer()
    }

    /**
     * Check if required permissions have already been granted
     */
    private fun hasPermissions(): Boolean {
        return requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Exit the plug-in due to missing permissions
     * The camera cannot ask for permissions, so the plug-in must be closed
     */
    private fun exitDueToMissingPermissions() {
        Log.w(TAG, "Permissions missing. Grant permissions from the system settings and restart the plug-in")
        updateCameraDisplay(middleText = resources.getString(R.string.permissions_missing), bottomText = "")
        exitWithStatus(PluginExitStatus.PermissionsMissing)
    }

    /**
     * Start inertial sensors data acquisition
     */
    private fun registerSensorsToServer() {
        getSystemService(SensorManager::class.java)?.let {
            val accelerationSensor = AccelerationSensor(it)
            activeSensors.add(accelerationSensor)

            val gyroscopeSensor = GyroscopeSensor(it)
            activeSensors.add(gyroscopeSensor)

            signalingServer.registerSensors(accelerationSensor, gyroscopeSensor)
        }
    }

    /**
     * Update the UI when a peer is connected
     */
    override fun onPeerConnected(peer: SignalingServerEventHandler.Peer) {
        when (peer) {
            SignalingServerEventHandler.Peer.Headset -> {
                Logger.log(TAG, "Headset connected")
                runOnUiThread {
                    binding.headsetConnectionStatus.setText(R.string.connected)
                    binding.headsetConnectionStatus.setTextColor(resources.getColor(R.color.green, theme))
                    binding.headsetImg.setImageResource(R.drawable.vr_headset)
                }
            }
            SignalingServerEventHandler.Peer.Smartphone -> {
                Logger.log(TAG, "Smartphone connected")
                runOnUiThread {
                    binding.smartphoneConnectionStatus.setText(R.string.connected)
                    binding.smartphoneConnectionStatus.setTextColor(resources.getColor(R.color.green, theme))
                    binding.smartphoneImg.setImageResource(R.drawable.smartphone)
                }
            }
            else -> {}
        }
    }

    /**
     * Update the UI when a peer is disconnected
     */
    override fun onPeerDisconnected(peer: SignalingServerEventHandler.Peer) {
        when (peer) {
            SignalingServerEventHandler.Peer.Headset -> {
                Logger.log(TAG, "Headset disconnected")
                runOnUiThread {
                    binding.headsetConnectionStatus.setText(R.string.not_connected)
                    binding.headsetConnectionStatus.setTextColor(resources.getColor(R.color.red, theme))
                    binding.headsetImg.setImageResource(R.drawable.headset_off)
                }
            }
            SignalingServerEventHandler.Peer.Smartphone -> {
                Logger.log(TAG, "Smartphone disconnected")
                runOnUiThread {
                    binding.smartphoneConnectionStatus.setText(R.string.not_connected)
                    binding.smartphoneConnectionStatus.setTextColor(resources.getColor(R.color.red, theme))
                    binding.smartphoneImg.setImageResource(R.drawable.smartphone_off)
                }
            }
            SignalingServerEventHandler.Peer.Camera -> { }
        }
    }

    /**
     * Show a loading dialog while sensor data are being sent to the server
     * Only for debugging purposes
     */
    override fun onUploadingStatsToServer() {
        Logger.log(TAG, "Uploading stats to server")
    }

    /**
     * Hide the loading dialog when sensor data are received by the server
     * Only for debugging purposes
     */
    override fun onStatsUploadedToServer() {
        Logger.log(TAG, "Stats uploaded to server")
        runOnUiThread {
            Toast.makeText(this, R.string.stats_data_saved, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Show a toast when sensor data are not sent to the server
     * Only for debugging purposes
     */
    override fun onFailedToUploadStatsToServer() {
        Logger.log(TAG, "Failed to upload stats to server")
        runOnUiThread {
            Toast.makeText(this, R.string.stats_data_failed, Toast.LENGTH_SHORT).show()
        }
    }

    override fun startStreaming() {
        webRTC.startStreaming()
    }

    override fun stopStreaming() {
        webRTC.resetConnection()
    }

    override fun onAnswerReceived(message: WebRTCAnswer) {
        webRTC.onAnswerReceived(message)
    }

    override fun onIceCandidateReceived(candidate: IceCandidate) {
        webRTC.addIceCandidate(candidate)
    }

    override fun onStartGettingStats() {
        webRTC.startBitrateStatsAcquisition()
    }

    override fun onStopGettingStats() {
        webRTC.stopBitrateStatsAcquisition()
        updateCameraDisplay(bottomText = "")
    }

    /**
     * Update the UI based on the call status
     */
    override fun onCallStatusUpdate(callStatus: CallStatus) {
        Logger.log(TAG, "Call status: $callStatus")

        val middleDisplayTest = callStatus.displayText
        val bottomDisplayText = if (callStatus == CallStatus.ConnectingToServer) "" else null
        updateCameraDisplay(middleText = middleDisplayTest, bottomText = bottomDisplayText)

        runOnUiThread {
            // Display status (for debugging purposes)
            binding.statusLabel.text = middleDisplayTest
        }

        if (callStatus == CallStatus.ConnectionFailed)
            exitWithStatus(PluginExitStatus.ConnectionLost)
    }

    override fun sendMessage(message: WebRTCMessage) {
        signalingServer.sendMessage(message)
    }

    /**
     * Notify to the camera OS that the plug-in is no more controlling the camera
     */
    override fun releaseCameraControl() {
        Logger.log(TAG, "Camera control released")
        notificationCameraOpen()

        // Wait for the camera to be ready
        // Otherwise, there might be conflicts with other processes that use the camera
        sleep(500)
    }

    /**
     * Notify to the camera OS that the plug-in is controlling the camera
     */
    override fun getCameraControl() {
        Logger.log(TAG, "Acquiring camera control")
        notificationCameraClose()
        
        // Wait for the camera to be ready
        // Otherwise, there might be conflicts with other processes that use the camera
        sleep(500)
    }

    override fun onAvailableBandwidthUpdate(bandMbps : Double) {
        updateCameraDisplay(bottomText = "Band: ${bandMbps.toInt()} Mbps")
    }

    override fun onUsedBandwidthUpdate(bitrateMbps: Double, targetMbps: Double, fps : String) {
        signalingServer.saveBitrateStat(bitrateMbps, targetMbps)
        signalingServer.saveFPSStat(fps)

        updateCameraDisplay(bottomText = "${bitrateMbps.toInt()}/${targetMbps.toInt()} Mbps, fps: $fps")
    }

    override fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState?) {
        signalingServer.saveWebRTCConnectionState(state)
    }

    /**
     * Stop the call, close the connection, unregister the sensors and show a notification on the camera
     */
    private fun stopCallAndExitPlugin() {
        runOnUiThread {
            Logger.log(TAG, "Stopping the plug-in")

            // Stop reading sensor data
            getSystemService(SensorManager::class.java)?.let { sensorManager ->
                activeSensors.forEach { sensorManager.unregisterListener(it) }
            }

            // Disconnects from the call and the signaling server
            webRTC.stopCall()
            signalingServer.stopConnection()

            // Set exit status and finish the plug-in
            when (pluginExitStatus) {
                PluginExitStatus.ModeKeyLongPress -> notificationSuccess()
                PluginExitStatus.PermissionsMissing -> notificationError(resources.getString(R.string.finish_message_permissions_denied))
                PluginExitStatus.ConnectionLost -> notificationError(resources.getString(R.string.finish_message_connection_lost))
                PluginExitStatus.UnknownError -> notificationError(resources.getString(R.string.finish_message_unknown_error))
            }
        }
    }

    /**
     * Stops the plug-in and closes the connection
     */
    private fun exitWithStatus(status: PluginExitStatus) {
        Logger.log(TAG, "Exiting the plug-in with status: $status")
        pluginExitStatus = status
        stopCallAndExitPlugin()
    }

    /**
     * Update the text on the camera display
     * @param middleText The text to show in the middle of the display
     * @param bottomText The text to show at the bottom of the display
     * If one of the two is null, the corresponding text will not be updated
     * Use "" to clear the text
     */
    private fun updateCameraDisplay(middleText: String? = null, bottomText: String? = null) {
        val output: MutableMap<TextArea, String> = EnumMap(TextArea::class.java)
        middleText?.let { output[TextArea.MIDDLE] = it }
        bottomText?.let { output[TextArea.BOTTOM] = it }

        notificationOledTextShow(output)
    }

    /**
     * Get a room code based on the camera model and serial number
     */
    private fun formatRoomCode(): String {
        val modelNumber =  model.split(" ").lastOrNull()

        val prefix = when (modelNumber) {
            "X" -> "YR"
            "SC2" -> "YP"
            "Z1" -> "YN"
            "V" -> "YL"
            "SC" -> "YJ"
            "S" -> "XS"
            "m15" -> "SN"
            else -> "XL"
        }

        return "$prefix$serialNumber"
    }

    private val crashLogger = object : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            Logger.logError(TAG, "Uncaught exception $throwable")
            throwable.printStackTrace()

            saveCrashLog(throwable)
            exitWithStatus(PluginExitStatus.UnknownError)
        }

        private fun saveCrashLog(throwable: Throwable) {
            try {
                val logFile = File(applicationContext.getExternalFilesDir(null), "crash_${System.currentTimeMillis().toReadableDate()}.log")

                FileWriter(logFile).use { writer ->
                    printFullStackTrace(throwable, PrintWriter(writer))
                }
            } catch (e: Exception) {
                Logger.logError(TAG, "Error while saving crash log $e")
            }
        }

        private fun printFullStackTrace(throwable: Throwable, printWriter: PrintWriter) {
            printWriter.println(throwable.toString())
            throwable.stackTrace.forEach { element ->
                printWriter.print("\t $element \n")
            }
            val cause = throwable.cause
            if (cause != null) {
                printWriter.print("Caused by:\t")
                printFullStackTrace(cause, printWriter)
            }
            printWriter.print("\n")
        }
    }

    /**
     * Extension function to get the text to show on the camera display based on the call status
     */
    private val CallStatus.displayText: String
        get() = when (this) {
            CallStatus.ConnectingToServer -> resources.getString(R.string.connecting_to_server)
            CallStatus.CanStart -> resources.getString(R.string.connected)
            CallStatus.WaitingPeers -> resources.getString(R.string.waiting_peers)
            CallStatus.Started -> resources.getString(R.string.call_started)
            CallStatus.ConnectionFailed -> resources.getString(R.string.connection_failed)
            CallStatus.Disconnected -> resources.getString(R.string.disconnected)
        }

    /**
     * Sleep for the specified time
     */
    private fun <T> T.sleep(milliseconds: Int) {
        try {
            Thread.sleep(milliseconds.toLong())
        } catch (e: InterruptedException) {
            e.printStackTrace()
            throw RuntimeException(e)
        }
    }
}
