using System;
using System.Collections;
using System.Collections.Generic;
using ANT_Managed_Library;
using UnityEngine;
using UnityEngine.UI;
using TMPro;


namespace Telecyclette
{
    public class SensorModule : MonoBehaviour
    {

        #region SINGLETON
        // Singleton pattern is implemented here
        // to ensure one and only one instance of this class throughout the game/application
        // This is useful to avoid multiple instances of this class to be created
        // as we need only one instance of this class to be created

        public static SensorModule Instance { get; private set; }

        private void MonoAwakeSingleton()
        {
            // If there is an instance, and it's not me, delete myself.

            if (Instance != null && Instance != this)
                Destroy(this);
            else
                Instance = this;
        }

        #endregion

        #region MONOBEHAVIOUR
        // Here list all the MonoBehaviour methods called in this class

        private void Awake()
        {
            DeveloperNote = null;
            MonoAwakeSingleton();
            MonoAwakeDataProcessing();
            SensorConnectionIndicator(0);
        }

        // Start is called before the first frame update
        private void Start()
        {
            AutoConnectSensorChannel();

            //GameObject.Find("SpeedText").transform.localScale = new Vector3(0, 0, 0);
        }

        private void FixedUpdate()
        {
            ProcessRidingData();
        }

        // Update is called once per frame
        private void Update()
        {
            //if (enableMockupDisplay)
            //    MonoUpdateMockupDisplay();
        }

        private void OnApplicationQuit()
        {

            SensorConnectionIndicator(0);
            Close();
        }

        #endregion


        [TextArea(6,15)]
        public string DeveloperNote = "The sensor has to be connected through a ANT+ USB dongle. The sensor offers two modes: speed and cadence. To switch mode, remove the battery first and then insert it again, and the sensor will automatically switch to the other mode. \nSpeed mode = Red LED \nCadence mode = Blue LED";

        #region CONNECTION
        // Here list all the methods related to connection to the sensor
        // the sensor has to be connected through a ANT+ USB dongle
        // the sensor offers two modes: speed and cadence
        // to switch mode, uninstall the battery first and then reinstall it
        // the sensor will automatically switch to the other mode
        // Speed mode = Red LED and Cadence mode = Blue LED

        [Header("Sensor Connection")]
        [SerializeField] private bool autoConnectWhenStart = true;
        [SerializeField] private bool hideRXFail = true;
        [SerializeField] private bool outputInConsole;

        private AntChannel _speedChannel = null;
        private AntChannel _cadenceChannel = null;
        private AntChannel _backgroundScanChannel = null;

        private bool _hasConnectedToCadenceChannel = false;
        private bool _hasConnectedToSpeedChannel = false;
        [SerializeField] private Image sensorIndicator;

        [SerializeField] private Color colorOff;
        [SerializeField] private Color colorOn;
        [SerializeField] private Color colorIdle;

        public void AutoConnectSensorChannel()
        {
            InitDevice();

            if (!autoConnectWhenStart)
                return;

            AutoConnectViaBackgroundScanChannel();
        }

        private void CreateSpeedChannel(ushort deviceNumber, byte transType)
        {
            // call the ConfigureAnt method for a slave channel with the correct ANT speed display settings 
            // found in ANT+_Device_Profile_-_Bicycle_Speed_and_Cadence_2.0.pdf on thisisant.com
            // note: collision is a normal behaviour searching for a master.

            _speedChannel = AntManager.Instance.OpenChannel(
                ANT_ReferenceLibrary.ChannelType.BASE_Slave_Receive_0x00,
                AntManager.Instance.GetFreeChannelID(),
                deviceNumber,
                123,
                transType,
                57,
                8118,
                false
                );

            _speedChannel.onChannelResponse += OnChannelResponse;
            _speedChannel.onReceiveData += OnReceiveSpeedData;
            _hasConnectedToSpeedChannel = true;

            _speedChannel.hideRXFAIL = this.hideRXFail;
        }

        private void CreateCadenceChannel(ushort deviceNumber, byte transType)
        {
            _cadenceChannel = AntManager.Instance.OpenChannel(
                ANT_ReferenceLibrary.ChannelType.BASE_Slave_Receive_0x00,
                AntManager.Instance.GetFreeChannelID(),
                deviceNumber,
                122,
                transType,
                57,
                8102,
                false
                );

            _cadenceChannel.onChannelResponse += OnChannelResponse;
            _cadenceChannel.onReceiveData += OnReceiveCadenceData;
            _hasConnectedToCadenceChannel = true;

            _cadenceChannel.hideRXFAIL = this.hideRXFail;
        }

        private void AutoConnectViaBackgroundScanChannel()
        {
            SensorConnectionIndicator(1);
            _backgroundScanChannel = AntManager.Instance.OpenBackgroundScanChannel(0);

            _backgroundScanChannel.onReceiveData += OnReceiveBackgroundScanDataAndAutoConnect;
            _backgroundScanChannel.onChannelResponse += OnChannelResponse;
        }

        private void InitDevice()
        {
            if (AntManager.Instance.device != null)
                return;

            AntManager.Instance.Init();
            AntManager.Instance.onDeviceResponse += OnDeviceResponse;

            // if usb dongle is unplugged for example
            AntManager.Instance.onSerialError += OnSerialError;
        }

        #endregion

        #region CLOSE CHANNEL
        // Here list all the methods shutting down the ANT+ channel

        public void Close()
        {
            if (_speedChannel != null)
                CloseSpeedChannel();

            if (_cadenceChannel != null)
                CloseCadenceChannel();

            if (_backgroundScanChannel != null)
                CloseBackgroundScanChannel();

            StopCoroutine(nameof(ReconnectCoroutine));
        }

        private void CloseSpeedChannel()
        {
            _speedChannel.onReceiveData -= OnReceiveSpeedData;

            try
            {
                _speedChannel.Close();
            }
            catch (ObjectDisposedException ode)
            {
                CommonUtils.DebugLog(ode.Message);
            }

            _speedChannel = null;

            _hasConnectedToSpeedChannel = false;
        }

        private void CloseCadenceChannel()
        {
            _cadenceChannel.onReceiveData -= OnReceiveCadenceData;

            try
            {
                _cadenceChannel.Close();
            }
            catch (ObjectDisposedException ode)
            {
                CommonUtils.DebugLog(ode.Message);
            }

            _cadenceChannel = null;

            _hasConnectedToCadenceChannel = false;
            SensorConnectionIndicator(0);
        }

        private void CloseBackgroundScanChannel()
        {
            _backgroundScanChannel.onReceiveData -= OnReceiveBackgroundScanDataAndAutoConnect;
            _backgroundScanChannel.onChannelResponse -= OnChannelResponse;

            try
            {
                _backgroundScanChannel.Close();
            }
            catch (ObjectDisposedException ode)
            {
                CommonUtils.DebugLog(ode.Message);
            }

            _backgroundScanChannel = null;
        }

        #endregion

        #region BIKE CADENCE
        // Here list all the properties and methods related to the sensor in cadence mode

        // variable use for speed display
        private float _prevRevCountCadence = 0;
        private float _prevMeasureTimeCadence = 0;
        private float _stopRevCountCadence = 0;

        private float _sensorCall2timeConversion = 0;


        public static float _cadence;

        private void OnReceiveCadenceData(Byte[] data)
        {
            // output the data to our log window
            string dataString = "RX: ";
            foreach (byte b in data)
                dataString += b.ToString("X") + " ";
            DisplayText(dataString);

            int curMeasureTime = (data[4]) | data[5] << 8;
            int curRevCount = (data[6]) | data[7] << 8;


            // if (_prevMeasureTimeCadence != 0 && _prevMeasureTimeCadence < curMeasureTime && 
            //     _prevRevCountCadence < curRevCount && _prevRevCountCadence > 0)
            if (_prevMeasureTimeCadence != 0 && _prevMeasureTimeCadence < curMeasureTime)
            {
                // cadence formula as described in the ant+ device profile doc
                _cadence = (60f * (curRevCount - _prevRevCountCadence) * 1024) / (curMeasureTime - _prevMeasureTimeCadence);

                _stopRevCountCadence = 0;
            }
            else
                _stopRevCountCadence = Mathf.Clamp(++_stopRevCountCadence, 0, (3.6707f * dataBufferTime)); // Linear equation: y = 3,7647x - 1,3828. To revert to normal, just delete 3.7647f (line 266, 268 and 312 incl casting (int)

            _cadence = Convert.ToInt32(_stopRevCountCadence < (3.6707f * dataBufferTime)) * _cadence; // To revert to normal, just delete 3.7647f

            _prevMeasureTimeCadence = curMeasureTime;
            _prevRevCountCadence = curRevCount;
        }

        #endregion

        #region BIKE SPEED
        // Here list all the properties and methods related to the sensor in speed mode

        private float _ridingDistance = 0;
        private int _prevRevCountSpeed = 0;
        private int _prevMeasureTimeSpeed = 0;
        private int _stopRevCountSpeed = 0;
        private int _revCountOrigin;

        private float _speed;

        private void OnReceiveSpeedData(Byte[] data)
        {
            // output the data to our log window
            string dataString = "RX: ";
            foreach (byte b in data)
                dataString += b.ToString("X") + " ";
            DisplayText(dataString);

            int curMeasureTime = data[4] | data[5] << 8;
            int curRevCount = data[6] | data[7] << 8;

            // CommonUtils.DebugLog(curRevCount.ToString());

            // if (_prevMeasureTimeSpeed != 0 && _prevMeasureTimeSpeed < curMeasureTime && 
            //     _prevRevCountSpeed < curRevCount && _prevRevCountSpeed > 0)
            if (_prevMeasureTimeSpeed != 0 && _prevMeasureTimeSpeed < curMeasureTime)
            {
                // speed formula as described in the ant+ device profile doc
                _speed =
                    (2.070f * (curRevCount - _prevRevCountSpeed) * 1024) / (curMeasureTime - _prevMeasureTimeSpeed);
                _speed *= 3.6f;

                _stopRevCountSpeed = 0;
            }
            else
                _stopRevCountSpeed = Mathf.Clamp(++_stopRevCountSpeed, 0, (int)(3.7647f * dataBufferTime - 1.3828f));

            _speed = Convert.ToInt32(_stopRevCountSpeed < 3.7647f * dataBufferTime - 1.3828f) * _speed;

            // riding distance
            if (_revCountOrigin == 0)
                _revCountOrigin = curRevCount;

            _ridingDistance = 2.070f * (curRevCount - _revCountOrigin);

            _prevMeasureTimeSpeed = curMeasureTime;
            _prevRevCountSpeed = curRevCount;
        }

        #endregion

        #region BACKGROUND SCAN
        // Here list all the properties and methods related to the background scan channel

        private void OnReceiveBackgroundScanDataAndAutoConnect(Byte[] data)
        {
            // extended info DeviceType byte
            // use the ExtendedMessageFormats to identify nodes
            byte deviceType = data[12];
            ushort deviceNumber = (ushort)(data[10] | data[11] << 8);
            byte transType = data[13];

            CommonUtils.DebugLog("scan found ID : " + deviceNumber + "of TYPE: " + deviceType);
            switch (deviceType)
            {
                case AntplusDeviceType.BikeSpeedCadence:
                    CommonUtils.DebugLog("Scan Found BikeSpeedCadence");
                    break;
                case AntplusDeviceType.BikeCadence:
                    CommonUtils.DebugLog("Scan Found BikeCadence");
                    CreateCadenceChannel(deviceNumber, transType);
                    break;
                case AntplusDeviceType.BikeSpeed:
                    CommonUtils.DebugLog("Scan Found BikeSpeed");
                    CreateSpeedChannel(deviceNumber, transType);
                    break;
                default:
                    CommonUtils.DebugLog("Scan Found Unknown device");
                    break;
            }

            SensorConnectionIndicator(2);
            CloseBackgroundScanChannel();
        }

        #endregion

        #region DATA PROCESSING
        // Here list all the properties and methods related to the data processing
        // the data processing is done in FixedUpdate() to ensure a fixed time step
        // the data are post-processed by moving average algorithm (https://en.wikipedia.org/wiki/Moving_average)

        [Header("Sensor Data Processing")]
        [SerializeField] private bool useSmoothedSignal = false;
        [SerializeField] private float dataMultiplier;
        [SerializeField] private int smoothDataLength = 10;
        //[SerializeField] private float dataBufferLength = 5;
        [Tooltip("This adjusts the time buffer (in seconds) before returning 0 from sensor null readings.")]
        [SerializeField] private float dataBufferTime = 5.0f;
        // [SerializeField] private bool useAccelerationAndDeceleration = true;    
        // [SerializeField] private float accelerationConstant = 3f;
        // [SerializeField] private float decelerationConstant = 3f;
        // [SerializeField] private bool bothDirectionsGoForward = false;

        private FixedSizedQueue<float> _averageQueue;
        private int _curAverageCount = 0;
        public static float _smoothedCadence = 0;
        private float _smoothedSpeed = 0;

        public float sensorOutputCadence { private set; get; }
        public float sensorOutputSpeed { private set; get; }
        public float RidingSpeed { private set; get; }

        private void MonoAwakeDataProcessing()
        {
            _averageQueue = new FixedSizedQueue<float>(smoothDataLength);
        }

        private void ProcessRidingData()
        {
            AverageRidingData();

            sensorOutputCadence = ((2 * Mathf.PI * 0.6f) / 60) *
                (Convert.ToInt32(useSmoothedSignal) * _smoothedCadence +
                Convert.ToInt32(!useSmoothedSignal) * _cadence) *
                dataMultiplier * Time.fixedDeltaTime;

            sensorOutputSpeed = (Convert.ToInt32(useSmoothedSignal) * _smoothedSpeed +
                     Convert.ToInt32(!useSmoothedSignal) * _speed) *
                    dataMultiplier * Time.fixedDeltaTime;

            float sensorOutput = Convert.ToInt32(_hasConnectedToCadenceChannel) * sensorOutputCadence +
                                 Convert.ToInt32(_hasConnectedToSpeedChannel) * sensorOutputSpeed;

            // float curSpeedTarget = bothDirectionsGoForward ? Mathf.Abs(sensorOutput) : sensorOutput;

            // RidingSpeed = Convert.ToInt32(useAccelerationAndDeceleration) * 
            //               (RidingSpeed +
            //               Mathf.Max((curSpeedTarget - RidingSpeed) * accelerationConstant, -decelerationConstant) * 
            //               Time.fixedDeltaTime) +
            //               Convert.ToInt32(!useAccelerationAndDeceleration) * curSpeedTarget;

            RidingSpeed = sensorOutput;
            // x = x < 0.005f ? _speed : 0;

        }

        private void AverageRidingData()
        {
            // _averageQueue.Enqueue(_speed);

            _curAverageCount = (++_curAverageCount) % Int32.MaxValue;

            // This will calculate the MovingAverage AFTER the very first value of the MovingAverage
            // if (_curAverageCount < smoothDataCount) 
            //     return;

            _smoothedCadence +=
                Convert.ToInt32(_curAverageCount > smoothDataLength) *
                ((_cadence - _smoothedCadence) / (smoothDataLength + 1)) +
                Convert.ToInt32(_curAverageCount == smoothDataLength) *
                _smoothedCadence / smoothDataLength +
                Convert.ToInt32(_curAverageCount < smoothDataLength) *
                _cadence;

            _smoothedSpeed +=
                Convert.ToInt32(_curAverageCount >= smoothDataLength) *
                ((_speed - _smoothedSpeed) / (smoothDataLength + 1)) +
                Convert.ToInt32(_curAverageCount == smoothDataLength) *
                _smoothedSpeed / smoothDataLength +
                Convert.ToInt32(_curAverageCount < smoothDataLength) *
                _speed;

        }

        #endregion

        #region UTILS

        private void OnDeviceResponse(ANT_Response response)
        {
            CommonUtils.DebugLog("device:" + response.getMessageID().ToString());
        }

        private void OnSerialError(SerialError serialError)
        {
            CommonUtils.DebugLog("Error:" + serialError.error.ToString());

            // attempt to auto reconnect if the USB was unplugged
            if (serialError.error != ANT_Device.serialErrorCode.DeviceConnectionLost)
                return;

            foreach (AntChannel channel in AntManager.Instance.channelList)
                channel.PauseChannel();

            StartCoroutine(nameof(ReconnectCoroutine), serialError.sender.getSerialNumber());
        }

        private IEnumerator ReconnectCoroutine(uint serial)
        {
            Debug.Log("looking for usb device " + serial.ToString());

            // polling to try and find the USB device
            while (true)
            {
                if (ANT_Common.getNumDetectedUSBDevices() > 0)
                {
                    ANT_Device device = new ANT_Device();

                    if (device.getSerialNumber() == serial)
                    {
                        Debug.Log("usb found!");
                        AntManager.Instance.Reconnect(device);
                        foreach (AntChannel channel in AntManager.Instance.channelList)
                            channel.ReOpen();

                        yield break;
                    }

                    device.Dispose();
                }

                yield return new WaitForSeconds(0.1f);
            }
        }

        private void OnChannelResponse(ANT_Response response)
        {
            // if (response.getChannelEventCode() == ANT_ReferenceLibrary.ANTEventID.EVENT_RX_FAIL_0x02)
            //     DisplayText("channel " + response.antChannel.ToString() + " " + "RX fail");
            // else if (response.getChannelEventCode() == ANT_ReferenceLibrary.ANTEventID.EVENT_RX_FAIL_GO_TO_SEARCH_0x08)
            //     DisplayText("channel " + response.antChannel.ToString() + " " + "Go to search");
            // else if (response.getChannelEventCode() == ANT_ReferenceLibrary.ANTEventID.EVENT_TX_0x03)
            //     DisplayText("channel " + response.antChannel.ToString() + " " + "Tx: (" + response.antChannel.ToString() + ")" + BitConverter.ToString(hrChannel.txBuffer));
            // else
            //     DisplayText("channel " + response.antChannel.ToString() + " " + response.getChannelEventCode());

            switch (response.getChannelEventCode())
            {
                case ANT_ReferenceLibrary.ANTEventID.EVENT_RX_FAIL_0x02:
                    DisplayText("channel " + response.antChannel.ToString() + " " + "RX fail");
                    break;
                case ANT_ReferenceLibrary.ANTEventID.EVENT_RX_FAIL_GO_TO_SEARCH_0x08:
                    DisplayText("channel " + response.antChannel.ToString() + " " + "Go to search");
                    break;
                default:
                    DisplayText("channel " + response.antChannel.ToString() + " " + response.getChannelEventCode());
                    break;
            }
        }

        // public Text dataDisplay;
        private List<string> _logDisplay = new List<string>();

        // Display content of the string list to the UI text
        private void DisplayText(string s)
        {
            // dataDisplay.text = "";
            _logDisplay.Add(s + "\n");

            if (_logDisplay.Count > 13)
                _logDisplay.RemoveAt(0);

            foreach (string log in _logDisplay)
                // dataDisplay.text += log;
                if (outputInConsole)
                Debug.Log(log);
        }

        #endregion

        #region Data output

        [Header("Sensor Connection")]
        [SerializeField] private TextMeshProUGUI jitterText;



        #endregion

        private void SensorConnectionIndicator(int sensorState)
        {
            if (sensorState == 0)
            {
                sensorIndicator.color = colorOff;
            }
            else if (sensorState == 1)
            {
                sensorIndicator.color = colorIdle;
            }
            else
            {
                sensorIndicator.color = colorOn;
            }
        }

        #region LEGACY

        // Here list all the legacy code that were created before the refactoring

        // private void OnReceiveBackgroundScanData(Byte[] data)
        // {
        //     // extended info DeviceType byte
        //     // use the ExtendedMessageFormats to identify nodes
        //     byte deviceType = data[12]; 
        //     
        //     CommonUtils.DebugLog("scan found ID : "+ (data[10] | data[11] << 8) + "of TYPE: " + deviceType);
        //     switch (deviceType)
        //     {
        //         case AntplusDeviceType.BikeSpeedCadence:
        //             CommonUtils.DebugLog("Scan Found BikeSpeedCadence"); 
        //             break;
        //         case AntplusDeviceType.BikeCadence:
        //             CommonUtils.DebugLog("Scan Found BikeCadence");
        //             break;
        //         case AntplusDeviceType.BikeSpeed:
        //             CommonUtils.DebugLog("Scan Found BikeSpeed");
        //             break;
        //         default:
        //             CommonUtils.DebugLog("Scan Found Found Unknown device");
        //             break;
        //     }
        // }        

        #endregion

    }
}
