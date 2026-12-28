package it.unimi.thetasmartphone

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import it.unimi.thetacamera.call.messages.WebRTCMessage
import it.unimi.thetacamera.call.messages.WebRTCOffer
import it.unimi.thetasmartphone.model.api.CallParameters
import it.unimi.thetasmartphone.model.api.CommunicationController
import it.unimi.thetasmartphone.model.call.SignalingServer
import it.unimi.thetasmartphone.model.call.WebRTCManager
import it.unimi.thetasmartphone.model.call.callback.SignalingServerEventHandler
import it.unimi.thetasmartphone.model.call.callback.WebRTCEventHandler
import it.unimi.thetasmartphone.model.cycling_speed.CyclingSpeedFeedbackManager
import it.unimi.thetasmartphone.model.cycling_speed.DiscreteFeedbackPolicy
import it.unimi.thetasmartphone.model.preferences.CallPreferences
import it.unimi.thetasmartphone.utils.Logger
import it.unimi.thetasmartphone.view.AudioFeedbackController
import it.unimi.thetasmartphone.view.activity.CallActivity
import it.unimi.thetasmartphone.view_model.CallEventListener
import it.unimi.thetasmartphone.view_model.CallEventListener.CallStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection

class CallService : Service(), SignalingServerEventHandler, CallEventListener, WebRTCEventHandler {

    private var webRTCManager: WebRTCManager? = null
    private var server: SignalingServer? = null

    private val callData: CallPreferences by lazy { CallPreferences(applicationContext) }

    private val audioFeedbackManager: AudioFeedbackController by lazy { AudioFeedbackController(applicationContext) }
    private var cyclingSpeedFeedbackManager : CyclingSpeedFeedbackManager? = null

    private var locationListener: LocationListener? = null
    private val isAcquiringLocationData
        get() = locationListener != null

    private val activityCallback: CallEventListener?
        get() = CallbackHandler.callback

    companion object {
        val TAG = CallService::class.simpleName
        const val NOTIFICATION_CHANNEL_ID = "TelecycletteNotificationChannel"
        const val NOTIFICATION_CHANNEL_NAME = "Notifiche di Telecyclette"
        const val NOTIFICATION_ID = 1
    }

    object CallbackHandler {
        var callback: CallEventListener? = null
    }

    enum class Action(val action: String) {
        INIT_SERVICES("START_SERVICE"),
        STOP_CALL("STOP_CALL"),
        START_CALL("START_CALL"),
        ENABLE_VOLUME("ENABLE_VOLUME"),
        DISABLE_VOLUME("DISABLE_VOLUME");

        fun launch(context: Context) {
            ContextCompat.startForegroundService(context, getIntent(context))
        }

        private fun getIntent(context: Context): Intent {
            return Intent(context, CallService::class.java).apply {
                action = this@Action.action
            }
        }
    }

    override fun onCreate() {
        Logger.log(TAG, "CallService created")
        super.onCreate()

        // Notification channel
        val notificationChannel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            NOTIFICATION_CHANNEL_NAME,
            NotificationManager.IMPORTANCE_MIN
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(notificationChannel)
    }

    override fun onBind(intent: Intent?): IBinder? {
        // We don't need to bind to the activity, so return null
        return null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Receive intents from the activity and react accordingly

        intent?.action?.let { action ->
            Logger.log(TAG, "Received intent with action: $action")

            when (action) {
                Action.INIT_SERVICES.action -> startServices()
                Action.STOP_CALL.action -> server?.stopCall() ?: Logger.logError(TAG, "Cannot stop call; SignalingServer not initialized")
                Action.START_CALL.action -> server?.startCall() ?: Logger.logError(TAG, "Cannot start call; SignalingServer not initialized")
                Action.ENABLE_VOLUME.action -> webRTCManager?.enableVolume()
                Action.DISABLE_VOLUME.action -> webRTCManager?.disableVolume()
                else -> Logger.logError(TAG, "Unknown action: $action")
            }
        }

        return START_STICKY
    }

    @Synchronized
    private fun startServices() {
        Logger.log(TAG, "Starting Services")

        activityCallback?.let {
            CoroutineScope(Dispatchers.IO).launch {
                retrieveCallParameters()
                showNotification()
                setupSensorDataAcquisition()
                setupWebRTC()
                setupSignallingServer()
            }
        } ?: Logger.logError(TAG, "Cannot start services; no CallEventListener found")
    }

    private suspend fun retrieveCallParameters() {
        val callParameters = (CommunicationController.getCallParameters() ?: CallParameters())
        onCallParameters(callParameters)
    }

    /**
     * Show a notification to keep the service alive
     */
    private fun showNotification() {
        val notificationIntent = Intent(this@CallService, CallActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(this@CallService, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(this@CallService, NOTIFICATION_CHANNEL_ID).run {
            setContentTitle(resources.getString(R.string.notification_title))
            setContentText(resources.getString(R.string.notification_message))
            setSmallIcon(R.drawable.ic_call)
            setContentIntent(pendingIntent)
            build()
        }

        startForeground(NOTIFICATION_ID, notification)
    }

    /**
     * Setup of the GPS sensor to get the location of the device when it is moving
     */
    @SuppressLint("MissingPermission")
    private fun setupSensorDataAcquisition() {
        if (isAcquiringLocationData) return
        Logger.log(TAG, "Enabling GPS")

        CoroutineScope(Dispatchers.Main).launch {
            val locationManager = getSystemService(LocationManager::class.java)

            locationListener = LocationListener {
                    location ->
                server?.saveGPSPosition(location.latitude, location.longitude)
            }.apply {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    0,
                    0F,
                    this
                )
            }
        }
    }

    private fun setupWebRTC() {
        if (webRTCManager == null)
            webRTCManager = WebRTCManager(applicationContext, this)
        webRTCManager?.initCall()
    }

    private fun setupSignallingServer() {
        CoroutineScope(Dispatchers.Main).launch {
            if (server == null)
                server = SignalingServer(applicationContext, this@CallService, this@CallService)
            server?.connect()
        }
    }

    override fun onDestroy() {
        Logger.log(TAG, "CallService destroyed")
        super.onDestroy()

        removeNotification()
        stopSensorDataAcquisition()
        webRTCManager?.stopCall()
        server?.disconnect()

        audioFeedbackManager.unload()

        // The server will update the call status on reconnection
        callData.isCallStarted = false
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    /**
     * Remove the notification channel
     */
    private fun removeNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel(NOTIFICATION_CHANNEL_ID)
    }

    /**
     * Stop latitude and longitude data acquisition
     */
    private fun stopSensorDataAcquisition() {
        Logger.log(TAG, "Stopping sensor data acquisition")

        locationListener?.let {
            val locationManager = getSystemService(LocationManager::class.java)
            locationManager.removeUpdates(it)
        }

        locationListener = null
    }

    override fun onStartStreaming(): Boolean {
        return webRTCManager?.startStreaming() ?: run {
            Logger.logError(TAG, "Could not start streaming; WebRTC not initialized")
            false
        }
    }

    override fun onOfferReceived(message: WebRTCOffer) {
        webRTCManager?.onOfferReceived(message) ?: Logger.logError(TAG, "Could not handle offer; WebRTC not initialized")
    }

    override fun onIceCandidateReceived(candidate: IceCandidate) {
        webRTCManager?.addIceCandidate(candidate) ?: Logger.logError(TAG, "Could not handle ICE candidate; WebRTC not initialized")
    }

    override fun onReinitializeConnection() {
        webRTCManager?.resetConnection() ?: Logger.logError(TAG, "Could not reinitialize connection; WebRTC not initialized")
    }

    override fun onStartGettingStats() {
        webRTCManager?.startBitrateStatsAcquisition() ?: Logger.logError(TAG, "Could not start getting stats; WebRTC not initialized")
    }

    override fun onStopGettingStats() {
        webRTCManager?.stopBitrateStatsAcquisition() ?: Logger.logError(TAG, "Could not stop getting stats; WebRTC not initialized")
    }

    override fun onMessageToSend(message: WebRTCMessage) {
        server?.sendMessage(message) ?: Logger.logError(TAG, "Could not send message; SignalingServer not initialized")
    }

    override fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState?) {
        server?.saveWebRTCConnectionState(state) ?: Logger.logError(TAG, "Could not save connection state; SignalingServer not initialized")
    }

    override fun onPeerConnected(peer: CallEventListener.Peer) {
        activityCallback?.onPeerConnected(peer)

        audioFeedbackManager.playConnected()
    }

    override fun onPeerDisconnected(peer: CallEventListener.Peer) {
        activityCallback?.onPeerDisconnected(peer)

        audioFeedbackManager.playDisconnected()
    }

    override fun onCallStatusUpdate(callStatus: CallStatus) {
        activityCallback?.onCallStatusUpdate(callStatus)

        if (callStatus == CallStatus.Started)
            cyclingSpeedFeedbackManager?.startFeedback()
        else
            cyclingSpeedFeedbackManager?.stopFeedback()
    }

    override fun onStatsUploadedToServer() {
        activityCallback?.onStatsUploadedToServer()
    }

    override fun onUploadingStatsToServer() {
        activityCallback?.onUploadingStatsToServer()
    }

    override fun onFailedToUploadStatsToServer() {
        activityCallback?.onFailedToUploadStatsToServer()
    }

    override fun onCyclingSpeed(speed: Double) {
        cyclingSpeedFeedbackManager?.onCyclingSpeedUpdate(speed)
    }

    fun onCallParameters(parameters: CallParameters) {
        cyclingSpeedFeedbackManager?.stopFeedback()

        cyclingSpeedFeedbackManager = CyclingSpeedFeedbackManager(
            DiscreteFeedbackPolicy.Builder().run {
                setSpeedQueueLength(parameters.speed_queue_length)
                setFeedbackInterval(parameters.feedback_interval)
                setStartDelay(parameters.feedback_delay)
                setStopBelow(parameters.stop_below)
                setChangeFactor(parameters.change_factor)
                setExcludeSpeedOutliers(parameters.exclude_speed_outliers)
                build()
            },
            audioFeedbackManager
        )
    }
}
