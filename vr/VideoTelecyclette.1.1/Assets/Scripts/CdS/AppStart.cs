using Telecyclette;
using System.IO;
using TMPro;
using UnityEngine;
using UnityEngine.SceneManagement;
using UnityEngine.Video;
using UnityEngine.XR;

public class AppStart : MonoBehaviour
{

    // Drives, files & folders
    public static string fnin = "InputArg.txt";

    private string folderVideo;
    private string fnVideo1;
    public static string fnVideo;
    public static string fnCoospo;
    public static string fnPoseOriginal;
    public static string fnEye;
    public static string fnGeoloc;
    public static string fnConn;

    // Misc var
    public static float exposure = 1.1f;
    public static float horizontalOffset = 90f;

    public static float horizontalUserOffset;

    public static uint ID;
    public static uint SESSION;
    public static uint GROUP;
    public static uint PHASE;
    public static uint maxDuration;
    public static uint gain;
    public static uint facility;

    public static double StartTime;
    public static double CurrentTime;
    private static double RealTime;

    private bool poseheadFlag = true;
    private static bool sessionstartFlag = false;

    public static double videoDur;
    /*
    public bool videoisPlaying;
    private bool videoSwitch1 = true;
    private bool videoSwitch2 = true;
    public ulong videoFrames = 1000;
    public ulong currentFrame = 1;
    */

    public static VideoPlayer myVideoplayer;

    public GameObject RearView;

    // Start is called before the first frame update
    void Start() 
    {

        // Read input arg from file
        StreamReader fin = new StreamReader(fnin);
        folderVideo = fin.ReadLine();
        UnityEngine.Debug.Log(folderVideo); 
        fnVideo1 = fin.ReadLine();
        UnityEngine.Debug.Log(fnVideo1);
        fnCoospo = fin.ReadLine();
        UnityEngine.Debug.Log(fnCoospo);
        fnPoseOriginal = fin.ReadLine();
        UnityEngine.Debug.Log(fnPoseOriginal);
        fnEye = fin.ReadLine();
        UnityEngine.Debug.Log(fnEye); 
        fnGeoloc = fin.ReadLine();
        UnityEngine.Debug.Log(fnGeoloc);
        fnConn = fin.ReadLine();
        UnityEngine.Debug.Log(fnConn);
        maxDuration = uint.Parse(fin.ReadLine());
        UnityEngine.Debug.Log("Duration " + maxDuration);
        ID = uint.Parse(fin.ReadLine());
        UnityEngine.Debug.Log("ID " + ID);
        SESSION = uint.Parse(fin.ReadLine());
        UnityEngine.Debug.Log("SESSION " + SESSION);
        GROUP = uint.Parse(fin.ReadLine());
        UnityEngine.Debug.Log("GROUP " + GROUP);
        PHASE = uint.Parse(fin.ReadLine());
        UnityEngine.Debug.Log("PHASE " + PHASE);
        facility = uint.Parse(fin.ReadLine());
        UnityEngine.Debug.Log("Facility " + facility);
        gain = uint.Parse(fin.ReadLine());
        UnityEngine.Debug.Log("Gain " + gain);
        SpeedControl.videospeedcontrol = bool.Parse(fin.ReadLine());
        UnityEngine.Debug.Log("Videospeedcontrol " + SpeedControl.videospeedcontrol);
        SpeedControl.fanspeedcontrol = bool.Parse(fin.ReadLine());
        UnityEngine.Debug.Log("fanspeedcontrol " + SpeedControl.fanspeedcontrol);
        fin.Close();

        maxDuration = maxDuration * 60; // seconds

        // Set and start video player
        myVideoplayer = gameObject.GetComponent<VideoPlayer>();
        fnVideo = fnVideo1;
        myVideoplayer.url = folderVideo + fnVideo1;

        myVideoplayer.Prepare();
        myVideoplayer.Stop();

        if (GROUP == 1 || PHASE == 1)
        {
            myVideoplayer.Play();

            // Get initial time
            StartTime = Time.time;

            sessionstartFlag = true;

            RealTime = 0f;
        }
        
        if (sessionstartFlag == true)
        {
            myVideoplayer.Play();
        }
    }

    // Update is called once per frame
    void FixedUpdate()
    {

        if (Input.GetKeyDown(KeyCode.Space) && !sessionstartFlag && GROUP > 1 && PHASE == 2)
        {
            // Set and start video player
            myVideoplayer.Play();

            // Get initial time
            StartTime = Time.time;

            sessionstartFlag = true;

            RealTime = Time.realtimeSinceStartup;
        }
        
        // Get current time
        CurrentTime = Time.time - StartTime;

        // Video horizontal rotation offset
        RenderSettings.skybox.SetFloat("_Rotation", horizontalOffset);
        if (Input.GetKeyDown(KeyCode.LeftArrow))
        {
            horizontalOffset = horizontalOffset - 10f;
        }
        if (Input.GetKeyDown(KeyCode.RightArrow))
        {
            horizontalOffset = horizontalOffset + 10f;
        }
        horizontalUserOffset = horizontalOffset - 90.0f;

        // Augmented gaze change
        if (Input.GetKeyDown(KeyCode.F1))
        {
            gain = 1;
        }
        if (Input.GetKeyDown(KeyCode.F2))
        {
            gain = 2;
        }
        if (Input.GetKeyDown(KeyCode.F3))
        {
            gain = 3;
        }

        // Video speed toggle and control
        if (Input.GetKeyDown(KeyCode.F4))
        {
            SpeedControl.videospeedcontrol = !SpeedControl.videospeedcontrol;
        }
        if (Input.GetKeyDown(KeyCode.F5))
        {
            SpeedControl.controlVideoSpeed = SpeedControl.controlVideoSpeed - 0.5f;
        }
        if (Input.GetKeyDown(KeyCode.F6))
        {
            SpeedControl.controlVideoSpeed = SpeedControl.controlVideoSpeed + 0.5f;
        }

        // Fan speed toggle and control
        if (Input.GetKeyDown(KeyCode.F7))
        {
            SpeedControl.fanspeedcontrol = !SpeedControl.fanspeedcontrol;
        }
        if (Input.GetKeyDown(KeyCode.F8))
        {
            SpeedControl.controlFanSpeed = SpeedControl.controlFanSpeed - 30f;
        }
        if (Input.GetKeyDown(KeyCode.F9))
        {
            SpeedControl.controlFanSpeed = SpeedControl.controlFanSpeed + 30f;
        }

        // Video exposure 
        RenderSettings.skybox.SetFloat("_Exposure", exposure);
        if (Input.GetKeyDown(KeyCode.F10))
        {
            exposure = exposure - .05f;
        }
        if (Input.GetKeyDown(KeyCode.F11))
        {
            exposure = exposure + .05f;
        }

        // Reload scene (restart)
        if (Input.GetKeyDown(KeyCode.F12))
        {
            if (SpeedControl.videospeedcontrol) { SpeedControl.videoSpeed = 0f; }
            if (SpeedControl.fanspeedcontrol) { SpeedControl.fanSpeed = 0f; }
            SceneManager.LoadScene(SceneManager.GetActiveScene().name);
            sessionstartFlag = true;
        }

        if (Input.GetKeyDown(KeyCode.R))
        {
            if (RearView != null)
            {
                RearView.SetActive(!RearView.activeSelf);
            }
        }
        // Exit upon Esc keypress or maximum session duration
        if (Input.GetKeyDown(KeyCode.Escape) || (Time.realtimeSinceStartup - RealTime) > maxDuration)
        {
            Exit();
        }

        /*
        // Recenter scene (frontal re-alignment)
        if (Input.GetKeyDown(KeyCode.F11))
        {
            InputTracking.Recenter();
            //XRInputSubsystem.TryRecenter();
        }
        */

        /*
        // Anchor initial horizontal offset to current heading
        if (poseheadFlag && AugmentedGaze.poseHeadRot.y != 0)
        {
            horizontalOffset = horizontalOffset + AugmentedGaze.poseHeadRot.y;
            poseheadFlag = false;
            Debug.Log("Initial heading = " + AugmentedGaze.poseHeadRot.y + " deg");
        }
        */

        // Clip duration
        videoDur = myVideoplayer.length;

        // Dashboard
        Dashboard();

    }

    // Dashboard
    [Header("Dashboard")]
    [SerializeField] private TextMeshProUGUI textDashoboard;
    private void Dashboard()
    {
        //textDashoboard.text = "<mark=#ffff00aa> ";
        textDashoboard.text = "";
        //textDashoboard.text = textDashoboard.text + "Video: " + fnVideo + "\n";
        //textDashoboard.text = textDashoboard.text + "Rotazione della Testa: " + Mathf.Round((int)AugmentedGaze.poseHeadRot.y) + " / " + Mathf.Round((int)AugmentedGaze.poseRigRot.y + AugmentedGaze.poseHeadRot.y) + " deg\n";
        //textDashoboard.text = textDashoboard.text + "Rotazione della Testa: " + Mathf.Round((int)AugmentedGaze.poseHeadRot.y) + " deg\n";
        textDashoboard.text = textDashoboard.text + "Sessione Iniziata (Barra Spaziatrice per Iniziare): " + sessionstartFlag + "\n";
        textDashoboard.text = textDashoboard.text + "Cadenza: " + SensorModule._cadence.ToString("f1").Replace(",", ".") + " rpm" + "\n";
        textDashoboard.text = textDashoboard.text + "Tempo Passato: " + ((Time.realtimeSinceStartup - RealTime)/60f).ToString("f1") + " min\n";
        textDashoboard.text = textDashoboard.text + "\n";
        //textDashoboard.text = textDashoboard.text + "Rotazione Video (Freccetta destra/sinistra): " + horizontalUserOffset + " deg" + "\n";
        textDashoboard.text = textDashoboard.text + "Sguardo Aumentato: " + gain + "\n";
        textDashoboard.text = textDashoboard.text + "Velocità Video (F4 attivare/disattivare): " + (SpeedControl.videoSpeed).ToString("f3") + " (" + SpeedControl.videospeedcontrol + ")\n";
        //textDashoboard.text = textDashoboard.text + "Velocità Ventola (F7 attivare/disattivare): " + (SpeedControl.fanSpeed).ToString("f0") + " (" + SpeedControl.fanspeedcontrol + ")\n";
        textDashoboard.text = textDashoboard.text + "Ventola (F7 attivare/disattivare): " + SpeedControl.fanSpeed + " " + SpeedControl.fanspeedcontrol + "\n";
        textDashoboard.text = textDashoboard.text + "Luminosità (F10/F11 diminuire/aumentare): " + exposure.ToString("f2") + "\n";
        //textDashoboard.text = textDashoboard.text + "Recenter: F11\n";
        textDashoboard.text = textDashoboard.text + "Riavvio: F12\n";
        textDashoboard.text = textDashoboard.text + "Uscire: Esc\n";
    }

    void Exit()
    {

#if UNITY_EDITOR
        UnityEditor.EditorApplication.isPlaying = false;
#else
        Application.Quit();
#endif

    }

}

