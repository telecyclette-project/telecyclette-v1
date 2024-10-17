using Telecyclette;
using System.IO;
using TMPro;
using UnityEngine;
using UnityEngine.SceneManagement;
using UnityEngine.Video;
using RenderHeads.Media.AVProVideo;

public class AppStart : MonoBehaviour
{

    // Drives, files & folders
    public static string fnin = "InputArg.txt";
    public static string fnVideo;
    public static string fnCoospo;
    public static string fnPoseOriginal;
    public static string fnEye;
    public static string fnGeoloc;
    public static string fnConn;

    // Misc var
    public static float horizontalOffset = 90f;

    public static uint ID;
    public static uint SESSION;
    public static uint GROUP;
    public static uint PHASE;
    public static uint maxDuration;
    public static uint gain;
    public static uint facility;

    public static double videoDur;

    public static double StartTime;
    public static double CurrentTime;

    private bool poseheadFlag = true;

    public static VideoPlayer myVideoplayer;
    public MediaPlayer mediaPlayer; // virker ikke med static ref. lav function call i speedControl for at tilgå funktionerne i dette script. eller find automatisk i Start()
    public string videoPath;

    // Start is called before the first frame update
    void Start() 
    {

        mediaPlayer = FindObjectOfType<MediaPlayer>();

        // Read input arg from file
        StreamReader fin = new StreamReader(fnin);
        fnVideo = fin.ReadLine();
        Debug.Log(fnVideo);
        fnCoospo = fin.ReadLine();
        Debug.Log(fnCoospo);
        fnPoseOriginal = fin.ReadLine();
        Debug.Log(fnPoseOriginal);
        fnEye = fin.ReadLine();
        Debug.Log(fnEye); 
        fnGeoloc = fin.ReadLine();
        Debug.Log(fnGeoloc);
        fnConn = fin.ReadLine();
        Debug.Log(fnConn);

        ID = uint.Parse(fin.ReadLine());
        Debug.Log("ID " + ID);
        SESSION = uint.Parse(fin.ReadLine());
        Debug.Log("SESSION " + SESSION);
        GROUP = uint.Parse(fin.ReadLine());
        Debug.Log("GROUP " + GROUP);
        PHASE = uint.Parse(fin.ReadLine());
        Debug.Log("PHASE " + PHASE);
        maxDuration = uint.Parse(fin.ReadLine());
        Debug.Log("Duration " + maxDuration);
        gain = uint.Parse(fin.ReadLine());
        Debug.Log("Gain " + gain);
        facility = uint.Parse(fin.ReadLine());
        Debug.Log("Facility " + facility);
        SpeedControl.videospeedcontrol = bool.Parse(fin.ReadLine());
        Debug.Log("Videospeedcontrol " + SpeedControl.videospeedcontrol);
        SpeedControl.fanspeedcontrol = bool.Parse(fin.ReadLine());
        Debug.Log("fanspeedcontrol " + SpeedControl.fanspeedcontrol);
        fin.Close();

        maxDuration = maxDuration * 60; // seconds

        videoPath = AppStart.fnVideo;  
        Debug.Log("Video path: " + videoPath);

        mediaPlayer.OpenVideoFromFile(MediaPlayer.FileLocation.AbsolutePathOrURL, videoPath, autoPlay: false);
        if (mediaPlayer.m_VideoPath != null)
        {
            Debug.Log("Video path loaded!");
        }

        mediaPlayer.Control.Play(); // ^ would suggest adding this as a public function.

        // Set and start video player
        //myVideoplayer = gameObject.GetComponent<VideoPlayer>();
        //myVideoplayer.url = AppStart.fnVideo;
        //myVideoplayer.Prepare();
        //myVideoplayer.Play();

        // Get initial time
        StartTime = Time.time;

    }

    // Update is called once per frame
    void FixedUpdate()
    {

        // Get current time
        CurrentTime = Time.time - StartTime;

        // Anchor initial horizontal offset to current heading
        /*
         * if (poseheadFlag && AugmentedGaze.poseHead.y != 0)
        {
            horizontalOffset = horizontalOffset + AugmentedGaze.poseHead.y;
            poseheadFlag = false;
            Debug.Log("Initial heading = " + AugmentedGaze.poseHead.y + " deg");
        }
        */

        // Gain change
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

        // Video speed control and toggle
        if (Input.GetKeyDown(KeyCode.F4))
        {
            SpeedControl.controlVideoSpeed = SpeedControl.controlVideoSpeed - 0.1f;
        }
        if (Input.GetKeyDown(KeyCode.F5))
        {
            SpeedControl.controlVideoSpeed = SpeedControl.controlVideoSpeed + 0.1f;
        }
        if (Input.GetKeyDown(KeyCode.F8))
        {
            SpeedControl.videospeedcontrol = !SpeedControl.videospeedcontrol;
        }

        // Fan speed control and toggle
        if (Input.GetKeyDown(KeyCode.F6))
        {
            SpeedControl.controlFanSpeed = SpeedControl.controlFanSpeed - 0.1f;
        }
        if (Input.GetKeyDown(KeyCode.F7))
        {
            SpeedControl.controlFanSpeed = SpeedControl.controlFanSpeed + 0.1f;
        }
        if (Input.GetKeyDown(KeyCode.F9))
        {
            SpeedControl.fanspeedcontrol = !SpeedControl.fanspeedcontrol;
        }

        // Video horizontal rotation offset
        RenderSettings.skybox.SetFloat("_Rotation", horizontalOffset);
        if (Input.GetKeyDown(KeyCode.F11))
        {
            horizontalOffset = horizontalOffset - 1f;
        }
        if (Input.GetKeyDown(KeyCode.F12))
        {
            horizontalOffset = horizontalOffset + 1f;
        }

        // Reload scene
        if (Input.GetKeyDown(KeyCode.F10))
        {
            SceneManager.LoadScene(SceneManager.GetActiveScene().name);
        }

        // Exit upon Esc keypress or maximum session duration
        if (Input.GetKeyDown(KeyCode.Escape) || Time.realtimeSinceStartup > maxDuration)
        {
            Exit();
        }

        // Video duration (doesn't work in Start)
        //videoDur = myVideoplayer.length;
        videoDur = mediaPlayer.Info.GetDurationMs() / 1000; 

        // Dashboard
        Dashboard();

        
    }

    public void StartVideo()
    {
        mediaPlayer.Control.Play();
    }

    // Dashboard
    [Header("Dashboard")]
    [SerializeField] private TextMeshProUGUI textDashoboard;
    private void Dashboard()
    {
        textDashoboard.text = "DASHBOARD (F10 to reset, Esc to exit)\n";
        textDashoboard.text = textDashoboard.text + "Cadence: " + SensorModule._cadence.ToString().Replace(",", ".") + " rpm" + "\n";
        textDashoboard.text = textDashoboard.text + "Heading: " + Mathf.Round((int)AugmentedGaze.poseHeadRot.y + AugmentedGaze.poseRigRot.y) + " deg\n";
        textDashoboard.text = textDashoboard.text + "Gain (F1/F2/F3): " + gain + "\n";
        textDashoboard.text = textDashoboard.text + "Clip speed (F4/F5, F8 toggle): " + SpeedControl.videoSpeed + " (" + SpeedControl.videospeedcontrol + ")\n";
        textDashoboard.text = textDashoboard.text + "Fan speed (F6/F7, F9 toggle): " + SpeedControl.fanSpeed + " (" + SpeedControl.fanspeedcontrol + ")\n";
        textDashoboard.text = textDashoboard.text + "Clip pan offset (F11/F12): " + horizontalOffset + " deg" + "\n";
        textDashoboard.text = textDashoboard.text + "Clip duration: " + Mathf.Round((uint)videoDur) + " sec\n";
        textDashoboard.text = textDashoboard.text + "Elapsed time: " + Mathf.Round((uint)CurrentTime) + " sec\n";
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

