window.onload = init;
function init() {
  //HTML elements
  const joinBtn = document.getElementById("joinBtn");
  const stopBtn = document.getElementById("stopBtn");
  const inputRoom = document.getElementById("roomName");
  const inputPeer = document.getElementById("peerName");
  const connConfig = document.getElementById("connConfig");
  const transportPolicyConfig = document.getElementById(
    "transportPolicyConfig",
  );
  const videoCodec = document.getElementById("videoCodec");
  const CLIENT_URL = document.getElementById("CLIENT_URL");
  const SOCKET_ENDPOINT = document.getElementById("SOCKET_ENDPOINT");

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
  let peerID = "Camera";
  /**
   * Client role
   * @type {string}
   */
  const role = "camera";
  /**
   * Temporary authentication token to access the Web Client
   * @type {string}
   */
  const authToken = "<YOUR_TOKEN_HERE>";

  //VARIABLES OF THE STREAMING

  /**
   * Outgoing video track
   * @type {MediaStreamTrack}
   */
  let videoTrack;
  /**
   * Data channel for the communication
   */
  const dataChannels = {
    received_fps: null,
    received_bitrate: null,
  };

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
      //reconnect: true,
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
   * Peer connection between the Camera client and the VR Headset client
   * @type {RTCPeerConnection}
   */
  const peerConnection = new RTCPeerConnection(configuration);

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
   * Function that creates the video track and returns it
   * @returns {Promise<void>}
   */
  async function createVideoTrack() {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: {
          facingMode: "environment",
          width: {
            ideal: 3840,
          }, // Desired width for 4K
          height: {
            ideal: 2160,
          }, // Desired height for 4K
          frameRate: {
            ideal: 60,
            min: 24,
          }, // Desired frame rate
        },
      });
      videoTrack = stream.getVideoTracks()[0];
      console.log(
        `The video track is ${
          videoTrack.enabled ? "enabled" : "disabled"
        }, ${videoTrack.readyState} and ${
          videoTrack.muted ? "muted" : "unmuted"
        }`,
      );
      if (videoTrack) {
        console.log("Video track set");
        peerConnection.addTrack(videoTrack);
      } else console.error("No video track available");
    } catch (error) {
      console.error("Error accessing webcam:", error);
    }
  }

  /**
   * Handles the opening of a data channel
   * @param {string} dataChannelLabel
   */
  function onDataChannelOpen(dataChannelLabel) {
    console.log(`Data channel ${dataChannelLabel} opened`);
  }

  /**
   * Handles the closing of a data channel
   * @param {string} dataChannelLabel
   */
  function onDataChannelClose(dataChannelLabel) {
    console.log(`Data channel ${dataChannelLabel} closed`);
  }

  /**
   * Handles the incoming message
   * @param {string} dataChannelLabel
   * @param {MessageEvent<any>} message
   */
  function onDataChannelMessage(dataChannelLabel, message) {
    console.log(
      `Data channel ${dataChannelLabel} received message:`,
      message.data,
    );
  }

  /**
   * Create the data channels for the communication between the peers
   */
  function createDataChannels() {
    for (const key in dataChannels) {
      const dataChannel = peerConnection.createDataChannel(key);

      if (!dataChannel) {
        console.error(`Data channel ${key} not created`);
        return;
      }

      console.log(`Data channel ${key} created`);
      dataChannel.onopen = () => onDataChannelOpen(key);
      dataChannel.onclose = () => onDataChannelClose(key);
      dataChannel.onmessage = (event) => onDataChannelMessage(key, event);
      dataChannels[key] = dataChannel;
    }
  }

  /**
   * Function that manages the offer delivery to the right client
   * @param {string} receiverClient - Clint to send the offer
   */
  async function sendOfferToVR() {
    const sessionDescription = await peerConnection.createOffer();
    sessionDescription.sdp = updateBandwidth(sessionDescription.sdp);
    sessionDescription.sdp = preferCodec(sessionDescription.sdp);
    await peerConnection.setLocalDescription(sessionDescription);
    const offer = {
      type: "offer",
      room: room,
      receiver: "VR Headset",
      sender: "Camera",
      sdp: sessionDescription.sdp,
    };
    socket.emit("message", offer);
  }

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

  function showVideoTrackInfo() {
    const videoSender = videoTrack.getConstraints();
    console.log("Valori della traccia");
    peerConnection.getSenders().forEach((sender) => {
      if (!sender) return;
      const senderParams = sender.getParameters();
      console.log("Valori del sender prima della modifica");
      senderParams.encodings[0].networkPriority = "high";
      senderParams.encodings[0].priority = "high";
      senderParams.encodings[0].maxBitrate = 100000000;
      senderParams.encodings[0].maxFramerate = 60;
      senderParams.degradationPreference = "maintain-resolution";
      sender
        .setParameters(senderParams)
        .then(() => {
          const senderParams = sender.getParameters();
          console.log("Valori del sender dopo la modifica");
        })
        .catch((err) => {
          console.error(
            "Qualcosa è andato storto nel settaggio dei valori del Sender",
          );
        });
    });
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
    peerConnection.setConfiguration(configuration);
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
    peerConnection.setConfiguration(configuration);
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

  /**
   * HTML button to stop the communication
   */
  stopBtn.addEventListener("click", () => {
    if (!socket.connected) return console.log("Client not connected yet");
    stopConnection();
    socket.disconnect();
    console.log("Client disconnected");
  });

  function stopConnection() {
    console.log("Stopping connection");

    if (videoTrack !== undefined && videoTrack.readyState === "live")
      videoTrack.stop();

    for (const key in dataChannels) {
      const dataChannel = dataChannels[key];
      if (dataChannel && dataChannel.readyState === "open") dataChannel.close();
      dataChannels[key] = null;
    }
  }

  //PEER CONNECTIONS LISTENERS

  /**
   * Function to send the newly created ICE candidate to the correct peer, here the Camera; this is done by specifying the
   * Sender client and the Receiver client. This is needed to keep the ICE candidate of the different
   * {@link RTCPeerConnection} separated.
   * @param {RTCPeerConnectionIceEvent} event - Event containing the ICE candidate just generated
   */
  peerConnection.onicecandidate = function (event) {
    if (!event.candidate)
      return console.log("ICE candidates gathering completed");
    if (!event.candidate.candidate) return;
    const iceMessage = {
      type: "candidate",
      room: room,
      sender: "Camera",
      receiver: "VR Headset",
      id: event.candidate.sdpMid,
      label: event.candidate.sdpMLineIndex,
      candidate: event.candidate.candidate,
    };
    socket.emit("message", iceMessage);
  };
  peerConnection.onconnectionstatechange = function (event) {
    console.log("Connection state:", peerConnection.connectionState);
  };
  peerConnection.onicecandidateerror = function (event) {
    console.error(
      `ICE Candidate Error: ${event.errorText} (code: ${event.errorCode})`,
    );
    console.error(event);
  };
  peerConnection.oniceconnectionstatechange = function (connectionState) {
    console.log(`ICE Connection State Change: ${this.iceConnectionState}`);
  };
  peerConnection.onicegatheringstatechange = function (state) {
    console.log(`ICE Gathering State Change: ${this.iceGatheringState}`);
  };
  peerConnection.onnegotiationneeded = function (negotiation) {
    console.log("Negotiation needed");
  };
  peerConnection.onsignalingstatechange = function (signalingState) {
    console.log(`Connection state: ${this.connectionState}`);
  };

  //SOCKET LISTENERS

  function handleIncomingCandidate(message) {
    console.log(`Candidate received from ${message.sender}`);

    peerConnection.addIceCandidate(
      new RTCIceCandidate({
        sdpMLineIndex: message.label,
        candidate: message.candidate,
      }),
    );
  }

  async function handleIncomingAnswer(message) {
    console.log(`Answer received from ${message.sender}`);

    await peerConnection.setRemoteDescription(
      new RTCSessionDescription(message),
    );
  }

  /**
   * Function to manage the incoming messages from the server based on their `type` property
   */
  socket.on("message", async (message) => {
    if (message.receiver !== "Camera") return;

    switch (message.type) {
      case "candidate": {
        if (message.receiver !== "Camera") return;
        handleIncomingCandidate(message);
        break;
      }
      case "answer": {
        if (message.receiver !== "Camera") return;
        await handleIncomingAnswer(message);
        break;
      }
      default: {
        console.log("Message type not recognized");
        break;
      }
    }
  });
  socket.on("ready", () => {
    console.log("Message READY received, room full");
  });
  socket.on("start call", async () => {
    console.log("Call initiated by the Smartphone");
    await createVideoTrack();
    createDataChannels();
    showVideoTrackInfo();
    sendOfferToVR();
  });
  socket.on("stop call", () => {
    console.log("Stop call message received");
    stopConnection();
    socket.emit("session data available", room);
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
  socket.on("connect", function () {
    console.log("Socket connect to signaling server");
  });
}
