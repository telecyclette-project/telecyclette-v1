using System.Collections;
using System.Collections.Generic;
using UnityEngine;
using System.IO;
using UnityEngine.Networking;

namespace Telecylette.WebRTC
{   
    public class DataLogging : MonoBehaviour
    {
        [Header("Settings")]

        [Range(0.001f,1.0f)]
        [SerializeField] private float samplingSpeed;
        private string path;
        private bool isLogging;
        //private VideoSceneManager videoSceneManager;
        private StreamWriter stream_writer;
        [SerializeField] private WebRTCModule webRTCModule;
        public static float timer;

        [Header("Logging variables")]
        [SerializeField] private float jitter;
        [SerializeField] private float fps;
        [SerializeField] private float bitrate;

        void Start()
        {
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
            timer += Time.deltaTime;

        }



        public void BeginTest()
        {
            isLogging = true;
            StartCoroutine(BeginLogging());
        }

        private IEnumerator BeginLogging()
        {
            string dir = "Datalog/" + System.DateTime.UtcNow.ToLocalTime().ToString("dd MMMM, yyyy - HH.mm.ss") + ".txt";

            stream_writer = new StreamWriter(dir, true);
            stream_writer.WriteLine("Test started: " + System.DateTime.UtcNow.ToLocalTime().ToString("HH.mm.ss"));
            stream_writer.WriteLine("Time:\tBitrate:\tWebRTC FPS:\t System FPS \tJitter:");

            yield return new WaitForSecondsRealtime(samplingSpeed);

            while (isLogging)
            {
                stream_writer.WriteLine(CalculateTime() + "; " + bitrate +"; " + fps + "; " + (int)(1f / Time.unscaledDeltaTime) + "; " + jitter);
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
                stream_writer.WriteLine("test ended: " + System.DateTime.UtcNow.ToLocalTime().ToString("HH:mm:ss"));
                stream_writer.Close();
            }
        }

        public void EndDataLogging()
        {
            if (isLogging)
            {
                isLogging = false;
                //StartCoroutine(GetText());
                stream_writer.WriteLine("test ended: " + System.DateTime.UtcNow.ToLocalTime().ToString("HH:mm:ss"));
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


    }
}
