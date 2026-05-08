using Telecyclette;
using System;
using System.Collections;
using System.Collections.Generic;
using System.Globalization;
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
using UnityEngine.SceneManagement;

namespace Telecylette.WebRTC
{
    /// <summary>
    /// Class <c>WebRTCModule</c> models a Unity component to fully function as an interface.
    /// </summary>
    /// 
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
         * 2) Unity's official WebRTC package (https://docs.unity3d.com/Packages/com.unity.webrtc@3.0/manual/index.html)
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
         * 1) Socket.io Unity's interface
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

        private Action<SocketIOResponse> onPeerDisconnection;

        private void Start()
        {
            InitDebug();
            InitMicrophone();
            InitCodec();
            InitSpeedMatch();
            SetupGUIonStart();

            // IMPORTANT: This line is what keeps WebRTC running
            StartCoroutine(Unity.WebRTC.WebRTC.Update());
            ServerConnectionIndicator(0);
            PhoneConnectionIndicator(0);
            CamConnectionIndicator(0);
            MicConnectionIndicator(0);


        }

        private void Update()
        {
            UpdateDebug();

            if (Input.GetKeyDown(KeyCode.F12))
            {
                ResetCameraConnection();
                ResetPhoneConnection();
                ResetStreams();
                StartPhoneStreaming();
                StartCameraStreaming();
            }
            // amplitude = CalculateMicrophoneAmplitude();
            // volumeIndicator.fillAmount = amplitude;

            //Debug.Log("Microphone amplitude: "+ amplitude);
        }

        private void OnDestroy()
        {
            _socket?.Dispose();
        }

        #endregion
        
        #region WEBRTC STREAM

        [Header("Connection Configuration")]
        //[SerializeField] private string roomName;
        private string roomName;
        [SerializeField] private string peerID;

        // First check needed to start the communication establishment
        private bool _haveOtherClientsJoined = false;
            
        // Second check needed to start the communication establishment
        private bool _hasThisClientJoined = false;

        public void JoinRoom()
        {
            roomName = AppStart.CameraCode;

            if (_socket == null)
            {
                Debug.Log("Configuring a new socket");
                ConfigureSocket();
            }
            
            if (_socket!.Connected)
            {
                Debug.Log("Socket already connected");
                return;
            }
            
            ConfigurePeerConnection();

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
        
        private void StartPhoneStreaming()
        {
            // creation of the audio track
            CreateAudioStreamTrack();

            // creation of the data channel with the Smartphone
            CreateCadenceDataChannel();
            StartSendingCadenceData();

            if (_audioStreamTrack != null)
            {
                if (_phoneSender == null)
                {
                    Debug.Log("Audio track set");

                    // adding the audio track to the peer connection
                    _phoneSender = _phonePeerConnection.AddTrack(_audioStreamTrack);
                }
            }
            else
                Debug.LogWarning("No audio track available");

            if (_phoneTransceiver == null)
            {
                // add transceiver configuration
                RTCRtpTransceiverInit phoneTransceiverInit = new RTCRtpTransceiverInit
                {
                    direction = RTCRtpTransceiverDirection.SendRecv
                    // direction = RTCRtpTransceiverDirection.SendRecv
                };

                // add transceiver to listen for the audio track from the Phone
                _phonePeerConnection.AddTransceiver(TrackKind.Audio, phoneTransceiverInit);
            }
        }

        private void StartCameraStreaming()
        {
            if (_cameraTransceiver != null)
                return;

            // add transceiver configuration
            RTCRtpTransceiverInit cameraTransceiverInit = new RTCRtpTransceiverInit
            {
                direction = RTCRtpTransceiverDirection.RecvOnly
            };

            // add transceiver to listen for the video track from the Camera
            _cameraTransceiver = _cameraPeerConnection.AddTransceiver(TrackKind.Video, cameraTransceiverInit);
            SetCodec(_cameraPeerConnection);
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
            ResetCameraConnection();
            ResetPhoneConnection();
            ResetStreams();
            StopRecording();

            if (_socket is { Connected: true })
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
            if (_phonePeerConnection.SignalingState != RTCSignalingState.Stable)
                yield break;

            _phonePeerConnection.RestartIce();
            
            // Create the offer
            RTCSessionDescriptionAsyncOperation createOfferOp = _phonePeerConnection.CreateOffer();
            yield return new WaitUntil(() => createOfferOp.IsDone);
            
            if (createOfferOp.IsError)
            {
                Debug.LogWarning("An error has occurred during the establishment of the connection: " + createOfferOp.Error.message);
                yield break;
            }
            
            RTCSessionDescription sessionDescription = createOfferOp.Desc;
            // Debug.Log("Offer: " + 
            //           "type = " + sessionDescription.type + ", " +
            //           "sdp = " + sessionDescription.sdp);
            
            // Set the local description
            RTCSetSessionDescriptionAsyncOperation setLocalDescOp = 
                _phonePeerConnection.SetLocalDescription(ref sessionDescription);
            yield return new WaitUntil(() => setLocalDescOp.IsDone);
            
            if (setLocalDescOp.IsError)
            {
                Debug.LogWarning("An error has occurred during the establishment of the connection: " + setLocalDescOp.Error.message);
                yield break;
            }
            
            Debug.Log("Local description: " + 
                      "type = " + _phonePeerConnection.LocalDescription.type + ", " +
                      "sdp = " + _phonePeerConnection.LocalDescription.sdp);
            
            Dictionary<string, object> offerMessageDict = new Dictionary<string, object>
            {
                {"type", "offer"},
                {"room", roomName}, 
                {"sender", VR_PEER_NAME},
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
        [SerializeField] private AudioSource sourceAudioToWebRTC;
        [SerializeField] private AudioSource receiveAudio;

        [SerializeField] private bool useSphere = false;
        [SerializeField] private RawImage receiveImage;
        [SerializeField] private Texture2D testTexture;
        [SerializeField] private Renderer receiveRenderer;
        
        private static readonly int MainTex = Shader.PropertyToID("_MainTex");
        
        // [SerializeField] private Camera cam;
        // [SerializeField] private RawImage sourceImage;
        // private Coroutine _coroutineConvertFrame;
        
        // private WebCamTexture _webCamTexture;
        // private Texture2D _webcamCopyTexture;

        protected virtual void CaptureAudioStart()
        {
            //Echo configuration
            /*
            void PlayAudioSource(AudioSource source, AudioClip clip)
            {
                source.clip = clip;
                source.loop = true;
                source.Play();
            }

            if (!useMic)
            {
                PlayAudioSource(sourceAudio, defaultClip);
                PlayAudioSource(sourceAudioToWebRTC, defaultClip);

                return;
            }
        
            // var deviceName = Microphone.devices.First();
            //
            // foreach (var device in Microphone.devices)
            // {
            //     Debug.Log("mic name:" + device);
            // }
            
            _curMicName ??= Microphone.devices.First();
            
            Microphone.GetDeviceCaps(_curMicName, out _, out _);
            var micClip = Microphone.Start(_curMicName, true, 1, 48000);
        
            // set the latency to “0” samples before the audio starts to play.
            while (!(Microphone.GetPosition(_curMicName) > 0)) { }


            PlayAudioSource(sourceAudio, micClip);
            PlayAudioSource(sourceAudioToWebRTC, micClip);


            MicConnectionIndicator(1);
            //  StartCoroutine(MicrophoneAmplitude()); //Disabled since the audiosource method  GetOutputData() does not seem to work properly any longer.
            */

            if (!useMic)
            {
                sourceAudio.clip = defaultClip;
                sourceAudio.loop = true;
                sourceAudio.Play();

                return;
            }

            // var deviceName = Microphone.devices.First();
            //
            // foreach (var device in Microphone.devices)
            // {
            //     Debug.Log("mic name:" + device);
            // }

            _curMicName ??= Microphone.devices.First();

            Microphone.GetDeviceCaps(_curMicName, out _, out _);
            var micClip = Microphone.Start(_curMicName, true, 1, 48000);

            // set the latency to “0” samples before the audio starts to play.
            while (!(Microphone.GetPosition(_curMicName) > 0)) { }

            sourceAudio.clip = micClip;
            sourceAudio.loop = true;
            sourceAudio.Play();

            MicConnectionIndicator(1);    
            //  StartCoroutine(MicrophoneAmplitude()); //Disabled since the audiosource method  GetOutputData() does not seem to work properly any longer.

        }

        protected virtual void OnAudioTrack(AudioStreamTrack audioTrack)
        {
            // Function parameter "audiotrack" is for incoming audio to be rendered
            // While "_audioTrack" is the audio track to be sent from this client
            
            Debug.Log("AudioTrack event!");
            
            receiveAudio.SetTrack(audioTrack);
            receiveAudio.loop = true;
            receiveAudio.Play();
        }

        protected virtual void OnVideoTrack(VideoStreamTrack videoTrack)
        {
            Debug.Log("VideoTrack event!");

            videoTrack.OnVideoReceived += tex =>
            {
                if (useSphere)
                    receiveRenderer.material.SetTexture(MainTex, tex);
                else
                    receiveImage.texture = tex;

                if (useRecording)
                {
                    SetCapturedTexture(tex);
                    StartRecording();
                }
            };

            StartVideoStats();
            
            CaptureAudioStart();
            CamConnectionIndicator(2);
            //ConnectionIndicator("camera", 2);
        }

        protected virtual void StopVideoTrack()
        {
            if (_videoStreamTrack is { ReadyState: TrackState.Live })
            {
                _videoStreamTrack?.Stop();
                _videoStreamTrack?.Dispose();
            }
            
            if (useSphere)
                receiveRenderer.material.SetTexture(MainTex, null);
            else
                receiveImage.texture = null;
        }
        
        protected virtual void StopAudioTrack()
        {
            if (_audioStreamTrack is { ReadyState: TrackState.Live })
            {
                _audioStreamTrack?.Stop();
                _audioStreamTrack?.Dispose();
            }

            if (sourceAudio != null)
            {
                sourceAudio.Stop();
                sourceAudio.clip = null;
            }
            /*
            if (sourceAudioToWebRTC != null)
            {
                sourceAudioToWebRTC.Stop();
                sourceAudioToWebRTC.clip = null;
            }
            */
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
                    ServerConnectionIndicator(2);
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
                ConnectionIndicator(response.ToString(), 1);
            });
                
            _socket.OnUnityThread("ready", (response) =>
            {
                _haveOtherClientsJoined = true;
                ConnectionIndicator("camera_smartphone", 2);
                CamConnectionIndicator(1);
                Debug.Log("Message READY received, room full");
            });
            
            _socket.OnUnityThread("full", (response) =>
            {
                Debug.Log("full: " + response);
            });
            
            _socket.OnUnityThread("start call", (response) =>
            {
                Debug.Log("Call started by smartphone");
                if (AppStart.sessionData == false)
                { 
                    AppStart.StartTime = Time.time;
                    AppStart.RealTime = Time.realtimeSinceStartup;
                    AppStart.sessionData = true;
                }
                StartCameraStreaming();
                StartPhoneStreaming();
                Call(PHONE_PEER_NAME);
            });

            _socket.OnUnityThread("stop call", (response) =>
            {
                Debug.Log("Call stopped by smartphone");

                ResetCameraConnection();
                ResetPhoneConnection();
            });
            
            _socket.OnUnityThread("peer disconnection", (response) =>
            {
                var peer = response.GetValue<string>();
                Debug.Log(peer + " disconnected");

                switch (peer)
                {
                    case "camera":
                        ResetCameraConnection();
                        break;
                    case "smartphone":
                        ResetPhoneConnection();
                        break;
                }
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
                StopRecording(); // stops recording when session data is available, indicating end-of-call condition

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
                usernameID = response.GetValue<string>();
                //_socket.Emit("file name", data: (roomName, filenameID));  

                Dictionary<string, object> usernameMessageDict = new Dictionary<string, object>
            {
                {"filenameID", filenameID},
                {"room", roomName},
            };

                string usernameMessage = JsonConvert.SerializeObject(usernameMessageDict);

                _socket.EmitStringAsJSON("file name", usernameMessage);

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
                if ((string)response["receiver"] != VR_PEER_NAME)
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
                
                RTCSetSessionDescriptionAsyncOperation setRemoteDecsOp = 
                    _cameraPeerConnection.SetRemoteDescription(ref description);
                yield return new WaitUntil(() => setRemoteDecsOp.IsDone);
                
                if (setRemoteDecsOp.IsError)
                {
                    Debug.LogWarning("An error has occurred during the establishment of the connection: " + setRemoteDecsOp.Error.message);
                    yield break;
                }
                
                // Create answer
                RTCSessionDescriptionAsyncOperation createAnswerOp = _cameraPeerConnection.CreateAnswer();
                yield return new WaitUntil(() => createAnswerOp.IsDone);
                
                if (createAnswerOp.IsError)
                {
                    Debug.LogWarning("An error has occurred during the establishment of the connection: " + createAnswerOp.Error.message);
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
                    Debug.LogWarning("An error has occurred during the establishment of the connection: " + setLocalDescOp.Error.message);
                    yield break;
                }
                
                // Send the answer
                Dictionary<string, object> answerMessageDict = new Dictionary<string, object>
                {
                    {"type", "answer"},
                    {"room", roomName},
                    {"sender", VR_PEER_NAME},
                    {"receiver", CAMERA_PEER_NAME},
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
                if ((string)response["sender"] == CAMERA_PEER_NAME)
                {
                    RTCIceCandidateInit candidateInit = new RTCIceCandidateInit
                    {
                        candidate = (string)response["candidate"],
                        // sdpMid = (string)response["id"],
                        sdpMLineIndex = Convert.ToInt32(response["label"])
                    }; 

                    _cameraPeerConnection.AddIceCandidate(new RTCIceCandidate(candidateInit));
                }
        
                if ((string)response["sender"] == PHONE_PEER_NAME)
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
                if ((string)response["receiver"] != VR_PEER_NAME)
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
        
        private RTCRtpSender _phoneSender;
        private RTCRtpTransceiver _phoneTransceiver;
        private RTCRtpTransceiver _cameraTransceiver;

        private const string PHONE_PEER_NAME = "Smartphone";
        private const string CAMERA_PEER_NAME = "Camera";
        private const string VR_PEER_NAME = "VR Headset";

        private RTCConfiguration GetRtcConfiguration()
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

            return config;
        }
        
        private void ConfigurePeerConnection()
        {
            Debug.Log("Initializing connections");

            var config = GetRtcConfiguration();

            // Phone peer
            _phonePeerConnection = new RTCPeerConnection(ref config);
            _phonePeerConnection.OnIceConnectionChange += state => OnIceConnectionChange(PHONE_PEER_NAME, state);
            _phonePeerConnection.OnIceCandidate += candidate => OnIceCandidate(candidate, PHONE_PEER_NAME);
            _phonePeerConnection.OnTrack += OnTrack;
            _phonePeerConnection.OnNegotiationNeeded += OnRenegotiationNeeded;

            // Camera peer
            _cameraPeerConnection = new RTCPeerConnection(ref config);
            _cameraPeerConnection.OnIceConnectionChange += state => OnIceConnectionChange(CAMERA_PEER_NAME, state);
            _cameraPeerConnection.OnIceCandidate += candidate => OnIceCandidate(candidate, CAMERA_PEER_NAME);
            _cameraPeerConnection.OnTrack += OnTrack;
            _cameraPeerConnection.OnDataChannel += OnCameraDataChannel;
        }
        
        private void ResetCameraConnection()
        {
            Debug.Log("Resetting camera connection");

            var config = GetRtcConfiguration();

            CloseCameraChannels();
            _cameraPeerConnection.Close();
            
            _cameraTransceiver = null;
            
            StopVideoStats();

            _cameraPeerConnection = new RTCPeerConnection(ref config);
            _cameraPeerConnection.OnIceConnectionChange += state => OnIceConnectionChange(CAMERA_PEER_NAME, state);
            _cameraPeerConnection.OnIceCandidate += candidate => OnIceCandidate(candidate, CAMERA_PEER_NAME);
            _cameraPeerConnection.OnTrack += OnTrack;
            _cameraPeerConnection.OnDataChannel += OnCameraDataChannel;
        }

        private void ResetPhoneConnection()
        {
            Debug.Log("Resetting phone connection");

            var config = GetRtcConfiguration();

            ClosePhoneChannels();
            _phonePeerConnection.Close();

            _phoneSender = null;
            _phoneTransceiver = null;
            _cadenceDataChannel = null;

            _phonePeerConnection = new RTCPeerConnection(ref config);
            _phonePeerConnection.OnIceConnectionChange += state => OnIceConnectionChange(PHONE_PEER_NAME, state);
            _phonePeerConnection.OnIceCandidate += candidate => OnIceCandidate(candidate, PHONE_PEER_NAME);
            _phonePeerConnection.OnTrack += OnTrack;
            _phonePeerConnection.OnNegotiationNeeded += OnRenegotiationNeeded;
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
                {"sender", VR_PEER_NAME},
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
        }
        
        private void OnRenegotiationNeeded()
        {
            Call(PHONE_PEER_NAME);
        }
        
        private void OnIceConnectionChange(string peer, RTCIceConnectionState state)
        {
            switch (state)
            {
                case RTCIceConnectionState.New:
                    Debug.Log($"{peer} IceConnectionState: New");
                    break;
                case RTCIceConnectionState.Checking:
                    Debug.Log($"{peer} IceConnectionState: Checking");
                    break;
                case RTCIceConnectionState.Closed:
                    Debug.Log($"{peer} IceConnectionState: Closed");
                    break;
                case RTCIceConnectionState.Completed:
                    Debug.Log($"{peer} IceConnectionState: Completed");
                    break;
                case RTCIceConnectionState.Connected:
                    Debug.Log($"{peer} IceConnectionState: Connected");
                    break;
                case RTCIceConnectionState.Disconnected:
                    Debug.Log($"{peer} IceConnectionState: Disconnected");
                    
                    if (peer == PHONE_PEER_NAME)
                        _phonePeerConnection.RestartIce();
                    break;
                case RTCIceConnectionState.Failed:
                    Debug.Log($"{peer} IceConnectionState: Failed");
                    
                    if (peer == PHONE_PEER_NAME)
                        _phonePeerConnection.RestartIce();
                    break;
                case RTCIceConnectionState.Max:
                    Debug.Log($"{peer} IceConnectionState: Max");
                    break;
            }
        }

        #endregion

        #region MEDIA STREAM & TRACK
        
        private MediaStreamTrack _audioStreamTrack;
        private MediaStreamTrack _videoStreamTrack;
        
        private int _tracksCount = 0;
        
        private void CreateAudioStreamTrack()
        {
            //_audioStreamTrack ??= new AudioStreamTrack(sourceAudioToWebRTC);
            _audioStreamTrack ??= new AudioStreamTrack(sourceAudio);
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
            
            _tracksCount = 0;
        }

        #endregion

        #region DATA CHANNEL
        
        private void CloseCameraChannels()
        {
            if (_bitrateDataChannel is { ReadyState: RTCDataChannelState.Open })
            {
                StopSendingBitrateData();
                _bitrateDataChannel.Close();
            }
            
            if (_fpsDataChannel is { ReadyState: RTCDataChannelState.Open })
            {
                StopSendingFPSData();
                _fpsDataChannel.Close();
            }
        }

        private void ClosePhoneChannels()
        {
            if (_cadenceDataChannel is { ReadyState: RTCDataChannelState.Open })
            {
                StopSendingCadenceData();
                _cadenceDataChannel.Close();
            }
        }

        private void OnOpenDataChannel()
        {
            Debug.Log("Data channel opened");
        }

        private void OnCloseDataChannel()
        {
            Debug.Log("Data channel closed");
        }

        private void OnMessageDataChannel(byte[] message)
        {
            Debug.Log("Message received: " + System.Text.Encoding.UTF8.GetString(message));
        }

        #endregion

        #region CAMERA DATA CHANNEL
        
        private RTCDataChannel _fpsDataChannel;
        private RTCDataChannel _bitrateDataChannel;
        private const string FPS_DATA_CHANNEL_LABEL = "received_fps";
        private const string BITRATE_DATA_CHANNEL_LABEL = "received_bitrate";
        private const float DATA_INTERVAL = 1f; // transmission rate: 1 sec

        private void OnCameraDataChannel(RTCDataChannel channel)
        {
            switch (channel.Label)
            {
                case FPS_DATA_CHANNEL_LABEL:
                    _fpsDataChannel = channel;
                    Debug.Log("FPS Data channel received");
                    StartSendingFPSData();
                    break;
                case BITRATE_DATA_CHANNEL_LABEL:
                    _bitrateDataChannel = channel;
                    Debug.Log("Bitrate Data channel received");
                    StartSendingBitrateData();
                    break;
                default:
                    Debug.Log("Data channels discarded, incoming label(s) is/are: " + channel.Label);
                    return;
            }

            channel.OnMessage = OnMessageDataChannel;
            channel.OnOpen = OnOpenDataChannel;
            channel.OnClose = OnCloseDataChannel;
        }

        #endregion
        
        #region CADENCE DATA CHANNEL
       
        [Header("Cadence Data Channel")]
        [SerializeField] private SensorModule sensorModule;
        [SerializeField] private float cadenceDataInterval = 1f;

        private RTCDataChannel _cadenceDataChannel;
        private const string CADENCE_DATA_CHANNEL_LABEL = "cycling_speed";

        private void CreateCadenceDataChannel()
        {
            RTCDataChannelInit dataChannelInit = new RTCDataChannelInit
            {
                ordered = true,
                maxRetransmits = -1,
            };
            
            _cadenceDataChannel = _phonePeerConnection.CreateDataChannel(CADENCE_DATA_CHANNEL_LABEL, dataChannelInit);

            _cadenceDataChannel.OnMessage = OnMessageDataChannel;
            _cadenceDataChannel.OnOpen = OnOpenDataChannel;
            _cadenceDataChannel.OnClose = OnCloseDataChannel;
        }
        
        #endregion

        #region DATA SENDING

        private Coroutine _sendFPSCoroutine;
        private Coroutine _sendBitrateCoroutine;
        private Coroutine _sendCadenceCoroutine;

        private void StartSendingFPSData()
        {
            _sendFPSCoroutine = StartCoroutine(SendFPSDataCoroutine());

        }

        private void StopSendingFPSData()
        {
            if (_sendFPSCoroutine != null)
                StopCoroutine(_sendFPSCoroutine);
            _sendFPSCoroutine = null;
        }

        private IEnumerator SendFPSDataCoroutine()
        {
            if(_fpsDataChannel is {ReadyState: RTCDataChannelState.Closed})
            {
                Debug.LogWarning("Cannot send data on FPS Data Channel: closed");
                yield break;
            }

            yield return new WaitUntil(() => _fpsDataChannel is not { ReadyState: RTCDataChannelState.Connecting });

            while (_fpsDataChannel is { ReadyState: RTCDataChannelState.Open })
            {
                _fpsDataChannel.Send(Framerate.ToString(CultureInfo.InvariantCulture));
                Debug.Log("Sending FPS data to camera: " + Framerate);

                yield return new WaitForSeconds(DATA_INTERVAL);
            }
        }

        private void StartSendingBitrateData()
        {
            _sendBitrateCoroutine = StartCoroutine(SendBitrateDataCoroutine());
        }

        private void StopSendingBitrateData()
        {
            if (_sendBitrateCoroutine != null)
                StopCoroutine(_sendBitrateCoroutine);
            _sendBitrateCoroutine = null;
        }

        private IEnumerator SendBitrateDataCoroutine()
        {
            if(_bitrateDataChannel is {ReadyState: RTCDataChannelState.Closed})
            {
                Debug.LogWarning("Cannot send data on Bitrate Data Channel: closed");
                yield break;
            }

            yield return new WaitUntil(() => _bitrateDataChannel is not { ReadyState: RTCDataChannelState.Connecting });

            while (_bitrateDataChannel is { ReadyState: RTCDataChannelState.Open })
            {
                _bitrateDataChannel.Send(Bitrate.ToString(CultureInfo.InvariantCulture));
                Debug.Log("Sending Bitrate data to camera: " + Bitrate);

                yield return new WaitForSeconds(DATA_INTERVAL);
            }
        }

        private void StartSendingCadenceData()
        {
            _sendCadenceCoroutine = StartCoroutine(SendCadenceDataCoroutine());
        }
        
        private void StopSendingCadenceData()
        {
            if (_sendCadenceCoroutine != null)
                StopCoroutine(_sendCadenceCoroutine);
            _sendCadenceCoroutine = null;
        }
        
        private IEnumerator SendCadenceDataCoroutine()
        {
            if(_cadenceDataChannel is {ReadyState: RTCDataChannelState.Closed})
            {
                Debug.LogWarning("Cannot send data on Cadence Data Channel: closed");
                yield break;
            }

            yield return new WaitUntil(() => _cadenceDataChannel is not { ReadyState: RTCDataChannelState.Connecting });

            while (_cadenceDataChannel is { ReadyState: RTCDataChannelState.Open })
            {
                var cadence = SensorModule._smoothedCadence;
                _cadenceDataChannel.Send(cadence.ToString(CultureInfo.InvariantCulture));
                Debug.Log("Sending cadence data to phone: " + cadence);

                yield return new WaitForSeconds(cadenceDataInterval);
            }
        }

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
            // captureFromTexture.FilenamePrefix = filenameID + "-" + "Rec-" + DateTime.Now.ToString("yyyy-MM-dd-HH-mm-ss");
            captureFromTexture.FilenamePrefix = "Video" + "_" + "ID" + "_" + AppStart.ID + "_" + "SESSION" + "_" + AppStart.SESSION;

            //captureFromTexture.ForceAudioInputDeviceIndex = micDropdown.value;
            //captureFromTexture.UnityAudioCapture;
            //captureFromTexture.FrameRate = Framerate;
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
                
                // newSdp = sdp.Replace(/c=IN (.*)\r\n/, "c=IN $1\r\nb=" + modifier + ":" + bandwidth + "\r\n")
                
                string pattern = @"c=IN (.*)\r\n";
                string replacement = $"c=IN $1\r\nb={modifier}:{bandwidth}\r\n";

                newSdp = Regex.Replace(sdp, pattern, replacement);
            } 
            else 
            {
                Debug.Log("Bandwidth update, found given modifier");
                // newSdp = sdp.Replace(
                //     new RegExp("b=" + modifier + ":.*\r\n"),
                //     "b=" + modifier + ':' + bandwidth + "'\r\n"
                //     );
                
                string pattern = $@"b={Regex.Escape(modifier)}:.*\r\n";
                string replacement = $"b={modifier}:{bandwidth}\r\n";

                newSdp = Regex.Replace(sdp, pattern, replacement);
            }

            return newSdp;
        }
        
        #endregion

        #region MICROPHONE
        
        // Microphone is found by Unity's utility class Microphone
        [Header("Microphone Configuration")]
        [SerializeField] private TMP_Dropdown micDropdown;
        [SerializeField] private float amplitude;
        private readonly int sampleWindow = 128;

        private string _curMicName;
        
        private void InitMicrophone()
        {
            if (!useMic)
                return;
            
            micDropdown.options.Clear();
            micDropdown.options.AddRange(Microphone.devices.Select(device => new TMP_Dropdown.OptionData { text = device }));
            //micDropdown.options.AddRange(Microphone.devices.)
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
                .Select(codec => new TMP_Dropdown.OptionData { text = codec.mimeType})
                //.Select(codec => new TMP_Dropdown.OptionData { text = codec.mimeType + " " + codec.sdpFmtpLine })
                .ToList();
            
            codecDropdown.options.Clear();
            codecDropdown.options.AddRange(list);
            codecDropdown.interactable = true;
        }

        private void SetCodec(RTCPeerConnection peer)
        {
            if (!useManualCodec)
                return;
            
            RTCRtpCodecCapability[] codecs;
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
        [SerializeField] private TextMeshProUGUI sensorText;

        public Text TestUI;

        public float Bitrate { get; private set; }
        public float Framerate { get; private set; }
        public float Jitter { get; private set; }
        private float Sensor { get; set; }

        private Coroutine _statsCoroutine;

        private void StartVideoStats()
        {
            _statsCoroutine = StartCoroutine(DisplayPeerConnectionStatsCoroutine(_cameraPeerConnection));
        }

        private void StopVideoStats()
        {
            if (_statsCoroutine != null)
                StopCoroutine(_statsCoroutine);
            _statsCoroutine = null;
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
                Sensor = SensorModule._cadence;
                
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

                byteRateText.text = $"Bitrate = {Bitrate} Mb/s";
                // outboundByteRateText.text = string.Format("Outbound byte Rate = {0} bytes/s", outboundByteRate);

                framerateText.text = $"Framerate = {Framerate} fps";

                jitterText.text = $"Jitter = {Jitter} ms ";

                TestUI.text =
                    $"Bitrate = {Bitrate} Mb/s\nFramerate = {Framerate} fps\nJitter = {Jitter} ms\nResolution = {0f}";
                sensorText.text = $"Cadence = {Sensor} RPM";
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
        
        private readonly List<float> _cadenceBuffer = new List<float>();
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
            _cadenceBuffer.Add(SensorModule._cadence);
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

            Debug.Log("We are about to send a signal, or not");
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
        public string usernameID;
        public string sessionDataPath = "/telecyclette/api/session-data/";
        public string cameraFilename = "camera.csv";
        public string phoneFilename = "smartphone.csv";
        public string bandwidthFilename = "available_bandwidth.csv";  
        
        public string downloadFolder = "Datalog";
        private bool camFileDownloaded = false;
        private bool smartphoneFileDownloaded = false;
        private bool availableBandwidthDownloaded = false;

        private IEnumerator DownloadFile(string path, string filename, string destFolder)
        {
            string camDestination = Path.Combine(
                Path.Combine(Directory.GetCurrentDirectory(), destFolder), 
                filename + "-" + "camera-" + DateTime.Now.ToString("yyyy-MM-dd-HH-mm-ss") + ".csv");

            string phoneDestination = Path.Combine(
            Path.Combine(Directory.GetCurrentDirectory(), destFolder),
                filename + "-" + "smartphone-" + DateTime.Now.ToString("yyyy-MM-dd-HH-mm-ss") + ".csv");

            string bandwidthDestination = Path.Combine(
            Path.Combine(Directory.GetCurrentDirectory(), destFolder),
                filename + "-" + "bandwidth-" + DateTime.Now.ToString("yyyy-MM-dd-HH-mm-ss") + ".csv");

            string fullUrlCam = Path.Combine(path, filenameID + "_" + cameraFilename);
            Debug.Log("Downloading from " + fullUrlCam);
            
            using (UnityWebRequest uwr = UnityWebRequest.Get(fullUrlCam))
            {
                uwr.downloadHandler = new DownloadHandlerFile(camDestination);
                yield return uwr.SendWebRequest();

                if (uwr.result != UnityWebRequest.Result.Success)
                {
                    Debug.LogWarning($"Failed to download file {filename}: {uwr.error}");
                }
                else
                {
                    Debug.Log($"File successfully downloaded and saved to {camDestination}");
                    camFileDownloaded = true;
                    DownloadCompleted();
                }
            }
            
            string fullUrlPhone = Path.Combine(path, filename + "_" + phoneFilename);
            Debug.Log("Downloading from " + fullUrlPhone);
            
            using (UnityWebRequest uwr = UnityWebRequest.Get(fullUrlPhone))
            {
                uwr.downloadHandler = new DownloadHandlerFile(phoneDestination);
                yield return uwr.SendWebRequest();

                if (uwr.result != UnityWebRequest.Result.Success)
                {
                    Debug.LogWarning($"Failed to download file {filename}: {uwr.error}");
                }
                else
                {
                    Debug.Log($"File successfully downloaded and saved to {phoneDestination}");
                    smartphoneFileDownloaded = true;
                    DownloadCompleted();
                }
            }

            string fullUrlBandwidth = Path.Combine(path, filename + "_" + bandwidthFilename);
            Debug.Log("Downloading from " + fullUrlBandwidth);
            
            using (UnityWebRequest uwr = UnityWebRequest.Get(fullUrlBandwidth))
            {
                uwr.downloadHandler = new DownloadHandlerFile(bandwidthDestination);
                yield return uwr.SendWebRequest();
            
                if (uwr.result != UnityWebRequest.Result.Success)
                {
                    Debug.LogWarning($"Failed to download file {filename}: {uwr.error}");
                }
                else
                {
                    Debug.Log($"File successfully downloaded and saved to {phoneDestination}");
                    availableBandwidthDownloaded = true;
                    DownloadCompleted();
                }
            }
        }

        #endregion

        #region GRAPHICAL USER INTERFACE

        [Header("User Interface")]
        [SerializeField] private TMP_InputField roomNameInput;
        [SerializeField] private GameObject loginPanel;
        [SerializeField] private GameObject mainPanel;
        [SerializeField] private GameObject debugPanel;
        [SerializeField] private GameObject stopButton;
        [SerializeField] private TMP_Dropdown roomSelectDropdown;
        [SerializeField] private Image camIndicator;
        [SerializeField] private Image phoneIndicator;
        [SerializeField] private Image serverIndicator;
        [SerializeField] private Image micIndicator;
        [SerializeField] private Image volumeIndicator;


        [SerializeField] private Color colorOff;
        [SerializeField] private Color colorOn;
        [SerializeField] private Color colorIdle;


        private void SetupGUIonStart()
        {
            loginPanel.SetActive(true);
            mainPanel.SetActive(true);
            mainPanel.GetComponent<Image>().enabled = true;
            debugPanel.SetActive(false);
            stopButton.SetActive(false);
        }

        public void ChangeRoom()
        {
            roomName = roomSelectDropdown.value switch
            {
                0 => "YN30106921",
                1 => "YN30105988",
                2 => "test",
                _ => "default name"
            };
        }

        private void DownloadCompleted()
        {
            if (smartphoneFileDownloaded && camFileDownloaded && availableBandwidthDownloaded)
            {
                #if UNITY_EDITOR
                                UnityEditor.EditorApplication.isPlaying = false;
                #else
                        Application.Quit();
                #endif
                //stopButton.SetActive(true);
            }
        }

        private void ConnectionIndicator(string client, int state)
        {
            if (client.Contains("smartphone"))
            {
                phoneIndicator.color = state switch
                {
                    0 => colorOff,
                    1 => colorIdle,
                    _ => colorOn
                };
            }

            if (client.Contains("camera"))
            {
                camIndicator.color = state switch
                {
                    0 => colorOff,
                    1 => colorIdle,
                    _ => colorOn
                };
            }
        }


        private void ServerConnectionIndicator(int state)
        {
            serverIndicator.color = state switch
            {
                0 => colorOff,
                1 => colorIdle,
                _ => colorOn
            };
        }

        private void PhoneConnectionIndicator(int state)
        {
            phoneIndicator.color = state switch
            {
                0 => colorOff,
                1 => colorIdle,
                _ => colorOn
            };
        }

        private void CamConnectionIndicator(int camState)
        {
            camIndicator.color = camState switch
            {
                0 => colorOff,
                1 => colorIdle,
                _ => colorOn
            };
        }

        private void MicConnectionIndicator(int state)
        {
            micIndicator.color = state switch
            {
                0 => colorOff,
                1 => colorIdle,
                _ => colorOn
            };
        }

        public void ReloadScene()
        {
            Scene scene = SceneManager.GetActiveScene();
            SceneManager.LoadScene(scene.name);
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
            
            receiveRenderer.material.SetTexture(MainTex, testTexture);
        }

        private void UpdateDebug()
        {
            if (!isDebug)
                return;
            
            // Debug.Log("Client connected: " + _socket.Connected);
            socketConnectedText.text = (_socket == null ? "Client not connected" : "Client connected: " + _socket.Connected);
        }

        private IEnumerator MicrophoneAmplitude()
        {

            while (_phonePeerConnection.SignalingState == RTCSignalingState.Stable)
            {
                amplitude = CalculateMicrophoneAmplitude();
                volumeIndicator.fillAmount = amplitude;

                Debug.Log("Microphone amplitude: " + amplitude);
                yield return null;
            }
            yield return 0; 
        }

        private float CalculateMicrophoneAmplitude()
        {
            {
                float[] audioSamples = new float[128];
                float sample = 0;
                float min = 0;
                float max = 1;
                
                sourceAudio.GetOutputData(audioSamples, micDropdown.value);
                foreach (float s in audioSamples)
                {
                    sample += Mathf.Abs(s);
                }
        
                float output = sample / sampleWindow * 100.0f;
                if (output > 0.001f) // due to background noise on non-connected mics, there will always be a little bit of feedback. 0.001 represents an estimated threshold
                {
                    MicConnectionIndicator(2);
                }
        
                return Mathf.Clamp(output,min,max);
        
            }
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

        public bool BothClientsJoined()
        {
            if (_hasThisClientJoined && _haveOtherClientsJoined)
            {
                return true;
            }
            else
                return false;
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