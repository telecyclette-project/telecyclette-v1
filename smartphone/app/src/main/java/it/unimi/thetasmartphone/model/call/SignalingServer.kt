package it.unimi.thetasmartphone.model.call

import android.content.Context
import android.os.Build
import com.lyft.kronos.AndroidClockFactory
import com.lyft.kronos.KronosClock
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import it.unimi.thetacamera.call.messages.WebRTCCandidate
import it.unimi.thetacamera.call.messages.WebRTCMessage
import it.unimi.thetacamera.call.messages.WebRTCOffer
import it.unimi.thetasmartphone.model.FileManager
import it.unimi.thetasmartphone.model.api.CommunicationController
import it.unimi.thetasmartphone.model.call.callback.SignalingServerEventHandler
import it.unimi.thetasmartphone.model.preferences.CallPreferences
import it.unimi.thetasmartphone.model.preferences.ConfigPreferences
import it.unimi.thetasmartphone.utils.Logger
import it.unimi.thetasmartphone.utils.toReadableDate
import it.unimi.thetasmartphone.view_model.CallEventListener
import it.unimi.thetasmartphone.view_model.CallEventListener.CallStatus
import it.unimi.thetasmartphone.view_model.CallEventListener.Peer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.PeerConnection
import java.io.File
import java.net.URI
import java.util.Collections
import java.util.Timer
import kotlin.concurrent.timer


class SignalingServer(
    applicationContext: Context,
    private val callEventListener: CallEventListener,   // Manage events we don't need to handle, e.g. UI events (peer connected, disconnected, etc.)
    private val signalingServerEventHandler: SignalingServerEventHandler     // Manage events we need to handle, e.g. WebRTC events
) {

    companion object {
        val TAG = SignalingServer::class.simpleName

        private val BASE_URL = URI.create("https://develop.ewlab.di.unimi.it/")
        private const val SOCKET_ENDPOINT = "/telecyclette/socket.io/"

        private const val AUTH_CODE = "<YOUR_TOKEN_HERE>"   // TODO
        private val peerID = Build.MODEL // TODO

        private const val SENSOR_DATA_ACQUISITION_PERIOD = 100L // milliseconds
        private const val EXPECTED_PEERS_CNT = 3    // Smartphone, camera, and VR
        private const val TIME_BETWEEN_STATS_SAVES = 5000L // milliseconds
        private const val RECONNECTION_PERIOD = 5000L // milliseconds
        private const val MAX_RECONNECTION_ATTEMPTS = 60 * 5 * 1000 / RECONNECTION_PERIOD    // After 5 minutes, stop trying to reconnect

        private const val WEBRTC_DEFAULT_STATE = "UNINITIALIZED"
    }

    // Messages exchanged with the signalling server
    private enum class Msg(val value: String) {
        FILENAME("file name"),
        JOIN_ROOM("create or join"),
        START_CALL("start call"),
        STOP_CALL("stop call"),
        USERNAME("username"),
        SESSION_DATA_AVAILABLE("session data available"),
        PEERS("members"),
        MESSAGE("message"),
        PEER_DISCONNECTED("peer disconnection"),
        PEER_JOINED_ROOM("join"),
        ROOM_CREATED("created"),
        ROOM_FULL("full"),
        ALL_PEERS_READY("ready"),
    }

    // Data about the app configuration
    private val config = ConfigPreferences(applicationContext)
    // Data about the call
    private val callData = CallPreferences(applicationContext)
    // Whether the smartphone is streaming or not: this is different from the call status as
    // the smartphone may stop streaming during the call if the VR disconnects
    private var isStreaming = false

    private lateinit var socket : Socket
    private val socketOptions = IO.Options.builder().run {
        setPath(SOCKET_ENDPOINT)
        setReconnection(false)  // Reconnection is managed by the app
        setAuth(mapOf("token" to AUTH_CODE))
        setQuery("peerID=$peerID&role=smartphone")
        build()
    }
    private val isSocketInitialized
        get() = ::socket.isInitialized
    private val connectedPeers = Collections.synchronizedSet(mutableSetOf<Peer>())

    // Reconnection management
    private var reconnectionTimer: Timer? = null
    private val isReconnecting
        get() = reconnectionTimer != null
    private var reconnectionAttemptsCnt = 0
    private var isDisconnectedByError = true
    private var triedToReconnect = false

    // Time synchronization
    private var kronosClock : KronosClock = AndroidClockFactory.createKronosClock(applicationContext)

    // Data acquired during the call to be saved to a file and uploaded to the server
    private var timestamps : MutableList<Long> = Collections.synchronizedList(mutableListOf())
    private var positions : MutableList<Array<Double>> = Collections.synchronizedList(mutableListOf())
    private var nextPosition = arrayOf(0.0, 0.0)
    private var signalingConnectionState: MutableList<Boolean> = Collections.synchronizedList(mutableListOf())
    private var webrtcConnectionState: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var nextWebrtcConnectionState: String = WEBRTC_DEFAULT_STATE

    // Stats acquisition management
    private var statsAcquisitionTimer: Timer? = null
    private val isAcquiringStats
        get() = statsAcquisitionTimer != null
    private var lastStatsSavedAtTimestamp = 0L

    // Stats file management
    private val fileManager = FileManager(applicationContext)
    private val statsFilename
        get() = "${callData.filename}_smartphone.csv"

    init {
        kronosClock.syncInBackground()
    }

    /**
     * Open a connection to the signalling server
     * If the connection is already open, do nothing
     */
    fun connect() {
        if (!isSocketInitialized) {
            Logger.log(TAG, "Creating a new socket")

            socket = IO.socket(BASE_URL, socketOptions)

            socket.on(Socket.EVENT_CONNECT) {
                onConnectedToSocket()
            }.on(Msg.ROOM_CREATED.value) {
                onRoomCreated()
            }.on(Msg.ROOM_FULL.value) {
                onRoomFull()
            }.on(Msg.PEER_JOINED_ROOM.value) { args ->
                // This is also called for the smartphone itself
                onPeerJoinedRoom(Peer.fromRole(args[0] as String))
            }.on(Msg.ALL_PEERS_READY.value) {
                onAllPeersReady()
            }.on(Msg.FILENAME.value) { args ->
                onSensorFilenameReceived(args[0] as String)
            }.on(Msg.START_CALL.value) {
                onCallStarted()
            }.on(Msg.PEER_DISCONNECTED.value) { args ->
                onPeerDisconnected(Peer.fromRole(args[0] as String))
            }.on(Msg.STOP_CALL.value) {
                onCallStopped()
            }.on(Msg.MESSAGE.value) { args ->
                WebRTCMessage.fromJSON(args[0] as JSONObject)?.let { onMessageReceived(it) }
            }.on(Socket.EVENT_DISCONNECT) {
                onDisconnectedFromSocket()
            }.on(Socket.EVENT_CONNECT_ERROR) {
                onConnectionError()
            }
        }

        if (!socket.connected()) {
            Logger.log(TAG, "Connecting to the signalling server")
            socket.connect()
        }
    }

    private fun onConnectionError() {
        Logger.log(TAG, "Error connecting to the signalling server")

        if (isDisconnectedByError)
            startReconnection()
    }

    private fun onConnectedToSocket() {
        Logger.log(TAG, "Socket connected to the signalling server")

        if (isReconnecting)
            stopReconnectionAttempts()

        isDisconnectedByError = true    // If the user manually disconnects, this will be set to false
        triedToReconnect = false

        socket.emit(Msg.JOIN_ROOM.value, config.room, Ack { args: Array<Any> ->
            if (args.isNotEmpty()) {
                callData.isCallStarted = args[0] as Boolean
                // Even if the call is started, we wait for all the peers to be ready
                // before sending the "start call" message
            }

            askConnectedPeers()
        })
    }

    /**
     * Ask the signalling server for the peers connected to the room
     */
    private fun askConnectedPeers() {
        socket.emit(
            Msg.PEERS.value, config.room,
            Ack { args: Array<Any> ->
                if (args.isEmpty()) return@Ack
                val peers = args[0] as JSONArray

                for (i in 0 until peers.length()) {
                    val peer = Peer.fromRole(peers.getString(i))
                    if (connectedPeers.add(peer))
                        callEventListener.onPeerConnected(peer)
                }

                if (connectedPeers.size < EXPECTED_PEERS_CNT)
                    callEventListener.onCallStatusUpdate(CallStatus.WaitingPeers)
                else if (callData.isCallStarted)
                    callEventListener.onCallStatusUpdate(CallStatus.Started)
                else
                    callEventListener.onCallStatusUpdate(CallStatus.CanStart)

                // We may have data from a previous call that was not sent
                // We may have data from a previous call that was not sent
                if (!callData.isCallStarted) {
                    if (!callData.statsDataSent)
                        saveAndSendStatsToServer()
                    uploadedFailedStatsToServer()
                }
            }
        )
    }

    private fun onRoomCreated() {
        Logger.log(TAG, "Room created")
    }

    private fun onRoomFull() {
        Logger.log(TAG, "Room full")
    }

    private fun onPeerJoinedRoom(peer: Peer) {
        connectedPeers.add(peer)
        callEventListener.onPeerConnected(peer)
    }

    private fun onAllPeersReady() {
        Logger.log(TAG, "All peers ready")

        // If the call has already started, sends the start message again
        // This is the case when someone crashed and reconnected
        if (callData.isCallStarted)
            startCall()
        else
            callEventListener.onCallStatusUpdate(CallStatus.CanStart)
    }

    private fun onSensorFilenameReceived(filename: String) {
        Logger.log(TAG, "Filename $filename received")
        callData.filename = filename
    }

    private fun onMessageReceived(msg: WebRTCMessage) {
        Logger.log(TAG, "Message received (${msg.local_timestamp}, ${msg.server_timestamp}): ${msg.type} from ${msg.sender} to ${msg.receiver}")

        if (msg.receiver != WebRTCMessage.Role.Smartphone)
            return

        when (msg) {
            is WebRTCOffer -> {
                Logger.log(TAG, "Received offer from ${msg.sender}")
                signalingServerEventHandler.onOfferReceived(msg)
            }
            is WebRTCCandidate -> {
                Logger.log(TAG, "Received candidate from ${msg.sender}")
                signalingServerEventHandler.onIceCandidateReceived(msg.getCandidate())
            }
        }
    }

    /**
     * Called when the "start call" message is received by the server
     */
    private fun onCallStarted() {
        Logger.log(TAG, "Starting call")
        sendUsername()

        callData.isCallStarted = true

        if (!isAcquiringStats)
            startSensorDataAcquisition()

        callEventListener.onCallStatusUpdate(CallStatus.Started)

        if (!isStreaming)
            isStreaming = signalingServerEventHandler.onStartStreaming()
    }

    /**
     * Called when a peer disconnects
     */
    private fun onPeerDisconnected(peer: Peer) {
        connectedPeers.remove(peer)
        callEventListener.onPeerDisconnected(peer)

        if (isStreaming && peer == Peer.Headset) {
            callEventListener.onCallStatusUpdate(CallStatus.WaitingPeers)
            signalingServerEventHandler.onReinitializeConnection()
            isStreaming = false
        }
        else
            callEventListener.onCallStatusUpdate(CallStatus.Started)
    }

    /**
     * Called when the "stop call" message is received by the server
     */
    private fun onCallStopped() {
        Logger.log(TAG, "Stopping the call")

        callData.isCallStarted = false

        if (isStreaming) {
            signalingServerEventHandler.onReinitializeConnection()
            isStreaming = false
        }

        saveAndSendStatsToServer()

        if (connectedPeers.size == EXPECTED_PEERS_CNT)
            callEventListener.onCallStatusUpdate(CallStatus.CanStart)
        else
            callEventListener.onCallStatusUpdate(CallStatus.WaitingPeers)
    }

    /**
     * Called when the connection to the signalling server is lost
     * If the disconnection was not caused by the user, try to reconnect
     */
    private fun onDisconnectedFromSocket() {
        Logger.log(TAG, "Socket disconnected from the signalling server")
        connectedPeers.forEach { callEventListener.onPeerDisconnected(it) }
        connectedPeers.clear()

        if (isDisconnectedByError && !triedToReconnect)
            startReconnection()
        else
            callEventListener.onCallStatusUpdate(CallStatus.Disconnected)
    }

    /**
     * Try to reconnect to the signalling server
     * If the connection is not established after a certain number of attempts, stop the reconnection
     * and notify the user
     */
    private fun startReconnection() {
        if (isReconnecting || triedToReconnect) return
        triedToReconnect = true

        Logger.log(TAG, "Trying to reconnect to the signalling server")

        callEventListener.onCallStatusUpdate(CallStatus.ConnectingToServer)
        reconnectionAttemptsCnt = 0

        // If the camera was streaming, stop the streaming
        // When it reconnects, it will start streaming again
        if (isStreaming) {
            signalingServerEventHandler.onReinitializeConnection()
            isStreaming = false
        }

        reconnectionTimer = timer(period = RECONNECTION_PERIOD) {
            if (reconnectionAttemptsCnt >= MAX_RECONNECTION_ATTEMPTS) {
                Logger.log(TAG, "Max reconnection attempts reached")
                stopReconnectionAttempts()
                socket.disconnect()
                callEventListener.onCallStatusUpdate(CallStatus.ConnectionFailed)
            } else {
                reconnectionAttemptsCnt++
                connect()
            }
        }
    }

    /**
     * Stop the reconnection attempts
     */
    private fun stopReconnectionAttempts() {
        Logger.log(TAG, "Stopping reconnection attempts")
        reconnectionTimer?.cancel()
        reconnectionTimer = null
        reconnectionAttemptsCnt = 0
    }

    /**
     * Send the username to the signalling server
     */
    private fun sendUsername() {
        Logger.log(TAG, "Sending username")
        socket.emit(Msg.USERNAME.value, config.room, config.username)
    }

    /**
     * Ask the server to start the call.
     * The call is not started immediately but after a confirmation by the server
     */
    fun startCall() {
        socket.emit(Msg.START_CALL.value, config.room)
        Logger.log(TAG, "Start call message sent")
    }

    /**
     * Ask the server to stop the call.
     * The call is not stopped immediately but after a confirmation by the server
     */
    fun stopCall() {
        socket.emit(Msg.STOP_CALL.value, config.room)
        Logger.log(TAG, "Stop call message sent")
    }

    /**
     * Send a message to the signalling server
     */
    fun sendMessage(message: WebRTCMessage) {
        Logger.log(TAG, "Sending ${message.type} message (${message.local_timestamp}) to ${message.receiver}")
        socket.emit(Msg.MESSAGE.value, message.toJSON())
    }

    /**
     * Start the acquisition of sensor data
     */
    private fun startSensorDataAcquisition() {
        if (isAcquiringStats) return

        Logger.log(TAG, "Starting sensor data acquisition")

        callData.statsDataSent = false
        signalingServerEventHandler.onStartGettingStats()

        statsAcquisitionTimer = timer(period = SENSOR_DATA_ACQUISITION_PERIOD) {
            val timestamp = kronosClock.getCurrentTimeMs()
            timestamps.add(timestamp)
            positions.add(nextPosition)
            signalingConnectionState.add(isSocketInitialized && socket.connected())
            webrtcConnectionState.add(nextWebrtcConnectionState)

            if (timestamp - lastStatsSavedAtTimestamp > TIME_BETWEEN_STATS_SAVES) {
                saveSensorDataToFile()
                lastStatsSavedAtTimestamp = timestamp
            }
        }
    }

    /**
     * Stop the acquisition of sensor data
     */
    private fun stopStatsAcquisition() {
        Logger.log(TAG, "Stopping sensor data acquisition")

        statsAcquisitionTimer?.cancel()
        statsAcquisitionTimer = null
        signalingServerEventHandler.onStopGettingStats()
    }

    /**
     * Save the sensor data to a file and upload it to the server
     */
    private fun saveAndSendStatsToServer() {
        stopStatsAcquisition()

        if (callData.statsDataSent)
            return

        CoroutineScope(Dispatchers.IO).launch {
            Logger.log(TAG, "Uploading stats to server")

            callEventListener.onUploadingStatsToServer()

            val statsFile = saveSensorDataToFile().await()
            val isStatsUploaded = statsFile?.let { CommunicationController.uploadFile(it) } ?: false

            if (isStatsUploaded)
                onStatsUploadedToServer(statsFile!!)
            else
                onFailedToUploadStatsToServer(statsFile)

            callData.clearStatsData()
        }
    }

    private fun uploadedFailedStatsToServer() {
        CoroutineScope(Dispatchers.IO).launch {
            val files = fileManager.getAllFilesByName(Regex("failed_.*\\.csv"))

            val uploadJobs = files.map { file ->
                async {
                    val fields = file.name.split("_")
                    val filename = fields.drop(1).joinToString("_")
                    Logger.log(TAG, "${file.name} -> $filename")
                    val isUploaded = CommunicationController.uploadFile(file, filename)
                    if (isUploaded) {
                        fileManager.rename(file, "uploaded_$filename")
                    }
                }
            }

            uploadJobs.awaitAll()
        }
    }

    /**
     * Called when the upload of stats to the server fails
     */
    private fun onFailedToUploadStatsToServer(statsFile: File?) {
        Logger.logError(TAG, "Error uploading stats to server")
        callEventListener.onFailedToUploadStatsToServer()

        val date = kronosClock.getCurrentTimeMs().toReadableDate()

        statsFile?.let {
            fileManager.rename(statsFile, "failed_${date}_${statsFilename}")
        }
    }

    /**
     * Called when the upload of stats to the server is successful
     */
    private fun onStatsUploadedToServer(statsFile: File) {
        Logger.log(TAG, "Stats successfully uploaded to server")
        callEventListener.onStatsUploadedToServer()
        val date = kronosClock.getCurrentTimeMs().toReadableDate()
        fileManager.rename(statsFile, "uploaded_${date}_${statsFilename}")
        socket.emit(Msg.SESSION_DATA_AVAILABLE.value, config.room)
    }

    /**
     * Save the sensor data to a file
     */
    private fun saveSensorDataToFile(): Deferred<File?> = CoroutineScope(Dispatchers.IO).async {
        val content = formatSensorData()
        fileManager.writeToFile(content, statsFilename, true)
    }

    /**
     * Format the sensor data to be saved to a file
     */
    private fun formatSensorData(): String {
        val content = StringBuilder()

        // Synchronize and copy lists
        val copyTimestamps = ArrayList(timestamps)
        timestamps.clear()
        val copyPositions = ArrayList(positions)
        positions.clear()
        val copySignaling = ArrayList(signalingConnectionState)
        signalingConnectionState.clear()
        val copyWebrtc = ArrayList(webrtcConnectionState)
        webrtcConnectionState.clear()

        if (!fileManager.exists(statsFilename))
            content.append("timestamp;latitude;longitude;signaling-connected;webrtc-state\n")

        val minLength = minOf(copyTimestamps.size, copyPositions.size)
        for (i in 0 until minLength) {
            val ts = copyTimestamps[i]
            val posValues = copyPositions[i].joinToString(";")
            val signaling = copySignaling[i]
            val webrtc = copyWebrtc[i]
            content.append("$ts;$posValues;$signaling;$webrtc\n")
        }

        return content.toString()
    }


    /**
     * Update the GPS position
     */
    fun saveGPSPosition(latitude: Double, longitude: Double) {
        nextPosition = arrayOf(latitude, longitude)
    }

    fun saveWebRTCConnectionState(state: PeerConnection.PeerConnectionState?) {
        if (!isAcquiringStats)
            return

        nextWebrtcConnectionState = state?.toString() ?: WEBRTC_DEFAULT_STATE
    }

    /**
     * Interrupts the connection to the signalling server
     */
    fun disconnect() {
        isDisconnectedByError = false

        if (socket.isActive)
            socket.disconnect()

        stopReconnectionAttempts()
        stopStatsAcquisition()
        kronosClock.shutdown()
    }
}