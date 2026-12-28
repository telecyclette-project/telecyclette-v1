package it.unimi.thetacamera.network

import android.content.Context
import android.os.Build
import com.lyft.kronos.AndroidClockFactory
import com.lyft.kronos.KronosClock
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import it.unimi.thetacamera.callback.SignalingServerEventHandler
import it.unimi.thetacamera.callback.SignalingServerEventHandler.CallStatus
import it.unimi.thetacamera.callback.SignalingServerEventHandler.Peer
import it.unimi.thetacamera.model.CommunicationController
import it.unimi.thetacamera.model.FileManager
import it.unimi.thetacamera.preferences.CallPreferences
import it.unimi.thetacamera.sensors.AccelerationSensor
import it.unimi.thetacamera.sensors.GyroscopeSensor
import it.unimi.thetacamera.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.PeerConnection
import java.io.File
import java.net.URI
import java.util.Collections
import java.util.Timer
import kotlin.concurrent.timer
import kotlin.math.round

class SignalingServer(
    private val room: String,
    applicationContext: Context,
    private val eventHandler: SignalingServerEventHandler
) {
    companion object {
        private val TAG = SignalingServer::class.simpleName

        private const val RUN_BANDWIDTH_ESTIMATE = true

        private val BASE_URL = URI.create("https://develop.ewlab.di.unimi.it/")
        private const val SOCKET_ENDPOINT = "/telecyclette/socket.io/"
        private const val DUMMY_FILE_SIZE_MB = 100

        private const val AUTH_CODE = "AUTH_TOKEN_HERE>"   // TODO
        private val peerID = Build.MODEL // TODO

        private const val STATS_ACQUISITION_PERIOD = 100L // milliseconds
        private const val EXPECTED_PEERS_CNT = 3    // Smartphone, VR, and the camera itself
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
        SESSION_DATA_AVAILABLE("session data available"),
        PEERS("members"),
        MESSAGE("message"),
        PEER_DISCONNECTED("peer disconnection"),
        PEER_JOINED_ROOM("join"),
        ROOM_CREATED("created"),
        ROOM_FULL("full"),
        ALL_PEERS_READY("ready"),
    }

    private lateinit var socket: Socket
    private val socketOptions = IO.Options.builder().run {
        setPath(SOCKET_ENDPOINT)
        setReconnection(false)  // We manage the reconnection ourselves
        setAuth(mapOf("token" to AUTH_CODE))
        setQuery("peerID=$peerID&role=camera")
        build()
    }
    private val isSocketInitialized
        get() = ::socket.isInitialized
    private val connectedPeers = mutableSetOf<Peer>()

    // Reconnection management
    private var reconnectionTimer: Timer? = null
    private val isReconnecting
        get() = reconnectionTimer != null
    private var reconnectionAttemptsCnt = 0
    private var isDisconnectedByError = true
    private var triedToReconnect = false

    private val callData = CallPreferences(applicationContext)
    // Whether the call has started or not
    private var isCallStarted = false
    // Whether the camera is streaming or not: this is different from the call status as
    // the camera may stop streaming during the call if the VR disconnects
    private var isStreaming = false

    // Time synchronization
    private var kronosClock: KronosClock = AndroidClockFactory.createKronosClock(applicationContext)

    // Data acquired during the call to be saved to a file and uploaded to the server
    private var timestamps : MutableList<Long> = Collections.synchronizedList(mutableListOf())
    private var accelerometerData : MutableList<Array<Float>> = Collections.synchronizedList(mutableListOf())
    private lateinit var accelerometer: AccelerationSensor
    private var gyroscopeData : MutableList<Array<Float>> = Collections.synchronizedList(mutableListOf())
    private lateinit var gyroscope: GyroscopeSensor
    private var bitrateData : MutableList<Double> = Collections.synchronizedList(mutableListOf())
    private var targetBitrateData : MutableList<Double> = Collections.synchronizedList(mutableListOf())
    private var nextBitrateMbps : Double = 0.0
    private var nextTargetBitrateMbps : Double = 0.0
    private var fpsData : MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var nextFps : String = "0.0"
    private var signalingConnectionState: MutableList<Boolean> = Collections.synchronizedList(mutableListOf())
    private var webrtcConnectionState: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var nextWebrtcConnectionState: String = WEBRTC_DEFAULT_STATE

    // Stats acquisition management
    private var statsAcquisitionTimer: Timer? = null
    private val isAcquiringStats
        get() = statsAcquisitionTimer != null
    private var lastStatsSavedAtTimestamp = Long.MIN_VALUE

    // Stats file management
    private val fileManager = FileManager(applicationContext)
    private val statsFilename
        get() = "${callData.filename}_camera.csv"
    private val bitrateEstimateFilename
        get() = "${callData.filename}_available_bandwidth.csv"

    init {
        kronosClock.syncInBackground()
    }

    /**
     * Open a connection to the signalling server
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
                // This is also called for the camera itself
                onPeerJoinedRoom(Peer.fromRole(args[0] as String))
            }.on(Msg.ALL_PEERS_READY.value) {
                onAllPeersReady()
            }.on(Msg.FILENAME.value) { args ->
                onStatsFilenameReceived(args[0] as String)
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

        isDisconnectedByError = true
        triedToReconnect = false

        socket.emit(Msg.JOIN_ROOM.value, room, Ack { args: Array<Any> ->
            if (args.isNotEmpty()) {
                isCallStarted = args[0] as Boolean
                // Even if the call has already started we wait for the smarthphone to resend the "start call" message
                // to start streaming
            }

            askConnectedPeers()
        })
    }

    /**
     * Ask the signalling server for the peers connected to the room
     */
    private fun askConnectedPeers() {
        socket.emit(Msg.PEERS.value, room,
            Ack { args ->
                if (args.isEmpty()) return@Ack
                val peers = args[0] as? JSONArray ?: return@Ack

                for (i in 0 until peers.length()) {
                    val peer = Peer.fromRole(peers.getString(i))
                    if (connectedPeers.add(peer))
                        eventHandler.onPeerConnected(peer)
                }

                if (connectedPeers.size < EXPECTED_PEERS_CNT)
                    eventHandler.onCallStatusUpdate(CallStatus.WaitingPeers)
                else if (isCallStarted)
                    eventHandler.onCallStatusUpdate(CallStatus.Started)
                else
                    eventHandler.onCallStatusUpdate(CallStatus.CanStart)

                // We may have data from a previous call that was not sent
                if (!isCallStarted) {
                    if (!callData.statsDataSent)
                        saveAndSendStatsToServer()
                    uploadedFailedStatsToServer()
                }
                // If the call had already started, the smartphone should send the message again
            }
        )
    }

    private fun onRoomCreated() {
        Logger.log(TAG, "Room created")
    }

    private fun onRoomFull() {
        Logger.log(TAG, "All peers are connected to the room")
    }

    private fun onPeerJoinedRoom(peer: Peer) {
        connectedPeers.add(peer)
        eventHandler.onPeerConnected(peer)
    }

    private fun onAllPeersReady() {
        Logger.log(TAG, "All peers ready")

        if (isCallStarted)
            eventHandler.onCallStatusUpdate(CallStatus.Started)
        else
            eventHandler.onCallStatusUpdate(CallStatus.CanStart)
    }

    /**
     * Called when the filename of the stats is received by the VR
     * The filename is simply saved in local storage and used to save the stats
     */
    private fun onStatsFilenameReceived(filename: String) {
        Logger.log(TAG, "Filename $filename received")
        callData.filename = filename
    }

    /**
     * Called when a message is received from another peer
     * Message can be of three types:
     * - WebRTCOffer: SDP offer. This is not used by the camera as the camera itself sends the offer
     * - WebRTCAnswer: SDP answer received from the VR in response to the camera's offer
     * - WebRTCCandidate: ICE candidate received from the VR to establish the connection
     */
    private fun onMessageReceived(msg: WebRTCMessage) {
        Logger.log(TAG, "Message received (${msg.local_timestamp}, ${msg.server_timestamp}): ${msg.type} from ${msg.sender} to ${msg.receiver}")

        if (msg.receiver != WebRTCMessage.Role.Camera)
            return

        when (msg) {
            is WebRTCAnswer -> {
                Logger.log(TAG, "Received answer from ${msg.sender}")
                eventHandler.onAnswerReceived(msg)
            }
            is WebRTCCandidate -> {
                Logger.log(TAG, "Received candidate from ${msg.sender}")
                eventHandler.onIceCandidateReceived(msg.getCandidate())
            }
        }
    }

    /**
     * Called when the call is started by the smartphone
     * This will start the acquisition of stats and the video streaming
     */
    private fun onCallStarted() {
        Logger.log(TAG, "Starting call")
        isCallStarted = true

        if (!isAcquiringStats) {
            saveBitrateEstimateToFile()
            startStatsAcquisition()
        }
        eventHandler.onCallStatusUpdate(CallStatus.Started)

        startStreaming()
    }

    /**
     * Called when a peer disconnects from the room
     */
    private fun onPeerDisconnected(peer: Peer) {
        connectedPeers.remove(peer)
        eventHandler.onPeerDisconnected(peer)

        if (peer != Peer.Camera)
            eventHandler.onCallStatusUpdate(CallStatus.WaitingPeers)

        // If the VR disconnects, we need to stop the streaming
        // When the VR reconnects, the smartphone will send the start call message again
        if (peer == Peer.Headset)
            stopStreaming()
    }

    /**
     * Called when the call is stopped by the smartphone
     */
    private fun onCallStopped() {
        Logger.log(TAG, "Call stopped by smartphone")
        isCallStarted = false
        stopStreaming()

        CoroutineScope(Dispatchers.IO).launch {
            stopStatsAcquisition()
            saveBitrateEstimateToFile().await()
            saveAndSendStatsToServer()
        }

        if (connectedPeers.size == EXPECTED_PEERS_CNT)
            eventHandler.onCallStatusUpdate(CallStatus.CanStart)
        else
            eventHandler.onCallStatusUpdate(CallStatus.WaitingPeers)
    }

    /**
     * Stop the streaming of the video
     * If the streaming has not started yet, do nothing
     */
    private fun stopStreaming() {
        if (!isStreaming)
            return

        eventHandler.stopStreaming()
        isStreaming = false
    }

    /**
     * Start the streaming of the video
     * If the streaming is already started, do nothing
     */
    private fun startStreaming() {
        if (isStreaming)
            return

        eventHandler.startStreaming()
        isStreaming = true
    }

    /**
     * Called when the connection to the signalling server is lost
     * If the disconnection was not caused by the user, try to reconnect
     */
    private fun onDisconnectedFromSocket() {
        Logger.log(TAG, "Socket disconnected from the signalling server")
        connectedPeers.forEach { eventHandler.onPeerDisconnected(it) }
        connectedPeers.clear()

        if (isDisconnectedByError && !triedToReconnect)
            startReconnection()
        else
            eventHandler.onCallStatusUpdate(CallStatus.Disconnected)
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

        eventHandler.onCallStatusUpdate(CallStatus.ConnectingToServer)
        reconnectionAttemptsCnt = 0

        stopStreaming()

        reconnectionTimer = timer(period = RECONNECTION_PERIOD) {
            if (reconnectionAttemptsCnt > MAX_RECONNECTION_ATTEMPTS) {
                Logger.log(TAG, "Max reconnection attempts reached")
                socket.disconnect()
                eventHandler.onCallStatusUpdate(CallStatus.ConnectionFailed)
                stopReconnectionAttempts()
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
        reconnectionTimer?.cancel()
        reconnectionTimer = null
        reconnectionAttemptsCnt = 0
    }

    /**
     * Send a message to the signalling server
     */
    fun sendMessage(message: WebRTCMessage) {
        Logger.log(TAG, "Sending ${message.type} message (${message.local_timestamp}) to ${message.receiver}")
        socket.emit(Msg.MESSAGE.value, message.toJSON())
    }

    /**
     * Start the stats acquisition
     */
    private fun startStatsAcquisition() {
        if (isAcquiringStats) return

        Logger.log(TAG, "Starting stats acquisition")

        callData.statsDataSent = false
        eventHandler.onStartGettingStats()

        statsAcquisitionTimer = timer(period = STATS_ACQUISITION_PERIOD) {
            if (!isAcquiringStats)
                return@timer

            val timestamp = kronosClock.getCurrentTimeMs()
            timestamps.add(timestamp)

            accelerometerData.add(accelerometer.toArray())
            gyroscopeData.add(gyroscope.toArray())
            bitrateData.add(nextBitrateMbps)
            targetBitrateData.add(nextTargetBitrateMbps)
            fpsData.add(nextFps)
            signalingConnectionState.add(isSocketInitialized && socket.connected())
            webrtcConnectionState.add(nextWebrtcConnectionState)

            if (timestamp - lastStatsSavedAtTimestamp > TIME_BETWEEN_STATS_SAVES) {
                saveStatsToFile()
                lastStatsSavedAtTimestamp = timestamp
            }
        }
    }

    /**
     * Stop acquiring stats
     */
    private fun stopStatsAcquisition() {
        if (!isAcquiringStats)
            return

        Logger.log(TAG, "Stopping stats acquisition")

        statsAcquisitionTimer?.cancel()
        statsAcquisitionTimer = null
        eventHandler.onStopGettingStats()
    }

    /**
     * Save stats to a file and upload it to the server
     */
    private fun saveAndSendStatsToServer() {
        stopStatsAcquisition()

        if (callData.statsDataSent)
            return

        CoroutineScope(Dispatchers.IO).launch {
            Logger.log(TAG, "Uploading stats to server")

            eventHandler.onUploadingStatsToServer()

            val bitrateFile = fileManager.getFile(bitrateEstimateFilename)
            val statsFile = saveStatsToFile().await()

            val isBitrateUploaded = bitrateFile?.let { CommunicationController.uploadFile(it) } == true
            val isStatsUploaded = statsFile?.let { CommunicationController.uploadFile(it) } == true

            if (isBitrateUploaded && isStatsUploaded)
                onStatsUploadedToServer(bitrateFile!!, statsFile!!)
            else
                onFailedToUploadStatsToServer(bitrateFile, statsFile)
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
     * Get an estimate of the streaming bitrate in Mbps
     * This is done by uploading a dummy file to the server and measuring the time it takes
     */
    private suspend fun getBitrateEstimate(): Double? = coroutineScope {
        if (!RUN_BANDWIDTH_ESTIMATE)
            return@coroutineScope -1.0

        val dummyFile = fileManager.getDummyFile(DUMMY_FILE_SIZE_MB) ?: run {
            Logger.logError(TAG, "Error creating dummy file")
            return@coroutineScope null
        }

        val fileSizeInBytes = dummyFile.length()
        val startTime = kronosClock.getCurrentTimeMs()

        val fileUploaded = CommunicationController.uploadFile(dummyFile)

        val endTime = kronosClock.getCurrentTimeMs()
        if (!fileUploaded) {
            return@coroutineScope null
        }

        val durationInSeconds = (endTime - startTime) / 1000.0
        val bandwidthInMbps = (fileSizeInBytes * 8 / durationInSeconds) / 1000_000.0

        Logger.log(TAG, "Bandwidth estimate: $bandwidthInMbps Mbps")

        fileManager.delete(dummyFile)
        return@coroutineScope round(bandwidthInMbps * 1000) / 1000.0
    }

    /**
     * Called when the upload of stats to the server fails
     */
    private fun onFailedToUploadStatsToServer(bitrateFile: File?, statsFile: File?) {
        Logger.logError(TAG, "Error uploading stats to server")
        eventHandler.onFailedToUploadStatsToServer()

        bitrateFile?.let {
            fileManager.rename(bitrateFile, "failed_${bitrateEstimateFilename}")
        }

        statsFile?.let {
            fileManager.rename(statsFile, "failed_${statsFilename}")
        }
    }

    /**
     * Called when the upload of stats to the server is successful
     */
    private fun onStatsUploadedToServer(bitrateFile: File, statsFile: File) {
        Logger.log(TAG, "Stats successfully uploaded to server")
        eventHandler.onStatsUploadedToServer()

        fileManager.rename(bitrateFile, "uploaded_${bitrateEstimateFilename}")
        fileManager.rename(statsFile, "uploaded_${statsFilename}")

        socket.emit(Msg.SESSION_DATA_AVAILABLE.value, room)
    }

    /**
     * Compute the bitrate estimate and save it to a file in csv format
     */
    private fun saveBitrateEstimateToFile(): Deferred<File?> = CoroutineScope(Dispatchers.IO).async {
        val bitrateMbps = getBitrateEstimate()
        val content = formatBitrateEstimate(bitrateMbps)

        bitrateMbps?.let {
            eventHandler.onAvailableBandwidthUpdate(it)
            fileManager.writeToFile(content, bitrateEstimateFilename, true)
        }
    }

    /**
     * Format the bitrate estimate to be saved to a file
     */
    private fun formatBitrateEstimate(bitrateMbps: Double?): String {
        val content = StringBuilder()

        if (!fileManager.exists(bitrateEstimateFilename))
            content.append("timestamp;bitrate\n")

        val now = kronosClock.getCurrentTimeMs()
        content.append("$now;${bitrateMbps ?: -1.0}\n")

        return content.toString()
    }

    /**
     * Save stats to a file
     * If the file does not exist, create it and add its header
     * If the file exists, append the new data
     */
    private fun saveStatsToFile(): Deferred<File?> = CoroutineScope(Dispatchers.IO).async {
        val content = formatStats()
        Logger.log(TAG, "Saving stats to file")
        fileManager.writeToFile(content, statsFilename, true)
    }

    /**
     * Format stats to be saved to a file
     */
    private fun formatStats(): String {
        val content = StringBuilder()

        val copyTimestamps = ArrayList(timestamps)
        timestamps.clear()
        val copyAcc = ArrayList(accelerometerData)
        accelerometerData.clear()
        val copyGyro = ArrayList(gyroscopeData)
        gyroscopeData.clear()
        val copyBitrate = ArrayList(bitrateData)
        bitrateData.clear()
        val copyTargetBitrate = ArrayList(targetBitrateData)
        targetBitrateData.clear()
        val copyFPS = ArrayList(fpsData)
        fpsData.clear()
        val copySignaling = ArrayList(signalingConnectionState)
        signalingConnectionState.clear()
        val copyWebrtc = ArrayList(webrtcConnectionState)
        webrtcConnectionState.clear()

        if (!fileManager.exists(statsFilename))
            content.append("timestamp;acceleration-x;acceleration-y;acceleration-z;rotation-x;rotation-y;rotation-z;bitrate;fps;signaling-connected;webrtc-state;target-bitrate\n")

        val minLength = minOf(copyTimestamps.size, copyAcc.size, copyGyro.size, copyBitrate.size, copyTargetBitrate.size, copyFPS.size)
        for (i in 0 until minLength) {
            val ts = copyTimestamps[i]
            val accValues = copyAcc[i].joinToString(";")
            val gyroValues = copyGyro[i].joinToString(";")
            val bitrate = copyBitrate[i]
            val targetBitrate = copyTargetBitrate[i]
            val fps = copyFPS[i]
            val signaling = copySignaling[i]
            val webrtc = copyWebrtc[i]
            content.append("$ts;$accValues;$gyroValues;$bitrate;$fps;$signaling;$webrtc;$targetBitrate\n")
        }

        return content.toString()
    }

    /**
     * Register the \s used to acquire the stats during the call
     */
    fun registerSensors(accelerationSensor: AccelerationSensor, gyroscopeSensor: GyroscopeSensor) {
        this.accelerometer = accelerationSensor
        this.gyroscope = gyroscopeSensor
    }

    /**
     * Update the streaming bitrate
     */
    fun saveBitrateStat(bitrateMbps : Double, targetBitrateMbps: Double) {
        this.nextBitrateMbps = round(bitrateMbps * 1000) / 1000.0
        this.nextTargetBitrateMbps = round(targetBitrateMbps * 1000) / 1000.0
    }

    /**
     * Update the streaming fps
     */
    fun saveFPSStat(fps : String){
        this.nextFps = fps
    }

    fun saveWebRTCConnectionState(state: PeerConnection.PeerConnectionState?) {
        nextWebrtcConnectionState = state?.toString() ?: WEBRTC_DEFAULT_STATE
    }

    /**
     * Interrupts the connection to the signalling server
     */
    fun stopConnection() {
        if (!isSocketInitialized)
            return

        Logger.log(TAG, "Stopping connection to the signalling server")

        isDisconnectedByError = false

        stopReconnectionAttempts()
        stopStatsAcquisition()

        if (socket.connected())
            socket.disconnect()

        kronosClock.shutdown()
    }
}