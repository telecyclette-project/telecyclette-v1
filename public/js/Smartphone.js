window.onload = init;
function init() {
  //HTML elements
  const joinBtn = document.getElementById("joinBtn");
  const stopBtn = document.getElementById("stopBtn");
  const liveBtn = document.getElementById("liveBtn");
  const inputRoom = document.getElementById("roomName");
  const inputPeer = document.getElementById("peerName");
  const connConfig = document.getElementById("connConfig");
  const transportPolicyConfig = document.getElementById(
    "transportPolicyConfig",
  );
  const remoteVideo = document.querySelector("#remoteVideo");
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
  let peerID = "Smartphone";
  /**
   * Client role
   * @type {string}
   */
  const role = "smartphone";
  /**
   * Temporary authentication token to access the Web Client
   * @type {string}
   */
  const authToken = "<YOUR_TOKEN_HERE>";

  //VARIABLES OF THE STREAMING

  /**
   * Audio track
   * @type {MediaStreamTrack}
   */
  let audioTrack;
  /**
   * Data channel for the communication
   */
  const dataChannels = {
    cycling_speed: null,
  };
  /**
   * MediaStream object containing the incoming audio and video track,
   * used to set them as the source of the HTML video element
   * @type {MediaStream}
   *
   */
  let combinedStream = new MediaStream();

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
   * Peer connection between the Smartphone client and the VR Headset client
   * @type {RTCPeerConnection}
   */
  const peerConnection = new RTCPeerConnection(configuration);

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
        peerConnection.addTrack(audioTrack);
      } else console.error("No audio track available");
    } catch (error) {
      console.error("Error accessing microphone:", error);
      return null;
    }
  }

  function listenToIncomingAudioVideoStreams() {
    peerConnection.addTransceiver("audio", { direction: "recvonly" });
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

  function stopConnection() {
    console.log("Stopping connection");

    if (audioTrack !== undefined && audioTrack.readyState === "live")
      audioTrack.stop();

    for (const key in dataChannels) {
      const dataChannel = dataChannels[key];
      if (dataChannel && dataChannel.readyState === "open") dataChannel.close();
      dataChannels[key] = null;
    }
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
    await createAudioTrack();
    socket.connect();
    socket.emit("create or join", room);
  });

  /**
   * HTML button to set the source and see the incoming audio-video stream
   */
  liveBtn.addEventListener("click", () => {
    if (!remoteVideo.srcObject) return console.log("Source not available");
    console.log("Setting source");
    remoteVideo.play();
  });

  /**
   * HTML button to stop the communication
   */
  stopBtn.addEventListener("click", () => {
    if (!socket.connected) return console.log("Client not connected yet");
    combinedStream = new MediaStream(); //TODO controlla questa roba
    remoteVideo.srcObject = combinedStream;
    socket.emit("stop call", room);
    setTimeout(() => {
      socket.emit("session data available", room);
      socket.disconnect();
      console.log("Client disconnected");
    }, 1000);
  });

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
      sender: "Smartphone",
      receiver: "VR Headset",
      id: event.candidate.sdpMid,
      label: event.candidate.sdpMLineIndex,
      candidate: event.candidate.candidate,
    };
    socket.emit("message", iceMessage);
  };

  /**
   * Function to take the incoming track and add it to the `combinedStream`. When the correct number of tracks are gethered,
   * here two, the source of the HTML video element is set so that the tracks will be visible and audible.
   * @param {RTCTrackEvent} event - Event containing the incoming track (Can be both audi oand video track)
   * @returns {undefined}
   */
  peerConnection.ontrack = function (event) {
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
    if (combinedStream.getTracks().length === 1) {
      remoteVideo.srcObject = combinedStream;
    }
  };
  peerConnection.ondatachannel = (event) => {
    const dataChannel = event.channel;
    console.log(`Data channel ${dataChannel.label} created by the headset`);

    if (dataChannels[dataChannel.label] === undefined) {
      console.error(`Data channel ${dataChannel.label} not found`);
      return;
    }

    event.channel.onopen = (event) =>
      onDataChannelOpen(dataChannel.label, event);
    event.channel.onclose = (event) =>
      onDataChannelClose(dataChannel.label, event);
    event.channel.onmessage = (event) =>
      onDataChannelMessage(dataChannel.label, event);
    dataChannels[dataChannel.label] = dataChannel;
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

  async function handleIncomingOffer(message) {
    try {
      await peerConnection.setRemoteDescription(
        new RTCSessionDescription(message),
      );
      const sessionDescription = await peerConnection.createAnswer();
      await peerConnection.setLocalDescription(sessionDescription);
      const answer = {
        type: "answer",
        room: room,
        receiver: "VR Headset",
        sender: "Smartphone",
        sdp: sessionDescription.sdp,
      };
      socket.emit("message", answer);
    } catch (error) {
      console.log(
        "An error has occurred during the establishment of the connection!",
        error,
      );
    }
  }

  /**
   * Function to manage the incoming messages from the server based on their `type` property
   */
  socket.on("message", async (message) => {
    if (message.receiver !== "Smartphone") return;

    switch (message.type) {
      case "candidate":
        if (message.receiver !== "Smartphone") return;
        handleIncomingCandidate(message);
        break;
      case "offer":
        if (message.receiver !== "Smartphone") return;
        await handleIncomingOffer(message);
        break;
      default:
        break;
    }
  });
  socket.on("ready", () => {
    console.log("Message READY received, room full");
    console.log("Sending start call message");
    console.log("Sending username to VR Headset");
    socket.emit("start call", room);
    socket.emit("username", room, "TestUsername");
  });
  socket.on("file name", (fileName) => {
    console.log(`The file name received is ${fileName}`);
  });
  socket.on("sensors data received", () => {
    console.log("Sensors data received correctly");
  });
  socket.on("full", (message) => {
    console.log("full", message);
  });
  socket.on("peer disconnection", function (message) {
    console.log("Server says:", message);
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
  socket.on("stop call", function () {
    stopConnection();
  });
  socket.on("connect", function () {
    console.log("Socket connect to signaling server");
  });
}
