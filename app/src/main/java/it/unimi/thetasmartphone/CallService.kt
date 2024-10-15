package it.unimi.thetasmartphone

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import it.unimi.thetasmartphone.activity.LiveActivity
import it.unimi.thetasmartphone.callback.LiveCallback
import it.unimi.thetasmartphone.callback.ServiceCallback
import it.unimi.thetasmartphone.network.SignallingServer
import it.unimi.thetasmartphone.network.WebRTC
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.webrtc.IceCandidate

class CallService : Service(), ServiceCallback {

    private lateinit var  locationManager: LocationManager
    private lateinit var webRTC: WebRTC
    private lateinit var signalling: SignallingServer
    private lateinit var audioManager: AudioManager
    private var liveCallback: LiveCallback? = null
    private var volume: Int = 0

    private val ACTION_START_SERVICE = "StartService"
    private val ACTION_STOP_CALL = "StopCall"
    private val ACTION_START_CALL = "StartCall"

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                "WebRTCServiceChannel",
                "WebRTC Service Channel",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun startServices() {
        CoroutineScope(Dispatchers.IO).launch {
            val notificationIntent = Intent(this@CallService, LiveActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(this@CallService, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE)

            // Configura la notifica per il foreground service
            val notification = NotificationCompat.Builder(this@CallService, "WebRTCServiceChannel")
                .setContentTitle("WebRTC Service")
                .setContentText("Chiamata in corso...")
                .setSmallIcon(R.drawable.ic_call)
                .setContentIntent(pendingIntent)
                .build()

            // Avvia il servizio come foreground
            startForeground(1, notification)

            // Esegui setup dei servizi in background
            withContext(Dispatchers.IO) {
                setupSensor()
                setupWebRTC()
                setupSignalling()
                setupAudio()
            }
        }
    }

    private val tag = "WebRTCService"

    override fun onBind(intent: Intent?): IBinder? {
        // Non ci servono legami con l'attività, quindi restituisci null
        return null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Qui puoi iniziare a gestire la connessione WebRTC e Signalling
        // Assumi che CallbackHandler.callback sia l'istanza di MyCallback

        intent?.let {
            val action = it.action
            when (action) {
                ACTION_START_SERVICE -> {
                    Log.d(tag, "Start Services")
                    liveCallback = CallbackHandler.callback

                    if (liveCallback != null) {
                        startServices()
                    } else {
                        Log.e("LiveService", "MyCallback is null!")
                    }
                }
                ACTION_STOP_CALL -> signalling.stopCall()
                ACTION_START_CALL -> signalling.startCall()

                else -> Log.e(tag, "Unknown action: $action")
            }
        }
        return START_STICKY
    }

    /**
     * setup of GPS sensor. this function update the value of latitude and longitude when these values change
     */
    @SuppressLint("MissingPermission")
    private fun setupSensor() {
        // Esegui il setup del sensor in background
        CoroutineScope(Dispatchers.Main).launch {
            locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager

            // Richiedi aggiornamenti di posizione
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                0,
                0f,
                object : android.location.LocationListener {
                    override fun onLocationChanged(location: Location) {
                        // Passa i dati al thread principale
                        CoroutineScope(Dispatchers.Main).launch {
                            // Aggiorna la posizione GPS
                            signalling.setGPS(location.latitude, location.longitude)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

                    override fun onProviderEnabled(provider: String) {}

                    override fun onProviderDisabled(provider: String) {}
                }
            )
        }
    }


    private fun setupWebRTC() {
        // Configurazione del WebRTC
        webRTC = WebRTC(applicationContext, this)
        webRTC.connect()
    }

    private fun setupSignalling() {
        val serviceCallback = this
        // Configurazione del Signalling Server
        CoroutineScope(Dispatchers.Main).launch {
            signalling = SignallingServer(applicationContext, liveCallback!!, serviceCallback)
            signalling.connectToSignallingServer()
        }
    }

    private fun setupAudio() {
        // Configurazione dell'Audio Manager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (volume == 0) {
            volume = 80
        }
        audioManager.isMicrophoneMute = false
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volume, AudioManager.FLAG_SHOW_UI)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Chiudi tutte le connessioni quando il servizio viene distrutto
        webRTC.stopWebrtc()
        signalling.stopSignalling()
    }

    object CallbackHandler {
        var callback: LiveCallback? = null
    }

    override fun startStreamingVideo(): Boolean {
        return webRTC.startStreamingVideo()
    }

    override fun sendMessage(message: JSONObject) {
        signalling.sendMessage(message)
    }

    override fun offerReceived(message: JSONObject) {
        webRTC.offerReceived(message)
    }

    override fun answerReceived(message: JSONObject) {
        webRTC.answerReceived(message)
    }

    override fun peerReceived(candidate: IceCandidate) {
        webRTC.peerReceived(candidate)
    }

    override fun restartCall() {
        webRTC.restartCall()
    }
}
