// M2MqttTelecyclette.cs - Read MQTT Messages from Motolife bicycle 
// Author: Gabriel Baud-Bovy

using System.Collections;
using System.Collections.Generic;
using UnityEngine;
using uPLibrary.Networking.M2Mqtt;
using uPLibrary.Networking.M2Mqtt.Messages;
using M2MqttUnity;


namespace M2MqttUnity.Motolife
{

    // Classes to decode Motolife Message
    #region MotolifeMsg

    [System.Serializable]
    public class MotolifeLwtMsg
    {
        public string Device;
        public string Model;
        // public sting SerialNumber;
        public string Status;
        public string Time;
    }

    [System.Serializable]
    public class MotolifeDeviceMsg
    {
        public string Type;
    }

    [System.Serializable]
    public class MotolifeDeviceStatusMsg
    {
        public string Type;
        public MotolifeDeviceStatusValueMsg Value;
    }

    [System.Serializable]
    public class MotolifeDeviceStatusValueMsg
    {
        public int Speed;
        public int Power;
        public string Mode;
        public string Direction;
        public string Time;
    }
    #endregion

    // Note: M2MqttUnityClient inherits from MonoBeahviour
    public class M2MqttTelecyclette : M2MqttUnityClient
    {

        // Variable where current biking velocity is stored
        public static int _cadence;
        public static int _smoothedCadence;

        [Header("Motolife Parameters")]
        [Tooltip("Serial Number of the bicycle ")]
        public string serialNumber; // This must be set in the inspector

        // List of QMTT Motolife Topics
        string MotolifeLwtTopic = "Chinesport/Motolife/LWT";
        string MotolifeDeviceTopic;  // "Chinesport/Motolife/230004382"


        #region SINGLETON
        // Singleton pattern is implemented here
        // to ensure one and only one instance of this class throughout the game/application
        // This is useful to avoid multiple instances of this class to be created
        // as we need only one instance of this class to be created

        public static M2MqttTelecyclette Instance { get; private set; }

        protected override void Awake()
        {
            // If there is an instance, and it's not me, delete myself.
            if (Instance != null && Instance != this)
                Destroy(this);
            else
                Instance = this;

            // call base class
            base.Awake();
        }

        #endregion

        #region MQTT
        protected override void SubscribeTopics()
        {
            client.Subscribe(new string[] { MotolifeLwtTopic }, new byte[] { MqttMsgBase.QOS_LEVEL_EXACTLY_ONCE });
            client.Subscribe(new string[] { MotolifeDeviceTopic }, new byte[] { MqttMsgBase.QOS_LEVEL_EXACTLY_ONCE });
        }

        protected override void UnsubscribeTopics()
        {
            client.Unsubscribe(new string[] { MotolifeLwtTopic });
            client.Unsubscribe(new string[] { MotolifeDeviceTopic });
        }

        protected override void DecodeMessage(string topic, byte[] message)
        {
            Debug.LogFormat("Message received on topic: {0}", topic);

            string json = System.Text.Encoding.ASCII.GetString(message);

            if (topic == MotolifeLwtTopic) {

                MotolifeLwtMsg msg = JsonUtility.FromJson<MotolifeLwtMsg>(json);
                Debug.Log("LWT Msg");
            }
            else if (topic == MotolifeDeviceTopic) 
            {
                MotolifeDeviceMsg msg = JsonUtility.FromJson<MotolifeDeviceMsg>(json);
                switch (msg.Type)
                {
                    case "Status":
                        MotolifeDeviceStatusMsg status = JsonUtility.FromJson<MotolifeDeviceStatusMsg>(json);
                        // store biking velocity
                        _cadence = status.Value.Speed;
                        _smoothedCadence = status.Value.Speed;
                        //Debug.Log("Status Msg: cadence =" + _cadence.ToString());
                        break;

                    case "Command":
                        Debug.Log("Command Msg");
                        break;

                    default:
                        Debug.Log("Unknown Motolife Device Message Type");
                        break;
                }
 
            } 
            else
            {
                Debug.Log("Unknown Message Topic");
            }
        }
        #endregion

        protected override void Start()
        {
            autoConnect = true;
            base.Start();

            // Configure MQTT for bicyce 
            MotolifeDeviceTopic  = "Chinesport/Motolife/" + serialNumber; 

            Debug.Log("Start");
        }

        #region Optional
        // The following methods can be removed if there is nothing special to do.

        protected override void OnConnecting()
        {
            base.OnConnecting();
            Debug.Log("Connecting to broker on " + this.brokerAddress + ":" + this.brokerPort.ToString() + "...\n");
        }

        protected override void OnConnected()
        {
            base.OnConnected();
            Debug.Log("Connected to broker on " + brokerAddress + "\n");
        }

        protected override void OnConnectionFailed(string errorMessage)
        {
            Debug.Log("CONNECTION FAILED! " + errorMessage);
        }

        protected override void OnDisconnected()
        {
            Debug.Log("Disconnected.");
        }

        protected override void OnConnectionLost()
        {
            Debug.Log("CONNECTION LOST!");
        }
        #endregion

    }

}


