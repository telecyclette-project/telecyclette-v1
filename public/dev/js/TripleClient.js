window.onload = init;
function init() {
  //HTML elements
  const joinBtn = document.getElementById("joinBtn");
  const startBtn = document.getElementById("startBtn");
  const stopBtn = document.getElementById("stopBtn");
  const liveBtn = document.getElementById("liveBtn");
  const inputRoom = document.getElementById("roomName");
  const inputPeer = document.getElementById("peerName");
  const remoteVideo = document.querySelector("#remoteVideo");
  const clientSelection = document.getElementById("clientSelection");
  const CLIENT_URL = document.getElementById("URL");
  const CLIENT_PATH = document.getElementById("PATH");

  //Variables for the connection to the signaling server
  let room = "STANZA";
  let peerID = "Client di Test";
  const authToken = "TODO";
  const urlRemote = "TODO";
  const prodPath = "/telecyclette/socket.io/";
  const urlLocal = "localhost:3030";
  const devPath = "/socket.io/";

  let firstOK = false;
  let secondOK = false;

  //Variables of the streaming

  /**
   * @type {MediaStreamTrack} - Audio track
   */
  let audioTrack;
  /**
   * @type {MediaStreamTrack} - Video track
   */
  let videoTrack;
  /**
   * @type {RTCDataChannel} - Data channel used to send data from the Camera or the Smartphone accordingly
   */
  let dataChannel;
  let clientSelectionValue;
  let combinedStream = new MediaStream();
  let tracksCount = 0;
  let channelAvailable;

  //Signaling server connection functions

  //Connection to the signaling server
  const socket = io.connect(CLIENT_URL.textContent, {
    path: CLIENT_PATH.textContent,
    autoConnect: false,
    //reconnect: true,
    auth: {
      token: authToken,
    },
    query: {
      peerID: peerID,
    },
    transports: ["polling"],
  });

  //configuration of the WebRTC connection
  const configuration = {
    iceServers: [{ urls: "stun:stun.l.google.com:19302" }],
  };
  const peerConnection = new RTCPeerConnection(configuration);
  console.log("JS file requested in DEVELOPMENT version");
  console.log("Connection", peerConnection);

  //creation of the audio tracks
  async function createAudioTrack() {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      audioTrack = stream.getAudioTracks()[0];
      console.log(
        `The audio track is ${audioTrack.readyState} and ${audioTrack.muted ? "muted" : "unmuted"}`,
      );
      console.log(
        `The audio track is ${audioTrack.enabled ? "enabled" : "disabled"}`,
      );
      return audioTrack;
    } catch (error) {
      console.error("Error accessing microphone:", error);
      return null;
    }
  }
  //creation of the video track
  async function createVideoTrack() {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: true });
      videoTrack = stream.getVideoTracks()[0];
      console.log(
        `The video track is ${videoTrack.readyState} and ${videoTrack.muted ? "muted" : "unmuted"}`,
      );
      console.log(
        `The video track is ${videoTrack.enabled ? "enabled" : "disabled"}`,
      );
      return videoTrack;
    } catch (error) {
      console.error("Error accessing webcam:", error);
      return null;
    }
  }

  /**
   * Create the data channel for the communication between the peers
   * @param {RTCPeerConnection} peerConnection - Peer connection needed to create the data channel
   * @param {string} label - Name of the data channel
   * @param {RTCDataChannelInit} [dataChannelDict] - Object providing configuration options for the data channel
   */
  function createDataTrack(peerConnection, label, dataChannelDict) {
    dataChannel = peerConnection.createDataChannel(label, dataChannelDict);
    channelAvailable = false;
    dataChannel.onopen = onOpenHandler;
    dataChannel.onclose = onCloseHandler;
    dataChannel.onmessage = onMessageHandler;
  }

  //LISTENERS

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
   * @param {Ebent} ev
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

  //button to set the video source
  liveBtn.addEventListener("click", () => {
    if (!remoteVideo.srcObject) {
      console.log("Source already set");
      return;
    }
    console.log("Setting source");
    remoteVideo.play();
  });

  //button to stop the connection
  stopBtn.addEventListener("click", () => {
    if (socket.connected) {
      if (audioTrack.readyState === "live") audioTrack.stop();
      if (videoTrack.readyState === "live") videoTrack.stop();
      if (dataChannel.readyState === "open") dataChannel.close();
      if (tracksCount > 0) {
        combinedStream = new MediaStream(); //TODO controlla questa roba
        tracksCount = 0;
      }
      socket.disconnect();
      console.log("Client disconnected");
    }
    console.log("Client not connected yet");
  });

  function gatherNames() {
    const roomName = inputRoom.value;
    const peerName = inputPeer.value;
    if (roomName) {
      room = roomName;
      inputRoom.value = "";
    } else {
      room = "STANZA";
    }
    if (peerName) {
      peerID = peerName;
      inputPeer.value = "";
    } else {
      peerID = "Client di Test";
    }
    console.log("Elements:", roomName, peerName);
  }

  //button to join the room
  joinBtn.addEventListener("click", async () => {
    if (socket.connected) {
      console.log("Socket already connected");
      return;
    }
    //getting room and peer's name
    gatherNames();
    //connection between the tracks and the peerConnection
    let audioTrack, videoTrack;
    clientSelectionValue = clientSelection.value;
    if (clientSelectionValue === "Camera") {
      audioTrack = await createAudioTrack();
      videoTrack = await createVideoTrack();
      dataChannel = createDataTrack(peerConnection, "Camera channel");
    }
    if (clientSelectionValue === "Smartphone") {
      dataChannel = createDataTrack(peerConnection, "Smartphone channel");
    }
    if (audioTrack) {
      console.log("Audio track set");
      peerConnection.addTrack(audioTrack);
    } else console.error("No audio track available");
    if (videoTrack) {
      console.log("Video track set");
      peerConnection.addTrack(videoTrack);
    } else console.error("No video track available");
    if (dataChannel) {
      console.log("Data channel created");
    } else console.log("No data channel available");
    if (clientSelectionValue === "Camera") {
      //receives nothing
    }
    if (clientSelectionValue === "Smartphone") {
      peerConnection.addTransceiver("audio", { direction: "recvonly" });
      //peerConnection.addTransceiver("video", { direction: "recvonly" })
    }
    peerConnection.getSenders().forEach((sender) => {
      try {
        console.log(
          `The ${sender.track.kind} track is added to the peer connection`,
        );
      } catch (error) {
        console.error("No tracks added");
      }
    });
    /* 
        addTrack() method returns an RTCRtpSender which can be inserted into its respective transceiver. This is done
        by default from this method
        more at https://groups.google.com/g/discuss-webrtc/c/sEaLHP9yYlQ?pli=1
    
        const arrTrans = peerConnection.getTransceivers()
        arrTrans[0].sender = peerConnection.addTrack(track)
            */
    if (!socket.connected) {
      socket.io.opts.query.peerID = peerID;
      socket.connect();
      console.log("Client connected");
    }
    secondOK = true;
    socket.emit("create or join", room);
    peerConnection.getTransceivers().forEach((transceiver) => {
      console.log("Transceiver found:", transceiver);
    });
  });

  //button to start the connection
  startBtn.addEventListener("click", async () => {
    if (!firstOK || !secondOK || clientSelectionValue === "Smartphone") return;
    doCall("VR Headset");
  });

  // Assume pc is the RTCPeerConnection object and remoteStream is the MediaStream object
  //let div = document.getElementById("stats") // Get the HTML element to display the stats
  setInterval(() => {
    // Set a timer to run every second
    let statsVideoTrack = combinedStream.getVideoTracks()[0]; // Get the first video track
    if (!statsVideoTrack || !peerConnection) return;
    peerConnection.getStats(statsVideoTrack).then((stats) => {
      // Get the stats for the video track
      for (let report of stats.values()) {
        // Loop through the stats report
        if (report.type === "inbound-rtp") {
          // Find the inbound RTP report
          let width = report.frameWidth; // Get the width of the video frame
          let height = report.frameHeight; // Get the height of the video frame
          //sì
          console.log(
            `The resolution of the incoming video stream is ${width}x${height}`,
          ); // Update the HTML element with the stats
          let frameRate = report.framesPerSecond; // Get the frame rate of the video stream
          let bitRate = report.bitrate; // Get the bit rate of the video stream
          let quality = report.qualityLimitationReason; // Get the quality limitation reason of the video stream
          let codecId = report.codecId; // Get the codec ID of the video stream
          let codec = stats.get(codecId); // Get the codec object from the stats report
          let codecName = codec.mimeType; // Get the codec name from the codec object
          //sì
          console.log(
            `The frame rate of the incoming video stream is ${frameRate} FPS`,
          );
          //no
          console.log(
            `The bit rate of the incoming video stream is ${bitRate} bps`,
          );
          //no
          console.log(
            `The quality limitation reason of the incoming video stream is ${quality}`,
          );
          //video/H264
          console.log(`The codec of the incoming video stream is ${codecName}`);
        }
      }
    });
  }, 1000); // Run every 1000 milliseconds (1 second)

  //waiting for ICE message generation
  peerConnection.onicecandidate = function (event) {
    if (event.candidate) {
      console.log("Local ice candidates:", event);
      const iceMessage = {
        type: "candidate",
        room: room,
        sender: clientSelectionValue,
        receiver: "VR Headset",
        id: event.candidate.sdpMid,
        label: event.candidate.sdpMLineIndex,
        candidate: event.candidate.candidate,
      };
      socket.emit("message", iceMessage);
    } else {
      console.log("ICE candidates gathering completed");
    }
  };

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

  //tell whether the connection is ready or not
  peerConnection.onconnectionstatechange = function (event) {
    if (peerConnection.connectionState === "connected") {
      console.log("Connection established!");
    }
  };

  //listen for the streaming and add it to the vidoe source
  peerConnection.ontrack = function (event) {
    console.log("Track event", event);
    /* if (remoteVideo.srcObject) {
            console.log('Source already set')
            return
        } */
    let remoteStream;
    if (event.streams.length !== 0) {
      [remoteStream] = event.streams;
      remoteStream.getTracks().forEach((track) => {
        console.log(`Track ${track.kind} is ${track.readyState}`);
      });
      remoteVideo.srcObject = remoteStream;
      return;
    } else {
      // get the remote track
      const remoteTrack = event.track;
      console.log("Remote tracks", remoteTrack);
      // create a stream from the track
      remoteStream = new MediaStream([remoteTrack]);
      combinedStream.addTrack(remoteTrack);
      tracksCount++;
      console.log("Remote stream", remoteStream);
      // get the tracks from the stream
      remoteStream.getTracks().forEach((track) => {
        console.log(`Track ${track.kind} is ${track.readyState}`);
      });
    }
    //remoteVideo.srcObject = remoteStream
    if (tracksCount == 2) {
      remoteVideo.srcObject = combinedStream;
    }
  };

  /**
   * Function that manages the offer delivery to the right client
   * @param {string} receiverClient - Clint to send the offer
   */
  async function doCall(receiverClient) {
    const sessionDescription = await peerConnection.createOffer();
    console.log("Offer:", sessionDescription);
    await peerConnection.setLocalDescription(sessionDescription);
    console.log("Local description", peerConnection.localDescription);
    let offer;
    //se uso chrome ... non funziona
    const userAgent = navigator.userAgent;
    if (userAgent.indexOf("Chrome") !== -1) {
      console.log("Client is using Chrome.");
      offer = {
        type: "offer",
        room: room,
        receiver: receiverClient,
        sdp: sessionDescription.sdp,
      };
    } else {
      offer = {
        type: "offer",
        room: room,
        receiver: receiverClient,
        ...sessionDescription,
      };
    }
    console.log("Offer sent:", offer);
    socket.emit("message", offer);
  }

  socket.on("message", async (message) => {
    console.log("Message", message);
    if (message.type === "offer") {
      try {
        if (message.receiver !== clientSelectionValue) {
          console.log("Wrong offer. Returning!");
          return;
        }
        await peerConnection.setRemoteDescription(
          new RTCSessionDescription(message),
        );
        const sessionDescription = await peerConnection.createAnswer();
        console.log("Local answer:", sessionDescription);
        await peerConnection.setLocalDescription(sessionDescription);
        let answer;
        //se uso chrome ... non funziona
        const userAgent = navigator.userAgent;
        if (userAgent.indexOf("Chrome") !== -1) {
          console.log("Client is using Chrome.");
          answer = {
            type: "answer",
            room: room,
            receiver: message.receiver,
            sdp: sessionDescription.sdp,
          };
        } else {
          answer = {
            type: "answer",
            room: room,
            receiver: message.receiver,
            ...sessionDescription,
          };
        }
        console.log("Answer sent:", answer);
        socket.emit("message", answer);
      } catch (error) {
        console.log(
          "An error has occurred during the establishment of the connection!",
          error,
        );
      }
    } else if (message.type === "candidate") {
      if (message.candidate) {
        if (message.sender === "Camera" || message.sender === "Smartphone") {
          console.log("Wrong ice candidate Sender. Returning!");
          return;
        }
        if (message.receiver !== clientSelectionValue) {
          console.log("Candidate for the wrong client. Returning!");
          return;
        }
        console.log(
          "Remote ICE candidate",
          message,
          "from",
          message.sender,
          "to",
          message.receiver,
        );
        peerConnection.addIceCandidate(
          new RTCIceCandidate({
            sdpMLineIndex: message.label,
            candidate: message.candidate,
          }),
        );
      }
    } else if (message.type === "answer") {
      await peerConnection.setRemoteDescription(
        new RTCSessionDescription(message),
      );
      console.log("Remote description", peerConnection.remoteDescription);
    }
  });

  socket.on("created", (message) => {
    console.log("created", message);
  });
  //creazione e invio dell'offerta
  socket.on("join", (message) => {
    console.log("Message JOIN received");
  });
  socket.on("ready", () => {
    firstOK = true;
    console.log("Message READY received, room full");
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
