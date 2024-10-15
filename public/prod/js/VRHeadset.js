window.onload = init;
function init() {
  //HTML elements
  const joinBtn = document.getElementById("joinBtn");
  const stopBtn = document.getElementById("stopBtn");
  const liveBtn = document.getElementById("liveBtn");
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
  const CLIENT_URL = document.getElementById("URL");
  const CLIENT_PATH = document.getElementById("PATH");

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
  const authToken = "TODO";
  /**
   * Filename ID sent to the smartphone and camera clients
   * @type {string}
   */
  const filenameID = "test_filename_from_webvr";

  /**
   * First check needed to start the communication establishment
   * @type {boolean}
   */
  let firstOK = false;
  /**
   * Second check needed to start the communication establishment
   * @type {boolean}
   */
  let secondOK = false;

  //VARIABLES OF THE STREAMING

  /**
   * Audio track
   * @type {MediaStreamTrack}
   */
  let audioTrack;
  /**
   * Video track
   * @type {MediaStreamTrack}
   */
  let videoTrack;
  /**
   * Data channel used to exchange data with the Camera Client
   * @type {RTCDataChannel}
   */
  let remoteCameraChannel;
  /**
   * Data channel used to exchange data with the Smartphone Client
   * @type {RTCDataChannel}
   */
  let smartphoneDataChannel;
  /**
   * Object used to check if the data has been received
   */
  /* const sensorsDataReceived = {
        'cameraData': false,
        'smartphoneData': false,
        updateData: function(socket, label){
            this[label] = true
            if(this['cameraData'] && this['smartphoneData']){
                socket.emit('sensors data received', room)
                //stopDataChannels()
                peerConnectionCamera.close()
                peerConnectionSmartphone.close()
                peerConnectionCamera = null
                peerConnectionSmartphone = null
                peerConnectionCamera = new RTCPeerConnection(configuration)
                peerConnectionSmartphone = new RTCPeerConnection(configuration)
                setPeerConnectionHandlers()
                this['cameraData'] = false
                this['smartphoneData'] = false
            }
        },
        showInfo: function(){
            console.log('Messages from camera:', this['cameraData'])
            console.log('Messages from smartphone:', this['smartphoneData'])
        }
    } */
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
   * Variavble used to check when you can actually start using the data
   * channel (Unused for now and probably useless)
   * @type {boolean}
   */
  let channelAvailable = false;
  /**
   * Object used to record the incoming streaming
   * @type {MediaRecorder}
   */
  let mediaRecorder;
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

  //SIGNALING SERVER CONNECTION FUNCTIONS

  //CONNECTION TO THE SIGNALING SERVER

  /**
   * Socket used to communicate with the Signaling Server
   * @type {Socket}
   */
  const socket = io.connect(CLIENT_URL.textContent, {
    path: CLIENT_PATH.textContent,
    autoConnect: false,
    //reconnect: true,
    auth: {
      token: authToken,
    },
    query: {
      peerID: peerID,
      role: role,
    },
    transports: ["polling"],
  });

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
      ["video/red", "video/ulpfec", "video/rtx", "video/flexfec-03"].includes(
        codec.mimeType,
      )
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
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      audioTrack = stream.getAudioTracks()[0];
      console.log(
        `The audio track is ${audioTrack.enabled ? "enabled" : "disabled"}, ${audioTrack.readyState} and ${audioTrack.muted ? "muted" : "unmuted"}`,
      );
      if (audioTrack) {
        console.log("Audio track set");
        peerConnectionSmartphone.addTrack(audioTrack);
      } else console.error("No audio track available");
    } catch (error) {
      console.error("Error accessing microphone:", error);
    }
  }

  /**
   * Handles the opening of a data channel
   * @param {Event} ev - Opening event
   */
  function onOpenHandler(ev) {
    channelAvailable = true;
    console.log("Data channnel opened", ev);
  }

  /**
   * Handles the closing of a data channel
   * @param {Event} ev
   */
  function onCloseHandler(ev) {
    channelAvailable = false;
    console.log("Data channel closed", ev);
  }

  /**
   * Handles the incoming message
   * @this {RTCDataChannel}
   * @param {MessageEvent<any>} message
   */
  function onMessageHandler(message) {
    console.log("Message received:", message.data);
    try {
      const objMessage = JSON.parse(message.data);
      if (objMessage.message && objMessage.message === "EOF")
        sensorsDataReceived.updateData(socket, this.label);
    } catch (error) {}
  }

  /**
   * Create the data channel for the communication between the peers and set it's behaviour when opened, closed and when
   * a message is coming
   * @param {RTCPeerConnection} peerConnection - Peer connection needed to create the data channel
   * @param {string} label - Name of the data channel
   * @param {RTCDataChannelInit} [dataChannelDict] - Object providing configuration options for the data channel
   */
  function createDataTrack(peerConnection, label, dataChannelDict) {
    smartphoneDataChannel = peerConnection.createDataChannel(
      label,
      dataChannelDict,
    );
    channelAvailable = false;
    smartphoneDataChannel.onopen = onOpenHandler;
    smartphoneDataChannel.onclose = onCloseHandler;
    smartphoneDataChannel.onmessage = onMessageHandler;
    if (smartphoneDataChannel) {
      console.log("Data channel created");
    } else console.log("No data channel available");
  }

  /**
   * Function that manages the SDP offer delivery to the right client
   * @param {string} receiverClient - Clint to send the offer
   */
  async function doCall(receiverClient) {
    const sessionDescription = await peerConnectionSmartphone.createOffer();
    sessionDescription.sdp = updateBandwidth(sessionDescription.sdp);
    await peerConnectionSmartphone.setLocalDescription(sessionDescription);
    console.log("Local offer:", peerConnectionSmartphone.localDescription);
    const offer = {
      type: "offer",
      room: room,
      receiver: receiverClient,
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

  function showPeerConnectionsConfig() {
    console.log("Camera connection", peerConnectionCamera.getConfiguration());
    console.log(
      "Smartphone connection",
      peerConnectionSmartphone.getConfiguration(),
    );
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
        //transportPolicyConfig.disabled = true
        //transportPolicyConfig.dispatchEvent('change')
        configuration.iceServers.push({ urls: "stun:stun.l.google.com:19302" });
        if (this.value === "STUN") break;
      case "TURN":
        //transportPolicyConfig.disabled = false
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
        configuration.iceServers.push({ urls: "stun:stun.l.google.com:19302" });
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
    showPeerConnectionsConfig();
    socket.connect();
    console.log("Client connected");
    secondOK = true;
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

  /**
   * HTML button to set the source and see the incoming audio-video stream
   */
  liveBtn.addEventListener("click", () => {
    if (remoteVideo.srcObject.getTracks().length !== 2)
      return console.log(
        `Source not available. ${2 - remoteVideo.srcObject.getTracks().length} missing track(s)`,
      );
    console.log("Setting source");
    remoteVideo.play();
    interval = setInterval(async function () {
      const tempVideoTrack = combinedStream.getVideoTracks()[0];
      const settings = tempVideoTrack.getSettings();
      const statsReport = await peerConnectionCamera.getStats();
      const inboundStream = [...statsReport.values()].find(
        (stat) => stat.type === "inbound-rtp",
      );
      const bitrate = await computeBitrate(inboundStream);
      remoteVideoResLbl.textContent = `${settings.width} x ${settings.height}, ${Math.floor(settings.frameRate)}FPS - Incoming bitrate: ${Math.round(bitrate)}`;
    }, 1000);
  });

  function stopDataChannels() {
    if (
      remoteCameraChannel !== undefined &&
      remoteCameraChannel.readyState === "open"
    )
      remoteCameraChannel.close();
    if (
      smartphoneDataChannel !== undefined &&
      smartphoneDataChannel.readyState === "open"
    )
      smartphoneDataChannel.close();
  }

  function stopConnection() {
    if (audioTrack !== undefined && audioTrack.readyState === "live")
      audioTrack.stop();
    if (videoTrack !== undefined && videoTrack.readyState === "live")
      videoTrack.stop();
    combinedStream = new MediaStream(); //TODO controlla questa roba
    remoteVideo.srcObject = combinedStream;
    clearInterval(interval);
    remoteVideoResLbl.textContent = "Video resolution";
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
    console.log("Track event", event);
    if (event.streams.length !== 0) {
      console.log("New stream");
      const [remoteStream] = event.streams;
      remoteStream.getTracks().forEach((track) => {
        console.log(`Track ${track.kind} is ${track.readyState}`);
        combinedStream.addTrack(track);
      });
    } else {
      console.log("New track");
      const remoteTrack = event.track;
      console.log(`Track ${remoteTrack.kind} is ${remoteTrack.readyState}`);
      combinedStream.addTrack(remoteTrack);
    }
    //if the tracks gathered are two, they can be set
    if (combinedStream.getTracks().length === 2) {
      remoteVideo.srcObject = combinedStream;
      //const options = { mimeType: 'video/webm; codecs="vp9, opus"' }
      mediaRecorder = new MediaRecorder(combinedStream); //, options)
      mediaRecorderSetUp();
      //await synchronizeTime()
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
      console.log("Local ice candidates:", event);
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
     *
     * @param {Event} event
     */
    return function (event) {
      console.log(receiverClient, "connection state change");
      switch (peerConnectionCamera.connectionState) {
        case "new":
        case "connecting":
          console.log("Connecting...");
          break;
        case "connected":
          console.log("Connected");
          showStreamingVideo();
          break;
        case "disconnected":
          console.log("Disconnecting...");
          break;
        case "failed":
          console.log("Connection failed");
          break;
        case "closed":
          console.log("Connection closed");
          break;
        default:
          console.log(
            "Unknown connection state",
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
        `ICE Candidate Error from ${receiverClient}: ${event.errorText} (code: ${event.errorCode})`,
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
        `ICE Connection State Change from ${receiverClient}: ${this.iceConnectionState}`,
      );
    };
  }

  function onicegatheringstatechangeHandler(receiverClient) {
    /**
     * @type {Event}
     */
    return function (event) {
      console.log(
        `ICE Gathering State Change from ${receiverClient}: ${this.iceGatheringState}`,
      );
    };
  }

  function onnegotiationneededHandler(receiverClient) {
    /**
     * @type {Event}
     */
    return function (event) {
      console.log(`Negotiation needed from ${receiverClient}`);
    };
  }

  function onsignalingstatechangeHandler(receiverClient) {
    /**
     * @type {Event}
     */
    return function (event) {
      console.log(
        `Connection state from ${receiverClient}: ${this.connectionState}`,
      );
    };
  }

  function setPeerConnectionHandlers() {
    /* peerConnectionCamera.ondatachannel = (ev) => {
            const channelLabel = ev.channel.label
            console.log('Data channel received', channelLabel)
            if(channelLabel === 'cameraData'){
                remoteCameraChannel = ev.channel
                remoteCameraChannel.onopen = onOpenHandler
                remoteCameraChannel.onclose = onCloseHandler
                remoteCameraChannel.onmessage = onMessageHandler
            } else {
                console.log('Camera Data channel discarded', channelLabel)
            }
        } */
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
    statsReport.forEach((report) => {
      console.log("New report");
      console.table(report);
    });
    peerConnectionCamera.getTransceivers().forEach((transceiver) => {
      console.log("New transceiver");
      console.table(transceiver);
      const senderCapabilities = RTCRtpSender.getCapabilities("video");
      console.log("Sender's capabilities", senderCapabilities);
      const receiverCapabilities = RTCRtpReceiver.getCapabilities("video");
      console.log("Receiver's capabilities", receiverCapabilities);
    });
    peerConnectionCamera.getSenders().forEach((sender) => {
      console.log("New sender");
      const senderParams = sender.getParameters();
      console.table(senderParams);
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
    const origLineParts = mLine.split(" ").filter((part) => part.length > 0);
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
    console.log(
      "Remote ICE candidate from",
      message.sender,
      "to",
      message.receiver,
      ":",
      message,
    );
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
      await peerConnectionCamera.setRemoteDescription(
        new RTCSessionDescription(message),
      );
      const sessionDescription = await peerConnectionCamera.createAnswer();
      sessionDescription.sdp = updateBandwidth(sessionDescription.sdp);
      sessionDescription.sdp = preferCodec(sessionDescription.sdp);
      await peerConnectionCamera.setLocalDescription(sessionDescription);
      const answer = {
        type: "answer",
        room: room,
        receiver: "Camera",
        sdp: sessionDescription.sdp,
      };
      console.log("Local answer:", answer);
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
    console.log(
      "Remote description",
      peerConnectionSmartphone.remoteDescription,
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
    switch (message.type) {
      case "candidate":
        handleIncomingCandidate(message);
        break;
      case "offer":
        if (message.receiver !== "VR Headset") return;
        await handleIncomingOffer(message);
        break;
      case "answer":
        if (message.receiver !== "VR Headset") return;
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
    //creation of the data channel
    //createDataTrack(peerConnectionSmartphone, 'smartphoneData')
    doCall("Smartphone");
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
      //TODO API call to get both files
      const URL = CLIENT_URL.textContent;
      let response;

      const camera_filename = filenameID + "_camera.txt";
      response = await fetch(
        `${URL}/telecyclette/api/session-data/${camera_filename}`,
      );
      downloadFile(response, camera_filename);

      const smartphone_filename = filenameID + "_smartphone.txt";
      response = await fetch(
        `${URL}/telecyclette/api/session-data/${smartphone_filename}`,
      );
      downloadFile(response, smartphone_filename);

      roles.resetValues();
    }
  });
  socket.on("username", (username) => {
    console.log(`Username ${username} received, sending the file name`);
    socket.emit("file name", room, filenameID);
  });
  socket.on("full", (message) => {
    console.log("full", message);
  });
  socket.on("peer disconnection", function (message) {
    console.log(message, " disconnected!");
  });
  socket.on("connect_error", function (error) {
    console.log("Connection Error: ", error);
  });
  socket.on("connect_timeout", function () {
    console.log("Connection Timeout");
  });
  socket.on("error", function (error) {
    console.log("Error: ", error);
  });
  socket.on("reconnect_error", function (error) {
    console.log("Reconnection Error: ", error);
  });
  socket.on("reconnect_failed", function () {
    console.log("Reconnection Failed");
  });
}
