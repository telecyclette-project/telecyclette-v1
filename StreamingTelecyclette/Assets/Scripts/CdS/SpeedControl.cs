using Telecyclette;
using UnityEngine;
using RenderHeads.Media.AVProVideo;

public class SpeedControl : MonoBehaviour
{
 
    private float samplingfreqCoospo = 1; // FixedUpdate sampling frequency (Hz)
    private const int nsamplesCoospo = 3600; // max number of samples for each trial (1 hour at 1 Hz) 
    public const int nparCoospo = 3; // number of log elements for each Coospo sample (time, cadence, smoothed cadence)
    public static uint isampleCoospo = 0;
    private float tsec;
    private float tcad;
    private float scad;
    public float cadence;
    public static float fanSpeed;
    public static float videoSpeed;
    public static float controlVideoSpeed = 0;
    public static float controlFanSpeed = 0;
    public static bool videospeedcontrol = false;
    public static bool fanspeedcontrol = false;
    private const long nnsamplesCoospo = nsamplesCoospo * nparCoospo;
    public static float[] Coospoline = new float[nnsamplesCoospo];
    private AppStart appstart;

   private void Start()
    {
        appstart = FindObjectOfType<AppStart>();
    }

    // Update is called once per frame
    private void FixedUpdate()
    {

        // Get current cadence
        tcad = (float)AppStart.CurrentTime;
        cadence = SensorModule._cadence;
        scad = SensorModule._smoothedCadence;

        // Sample cadence at samplingfreq        
        if (tcad >= tsec)
        {
            
            // Log cadence
            Coospoline[isampleCoospo] = Mathf.Round(tcad * 1000);
            Coospoline[isampleCoospo + 1] = Mathf.Round(cadence * 1000); ;
            Coospoline[isampleCoospo + 2] = Mathf.Round(scad * 1000);
            Debug.Log("Vector index= " + isampleCoospo + ", Tsec= " + tsec + " sec" + ", tcad= " + tcad + ", Current Time = " + AppStart.CurrentTime + ", Cadence = " + Coospoline[isampleCoospo + 1] + " rpm, Smoothed cadence = " + Coospoline[isampleCoospo + 2] + " rpm");

            // Video speed control (TO CALIBRATE)
            videoSpeed = 1.0f;
            if (videospeedcontrol)
            {
                videoSpeed = scad + controlVideoSpeed;
            }
            Debug.Log("Video speed = " + videoSpeed + "x");
            appstart.mediaPlayer.Control.SetPlaybackRate(videoSpeed);
            //AppStart.myVideoplayer.playbackSpeed = videoSpeed;  

            // Fan speed control (TO DO)
            fanSpeed = 1.0f;
            if (fanspeedcontrol)
            {
                fanSpeed = scad + controlFanSpeed;
            }
            Debug.Log("Fan speed = " + fanSpeed + "x");
            // [Launch Bicocca function here...]

            // Update sampling
            isampleCoospo = isampleCoospo + nparCoospo;
            tsec = tcad + samplingfreqCoospo;

        }

    }

}

