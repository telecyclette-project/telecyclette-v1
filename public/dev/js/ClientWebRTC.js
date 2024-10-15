window.onload = init;
function init() {
  //HTML elements
  const startBtn = document.getElementById("startBtn");
  const stopBtn = document.getElementById("stopBtn");
  const liveBtn = document.getElementById("liveBtn");
  const inputRoom = document.getElementById("roomName");
  const inputPeer = document.getElementById("peerName");
  const remoteVideo = document.querySelector("#remoteVideo");
  const audioCheckbox = document.getElementById("audio");
  const videoCheckbox = document.getElementById("video");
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

  let isInitiator = false;
  let isChannelReady = false;
  let isStarted = false;

  //Variables of the streaming
  let audioTrack, videoTrack;
  let audioCheckboxValue, videoCheckboxValue;
  let combinedStream = new MediaStream();
  let tracksCount = 0;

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

  /*
      //possible states are: granted, denied and prompt
      navigator.permissions.query({name: 'microphone'})
          .then(function(permissionStatus) {
              console.log('Lo stato del permesso per il microfono è: ' + permissionStatus.state)
          })
      */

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

  //LISTENERS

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
      if (audioCheckboxValue) audioTrack.stop();
      if (videoCheckboxValue) videoTrack.stop();
      if (tracksCount > 0) {
        combinedStream = new MediaStream();
        tracksCount = 0;
      }
      socket.disconnect();
      console.log("Client disconnected");
    }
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

  //button to start the connection
  startBtn.addEventListener("click", async () => {
    if (socket.connected) return;
    //getting room and peer's name
    gatherNames();
    //webcam and mic access
    //connection between the tracks and the peerConnection
    let audioTrack, videoTrack;
    audioCheckboxValue = audioCheckbox.checked;
    videoCheckboxValue = videoCheckbox.checked;
    if (audioCheckboxValue) audioTrack = await createAudioTrack();
    if (videoCheckboxValue) videoTrack = await createVideoTrack();
    if (audioTrack) {
      console.log("Setting audio track");
      peerConnection.addTrack(audioTrack);
    } else console.error("No audio track available.");
    if (videoTrack) {
      console.log("Setting video track");
      peerConnection.addTrack(videoTrack);
    } else console.error("No video track available.");
    peerConnection.getSenders().forEach((sender) => {
      try {
        console.log(
          `The ${sender.track.kind} track is added to the peer connection`,
        );
      } catch (error) {
        console.error("No tracks added");
      }
    });
    // add a transceiver for video
    peerConnection.addTransceiver("video", { direction: "recvonly" });
    // add a transceiver for audio
    peerConnection.addTransceiver("audio", { direction: "recvonly" });
    if (!socket.connected) {
      socket.io.opts.query.peerID = peerID;
      socket.connect();
      console.log("Client connected");
    }
    console.log("Transceivers set");
    peerConnection.getTransceivers().forEach((transceiver) => {
      console.log("Transceiver", transceiver);
      /* console.log('', transceiver)
                  console.log('', transceiver)
                  console.log('', transceiver) */
    });
    socket.emit("create or join", room);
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

  socket.on("message", async (message) => {
    console.log("Message", message);
    if (message.type === "offer") {
      try {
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
            room: room,
            type: "answer",
            sdp: sessionDescription.sdp,
          };
        } else {
          answer = {
            room: room,
            type: "answer",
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
        console.log("Remote ICE candidate", message);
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
    isInitiator = true;
  });

  function maybeStart() {
    if (!isStarted && isChannelReady) {
      isStarted = true;
      if (isInitiator) doCall();
    }
  }

  async function doCall() {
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
        room: room,
        type: "offer",
        sdp: sessionDescription.sdp,
      };
    } else {
      offer = {
        room: room,
        type: "offer",
        ...sessionDescription,
      };
    }
    console.log("Offer sent:", offer);
    socket.emit("message", offer);
  }

  //creazione e invio dell'offerta
  socket.on("join", (message) => {
    isChannelReady = true;
    maybeStart();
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
