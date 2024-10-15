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
  const authToken = "TODO";

  //VARIABLES OF THE STREAMING

  /**
   * Audio track
   * @type {MediaStreamTrack}
   */
  let audioTrack;
  /**
   * Data channel used to exchange data with the VR Headset Client
   * @type {RTCDataChannel}
   */
  let dataChannel;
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
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      audioTrack = stream.getAudioTracks()[0];
      console.log(
        `The audio track is ${audioTrack.enabled ? "enabled" : "disabled"}, ${audioTrack.readyState} and ${audioTrack.muted ? "muted" : "unmuted"}`,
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
   * @param {Event} ev - Opening event
   */
  function onOpenHandler(ev) {
    channelAvailable = true;
    console.log("Data channnel opened", ev);
    function sendData() {
      if (dataChannel !== undefined && dataChannel.readyState === "open") {
        dataChannel.send(
          "Now it's " + Date.now().toString() + " by the Camera",
        );
        dataChannel.send(JSON.stringify({ message: "EOF" }));
      }
    }
    setTimeout(sendData, 2000);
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
   * @param {MessageEvent<any>} message
   */
  function onMessageHandler(message) {
    console.log("Message received:", message.data);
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
    console.log("Smartphone connection", peerConnection.getConfiguration());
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
        configuration.iceServers.push({ urls: "stun:stun.l.google.com:19302" });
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
        configuration.iceServers.push({ urls: "stun:stun.l.google.com:19302" });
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
    showPeerConnectionsConfig();
    await createAudioTrack();
    //listenToIncomingAudioVideoStreams()
    socket.connect();
    console.log("Client connected");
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
    if (audioTrack !== undefined && audioTrack.readyState === "live")
      audioTrack.stop();
    if (dataChannel !== undefined && dataChannel.readyState === "open")
      dataChannel.close();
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
    console.log("Local ice candidates:", event);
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
  /* peerConnection.ondatachannel = (ev) => {
          const channelLabel = ev.channel.label
          console.log('VR Headset Data channel received', channelLabel)
          if (channelLabel === 'smartphoneData') {
              dataChannel = ev.channel
              dataChannel.onopen = onOpenHandler
              dataChannel.onclose = onCloseHandler
              dataChannel.onmessage = onMessageHandler
          } else {
              console.log('Data channel discarded', channelLabel)
          }
      } */
  peerConnection.onicegatheringstatechange = function (state) {
    console.log("Ice gathering state", state);
  };
  peerConnection.onicecandidateerror = function (error) {
    console.log("Ice candidates error", error);
  };
  peerConnection.oniceconnectionstatechange = function (connectionState) {
    console.log("Ice connection state", connectionState);
  };
  peerConnection.onnegotiationneeded = function (negotiation) {
    console.log("Negotiation needed", negotiation);
  };
  peerConnection.onsignalingstatechange = function (signalingState) {
    console.log("Signaling state changed", signalingState);
  };
  peerConnection.onconnectionstatechange = function (event) {
    if (peerConnection.connectionState === "connected") {
      console.log("Connection established!");
    }
  };

  //SOCKET LISTENERS

  function handleIncomingCandidate(message) {
    console.log(
      "Remote ICE candidate from",
      message.sender,
      "to",
      message.receiver,
      ":",
      message,
    );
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
        sdp: sessionDescription.sdp,
      };
      console.log("Local answer:", answer);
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
        console.log("Message", message);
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
}
