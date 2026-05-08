using Telecyclette;
using UnityEngine;
using System.Collections.Generic;

public class AugmentedGaze : MonoBehaviour
{

    private const float horizRotation = 0f;
    private const float vertRotation = 0f;

    private const float rad2deg = 180.0f / 3.14159f;
    const double headrear = 60;
    const double slope = 0.2;
    private double a;
    private double x0;
    private double y0;
    private double y;
    public static uint Gain = 1;

    public static GameObject myCamera;
    public static GameObject myRig;

    public static Vector3 poseHeadRot;
    public static Vector3 poseHeadTransl;
    public static Vector3 poseRigRot;

    public static List<double> InstTiming = new List<double>();
    public static List<Vector3> InstposeHeadRot = new List<Vector3>();
    public static List<Vector3> InstposeHeadTransl = new List<Vector3>();
    public static List<Vector3> InstposeRigRot = new List<Vector3>();

    // Start is called before the first frame update
    void Start()
    {

        // Set initial values for sigmoidal gain function
        a = headrear * 2;
        x0 = headrear / 2;
        y0 = a / (1 + System.Math.Exp(-slope * -x0));

        // Associate camera and rig
        myCamera = GameObject.Find("Main Camera");
        myRig = GameObject.Find("XRRig");

    }

    // Update is called once per frame
    void FixedUpdate()
    {

        // Read head pose
        poseHeadRot = Quaternion.ToEulerAngles(myCamera.transform.localRotation) * rad2deg; // rotation (deg)
        poseHeadTransl = myCamera.transform.position; // translation

        // Set augmented gaze
        Gain = AppStart.gain;
        if (Gain < 2) // natural gain
        {
            poseRigRot.y = horizRotation;
        }
        if (Gain == 2) // Linear gain (here x3)
        {
            poseRigRot.y = poseHeadRot.y * 2.0f + horizRotation;
        }
        if (Gain == 3) // Non-linear gain
        {
            y = a / (1 + System.Math.Exp(-slope * (System.Math.Abs(poseHeadRot.y) - x0))) - y0;
            if (poseHeadRot.y < 0) { y = -y; }
            poseRigRot.y = (float)y + horizRotation;
        }
        poseRigRot.x = 0f + vertRotation;
        poseRigRot.z = 0f;

        // Apply augmented gaze
        myRig.transform.eulerAngles = poseRigRot;

        if (AppStart.sessionData == true)
        {
            // Timing log (list)
            InstTiming.Add(AppStart.CurrentTime);

            // Original head pose-rotation log (list)
            InstposeHeadRot.Add(poseHeadRot);

            // Transformed head pose-rotation log (list)
            InstposeRigRot.Add(poseRigRot);

            // Original head pose2-translation log (list)
            InstposeHeadTransl.Add(poseHeadTransl);
        }
        //Debug.Log("Time = " + AppStart.CurrentTime + ", Original head pose = " + poseHeadRot + ", Transformed head pose = " + poseRigRot);

    }

}



