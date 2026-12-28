window.onload = init;
function init() {
    //HTML elements
    const joinBtn = document.getElementById("joinBtn");
    const stopBtn = document.getElementById("stopBtn");
    const startRecBtn = document.getElementById("startRecBtn");
    const stopRecBtn = document.getElementById("stopRecBtn");
    const recLbl = document.getElementById("recLbl");
    const inputRoom = document.getElementById("roomName");
    const inputPeer = document.getElementById("peerName");
    const connConfig = document.getElementById("connConfig");
    const transportPolicyConfig = document.getElementById(
        "transportPolicyConfig",
    );
    const videoCodec = document.getElementById("videoCodec");
    const remoteVideo = document.querySelector("#remoteVideo");
    const remoteVideoResLbl = document.getElementById("remoteVideoRes");
    const CLIENT_URL = document.getElementById("CLIENT_URL");
    const SOCKET_ENDPOINT = document.getElementById("SOCKET_ENDPOINT");
    const API_ENDPOINT = document.getElementById("API_ENDPOINT");

    //VARIABLES FOR THE CONNECTION TO THE SIGNALING SERVER

    /**
     * Default room's name
     * @type {string}
     */
    let room = "STANZA";
    /**
     * Default peer's name
     * @type {string}
     */
    let peerID = "VR Headset";
    /**
     * Client role
     * @type {string}
     */
    const role = "headset";
    /**
     * Temporary authentication token to access the Web Client
     * @type {string}
     */
    const authToken = "<YOUR_TOKEN_HERE>";
    /**
     * Filename ID sent to the smartphone and camera clients
     * @type {string}
     */
    const filenameID = "test_filename_from_webvr";

    //VARIABLES OF THE STREAMING

    /**
     * Outgoing audio track
     * @type {MediaStreamTrack}
     */
    let audioTrack;

    const roles = {
        camera: false,
        smartphone: false,
        messageReceived: function (role) {
            this[role] = true;
            return this.camera && this.smartphone;
        },
        resetValues: function () {
            this.camera = false;
            this.smartphone = false;
        },
    };
    /**
     * MediaStream object containing the incoming audio and video track,
     * used to set them as the source of the HTML video element
     * @type {MediaStream}
     *
     */
    let combinedStream = new MediaStream();
    /**
     * Object used to record the incoming streaming
     * @type {MediaRecorder}
     */
    let mediaRecorder = undefined;
    /**
     * Array containig the data to be saved
     */
    const dataChunks = [];
    /**
     * Device's tiemstamp
     * @type {number}
     */
    let systemTime;
    /**
     * API's timestamp used to synchronize the clients
     * @type {number}
     */
    let APITime;
    /**
     * Delta time between the system and the API time
     * @type {number}
     */
    let deltaTime;
    /**
     * Tells whether the recording is started or not
     * @type {boolean}
     */
    let nowRecording = false;
    /**
     * Variable for the interval function to be deleted
     * @type {NodeJS.Timeout}
     */
    let interval;
    /**
     * Variable to compute the incoming bitrate
     * @type {number}
     */
    let previousBytesReceived = 0;
    /**
     * Variable to compute the incoming bitrate
     * @type {number}
     */
    let previousTimestamp = 0;
    /**
     * Dictionary containing the data channels to the smartphone client
     */
    const smartphoneDataChannels = {
        cycling_speed: null,
    };
    /**
     * Dictionary containing the data channels to the camera client
     */
    const cameraDataChannels = {
        received_fps: null,
        received_bitrate: null,
    };

    //SIGNALING SERVER CONNECTION FUNCTIONS

    //CONNECTION TO THE SIGNALING SERVER

    const parsedClientURL = new URL(CLIENT_URL.textContent);
    let socketPath = SOCKET_ENDPOINT.textContent;
    if (socketPath.startsWith("/")) socketPath = socketPath.substring(1);
    if (parsedClientURL.pathname.endsWith("/"))
        socketPath = `${parsedClientURL.pathname}${socketPath}`;
    else socketPath = `${parsedClientURL.pathname}/${socketPath}`;

    /**
     * Socket used to communicate with the Signaling Server
     * @type {Socket}
     */
    const socket = io.connect(
        `${parsedClientURL.protocol}//${parsedClientURL.host}`,
        {
            path: socketPath,
            autoConnect: false,
            auth: {
                token: authToken,
            },
            query: {
                peerID: peerID,
                role: role,
            },
            transports: ["polling"],
        },
    );

    //CONFIGURATION OF THE WEBRTC CONNECTION

    /**
     * Configuration to specify the STUN/TURN server
     * @type {RTCConfiguration}
     */
    const configuration = {
        iceServers: [{ urls: "stun:stun.l.google.com:19302" }],
    };
    /**
     * Peer connection between the VR Headset client and the Camera client
     * @type {RTCPeerConnection}
     */
    let peerConnectionCamera = new RTCPeerConnection(configuration);
    /**
     * Peer connection between the VR Headset client and the Smartphone client
     * @type {RTCPeerConnection}
     */
    let peerConnectionSmartphone = new RTCPeerConnection(configuration);

    setPeerConnectionHandlers();

    //Shows which codecs your browser supports
    const { codecs } = RTCRtpSender.getCapabilities("video");
    const codecsSet = new Set();
    codecs.forEach((codec) => {
        if (
            [
                "video/red",
                "video/ulpfec",
                "video/rtx",
                "video/flexfec-03",
            ].includes(codec.mimeType)
        )
            return;
        codecsSet.add(codec.mimeType.slice(6));
    });
    codecsSet.forEach((codec) => {
        const option = document.createElement("option");
        option.value = codec;
        option.textContent = option.value;
        videoCodec.appendChild(option);
    });

    //WEBRTC CONNECTION ESTABLISHMENT FUNCTIONS

    /**
     * Function that creates the audio track and returns it
     * @returns {Promise<void>}
     */
    async function createAudioTrack() {
        try {
            const stream = await navigator.mediaDevices.getUserMedia({
                audio: true,
            });
            audioTrack = stream.getAudioTracks()[0];
            console.log(
                `The audio track is ${
                    audioTrack.enabled ? "enabled" : "disabled"
                }, ${audioTrack.readyState} and ${
                    audioTrack.muted ? "muted" : "unmuted"
                }`,
            );
            if (audioTrack) {
                console.log("Audio track set");
                peerConnectionSmartphone.addTrack(audioTrack);
            } else console.error("No audio track available");
        } catch (error) {
            console.error("Error accessing microphone:", error);
        }
    }

    function createSmartphoneDataChannels() {
        function createDataChannel(peerConnection, label) {
            const dataChannel = peerConnection.createDataChannel(label);
            if (!dataChannel) {
                console.error(`Failed to create data channel ${label}`);
                console;
            }
            console.log(`Data channel ${label} created`);

            dataChannel.onopen = (event) =>
                onDataChannelOpen(dataChannel, event);
            dataChannel.onclose = (event) =>
                onDataChannelClose(dataChannel, event);
            dataChannel.onmessage = (event) =>
                onDataChannelMessage(dataChannel, event);

            return dataChannel;
        }

        console.log("Creating smartphone data channels");

        for (const dataChannelLabel in smartphoneDataChannels) {
            if (smartphoneDataChannels[dataChannelLabel])
                smartphoneDataChannels[dataChannelLabel].close();

            const dataChannel = createDataChannel(
                peerConnectionSmartphone,
                dataChannelLabel,
            );
            smartphoneDataChannels[dataChannelLabel] = dataChannel;
        }
    }

    function onDataChannelOpen(dataChannel, event) {
        console.log(`Data channel ${dataChannel.label} opened`);
    }

    function onDataChannelClose(dataChannel, event) {
        console.log(`Data channel ${dataChannel.label} closed`);
    }

    function onDataChannelMessage(dataChannel, event) {
        console.log(`Message received from ${dataChannel.label}:`, event.data);
    }

    /**
     * Function that manages the SDP offer delivery to the right client
     */
    async function sendOfferToSmartphone() {
        const sessionDescription = await peerConnectionSmartphone.createOffer();
        sessionDescription.sdp = updateBandwidth(sessionDescription.sdp);
        await peerConnectionSmartphone.setLocalDescription(sessionDescription);
        console.log("Sending offer to the Smartphone");
        const offer = {
            type: "offer",
            room: room,
            sender: "VR Headset",
            receiver: "Smartphone",
            sdp: sessionDescription.sdp,
        };
        socket.emit("message", offer);
    }

    //STREAMING RECORDING FUNCTIONS

    /**
     * Function that sets up the listeners for the MediaRecorder object in order to save the video
     */
    function mediaRecorderSetUp() {
        mediaRecorder.ondataavailable = function (dataAvailable) {
            dataChunks.push(dataAvailable.data);
        };
        mediaRecorder.onstart = function () {
            console.log("Recording has started");
            const mimeTypes = [
                'video/webm; codecs="vp8, vorbis"',
                'video/webm; codecs="vp9, opus"',
                'video/webm; codecs="vp8, opus"',
                'video/mp4; codecs="avc1.42E01E, mp4a.40.2"', // H.264 video and AAC audio
                'video/mp4; codecs="avc1.58A01E, mp4a.40.2"', // H.264 video and AAC audio
                'video/mp4; codecs="avc1.4D401E, mp4a.40.2"', // H.264 video and AAC audio
                'video/mp4; codecs="avc1.64001E, mp4a.40.2"', // H.264 video and AAC audio
                'video/mp4; codecs="avc1.640028, mp4a.40.2"', // H.264 video and AAC audio
                'video/mp4; codecs="mp4v.20.8, mp4a.40.2"', // MPEG-4 video and AAC audio
                'video/ogg; codecs="theora, vorbis"', // Theora video and Vorbis audio
            ];
            // Loop through the array and check each MIME type
            for (var i = 0; i < mimeTypes.length; i++) {
                if (MediaRecorder.isTypeSupported(mimeTypes[i])) {
                    console.log(mimeTypes[i] + " is supported");
                } else {
                    console.log(mimeTypes[i] + " is not supported");
                }
            }
        };
        mediaRecorder.onstop = function () {
            console.log("Recording has stopped");
            const blob = new Blob(dataChunks, { type: "video/mp4" });
            dataChunks.splice(0, dataChunks.length);

            const videoURL = URL.createObjectURL(blob);

            // Create a download link
            const downloadLink = document.createElement("a");
            downloadLink.href = videoURL;
            downloadLink.download = "recorded-video.mp4";
            downloadLink.textContent = "Download video";

            // Append the link to the body
            document.body.appendChild(downloadLink);
        };
    }

    /**
     * Function that fetch the time with an API call and calculate the delta time between that one and the system one
     */
    async function synchronizeTime() {
        const responseTimeData = await fetch(
            "https://worldtimeapi.org/api/timezone/Europe/Rome",
        );
        console.log("System Date", new Date().toISOString());
        systemTime = Date.now();
        const responseTime = await responseTimeData.json();
        console.log("API Date", responseTime.utc_datetime);
        const synchDate = new Date(responseTime.utc_datetime);
        APITime = synchDate.getTime();
        deltaTime = systemTime - APITime;
        console.log("System time is:", systemTime);
        console.log("API time:", APITime);
        console.log("Delta time is:", deltaTime);
    }

    //HTML HELPER FUNCTIONS

    /**
     * Function that set the Room and Peer's name for communication purposes based on the HTML input elements
     */
    function setPeerAndRoomNames() {
        const roomName = inputRoom.value;
        const peerName = inputPeer.value;
        if (roomName) {
            room = roomName;
            inputRoom.value = "";
        }
        if (peerName) {
            peerID = peerName;
            socket.io.opts.query.peerID = peerID;
            inputPeer.value = "";
        }
        console.log("Room and Peer's name:", room, peerID);
    }

    /**
     * Function to set the peer connection correct configuration
     * It specify the servers to be used: STUN, TURN or both
     */
    connConfig.addEventListener("change", function () {
        configuration.iceServers = [];
        switch (this.value) {
            case "STUN":
            case "default":
                configuration.iceServers.push({
                    urls: "stun:stun.l.google.com:19302",
                });
                if (this.value === "STUN") break;
            case "TURN":
                configuration.iceServers.push(
                    {
                        urls: "stun:turn.ewlab.di.unimi.it:3478",
                    },
                    {
                        urls: "turn:turn.ewlab.di.unimi.it:3478",
                        username: "test",
                        credential: "test123",
                    },
                    {
                        urls: "turn:turn.ewlab.di.unimi.it:3478?transport=tcp",
                        username: "test",
                        credential: "test123",
                    },
                    {
                        urls: "turn:turn.ewlab.di.unimi.it:5349",
                        username: "test",
                        credential: "test123",
                    },
                    {
                        urls: "turn:turn.ewlab.di.unimi.it:5349?transport=tcp",
                        username: "test",
                        credential: "test123",
                    },
                );
                break;
            default:
                configuration.iceServers.push({
                    urls: "stun:stun.l.google.com:19302",
                });
                break;
        }
        peerConnectionCamera.setConfiguration(configuration);
        peerConnectionSmartphone.setConfiguration(configuration);
    });

    /**
     * Function to set the peer connection correct transport policy
     * It specify the candidates to be used: all or relays only
     */
    transportPolicyConfig.addEventListener("change", function () {
        switch (this.value) {
            case "relay":
                configuration.iceTransportPolicy = "relay";
                break;
            default:
                configuration.iceTransportPolicy = "all";
                break;
        }
        peerConnectionCamera.setConfiguration(configuration);
        peerConnectionSmartphone.setConfiguration(configuration);
    });

    //HTML LISTENERS

    /**
     * HTML button to set the required information and data in order to start the Socket.io and WebRTC communications
     */
    joinBtn.addEventListener("click", async () => {
        if (socket.connected) return console.log("Socket already connected");
        setPeerAndRoomNames();
        socket.connect();
        socket.emit("create or join", room);
    });

    async function computeBitrate(report) {
        if (!report) return -1;
        const bytesReceived = report.bytesReceived;
        const timestamp = report.timestamp;
        let bitrate;
        if (previousBytesReceived)
            bitrate =
                (8 * (bytesReceived - previousBytesReceived)) /
                (timestamp - previousTimestamp);
        previousBytesReceived = bytesReceived;
        previousTimestamp = timestamp;
        return bitrate;
    }

    function showIncomingTracks() {
        if (combinedStream.getTracks().length == 0) return;

        console.log("Showing incoming tracks...");

        remoteVideo.srcObject = combinedStream;
        remoteVideo.play();

        if (combinedStream.getVideoTracks().length == 0) return;

        interval = setInterval(async function () {
            if (combinedStream.getVideoTracks().length == 0) {
                clearInterval(interval);
                return;
            }

            const tempVideoTrack = combinedStream.getVideoTracks()[0];
            const settings = tempVideoTrack.getSettings();
            const statsReport = await peerConnectionCamera.getStats();
            const inboundStream = [...statsReport.values()].find(
                (stat) => stat.type === "inbound-rtp",
            );
            const bitrate = await computeBitrate(inboundStream);

            settings.frameRate = settings.frameRate ? settings.frameRate : 0.0;

            remoteVideoResLbl.textContent = `${settings.width} x ${
                settings.height
            }, ${Math.floor(
                settings.frameRate,
            )} FPS - Incoming bitrate: ${Math.round(bitrate)}`;

            if (cameraDataChannels["received_fps"])
                cameraDataChannels["received_fps"].send(settings.frameRate);

            if (cameraDataChannels["received_bitrate"])
                cameraDataChannels["received_bitrate"].send(bitrate);
        }, 1000);
    }

    function removeIncomingVideoTrack() {
        combinedStream.getVideoTracks().forEach((track) => {
            track.stop();
            combinedStream.removeTrack(track);
        });
        showIncomingTracks();
    }

    function removeIncomingAudioTrack() {
        combinedStream.getAudioTracks().forEach((track) => {
            track.stop();
            combinedStream.removeTrack(track);
        });
        showIncomingTracks();
    }

    function stopConnection() {
        console.log("Stopping connection");

        if (audioTrack !== undefined && audioTrack.readyState === "live")
            audioTrack.stop();

        for (const dataChannelID in cameraDataChannels) {
            if (cameraDataChannels[dataChannelID])
                cameraDataChannels[dataChannelID].close();
            cameraDataChannels[dataChannelID] = null;
        }

        for (const dataChannelID in smartphoneDataChannels) {
            if (smartphoneDataChannels[dataChannelID])
                smartphoneDataChannels[dataChannelID].close();
            smartphoneDataChannels[dataChannelID] = null;
        }

        combinedStream = new MediaStream();
        remoteVideo.srcObject = combinedStream;
        clearInterval(interval);
        remoteVideoResLbl.textContent = "Not connected";
        mediaRecorder = undefined;

        peerConnectionCamera.close();
        peerConnectionSmartphone.close();
        peerConnectionCamera = new RTCPeerConnection(configuration);
        peerConnectionSmartphone = new RTCPeerConnection(configuration);
        setPeerConnectionHandlers();
    }

    /**
     * HTML button to stop the communication
     */
    stopBtn.addEventListener("click", () => {
        if (!socket.connected) return console.log("Client not connected yet");
        stopConnection();
        socket.disconnect();
        console.log("Client disconnected");
    });

    startRecBtn.addEventListener("click", () => {
        if (nowRecording || mediaRecorder === undefined) return;
        mediaRecorder.start();
        console.log("Recording STARTED");
        nowRecording = true;
        recLbl.textContent = "Recording";
        recLbl.style.color = "green";
    });

    stopRecBtn.addEventListener("click", () => {
        if (!nowRecording || mediaRecorder === undefined) return;
        mediaRecorder.stop();
        console.log("Recording STOPPED");
        nowRecording = false;
        recLbl.textContent = "Not Recording";
        recLbl.style.color = "red";
    });

    //PEER CONNECTIONS LISTENERS

    /**
     * Function to take the incoming track and add it to the `combinedStream`. When the correct number of tracks are gethered,
     * here two, the source of the HTML video element is set so that the tracks will be visible and audible.
     * @param {RTCTrackEvent} event - Event containing the incoming track (Can be both audio and video track)
     */
    async function ontrackHandler(event) {
        console.log("Track received");

        if (event.streams.length !== 0) {
            const [remoteStream] = event.streams;
            remoteStream.getTracks().forEach((track) => {
                console.log(`Track ${track.kind} is ${track.readyState}`);
                combinedStream.addTrack(track);
            });
        } else {
            const remoteTrack = event.track;
            console.log(
                `Track ${remoteTrack.kind} is ${remoteTrack.readyState}`,
            );
            combinedStream.addTrack(remoteTrack);
        }

        showIncomingTracks();

        if (
            combinedStream.getTracks().length >= 2 &&
            mediaRecorder !== undefined
        ) {
            mediaRecorder = new MediaRecorder(combinedStream);
            mediaRecorderSetUp();
        }
    }

    /**
     * Custom handler function for ICE candidate event
     * @param {string} receiverClient - Receiver client to send the ICE candidate
     * @returns {Function} Real handler function
     */
    function onicecandidateHandler(receiverClient) {
        /**
         * Function to send the newly created ICE candidate to the correct peer, here the Camera; this is done by specifying the
         * Sender client and the Receiver client. This is needed to keep the ICE candidate of the different
         * {@link RTCPeerConnection} separated.
         * @param {RTCPeerConnectionIceEvent} event - Event containing the ICE candidate just generated
         */
        return function (event) {
            if (!event.candidate)
                return console.log("ICE candidates gathering completed");
            if (!event.candidate.candidate) return;
            const iceMessage = {
                type: "candidate",
                room: room,
                sender: "VR Headset",
                receiver: receiverClient,
                id: event.candidate.sdpMid,
                label: event.candidate.sdpMLineIndex,
                candidate: event.candidate.candidate,
            };
            socket.emit("message", iceMessage);
        };
    }

    function onconnectionstatechangeHandler(receiverClient) {
        /**
         * @param {Event} event
         */
        return function (event) {
            switch (peerConnectionCamera.connectionState) {
                case "new":
                case "connecting":
                    console.log(receiverClient, "connecting...");
                    break;
                case "connected":
                    console.log(receiverClient, "connected");
                    showStreamingVideo();
                    break;
                case "disconnected":
                    console.log(receiverClient, "disconnecting...");
                    break;
                case "failed":
                    console.log(receiverClient, "connection failed");
                    break;
                case "closed":
                    console.log(receiverClient, "connection closed");
                    break;
                default:
                    console.log(
                        receiverClient,
                        "unknown connection state",
                        peerConnectionCamera.connectionState,
                    );
                    break;
            }
        };
    }

    function onicecandidateerrorHandler(receiverClient) {
        /**
         * Error while performing ICE negotiations through STUN servers
         * @param {RTCPeerConnectionIceErrorEvent} event
         */
        return function (event) {
            console.error(
                `ICE Candidate Error for ${receiverClient}: ${event.errorText} (code: ${event.errorCode})`,
            );
            console.error(event);
        };
    }

    function oniceconnectionstatechangeHandler(receiverClient) {
        /**
         * @type {Event}
         */
        return function (event) {
            console.log(
                `ICE Connection State Change for ${receiverClient}: ${this.iceConnectionState}`,
            );
        };
    }

    function onicegatheringstatechangeHandler(receiverClient) {
        /**
         * @type {Event}
         */
        return function (event) {
            console.log(
                `ICE Gathering State Change for ${receiverClient}: ${this.iceGatheringState}`,
            );
        };
    }

    function onnegotiationneededHandler(receiverClient) {
        /**
         * @type {Event}
         */
        return function (event) {
            console.log(`Negotiation needed for ${receiverClient}`);
        };
    }

    function onsignalingstatechangeHandler(receiverClient) {
        /**
         * @type {Event}
         */
        return function (event) {
            console.log(
                `Connection state for ${receiverClient}: ${this.connectionState}`,
            );
        };
    }

    function onCameraDataChannelsCreated(event) {
        const dataChannel = event.channel;
        console.log(`Data channel ${dataChannel.label} created by the camera`);

        if (cameraDataChannels[dataChannel.label] === undefined) {
            console.error(`Data channel ${dataChannel.label} not found`);
            return;
        }

        event.channel.onopen = (event) => onDataChannelOpen(dataChannel, event);
        event.channel.onclose = (event) =>
            onDataChannelClose(dataChannel, event);
        event.channel.onmessage = (event) =>
            onDataChannelMessage(dataChannel, event);
        cameraDataChannels[dataChannel.label] = dataChannel;
    }

    function setPeerConnectionHandlers() {
        peerConnectionCamera.onicecandidate = onicecandidateHandler("Camera");
        peerConnectionCamera.ontrack = ontrackHandler;
        peerConnectionCamera.onconnectionstatechange =
            onconnectionstatechangeHandler("Camera");
        peerConnectionCamera.onicecandidateerror =
            onicecandidateerrorHandler("Camera");
        peerConnectionCamera.oniceconnectionstatechange =
            oniceconnectionstatechangeHandler("Camera");
        peerConnectionCamera.onicegatheringstatechange =
            onicegatheringstatechangeHandler("Camera");
        peerConnectionCamera.onnegotiationneeded =
            onnegotiationneededHandler("Camera");
        peerConnectionCamera.onsignalingstatechange =
            onsignalingstatechangeHandler("Camera");
        peerConnectionCamera.ondatachannel = onCameraDataChannelsCreated;

        peerConnectionSmartphone.onicecandidate =
            onicecandidateHandler("Smartphone");
        peerConnectionSmartphone.ontrack = ontrackHandler;
        peerConnectionSmartphone.onconnectionstatechange =
            onconnectionstatechangeHandler("Smartphone");
        peerConnectionSmartphone.onicecandidateerror =
            onicecandidateerrorHandler("Smartphone");
        peerConnectionSmartphone.oniceconnectionstatechange =
            oniceconnectionstatechangeHandler("Smartphone");
        peerConnectionSmartphone.onicegatheringstatechange =
            onicegatheringstatechangeHandler("Smartphone");
        peerConnectionSmartphone.onnegotiationneeded =
            onnegotiationneededHandler("Smartphone");
        peerConnectionSmartphone.onsignalingstatechange =
            onsignalingstatechangeHandler("Smartphone");
    }

    //SOCKET LISTENERS

    /**
     * Update the bandwidth for the communication
     * @param {string} sdp - SDP string to be modified
     * @returns {string} updated SDP
     */
    function updateBandwidth(sdp) {
        const modifier = "AS";
        const bandwidth = 100000;
        let newSdp;
        if (sdp.indexOf("b=" + modifier + ":") === -1) {
            // insert b= after c= line.
            console.log("Attributo b non trovato");
            newSdp = sdp.replace(
                /c=IN (.*)\r\n/,
                "c=IN $1\r\nb=" + modifier + ":" + bandwidth + "\r\n",
            );
        } else {
            console.log("Attributo b sostituito");
            newSdp = sdp.replace(
                new RegExp("b=" + modifier + ":.*\r\n"),
                "b=" + modifier + ":" + bandwidth + "\r\n",
            );
        }
        console.log("Modifica effettuata:", newSdp === sdp);
        return newSdp;
    }

    async function showStreamingVideo() {
        const statsReport = await peerConnectionCamera.getStats();
        statsReport.forEach((report) => {});
        peerConnectionCamera.getTransceivers().forEach((transceiver) => {
            const senderCapabilities = RTCRtpSender.getCapabilities("video");
            const receiverCapabilities =
                RTCRtpReceiver.getCapabilities("video");
        });
        peerConnectionCamera.getSenders().forEach((sender) => {
            const senderParams = sender.getParameters();
        });
    }

    /**
     * Set the video codec for the incoming stream
     * @param {string} sdp - SDP of the answer
     * @returns {string} - New SDP
     */
    function preferCodec(sdp) {
        const videoCodecValue = videoCodec.options[videoCodec.selectedIndex];
        const codec = videoCodecValue ? videoCodecValue.value : "VP8";
        const lines = sdp.split("\r\n").filter((line) => line.length > 0);
        const mLineIndex = findMediaDescriptionLine(lines);
        if (mLineIndex === -1) {
            console.warn(`No mediaDescription line, so can't prefer ${codec}`);
            return sdp;
        }
        const codecPayloadTypes = [];
        const codecPattern = new RegExp(
            `^a=rtpmap:(\\d+) ${codec}(\\/\\d+)+[\r]?$`,
        );
        for (const line of lines) {
            const codecMatcher = line.match(codecPattern);
            if (codecMatcher) {
                codecPayloadTypes.push(codecMatcher[1]);
            }
        }
        if (codecPayloadTypes.length === 0) {
            console.warn(`No payload types with name ${codec}`);
            return sdp;
        }
        const newMLine = movePayloadTypesToFront(
            codecPayloadTypes,
            lines[mLineIndex],
        );
        if (!newMLine) return sdp;
        console.log(
            `Change media description from: ${lines[mLineIndex]} to ${newMLine}`,
        );
        lines[mLineIndex] = newMLine;
        return lines.join("\r\n") + "\r\n";
    }

    /**
     * Returns the index of the m (Media) line inside the SDP, -1 if the line is not found
     * @param {string[]} sdpLines - String array containing the lines of the SDP
     * @returns {number}
     */
    function findMediaDescriptionLine(sdpLines) {
        for (let i = 0; i < sdpLines.length; i++)
            if (sdpLines[i].startsWith("m=video ")) return i;
        return -1;
    }

    /**
     * Function to order the payload numbers inside the SDP m (Media) line
     * @param {string[]} preferredPayloadTypes - String array containing the payload numbers of the choosen codec
     * @param {string} mLine - m (Media) line inside the SDP
     * @returns {string | null}
     */
    function movePayloadTypesToFront(preferredPayloadTypes, mLine) {
        const origLineParts = mLine
            .split(" ")
            .filter((part) => part.length > 0);
        if (origLineParts.length <= 3) {
            console.error(`Wrong SDP media description format: ${mLine}`);
            return null;
        }
        const header = origLineParts.slice(0, 3);
        const unpreferredPayloadTypes = origLineParts
            .slice(3)
            .filter((pt) => !preferredPayloadTypes.includes(pt));
        const newLineParts = [
            ...header,
            ...preferredPayloadTypes,
            ...unpreferredPayloadTypes,
        ];
        return newLineParts.join(" ");
    }

    function handleIncomingCandidate(message) {
        console.log("Candidate received from", message.sender);
        if (message.sender === "Camera") {
            peerConnectionCamera.addIceCandidate(
                new RTCIceCandidate({
                    sdpMLineIndex: message.label,
                    candidate: message.candidate,
                }),
            );
        }
        if (message.sender === "Smartphone") {
            peerConnectionSmartphone.addIceCandidate(
                new RTCIceCandidate({
                    sdpMLineIndex: message.label,
                    candidate: message.candidate,
                }),
            );
        }
    }

    async function handleIncomingOffer(message) {
        try {
            console.log("Offer received from the Camera");
            await peerConnectionCamera.setRemoteDescription(
                new RTCSessionDescription(message),
            );
            const sessionDescription =
                await peerConnectionCamera.createAnswer();
            sessionDescription.sdp = updateBandwidth(sessionDescription.sdp);
            sessionDescription.sdp = preferCodec(sessionDescription.sdp);
            await peerConnectionCamera.setLocalDescription(sessionDescription);
            const answer = {
                type: "answer",
                room: room,
                sender: "VR Headset",
                receiver: "Camera",
                sdp: sessionDescription.sdp,
            };
            socket.emit("message", answer);
        } catch (error) {
            console.error(
                "An error has occurred during the establishment of the connection!",
                error,
            );
        }
    }

    async function handleIncomingAnswer(message) {
        await peerConnectionSmartphone.setRemoteDescription(
            new RTCSessionDescription(message),
        );
    }

    async function downloadFile(response, fileName) {
        const blob = await response.blob();
        const urlBlob = window.URL.createObjectURL(blob);
        console.log("File URL:", urlBlob);
        const link = document.createElement("a");
        link.href = urlBlob;
        link.download = fileName; //url.split('/').pop();
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
    }

    /**
     * Function to manage the incoming messages from the server based on their `type` property
     */
    socket.on("message", async (message) => {
        if (message.receiver !== "VR Headset") return;

        console.log(`${message.type} received from ${message.sender}`);

        switch (message.type) {
            case "candidate":
                handleIncomingCandidate(message);
                break;
            case "offer":
                if (message.sender === "Camera")
                    await handleIncomingOffer(message);
                break;
            case "answer":
                if (message.sender === "Smartphone")
                    await handleIncomingAnswer(message);
                break;
            default:
                console.log("Message", message);
                break;
        }
    });
    socket.on("ready", () => {
        firstOK = true;
        console.log("Message READY received, room full");
    });
    socket.on("start call", async () => {
        console.log("Call initiated by the Smartphone");
        await createAudioTrack();
        createSmartphoneDataChannels();
        sendOfferToSmartphone();
    });
    socket.on("stop call", () => {
        console.log("Stop call message received");
        stopConnection();
    });
    socket.on("session data available", async (role) => {
        console.log("Session data received", role);
        const canRequestFiles = roles.messageReceived(role);
        if (canRequestFiles) {
            console.log("Both 'session data available' have arrived");
            const URL = CLIENT_URL.textContent;
            let response;

            const camera_filename = filenameID + "_camera.csv";
            response = await fetch(
                `${URL}/api/session-data/${camera_filename}`,
            );
            downloadFile(response, camera_filename);

            const smartphone_filename = filenameID + "_smartphone.csv";
            response = await fetch(
                `${URL}/${API_ENDPOINT.textContent}/session-data/${smartphone_filename}`,
            );
            downloadFile(response, smartphone_filename);

            const bandwidth_filename = filenameID + "_available_bandwidth.csv";
            response = await fetch(
                `${URL}/${API_ENDPOINT.textContent}/session-data/${bandwidth_filename}`,
            );
            downloadFile(response, bandwidth_filename);

            roles.resetValues();
        }
    });
    socket.on("username", (username) => {
        console.log(`Username ${username} received, sending the file name`);
        socket.emit("file name", { room: room, filenameID: filenameID });
    });
    socket.on("full", (message) => {
        console.log("room full");
    });
    socket.on("peer disconnection", function (peer) {
        console.log(`${peer} disconnected!`);

        if (peer === "smartphone") {
            for (const dataChannelID in smartphoneDataChannels) {
                if (smartphoneDataChannels[dataChannelID])
                    smartphoneDataChannels[dataChannelID].close();
                smartphoneDataChannels[dataChannelID] = null;
            }

            removeIncomingAudioTrack();
            peerConnectionSmartphone.close();
            peerConnectionSmartphone = new RTCPeerConnection(configuration);
        } else if (peer === "camera") {
            for (const dataChannelID in cameraDataChannels) {
                if (cameraDataChannels[dataChannelID])
                    cameraDataChannels[dataChannelID].close();
                cameraDataChannels[dataChannelID] = null;
            }

            removeIncomingVideoTrack();
            peerConnectionCamera.close();
            peerConnectionCamera = new RTCPeerConnection(configuration);
        }

        setPeerConnectionHandlers();
    });
    socket.on("connect_error", function (error) {
        console.log(`Socket connection Error: ${error}`);
    });
    socket.on("connect_timeout", function () {
        console.log("Socket connection Timeout");
    });
    socket.on("error", function (error) {
        console.log(`Socket error: ${error}`);
    });
    socket.on("reconnect_error", function (error) {
        console.log(`Socket reconnection Error: ${error}`);
    });
    socket.on("reconnect_failed", function () {
        console.log("Socket reconnection Failed");
    });
    socket.on("connect", function () {
        console.log("Socket connect to signaling server");
    });
}
