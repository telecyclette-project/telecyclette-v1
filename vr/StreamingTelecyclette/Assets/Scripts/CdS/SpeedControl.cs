using Telecyclette;
using UnityEngine;

public class SpeedControl : MonoBehaviour
{
 
    private const int samplingfreqCoospo = 1; // FixedUpdate sampling frequency (Hz)
    private const int nsamplesCoospo = 360000; // max number of samples for each trial (for example 1 hour at 1 Hz) 
    public const int nparCoospo = 3; // number of log elements for each Coospo sample (time, cadence, smoothed cadence)
    public static uint isampleCoospo = 0;
    public static float videoSpeed;
    public static float maxVideospeed = 1.5f;
    public static float minVideospeed = 0.4f;
    private float tupdate;
    public float tcad;
    public static float scad = 0f;
    public static float cadence = 0f;
    public static float averageCadence = 50f; // rpm
    public static float minCadence = averageCadence * minVideospeed;
    public static float maxCadenceforfan = 50f; // rpm
    public static float kCadence = 255f / maxCadenceforfan;
    public static float fanSpeed;
    public static float controlVideoSpeed = 0;
    public static float controlFanSpeed = 0;
    public static bool videospeedcontrol = false;
    public static bool fanspeedcontrol = false;
    private const long nnsamplesCoospo = nsamplesCoospo * samplingfreqCoospo * nparCoospo;
    public static float[] Coospoline = new float[nnsamplesCoospo];
    public bool sensorSwitch;
    //public FanManager fanManager;

    // Update is called once per frame
    private void FixedUpdate()
    {

        // Get current cadence
        tcad = (float)AppStart.CurrentTime;

        if (sensorSwitch)
        {
            cadence = SensorModule._cadence;
            scad = SensorModule._smoothedCadence;
        }
        else
        {
            //cadence = M2MqttUnity.Motolife.M2MqttTelecyclette._cadence;
            //scad = M2MqttUnity.Motolife.M2MqttTelecyclette._smoothedCadence;
        }

        // Sample cadence at samplingfreq        
        if (tcad >= tupdate)
        {
            
            // Log cadence
            Coospoline[isampleCoospo] = Mathf.Round(tcad);
            Coospoline[isampleCoospo + 1] = Mathf.Round(cadence); ;
            Coospoline[isampleCoospo + 2] = Mathf.Round(scad);
            //Debug.Log("Vector index= " + isampleCoospo + ", Tupdate= " + tupdate + " sec" + ", tcad= " + tcad + ", Current Time = " + AppStart.CurrentTime + ", Cadence = " + Coospoline[isampleCoospo + 1] + " rpm, Smoothed cadence = " + Coospoline[isampleCoospo + 2] + " rpm");
            //Debug.Log("Tcad= " + tcad + ", Current Time = " + AppStart.CurrentTime + ", Cadence = " + cadence + " rpm, Smoothed cadence = " + scad + " rpm");

            // Video speed control
            videoSpeed = 1.0f;
            if (videospeedcontrol)
            { 
                videoSpeed = scad / averageCadence + controlVideoSpeed;
                if (videoSpeed > maxVideospeed) { videoSpeed = maxVideospeed; }
                if (videoSpeed < minVideospeed) { videoSpeed = minVideospeed; }
                if (scad < minCadence) { videoSpeed = 0f; }
            }
            //Debug.Log("Video speed = " + videoSpeed + "x");
            //AppStart.myVideoplayer.playbackSpeed = videoSpeed;

            // Fan speed control
            fanSpeed = 1.0f;
            if (fanspeedcontrol)
            {
                fanSpeed = (scad * kCadence) + controlFanSpeed;
                if (fanSpeed > 255) { fanSpeed = 255; }
                //fanManager.fanSpeedCadence(fanSpeed);
            }
            //Debug.Log("Fan speed = " + fanSpeed + "x");

            // Update sampling
            isampleCoospo = isampleCoospo + nparCoospo;
            tupdate = tcad + 1f / (float)samplingfreqCoospo;

        }

    }

}

