using System;
using System.Collections;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Text.RegularExpressions;
using System.Threading.Tasks;
using MathNet.Numerics.Statistics;
using Newtonsoft.Json;
using SocketIOClient;
using SocketIOClient.Newtonsoft.Json;
using TMPro;
using Unity.WebRTC;
using UnityEngine;
using UnityEngine.UI;
using RenderHeads.Media.AVProMovieCapture;
using UnityEngine.Networking;

namespace Telecylette.WebRTC
{
    /// <summary>
    /// Class <c>WebRTCModule</c> models a Unity component to fully function as a interface.
    /// </summary>
    public class WebRTCModule : MonoBehaviour
    {

        #region GENERAL COMMENTS

        /*
         * Hey... whoever is reading this piece of "text", welcome to this super long script full of redundancy:
         * Welcome!
         * I am the author of the script, aka Kiwi, who is trying to cover its real name using a pseudonym, or a stage name
         * Now I'm going to leave some messages for you interpreting how this piece of text works, so here I start:
         * Please bear in mind that this script contains two major parts to support a normal function:
         * 1) Unity's Socket.io interface by itisnajim on GitHub (https://github.com/itisnajim/SocketIOUnity)
         * 2) Unity's offcial WebRTC package (https://docs.unity3d.com/Packages/com.unity.webrtc@3.0/manual/index.html)
         * 
         * I shall explain what they are for soon, but before that, let's check the structure of WebRTC as the fundamental:
         * WebRTC does NOT require a constant server as normal video streaming technologies do (e.g. RTMP)
         * However, it does need a "hub" for information where two clients connect with each other
         * Also where they exchange something called "offer" and "answer"
         * To be more specific, one client reaches out first to the other, by sending something called "offer"
         * Fair enough, it doesn't know which client to go to - Hence comes the "hub"
         * The "hub" receives the offer, and re-distribute the piece of message to the registered clients
         * After receiving the "offer", the receiving client sends back its piece of information called "answer", to the "hub" of course
         * And the "hub" gives the answer back to the client who sent the "offer" earlier
         * Now mission complete to the "hub", because those two clients have known each other
         * And can talk to each other without the help of the "hub"
         * This process, to make it legit, is called "signaling", and the "hub" becomes "signaling server" accordingly
         * If we sort of picture WebRTC as two cute "lovers" with a matchmaker, then two clients become two "lovers"
         * And the signaling server becomes the "matchmaker"
         * 
         * Oki doki, now let's look back and talk about what those two techs are for:
         * 1) Socket.io Unity's interfave
         * It is exactly what the signaling server used in this project is built upon.
         * Since the server is built using Socket.io, it is only natural to fulfill the signaling process in Unity using its API
         * We have an old saying in China, "The donkey's lips are not the horse's mouth", don't make that mistake plz
         * In this script, you will find the Socket.io part in the region "SOCKET SIGNALING"
         * What's in it are most FIXED, so please don't change them without consulting Sergio's team, and be sure to test them thoroughly using Debug messages
         * Please refer to the code for the "cautions" when drafting the signaling part :)
         * 2) Unity' WebRTC package
         * Well, I mean, even if I don't write it down here, you would understand why it's required judging from the name of the package, no?
         * It is the core package to create the messages exchanged among clients, and to run everything after the connection is established
         * In simple, the package is the "love" or whatever to bind these two "lovers" together, so that they don't cheat, or at least not cheat very often
         * The usage of the package is very wide in the script
         * You can find its trace in the region "PEER CONNECTION", "MEDIA STREAM & TRACK", "xxx DATA CHANNEL", "BANDWIDTH CONTROL", "MICROPHONE", "CODEC" and "WEBRTC STATS"
         */

        #endregion

        #region MONOBEHAVIOUR

        private void Awake()
        {
            // ConfigureSocket();
        }

        private void Start()
        {
            InitDebug();
            InitMicrophone();
            InitCodec();
            InitSpeedMatch();
            
            // IMPORTANT: This line is what keeps WebRTC running
            StartCoroutine(Unity.WebRTC.WebRTC.Update());
        }

        private void Update()
        {
            UpdateDebug();
        }

        private void OnDestroy()
        {
            if (_socket != null)
                _socket.Dispose();
        }

        #endregion
        
        #region WEBRTC STREAM

        [Header("Connection Configuration")] 
        [SerializeField] private string roomName;
        [SerializeField] private string peerID;

        // First check needed to start the communication establishment
        private bool _haveOtherClientsJoined = false;
            
        // Second check needed to start the communication establishment
        private bool _hasThisClientJoined = false;

        public void JoinRoom()
        {
            if (_socket == null)
            {
                Debug.Log("Configuring a new socket");
                ConfigureSocket();
            }
            
            if (_socket.Connected)
            {
                Debug.Log("Socket already connected");
                return;
            }
            
            ConfigurePeerConnection();
            
            // creation of the audio track
            CreateAudioStreamTrack();
            
            // creation of the data channel with the Smartphone
            // smartphoneDataChannel = createDataTrack(peerConnectionSmartphone, 'Smartphone channel');
            // CreatePhoneDataChannel();
            CreateCadenceDataChannel();
            
            // setting of the channel with the Camera
            // ListenToCameraDataChannel();
            
            if (_audioStreamTrack != null)
            {
                Debug.Log("Audio track set");
                
                // adding the audio track to the peer connection
                _phonePeerConnection.AddTrack(_audioStreamTrack);
            }
            else
                Debug.LogWarning("No audio track available");
            
            Debug.Log(_phoneDataChannel != null ? "Data channel created" : "No data channel available");
            
            // add transceiver configuration
            RTCRtpTransceiverInit cameraTransceiverInit = new RTCRtpTransceiverInit
            {
                direction = RTCRtpTransceiverDirection.RecvOnly
            };
            
            RTCRtpTransceiverInit phoneTransceiverInit = new RTCRtpTransceiverInit
            {
                direction = RTCRtpTransceiverDirection.RecvOnly
                // direction = RTCRtpTransceiverDirection.SendRecv
            };
            
            // add transceiver to listen for the video track from the Camera
            _cameraPeerConnection.AddTransceiver(TrackKind.Video, cameraTransceiverInit);
            SetCodec(_cameraPeerConnection);
            
            // add transceiver to listen for the audio track from the Phone
            _phonePeerConnection.AddTransceiver(TrackKind.Audio, phoneTransceiverInit);
            
            if (!_socket.Connected)
            {
                // setting of the peer's ID inside the previously created socket
                // _socket.io.opts.query.peerID = peerID;
                
                // Connection activation.
                // It has to be activated here because it needs the socket object before setting the peer name
                // without actually starting the connection
                _socket.Connect();
            }
            
            // DEBUG USE - set to true automatically if isDebug is true
            _haveOtherClientsJoined = true;
            
            // second check setting
            _hasThisClientJoined = true;
            
            // tells the Server to create or join the room which name was gathered before
            // StartCoroutine(EmitCoroutine("create or join", roomName));
            // _socket.Emit("create or join", roomName);
        }

        public void StartStream()
        {
            // if (!_haveOtherClientsJoined || !_hasThisClientJoined)
            // {
            //     Debug.Log("Connection not established yet");
            //     return;
            // }
            //
            // Call(_phonePeerName);
            // CaptureAudioStart();
        }

        public void StopStream()
        {
            if (_socket == null || !_socket.Connected)
            {
                Debug.Log("Client not connected yet");
                return;
            }

            StopTracks();
            CloseDataChannels();
            ResetStreams();

            if (_socket != null && _socket.Connected)
            {
                _socket.Disconnect();
                Debug.Log("Client disconnected");
            }
        }
        
        private void Call(string receiverClientName)
        {
            StartCoroutine(CallCoroutine(receiverClientName));
        }

        private IEnumerator CallCoroutine(string receiverClientName)
        {
            // Create the offer
            RTCSessionDescriptionAsyncOperation createOfferOp = _phonePeerConnection.CreateOffer();
            yield return new WaitUntil(() => createOfferOp.IsDone);
            
            if (createOfferOp.IsError)
            {
                Debug.Log("An error has occurred during the establishment of the connection");
                yield break;
            }
            
            RTCSessionDescription sessionDescription = createOfferOp.Desc;
            // Debug.Log("Offer: " + 
            //           "type = " + sessionDescription.type + ", " +
            //           "sdp = " + sessionDescription.sdp);
            
            // Set the bandwidth
            sessionDescription.sdp = SetBandwidthInDesc(sessionDescription.sdp);
            Debug.Log("Offer after set bandwidth: " + sessionDescription);
            
            // Set the local description
            RTCSetSessionDescriptionAsyncOperation setLocalDescOp = 
                _phonePeerConnection.SetLocalDescription(ref sessionDescription);
            yield return new WaitUntil(() => setLocalDescOp.IsDone);
            
            if (setLocalDescOp.IsError)
            {
                Debug.Log("An error has occurred during the establishment of the connection");
                yield break;
            }
            
            Debug.Log("Local description: " + 
                      "type = " + _phonePeerConnection.LocalDescription.type + ", " +
                      "sdp = " + _phonePeerConnection.LocalDescription.sdp);
            
            Dictionary<string, object> offerMessageDict = new Dictionary<string, object>
            {
                {"type", "offer"},
                {"room", roomName}, 
                {"receiver", receiverClientName},
                {"sdp", sessionDescription.sdp}
            };
            
            string offer = JsonConvert.SerializeObject(offerMessageDict);
            
            Debug.Log("Offer sent: " + offer);
            // _socket.Emit("message", offer);
            _socket.EmitStringAsJSON("message", offer);

            // yield return StartCoroutine(EmitCoroutine("message", offer));
            
            // Task t = _socket.EmitAsync("message", offer);
            // yield return new WaitUntil(() => t.IsCompleted);
        }

        #endregion
        
        #region APP CONFIGURATION
        
        [Header("App Configuration")]
        [SerializeField] private bool useMic;
        [SerializeField] private AudioClip defaultClip;
        [SerializeField] private AudioSource sourceAudio;
        [SerializeField] private AudioSource receiveAudio;

        [SerializeField] private bool useSphere = false;
        [SerializeField] private RawImage receiveImage;
        [SerializeField] private Texture2D testTexture;
        [SerializeField] private Renderer receiveRenderer;
        
        // [SerializeField] private Camera cam;
        // [SerializeField] private RawImage sourceImage;
        // private Coroutine _coroutineConvertFrame;
        
        // private WebCamTexture _webCamTexture;
        // private Texture2D _webcamCopyTexture;

        protected virtual void CaptureAudioStart()
        {
            if (!useMic)
            {
                sourceAudio.clip = defaultClip;
                sourceAudio.loop = true;
                sourceAudio.Play();
                
                // _audioTrack = new AudioStreamTrack(sourceAudio);
                
                return;
            }
        
            // var deviceName = Microphone.devices.First();
            //
            // foreach (var device in Microphone.devices)
            // {
            //     Debug.Log("mic name:" + device);
            // }
            
            _curMicName ??= Microphone.devices.First();
            
            Microphone.GetDeviceCaps(_curMicName, out int minFreq, out int maxFreq);
            var micClip = Microphone.Start(_curMicName, true, 1, 48000);
        
            // set the latency to “0” samples before the audio starts to play.
            while (!(Microphone.GetPosition(_curMicName) > 0)) { }
        
            sourceAudio.clip = micClip;
            sourceAudio.loop = true;
            sourceAudio.Play();
            
            // _audioTrack = new AudioStreamTrack(sourceAudio);
        }

        protected virtual void OnAudioTrack(AudioStreamTrack audioTrack)
        {
            // Function parameter "audiotrack" is for incoming audio to be rendered
            // While "_audioTrack" is the audio track to be sent from this client
            
            Debug.Log("AudioTrack event!");
            
            // if (_audioStreamTrack == null)
            //     CaptureAudioStart();
            
            receiveAudio.SetTrack(audioTrack);
            receiveAudio.loop = true;
            receiveAudio.Play();
            
            // Call(_phonePeerName);
            // CaptureAudioStart();
            //     
            // StartSendingCadenceData();
        }

        protected virtual void OnVideoTrack(VideoStreamTrack videoTrack)
        {
            Debug.Log("VideoTrack event!");

            videoTrack.OnVideoReceived += tex =>
            {
                if (useSphere)
                    receiveRenderer.material.SetTexture("_BaseColor", tex);
                else
                    receiveImage.texture = tex;

                if (useRecording)
                    SetCapturedTexture(tex);
            };

            StartVideoStats();
            
            Call(_phonePeerName);
            CaptureAudioStart();
                
            // StartSendingCadenceData();
        }

        protected virtual void StopVideoTrack()
        {
            if (_videoStreamTrack != null && _videoStreamTrack.ReadyState == TrackState.Live)
            {
                _videoStreamTrack?.Stop();
                _videoStreamTrack?.Dispose();
            }
            
            if (useSphere)
                receiveRenderer.material.SetTexture("_BaseColor", null);
            else
                receiveImage.texture = null;
        }
        
        protected virtual void StopAudioTrack()
        {
            if (_audioStreamTrack != null && _audioStreamTrack.ReadyState == TrackState.Live)
            {
                _audioStreamTrack?.Stop();
                _audioStreamTrack?.Dispose();
            }

            if (sourceAudio != null)
            {
                sourceAudio.Stop();
                sourceAudio.clip = null;
            }

            if (receiveAudio != null)
            {
                receiveAudio.Stop();
                sourceAudio.clip = null;
            }
        }

        #endregion

        #region SOCKET SIGNALING

        [Header("Socket.io Configuration")] 
        [SerializeField] private string serverUrl;
        [SerializeField] private string path;
        [SerializeField] private string authToken;
        [SerializeField] private SocketIOClient.Transport.TransportProtocol transportProtocol;
        [SerializeField] private int reconnectionAttempts = 10;
        [SerializeField] private int reconnectionDelay = 1000;
            
        private SocketIOUnity _socket;
        
        private bool _isCamDataAvailable = false;
        private bool _isPhoneDataAvailable = false;

        // Refer to https://github.com/doghappy/socket.io-client-csharp for the documentation
        // Can be configured in inspector, but plz consult Sergio's team first before any changes are made
        private void ConfigureSocket()
        {
            Uri serverUri = new Uri(serverUrl);
            
            _socket = new SocketIOUnity(serverUri, new SocketIOOptions
            {
                Path = path,
                Auth = new Dictionary<string, string>
                {
                    { "token", $"{authToken}" }
                },
                Query = new Dictionary<string, string>
                {
                    { "peerID", $"{peerID}" },
                    { "role", "headset" }
                },
                Transport = transportProtocol,
                ReconnectionAttempts = reconnectionAttempts,
                ReconnectionDelay = reconnectionDelay,
                EIO = 4,
                // PLEASE KEEP THIS STUPID BOOL TO FALSE, THE ONLY WAY TO MAKE THINGS WORK :)
                AutoUpgrade = false
            });

            // use Newtonsoft.Json to support serialization of Il code RTCIceCandidateInit
            _socket.JsonSerializer = new NewtonsoftJsonSerializer();
            
            // Use OnUnityThread() (instead of On()) or UnityThread.executeInUpdate()to execute Unity's function
            _socket.OnConnected += (sender, args) => 
            {
                UnityThread.executeInUpdate(() => 
                {
                    Debug.Log("Connected to the server");
                    
                    // emit the room joining after the connection is established
                    _socket.Emit("create or join", roomName);
                });
            };
            
            _socket.OnReconnectFailed += (sender, args) => 
            {
                UnityThread.executeInUpdate(() => 
                {
                    Debug.LogWarning("Reconnection failed");
                });
            };
            
            _socket.OnReconnected += (sender, args) => 
            {
                UnityThread.executeInUpdate(() => 
                {
                    Debug.Log("Reconnected to the server");
                });
            };
            
            _socket.OnReconnectError += (sender, args) => 
            {
                UnityThread.executeInUpdate(() => 
                {
                    Debug.LogError("Reconnection error: " + args);
                    // Debug.LogError(args.InnerException);
                });
            };

            // register socket events
            _socket.OnUnityThread("message", (rawResponse) =>
            {
                Debug.Log("Message: " + rawResponse);

                StartCoroutine(HandleMessageCoroutine(rawResponse));
            });
            
            // _socket.On("ready", (response) =>
            // {
            //     UnityThread.executeInUpdate(() => 
            //     {
            //         _firstOK = true;
            //         Debug.Log("Message READY received, room full");
            //     });
            // });
            
            // _socket.OnUnityThread("created", (response) =>
            // {
            //     Debug.Log("Room created: " + response);
            // });
            
            _socket.OnUnityThread("join", (response) =>
            {
                Debug.Log("Room joined: " + response);
            });
                
            _socket.OnUnityThread("ready", (response) =>
            {
                _haveOtherClientsJoined = true;
                Debug.Log("Message READY received, room full");
            });
            
            _socket.OnUnityThread("full", (response) =>
            {
                Debug.Log("full: " + response);
            });
            
            _socket.OnUnityThread("peer disconnection", (response) =>
            {
                Debug.Log("Server says: " + response);
            });
            
            _socket.OnUnityThread("connect_error", (response) =>
            {
                Debug.Log("Connection Error: " + response);
            });
            
            _socket.OnUnityThread("connect_timeout", (response) =>
            {
                Debug.Log("Connection Timeout");
            });
            
            _socket.OnUnityThread("error", (response) =>
            {
                Debug.Log("Error: " + response);
            });
            
            _socket.OnUnityThread("reconnect_error", (response) =>
            {
                Debug.Log("Reconnection Error: " + response);
            });
            
            _socket.OnUnityThread("reconnect_failed", (response) =>
            {
                Debug.Log("Reconnection Failed");
            });
            
            _socket.OnUnityThread("session data available", (response) =>
            {
                Debug.Log(response.GetValue<string>() + " session data available");
            
                _isCamDataAvailable = 
                    _isCamDataAvailable || response.GetValue<string>() == "camera";
                _isPhoneDataAvailable = 
                    _isPhoneDataAvailable || response.GetValue<string>() == "smartphone";
                
                if (!(_isCamDataAvailable && _isPhoneDataAvailable)) 
                    return;
                
                Debug.Log("Both 'session data available' have arrived");
                
                // string url = serverUrl;
                // HttpClient client = new HttpClient();
            
                // // HttpResponseMessage responseMessage = await client.GetAsync($"{url}/telecyclette/api/session-data/cam.txt");
                // StartCoroutine(DownloadFile($"{serverUrl}{sessionDataPath}", camFilename, downloadPath));
                //
                // // responseMessage = await client.GetAsync($"{url}/telecyclette/api/session-data/smart.txt");
                // StartCoroutine(DownloadFile($"{serverUrl}{sessionDataPath}", phoneFilename, downloadPath));
                
                StartCoroutine(
                    DownloadFile(serverUrl + sessionDataPath, filenameID, downloadFolder));
                
                _isCamDataAvailable =_isPhoneDataAvailable = false;
            });

            _socket.OnUnityThread("username", (response) =>
            {
                Debug.Log("Username " + response.GetValue<string>() + " received, sending the file name");
                
                _socket.Emit("file name", data: (roomName, filenameID));
            });
            
            _socket.OnUnityThread("file name", response =>
            {
                Debug.Log("filename = " + response.GetValue<string>());
            });
        }

        // Core function handling the messages from Socket.io server
        // Most operations are async operations, which means the program will carry on being executed no matter the operation is yet done or not
        // But they are async not through await keyword, but through Unity's coroutine
        // By checking op.IsDone, we know if the sync op is done
        // If it is, then we move forward to the next operation
        private IEnumerator HandleMessageCoroutine(SocketIOResponse rawResponse)
        {
            Dictionary<string, object> response = rawResponse.GetValue<Dictionary<string, object>>();
                
            // receiving an SDP offer
            if ((string)response["type"] == "offer")
            {
                //if the offer is not for the VR Headset client, then ignore it
                if ((string)response["receiver"] != "VR Headset")
                {
                    Debug.Log("Wrong offer. Returning!");
                    yield break;
                }
        
                // Set the remote description
                RTCSessionDescription description = new RTCSessionDescription
                {
                    type = RTCSdpType.Offer,
                    sdp = (string)response["sdp"]
                };
                
                RTCSetSessionDescriptionAsyncOperation SetRemoteDecsOp = 
                    _cameraPeerConnection.SetRemoteDescription(ref description);
                yield return new WaitUntil(() => SetRemoteDecsOp.IsDone);
                
                if (SetRemoteDecsOp.IsError)
                {
                    Debug.Log("An error has occurred during the establishment of the connection");
                    yield break;
                }
                
                // Create answer
                RTCSessionDescriptionAsyncOperation createAnswerOp = _cameraPeerConnection.CreateAnswer();
                yield return new WaitUntil(() => createAnswerOp.IsDone);
                
                if (createAnswerOp.IsError)
                {
                    Debug.Log("An error has occurred during the establishment of the connection");
                    yield break;
                }
                
                // Set the local description
                RTCSessionDescription sessionDescription = createAnswerOp.Desc;
                // Debug.Log("Local answer: " + sessionDescription);
                
                // Set the bandwidth
                sessionDescription.sdp = SetBandwidthInDesc(sessionDescription.sdp);
                Debug.Log("Local answer after set bandwidth: " + sessionDescription);
                
                RTCSetSessionDescriptionAsyncOperation setLocalDescOp = 
                    _cameraPeerConnection.SetLocalDescription(ref sessionDescription);
                yield return new WaitUntil(() => setLocalDescOp.IsDone);
                
                if (setLocalDescOp.IsError)
                {
                    Debug.Log("An error has occurred during the establishment of the connection");
                    yield break;
                }
                
                // Send the answer
                Dictionary<string, object> answerMessageDict = new Dictionary<string, object>
                {
                    {"type", "answer"},
                    {"room", roomName},
                    {"receiver", _cameraPeerName},
                    {"sdp", sessionDescription.sdp}
                };
    
                string answer = JsonConvert.SerializeObject(answerMessageDict);
    
                Debug.Log("Answer sent: " + answer);
                _socket.EmitStringAsJSON("message", answer);
            }
            else if ((string)response["type"] == "candidate")
            {
                // receiving an ICE candidate
                if ((string)response["candidate"] == null) 
                    yield break;
                
                Debug.Log("Remote ICE candidate: " + response + 
                          " from " + response["sender"] + 
                          " to " + response["receiver"]);
                    
                // checking the sender
                if ((string)response["sender"] == _cameraPeerName)
                {
                    RTCIceCandidateInit candidateInit = new RTCIceCandidateInit
                    {
                        candidate = (string)response["candidate"],
                        // sdpMid = (string)response["id"],
                        sdpMLineIndex = Convert.ToInt32(response["label"])
                    }; 

                    _cameraPeerConnection.AddIceCandidate(new RTCIceCandidate(candidateInit));
                }
        
                if ((string)response["sender"] == _phonePeerName)
                {
                    // Debug.Log("Phone peer, candidate = " + response["candidate"]);
                    // Debug.Log("Phone peer, label = " + response["label"]);

                    RTCIceCandidateInit candidateInit = new RTCIceCandidateInit
                    {
                        candidate = (string)response["candidate"],
                        // sdpMid = (string)response["id"],
                        sdpMLineIndex = Convert.ToInt32(response["label"])
                    };
                    
                    _phonePeerConnection.AddIceCandidate(new RTCIceCandidate(candidateInit));
                }
            }
            else if ((string)response["type"] == "answer")
            {
                // receiving an SDP answer
                if ((string)response["receiver"] != "VR Headset")
                {
                    Debug.Log("Wrong answer. Returning!");
                    yield break;
                }

                
                RTCSessionDescription desc = new RTCSessionDescription
                {
                    type = RTCSdpType.Answer,
                    sdp = (string)response["sdp"]
                };
                
                RTCSetSessionDescriptionAsyncOperation setRemoteDescOp =
                    _phonePeerConnection.SetRemoteDescription(ref desc);
                yield return new WaitUntil(() => setRemoteDescOp.IsDone);
                
                Debug.Log("Remote description: " + _phonePeerConnection.RemoteDescription);
            }
        }
        
        #endregion

        #region PEER CONNECTION
        
        [Header("Peer Connection")]
        [SerializeField] private List<IceServer> iceServers = new List<IceServer>();

        private RTCPeerConnection _phonePeerConnection;
        private RTCPeerConnection _cameraPeerConnection;
        
        private string _phonePeerName = "Smartphone";
        private string _cameraPeerName = "Camera"; 

        private void ConfigurePeerConnection()
        {
            RTCIceServer[] servers = default;
            
            // server.urls = new[]
            // {
            //     "stun:stun.l.google.com:19302",
            //     "stun:stun1.l.google.com:19302",
            //     "stun:stun2.l.google.com:19302",
            //     "stun:stun3.l.google.com:19302",
            //     "stun:stun4.l.google.com:19302"
            // };

            // IceServer.builder("turn:turn.ewlab.di.unimi.it:3478").setUsername("test").setPassword("test123").createIceServer())
            
            // Add servers
            servers = iceServers.Select(iceServer => new RTCIceServer()
            {
                urls = new[] { iceServer.Url },
                username = iceServer.Username,
                credential = iceServer.Credential
            }).ToArray();

            RTCConfiguration config = new RTCConfiguration
            {
                iceServers = servers
            };

            // init peer connections
            // Phone peer
            _phonePeerConnection = new RTCPeerConnection(ref config);
            _phonePeerConnection.OnIceConnectionChange += state => OnIceConnectionChange(_phonePeerConnection, state);
            _phonePeerConnection.OnIceCandidate += candidate => OnIceCandidate(candidate, _phonePeerName);
            _phonePeerConnection.OnTrack += OnTrack;

            // Camera peer
            _cameraPeerConnection = new RTCPeerConnection(ref config);
            _cameraPeerConnection.OnIceConnectionChange += state => OnIceConnectionChange(_cameraPeerConnection, state);
            _cameraPeerConnection.OnIceCandidate += candidate => OnIceCandidate(candidate, _cameraPeerName);
            _cameraPeerConnection.OnTrack += OnTrack;
        }
        
        // PeerConnection callbacks
        private void OnIceCandidate(RTCIceCandidate candidate, string receiver)
        {
            if (candidate.Candidate == null)
            {
                Debug.Log("ICE candidates gathering completed");
                return;
            }
            
            Dictionary<string, object> iceMessageDict = new Dictionary<string, object>
            {
                {"type", "candidate"},
                {"room", roomName},
                {"sender", "VR Headset"},
                {"receiver", receiver},
                {"id", candidate.SdpMid},
                {"label", candidate.SdpMLineIndex},
                {"candidate", candidate.Candidate}
            };

            string iceMessage = JsonConvert.SerializeObject(iceMessageDict);
            
            _socket.EmitStringAsJSON("message", iceMessage);
        }

        // OnTrack() is the function to set the video and audio connect up
        private void OnTrack(RTCTrackEvent trackEvent)
        {
            switch (trackEvent.Track)
            {
                case VideoStreamTrack videoTrack:
                {
                    OnVideoTrack(videoTrack);
                    break;
                }
                case AudioStreamTrack audioTrack:
                {
                    OnAudioTrack(audioTrack);
                    break;
                }
            }

            // List<MediaStream> remoteStreams;
            //     
            // if (trackEvent.Streams.Count() != 0)
            // {
            //     remoteStreams = trackEvent.Streams.ToList();
            //     
            //     foreach (MediaStreamTrack t in remoteStreams.First().GetTracks())
            //         Debug.Log("Track ${t.Kind} is ${t.ReadyState}");
            //     
            //     // TODO: add the stream to whatever the remoteVideo is
            //     // remoteVideo.srcObject = remoteStreams.First();
            // } 
            // else 
            // {
            //     /**
            //      * The actual method to follow is this => combinedStream.addTrack(remoteTrack)
            //      * Actually, the remoteStream object is never used to set anything else. I will check and update the code
            //      */
            //     
            //     // get the remote track
            //     MediaStreamTrack remoteTrack = trackEvent.Track;
            //     Debug.Log("Remote tracks: " + remoteTrack);
            //     
            //     // create a stream from the track
            //     MediaStream remoteStream = new MediaStream();
            //     remoteStream.AddTrack(remoteTrack);
            //
            //     _combinedStream.AddTrack(remoteTrack);
            //     _tracksCount++;
            //     Debug.Log("Remote stream: " + remoteStream);
            //     
            //     // get the tracks from the stream
            //     foreach (MediaStreamTrack t in remoteStream.GetTracks())
            //         Debug.Log("Track ${t.Kind} is ${t.ReadyState}");
            // }
            
            // TODO: add the stream to whatever the remoteVideo is
            // if the tracks gathered are two, they can be set
            // if (_tracksCount == 2)
            //     remoteVideo.srcObject = combinedStream;
        }
        
        private void OnIceConnectionChange(RTCPeerConnection pc, RTCIceConnectionState state)
        {
            switch (state)
            {
                case RTCIceConnectionState.New:
                    Debug.Log($"{pc.ToString()} IceConnectionState: New");
                    break;
                case RTCIceConnectionState.Checking:
                    Debug.Log($"{pc.ToString()} IceConnectionState: Checking");
                    break;
                case RTCIceConnectionState.Closed:
                    Debug.Log($"{pc.ToString()} IceConnectionState: Closed");
                    break;
                case RTCIceConnectionState.Completed:
                    Debug.Log($"{pc.ToString()} IceConnectionState: Completed");
                    break;
                case RTCIceConnectionState.Connected:
                    Debug.Log($"{pc.ToString()} IceConnectionState: Connected");
                    break;
                case RTCIceConnectionState.Disconnected:
                    Debug.Log($"{pc.ToString()} IceConnectionState: Disconnected");
                    break;
                case RTCIceConnectionState.Failed:
                    Debug.Log($"{pc.ToString()} IceConnectionState: Failed");
                    break;
                case RTCIceConnectionState.Max:
                    Debug.Log($"{pc.ToString()} IceConnectionState: Max");
                    break;
                default:
                    throw new ArgumentOutOfRangeException(nameof(state), state, null);
            }
        }

        #endregion

        #region MEDIA STREAM & TRACK

        // private MediaStream _combinedStream;
        private MediaStreamTrack _audioStreamTrack;
        private MediaStreamTrack _videoStreamTrack;
        
        private int _tracksCount = 0;
        
        private void CreateAudioStreamTrack() 
        {
            _audioStreamTrack = new AudioStreamTrack(sourceAudio);
        }

        private void StopTracks()
        {
            StopAudioTrack();
            StopVideoTrack();
        }
        
        private void ResetStreams()
        {
            if (_tracksCount <= 0) 
                return;
            
            // TODO: controlla questa roba - haha thank you for beautiful italian comments
            // _combinedStream = new MediaStream();
            _tracksCount = 0;
        }

        #endregion

        #region DATA CHANNEL
        
        // !!! WARNING !!!
        // Please note that DataChannels are abandoned - Don't put any new functions into data channels
        private bool _channelAvailable = false;
        
        private void CloseDataChannels()
        {
            if (_phoneDataChannel != null && _phoneDataChannel.ReadyState == RTCDataChannelState.Open)
                _phoneDataChannel.Close();
            
            if (_cameraDataChannel != null && _cameraDataChannel.ReadyState == RTCDataChannelState.Open)
                _cameraDataChannel.Close();

            if (_cadenceDataChannel != null && _cadenceDataChannel.ReadyState == RTCDataChannelState.Open)
            {
                // StopSendingCadenceData();
                _cadenceDataChannel.Close();
            }
        }

        private void OnOpenDataChannel()
        {
            _channelAvailable = true;
            Debug.Log("Data channel opened");
        }

        private void OnCloseDataChannel()
        {
            _channelAvailable = false;
            Debug.Log("Data channel closed");
        }

        private void OnMessageDataChannel(byte[] message)
        {
            Debug.Log("Message received: " + System.Text.Encoding.UTF8.GetString(message));
        }

        #endregion

        #region CAMERA DATA CHANNEL
        
        // DEPRECATED: this data channel is not created on remote client anymore
        
        private RTCDataChannel _cameraDataChannel;
        private string _cameraDataChannelLabel = "Camera channel";
        
        private void ListenToCameraDataChannel()
        {
            // DO NOT create camera data channel locally, wait on remote peer
            // _cameraDataChannel = _cameraPeerConnection.CreateDataChannel(_cameraDataChannelLabel);
            _cameraPeerConnection.OnDataChannel = channel =>
            {
                if (channel.Label != _cameraDataChannelLabel)
                {
                    Debug.Log("Camera Data channel discarded, incoming label is " + channel.Label);
                    return;
                }
                
                _cameraDataChannel = channel;
                Debug.Log("Camera Data channel created");
                
                _cameraDataChannel.OnMessage = OnMessageDataChannel;
                _cameraDataChannel.OnOpen = OnOpenDataChannel;
                _cameraDataChannel.OnClose = OnCloseDataChannel;
                
                // start audio
                if (!_haveOtherClientsJoined || !_hasThisClientJoined)
                {
                    Debug.Log("Audio connection not established yet");
                    return;
                }
            
                // Call(_phonePeerName);
                // CaptureAudioStart();
                //
                // StartSendingCadenceData();
            };
        }

        #endregion

        #region AUDIO DATA CHANNEL
        
        // DEPRECATED: this data channel is not created on remote client anymore

        private RTCDataChannel _phoneDataChannel;
        private string _phoneDataChannelLabel = "Smartphone channel";

        private void CreatePhoneDataChannel()
        {
            _channelAvailable = false;
            
            _phoneDataChannel = _phonePeerConnection.CreateDataChannel(_phoneDataChannelLabel);
            
            _phoneDataChannel.OnMessage = OnMessageDataChannel;
            _phoneDataChannel.OnOpen = OnOpenDataChannel;
            _phoneDataChannel.OnClose = OnCloseDataChannel;
        }

        #endregion

        #region CADENCE DATA CHANNEL
        
        [Header("Cadence Data Channel")]
        [SerializeField] private float cadenceDataInterval = 0f;

        private RTCDataChannel _cadenceDataChannel;
        private string _cadenceDataChannelLabel = "Cadence channel";
        
        private void CreateCadenceDataChannel()
        {
            RTCDataChannelInit dataChannelInit = new RTCDataChannelInit
            {
                ordered = true,
                maxRetransmits = -1,
            };
            
            _cadenceDataChannel = _phonePeerConnection.CreateDataChannel(_cadenceDataChannelLabel, dataChannelInit);
            
            _cadenceDataChannel.OnMessage = OnMessageDataChannel;
            _cadenceDataChannel.OnOpen = OnOpenDataChannel;
            _cadenceDataChannel.OnClose = OnCloseDataChannel;
        }

        // public void StartSendingCadenceData()
        // {
        //     StartCoroutine(SendCadenceDataCoroutine());
        // }
        //
        // public void StopSendingCadenceData()
        // {
        //     StopCoroutine(SendCadenceDataCoroutine());
        // }
        //
        // private IEnumerator SendCadenceDataCoroutine()
        // {
        //     // TODO: Dummy data, replace it with real cadence data
        //     float data = 0.0f;
        //     
        //     while (_cadenceDataChannel != null && _cadenceDataChannel.ReadyState == RTCDataChannelState.Open)
        //     {
        //         _cadenceDataChannel.Send(data.ToString());
        //         
        //         yield return new WaitForSeconds(cadenceDataInterval);
        //     }
        // }

        #endregion

        #region RECORDING

        [Header("Recording")] 
        [SerializeField] private bool useRecording = false;
        [SerializeField] private CaptureFromTexture captureFromTexture;

        private void SetCapturedTexture(Texture tex)
        {
            if (captureFromTexture == null)
                return;
            
            captureFromTexture.SetSourceTexture(tex);
        }

        public void StartRecording()
        {
            if (!useRecording || captureFromTexture == null)
                return;
            
            captureFromTexture.StartCapture();
        }

        public void StopRecording()
        {
            if (!useRecording || captureFromTexture == null)
                return;
            
            captureFromTexture.StopCapture();
        }
        
        #endregion
        
        #region BANDWIDTH CONTROL

        [Header("Bandwidth Control")] 
        [SerializeField] private bool useBandwidthControl = false;
        
        // default value = 100Mb/s
        [Tooltip("In unit of Kb/s")] [SerializeField] private int bandwidth = 100000;
        //[SerializeField] private int framerate = 100;
        
        private string SetBandwidthInDesc(string sdp)
        {
            // Bandwidth is practically set by directly modifying the descriptions in offer and answer
            if (!useBandwidthControl)
                return sdp;
            
            const string modifier = "AS";
            string newSdp;
            
            // if (sdp.IndexOf("b=" + modifier + ":") == -1) 
            if (!sdp.Contains($"b={modifier}:"))
            {
                Debug.Log("Bandwidth update, failed to find given modifier");
                // insert b= after c= line.
                // console.log("Attributo b non trovato", )
                
                // newSdp = sdp.Replace(/c=IN (.*)\r\n/, "c=IN $1\r\nb=" + modifier + ":" + bandwidth + "\r\n")
                
                string pattern = @"c=IN (.*)\r\n";
                string replacement = $"c=IN $1\r\nb={modifier}:{bandwidth}\r\n";

                newSdp = Regex.Replace(sdp, pattern, replacement);
            } 
            else 
            {
                Debug.Log("Bandwidth update, found given modifier");
                // console.log("Attributo b sostituito")
                // newSdp = sdp.Replace(
                //     new RegExp("b=" + modifier + ":.*\r\n"),
                //     "b=" + modifier + ':' + bandwidth + "'\r\n"
                //     );
                
                string pattern = $@"b={Regex.Escape(modifier)}:.*\r\n";
                string replacement = $"b={modifier}:{bandwidth}\r\n";

                newSdp = Regex.Replace(sdp, pattern, replacement);
            }

            // Debug.Log("Modifica effettuata:" + newSdp == sdp);
            
            return newSdp;
        }
        
        #endregion

        #region MICROPHONE
        
        // Microphone is found by Unity's utility class Microphone
        [Header("Microphone Configuration")]
        [SerializeField] private TMP_Dropdown micDropdown;
        
        private string _curMicName;
        
        private void InitMicrophone()
        {
            if (!useMic)
                return;
            
            micDropdown.options.Clear();
            micDropdown.options.AddRange(Microphone.devices.Select(device => new TMP_Dropdown.OptionData { text = device }));
            micDropdown.interactable = true;
        }

        public void OnSwitchMic(int index)
        {
            if (index < 0 || index >= Microphone.devices.Length)
                return;

            _curMicName = Microphone.devices[index];
            
            Debug.Log("Mic switched to: " + _curMicName);
        }

        #endregion

        #region CODEC

        // Codec does not need to be changed manually as Unity's WebRTC function can automatically detect the Codec used by incoming streaming
        
        [Header("Codec Configuration")]
        [SerializeField] private bool useManualCodec = false;
        [SerializeField] private TMP_Dropdown codecDropdown;
        
        private readonly string[] excludeCodecMimeType = { "video/red", "video/ulpfec", "video/rtx" };
        private RTCRtpCodecCapability[] _availableCodecs;

        private void InitCodec()
        {
            var capabilities = RTCRtpSender.GetCapabilities(TrackKind.Video);
            _availableCodecs =
                capabilities.codecs.Where(codec => !excludeCodecMimeType.Contains(codec.mimeType)).ToArray();
            
            var list = _availableCodecs
                .Select(codec => new TMP_Dropdown.OptionData { text = codec.mimeType + " " + codec.sdpFmtpLine })
                .ToList();
            
            codecDropdown.options.Clear();
            codecDropdown.options.AddRange(list);
            codecDropdown.interactable = true;
        }

        private void SetCodec(RTCPeerConnection peer)
        {
            if (!useManualCodec)
                return;
            
            RTCRtpCodecCapability[] codecs = null;
            if (codecDropdown.value == 0)
            {
                codecs = RTCRtpSender.GetCapabilities(TrackKind.Video).codecs;
            }
            else
            {
                RTCRtpCodecCapability preferredCodec = _availableCodecs[codecDropdown.value - 1];
                codecs = new[] { preferredCodec };
            }
            
            RTCRtpTransceiver transceiver = peer.GetTransceivers().First();
            RTCErrorType error = transceiver.SetCodecPreferences(codecs);
            
            if (error != RTCErrorType.None)
                Debug.LogErrorFormat("RTCRtpTransceiver.SetCodecPreferences failed. {0}", error);
        }

        #endregion

        #region WEBRTC STATS
        
        // RTCInboundRTPStreamStats is the class that we are looking for in this session
        // It contains important information such as BitRate/ByteRate and codec

        [Header("WebRTC Stats")] 
        [SerializeField] private float statsUpdateInterval = 1.0f;
        [SerializeField] private TextMeshProUGUI actualCodecText;
        [SerializeField] private TextMeshProUGUI byteRateText;
        [SerializeField] private TextMeshProUGUI framerateText;
        [SerializeField] private TextMeshProUGUI jitterText;

        public Text TestUI;

        public float Bitrate { get; private set; }
        public float Framerate { get; private set; }
        public float Jitter { get; private set; }

        public void StartVideoStats()
        {
            StartCoroutine(DisplayPeerConnectionStatsCoroutine(_cameraPeerConnection));
        }
        
        public void StopVideoStats()
        {
            StopCoroutine(DisplayPeerConnectionStatsCoroutine(_cameraPeerConnection));
        }
        
        // public void StartAudioStats()
        // {
        //     StartCoroutine(DisplayPeerConnectionStatsCoroutine(_phonePeerConnection));
        // }
        //
        // public void StopAudioStats()
        // {
        //     StopCoroutine(DisplayPeerConnectionStatsCoroutine(_phonePeerConnection));
        // }

        // Display the peer connection stats.
        private IEnumerator DisplayPeerConnectionStatsCoroutine(RTCPeerConnection peerConnection)
        {
            ulong prevBytesReceived = 0;
            long prevTimeStamp = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
            
            while (true)
            {
                // interval control
                yield return new WaitForSeconds(statsUpdateInterval);
                
                if (peerConnection == null)
                    yield break;

                var op = peerConnection.GetStats();
                yield return op;
                if (op.IsError)
                {
                    Debug.LogErrorFormat("RTCPeerConnection.GetStats failed: {0}", op.Error);
                    yield break;
                }

                RTCStatsReport report = op.Value;

                // Outbound video stats
                // List<RTCOutboundRTPStreamStats> outBoundStatsList = report.Stats.Values.Where(
                //     stats => stats.Type == RTCStatsType.OutboundRtp).Cast<RTCOutboundRTPStreamStats>().ToList();
                //
                // if (!outBoundStatsList.Any())
                // {
                //     Debug.LogWarning($"{nameof(RTCStatsReport)} don't contain any {nameof(RTCOutboundRTPStreamStats)}");
                //     yield break;
                // }
                //
                // RTCOutboundRTPStreamStats outBoundStats = outBoundStatsList.FirstOrDefault(stats => stats.kind == "video");
                // if (outBoundStats == null)
                // {
                //     Debug.LogWarning($"{nameof(RTCOutboundRTPStreamStats)} with kind video is not included in {nameof(outBoundStatsList)}.");
                //     yield break;
                // }
                
                // Inbound video stats
                List<RTCInboundRTPStreamStats> inBoundStatsList = report.Stats.Values.Where(
                    stats => stats.Type == RTCStatsType.InboundRtp).Cast<RTCInboundRTPStreamStats>().ToList();

                if (!inBoundStatsList.Any())
                {
                    Debug.LogWarning($"{nameof(RTCStatsReport)} don't contain any {nameof(RTCInboundRTPStreamStats)}");
                    // yield break;
                    yield return null;
                    continue;
                }
                
                RTCInboundRTPStreamStats inBoundStats = inBoundStatsList.FirstOrDefault(stats => stats.kind == "video");
                if (inBoundStats == null)
                {
                    Debug.LogWarning($"{nameof(RTCInboundRTPStreamStats)} with kind video is not included in {nameof(inBoundStatsList)}.");
                    // yield break;
                    yield return null;
                    continue;
                }
                
                // List<RTCRemoteOutboundRtpStreamStats> outBoundStatsRemoteList = report.Stats.Values.Where(
                //     stats => stats.Type == RTCStatsType.RemoteOutboundRtp).Cast<RTCRemoteOutboundRtpStreamStats>().ToList();
                //
                // RTCRemoteOutboundRtpStreamStats outBoundStatsRemote = outBoundStatsRemoteList.FirstOrDefault(stats => stats.kind == "video");
                // if (outBoundStatsRemote == null)
                // {
                //     Debug.LogWarning($"{nameof(RTCRemoteOutboundRtpStreamStats)} with kind video is not included in {nameof(outBoundStatsRemoteList)}.");
                //     // yield break;
                //     yield return null;
                //     continue;
                // }
                
                // Calculate byte rate
                long curTimeStamp = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
                ulong curBytesReceived = inBoundStats.bytesReceived;
                Framerate = (float)inBoundStats.framesPerSecond;
                Jitter = (float)inBoundStats.jitter;
                
                // float byteRate = (curBytesReceived - prevBytesReceived) / (float)(curTimeStamp - prevTimeStamp);
                float byteRate = (curBytesReceived - prevBytesReceived) / statsUpdateInterval;
                Bitrate = (byteRate * 8f) / 1000000f;
                // float outboundByteRate = (float)(outBoundStatsRemote.bytesSent - prevOutboundBytes) / (curTimeStamp - prevTimeStamp);

                prevTimeStamp = curTimeStamp;
                prevBytesReceived = curBytesReceived;
                // prevOutboundBytes = outBoundStatsRemote.bytesSent;

                string codecId = inBoundStats.codecId;
                List<RTCCodecStats> codecStatsList = report.Stats.Values.Where(
                    stats => stats.Type == RTCStatsType.Codec).Cast<RTCCodecStats>().ToList();

                if (!codecStatsList.Any())
                {
                    Debug.LogWarning($"{nameof(RTCInboundRTPStreamStats)} don't contain any {nameof(RTCCodecStats)}");
                    // yield break;
                    yield return null;
                    continue;
                }

                RTCCodecStats codecStats =
                    codecStatsList.FirstOrDefault(stats => stats.Id == codecId);
                if (codecStats == null)
                {
                    Debug.LogWarning($"{nameof(RTCCodecStats)} with codecId {codecId} is not included in {nameof(codecStatsList)}.");
                    // yield break;
                    yield return null;
                    continue;
                }
                
                actualCodecText.text = string.Format("Using {0} {1}, payloadType={2}.",
                    codecStats.mimeType,
                    codecStats.sdpFmtpLine,
                    codecStats.payloadType
                );

                byteRateText.text = string.Format("Bitrate = {0} Mb/s", Bitrate);
                // outboundByteRateText.text = string.Format("Outbound byte Rate = {0} bytes/s", outboundByteRate);

                framerateText.text = string.Format("Framerate = {0} fps", Framerate);

                jitterText.text = string.Format("Jitter = {0} ms ", Jitter);

                TestUI.text = string.Format(
                    "Bitrate = {0} Mb/s\nFramerate = {1} fps\nJitter = {2} ms\nResolution = {3}",
                    Bitrate, Framerate, Jitter, 0f
                );
            }
        }

        #endregion

        #region SPEED MATCH

        [Header("Speed Match")] 
        [SerializeField] private bool useSpeedMatch = true;
        [SerializeField] private SpeedMatchMode speedMatchMode = SpeedMatchMode.Median;
        [SerializeField] private float speedMatchInterval = 5f;
        [SerializeField] private float lowestValidCadence = 5f;
        [SerializeField] [Range(0, 1f)] private float cadenceTolerance = 0.05f;
        
        private List<float> _cadenceBuffer = new List<float>();
        private float _prevCadence = 0f;
        
        private bool _wasCadenceValid = true;
        
        private void InitSpeedMatch()
        {
            if (!useSpeedMatch)
                return;
            
            RegisterSpeedMatchTime();
        }
        
        private void RegisterSpeedMatchTime()
        {
            UnityTimer.Timer.Register(
                speedMatchInterval, 
                OnCompleteSpeedMatch, 
                OnUpdateSpeedMatch, 
                useRealTime: true, 
                isLooped: true);
        }

        private void OnUpdateSpeedMatch(float elapsedTime)
        {
            if (elapsedTime > speedMatchInterval)
                return;
            
            // Debug.Log("Writing cadence data to buffer");
            
            // TODO: Feed actual data from cadence sensor
            _cadenceBuffer.Add(UnityEngine.Random.Range(0, 100f));
        }

        private void OnCompleteSpeedMatch()
        {
            Debug.Log("Calculating cadence data");
            float curCadence = speedMatchMode switch
            {
                SpeedMatchMode.Average => _cadenceBuffer.Average(),
                SpeedMatchMode.Median => _cadenceBuffer.Median(),
                _ => _cadenceBuffer.Median()
            };

            bool isCadenceValid = curCadence >= lowestValidCadence;
            bool isChangeAboveThreshold = Mathf.Abs(curCadence - _prevCadence) <= _prevCadence * cadenceTolerance;
            bool isIncreasing = curCadence > _prevCadence;

            Debug.Log("We are about to send a signal, or not xD");
            SendCadenceData(isCadenceValid, isChangeAboveThreshold, isIncreasing);

            _prevCadence = curCadence;
            _wasCadenceValid = isCadenceValid;
            _cadenceBuffer.Clear();
        }
        
        private void SendCadenceData(bool isCadenceValid, bool isChangeAboveThreshold, bool isIncreasing)
        {
            Debug.Log("_wasCadenceValid: " + _wasCadenceValid);
            Debug.Log("isCadenceValid: " + isCadenceValid);
            Debug.Log("isChangeAboveThreshold: " + isChangeAboveThreshold);
            Debug.Log("isIncreasing: " + isIncreasing);
            
            if (!_wasCadenceValid && isCadenceValid)
            {
                Debug.Log("Message sent: Restart");
                return;
            }
            
            if (_wasCadenceValid && !isCadenceValid)            
            {
                Debug.Log("Message sent: Stop");
                return;
            }
            
            if (isCadenceValid && isChangeAboveThreshold && isIncreasing)
            {
                Debug.Log("Message sent: SpeedUp");
                return;
            }
            
            if (isCadenceValid && isChangeAboveThreshold && !isIncreasing)
            {
                Debug.Log("Message sent: SlowDown");
                return;
            }
        }

        // private void SendCadenceData(bool isCadenceValid, bool isChangeAboveThreshold, bool isIncreasing)
        // {
        //     if (_cadenceDataChannel == null || _cadenceDataChannel.ReadyState != RTCDataChannelState.Open)
        //         return;
        //
        //     if (!_wasCadenceValid && isCadenceValid)
        //     {
        //         _cadenceDataChannel.Send("Restart");
        //         Debug.Log("Message sent: Restart");
        //         return;
        //     }
        //     
        //     if (_wasCadenceValid && !isCadenceValid)            
        //     {
        //         _cadenceDataChannel.Send("Stop");
        //         Debug.Log("Message sent: Stop");
        //         return;
        //     }
        //     
        //     if (isCadenceValid && isChangeAboveThreshold && isIncreasing)
        //     {
        //         _cadenceDataChannel.Send("SpeedUp");
        //         Debug.Log("Message sent: SpeedUp");
        //         return;
        //     }
        //     
        //     if (isCadenceValid && isChangeAboveThreshold && !isIncreasing)
        //     {
        //         _cadenceDataChannel.Send("SlowDown");
        //         Debug.Log("Message sent: SlowDown");
        //         return;
        //     }
        // }

        #endregion

        #region DOWNLOAD FILE

        [Header("Download File")] 
        public string filenameID;
        public string sessionDataPath = "/telecyclette/api/session-data/";
        public string cameraFilename = "camera.txt";
        public string phoneFilename = "smartphone.txt";
        
        public string downloadFolder = "Data";

        private IEnumerator DownloadFile(string path, string filename, string destFolder)
        {
            string destination = Path.Combine(
                Path.Combine(Application.dataPath, destFolder), 
                filename + "-" + DateTime.Now.ToString("yyyy-MM-dd-HH-mm-ss"));

            string fullUrlCam = Path.Combine(path, filenameID + "_" + cameraFilename);
            Debug.Log("Downloading from " + fullUrlCam);
            
            using (UnityWebRequest uwr = UnityWebRequest.Get(fullUrlCam))
            {
                uwr.downloadHandler = new DownloadHandlerFile(destination);
                yield return uwr.SendWebRequest();
        
                if (uwr.result != UnityWebRequest.Result.Success)
                    Debug.LogWarning($"Failed to download file {filename}: {uwr.error}");
                else
                    Debug.Log($"File successfully downloaded and saved to {destination}");
            }
            
            string fullUrlPhone = Path.Combine(path, filename + "_" + phoneFilename);
            Debug.Log("Downloading from " + fullUrlPhone);
            
            using (UnityWebRequest uwr = UnityWebRequest.Get(fullUrlPhone))
            {
                uwr.downloadHandler = new DownloadHandlerFile(destination);
                yield return uwr.SendWebRequest();
            
                if (uwr.result != UnityWebRequest.Result.Success)
                    Debug.LogWarning($"Failed to download file {filename}: {uwr.error}");
                else
                    Debug.Log($"File successfully downloaded and saved to {destination}");
            }
            
            // TEST ONLY
            string fullUrlTest = Path.Combine(path, "message.txt");
            Debug.Log("Downloading from " + fullUrlTest);
            
            using (UnityWebRequest uwr = UnityWebRequest.Get(fullUrlTest))
            {
                uwr.downloadHandler = new DownloadHandlerFile(destination);
                yield return uwr.SendWebRequest();
        
                if (uwr.result != UnityWebRequest.Result.Success)
                    Debug.LogWarning($"Failed to download file {filename}: {uwr.error}");
                else
                    Debug.Log($"File successfully downloaded and saved to {destination}");
            }
        }

        #endregion

        #region DEBUG
        
        [Header("Debug")]
        [SerializeField] private bool isDebug;
        [SerializeField] private TextMeshProUGUI socketConnectedText;

        private void InitDebug()
        {
            if (!isDebug) 
                return;
            
            receiveRenderer.material.SetTexture("_BaseColor", testTexture);
        }

        private void UpdateDebug()
        {
            if (!isDebug)
                return;
            
            // Debug.Log("Client connected: " + _socket.Connected);
            socketConnectedText.text = (_socket == null ? "Client not connected" : "Client connected: " + _socket.Connected);
        }

        #endregion

        #region LEGACY
        
        public void LiveStream()
        {
            // TODO: figure out remote video
            // if (!remoteVideo.srcObject)
            // {
            //     Debug.Log("Source already set");
            //     return;
            // }
            //
            // Debug.Log("Setting source");
            // remoteVideo.play();
            
            // CaptureAudioStart();
        }
        
        private IEnumerator EmitCoroutine(string eventName, string content)
        {
            Task t = _socket.EmitAsync(eventName, content);
            yield return new WaitUntil(() => t.IsCompleted);
        }
        
        #endregion
        
    }
    
    [Serializable]
    public struct IceServer
    {
        public string Url;
        public string Username;
        public string Credential;
    }

    public enum SpeedMatchMode
    {
        Average,
        Median
    }
}