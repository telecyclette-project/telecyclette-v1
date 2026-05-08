using System;
using Telecyclette;
using System.Collections;
using System.Collections.Generic;
using UnityEngine;
using System.IO;
using UnityEngine.Networking;
using UnityEngine.UI;

namespace Telecylette.WebRTC
{   
    public class DataLogging : MonoBehaviour
    {
        [Header("Settings")]

        [Range(0.001f,1.0f)]
        [SerializeField] private float samplingSpeed;
        private string path;
        public static bool isLogging;
        //private VideoSceneManager videoSceneManager;
        private StreamWriter stream_writer;
        [SerializeField] private WebRTCModule webRTCModule;
        public static float timer;
        [SerializeField] private bool useNTP;
        [SerializeField] private bool usePointDecimal;
        [SerializeField] private bool useSmoothCadence;

        [Header("Logging variables")]

        [SerializeField] private float jitter;
        [SerializeField] private float fps;
        [SerializeField] private float bitrate;
        //[SerializeField] private float cadence;
        [SerializeField] private double unixTime;
        [SerializeField] private long unixTimeMillis;
        [SerializeField] private long ntpTimeMilis;
        private long timestamp;

        void Start()
        {
            if (usePointDecimal)
            {
                System.Threading.Thread.CurrentThread.CurrentCulture = new System.Globalization.CultureInfo("en-US");
            }


            webRTCModule = (WebRTCModule)FindObjectOfType(typeof(WebRTCModule));

            isLogging = false;

            // Make folder Datalog in directory if it does not exist
            if (!Directory.Exists("Datalog"))
            {
                Debug.Log("Directory created at: " + Directory.GetCurrentDirectory());
                Directory.CreateDirectory("Datalog");
            }
            path = Directory.GetCurrentDirectory(); // stores directory location in 'path'

            Debug.Log("Directory created at: " + path);



            bitrate = webRTCModule.Bitrate;
            fps = webRTCModule.Framerate;
            jitter = webRTCModule.Jitter;

            //isLogging = true;
            //StartCoroutine(BeginLogging());
        }

        private void FixedUpdate()
        {
            bitrate = webRTCModule.Bitrate;
            fps = webRTCModule.Framerate;
            jitter = webRTCModule.Jitter;

            //cadence = useSmoothCadence ? SensorModule._smoothedCadence : SensorModule._cadence;
            
            timer += Time.deltaTime;

            unixTime = (long)System.DateTime.UtcNow.Subtract(System.DateTime.UnixEpoch).TotalSeconds;
            unixTimeMillis = System.DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
            //Debug.Log("Unixtime: " + unixTime + "\n Unixtime (ms):" + unixTimeMillis);

            if (NtpDateTime.Instance.DateSynchronized)
            {
                ntpTimeMilis = DateTimeToUnixMilliseconds(NtpDateTime.Instance.Now);
            }
            else
            {
                Debug.Log("NTP Synchronization in progress...");
            }

            timestamp = (useNTP) ? ntpTimeMilis : unixTimeMillis;

        }



        public void BeginTest()
        {
            isLogging = true;
            StartCoroutine(BeginLogging());
        }

        private IEnumerator BeginLogging()
        {
            //string dir = "Datalog/" + System.DateTime.UtcNow.ToLocalTime().ToString("dd MMMM, yyyy - HH.mm.ss") + ".csv";
            string dir = "Datalog/" + webRTCModule.filenameID + "-" + "VR-" + System.DateTime.Now.ToString("yyyy-MM-dd-HH-mm-ss") + ".csv";

            stream_writer = new StreamWriter(dir, true);
            stream_writer.WriteLine("Test started: \t;" + System.DateTime.UtcNow.ToLocalTime().ToString("HH.mm.ss"));
            stream_writer.WriteLine("Time:\t; Bitrate:\t; WebRTC FPS:\t; System FPS: \t; Jitter: \t; Sensor:");

            yield return new WaitForSecondsRealtime(samplingSpeed);

            while (isLogging)
            {
              
                //stream_writer.WriteLine(CalculateTime() + "; " + bitrate +"; " + fps + "; " + (int)(1f / Time.unscaledDeltaTime) + "; " + jitter);
                //stream_writer.WriteLine(timestamp + "; " + bitrate + "; " + fps + "; " + (int)(1f / Time.unscaledDeltaTime) + "; " + jitter + "; " + cadence);
                stream_writer.WriteLine(timestamp + "; " + bitrate + "; " + fps + "; " + (int)(1f / Time.unscaledDeltaTime) + "; " + jitter);
                stream_writer.Flush();

                yield return new WaitForSecondsRealtime(samplingSpeed);
            }
            stream_writer.Close();
        }

        // 0 references doesn't mean it doesn't do anything
        public void OnApplicationQuit()
        {
            if (isLogging)
            {
                isLogging = false;
                stream_writer.WriteLine("Test ended: \t;" + System.DateTime.UtcNow.ToLocalTime().ToString("HH:mm:ss"));
                stream_writer.WriteLine("UsernameID: \t;" + webRTCModule.usernameID);
                stream_writer.Close();
            }
        }

        public void EndDataLogging()
        {
            if (isLogging)
            {
                isLogging = false;
                //StartCoroutine(GetText());
                stream_writer.WriteLine("Test ended: \t;" + System.DateTime.UtcNow.ToLocalTime().ToString("HH:mm:ss"));
                stream_writer.WriteLine("UsernameID: \t;" + webRTCModule.usernameID);
                stream_writer.Close();
            }
        }

        public string CalculateTime()
        {
            float minutes = Mathf.FloorToInt(timer / 60);
            float seconds = Mathf.FloorToInt(timer - minutes * 60);
            float miliseconds = Mathf.FloorToInt(timer * 1000);
            miliseconds = (miliseconds % 1000) / 10;
            string time = string.Format("{0:00}:{1:00}:{2:00}", minutes, seconds, miliseconds);
            //Debug.Log("Time: "+time);
            return time;
        }

        public long DateTimeToUnixMilliseconds(DateTime time)
        {
            return ((DateTimeOffset)time).ToUnixTimeMilliseconds();
        }


    }
}
