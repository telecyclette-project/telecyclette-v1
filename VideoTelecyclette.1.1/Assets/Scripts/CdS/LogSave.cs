using Telecyclette;
using System.IO;
using UnityEngine;

public class LogSave : MonoBehaviour
{
 
    private static Vector3 thispose1;
    private static Vector3 thispose2;
    private static Vector3 thispose3;
    public static bool dataSaved = false;

    void OnDestroy()
    {

        if (!dataSaved)
        {

            // Save Cadence
            using (StreamWriter stream = new (AppStart.fnCoospo))
            for (uint i = SpeedControl.nparCoospo; i < SpeedControl.isampleCoospo - SpeedControl.nparCoospo + 1; i = i + SpeedControl.nparCoospo)
            {
                stream.Write(SpeedControl.Coospoline[i] * 1000 + ", " + SpeedControl.Coospoline[i + 1] * 1000 + ", " + SpeedControl.Coospoline[i + 2] * 1000 + "\n");
                //Debug.Log("SAVING on " + AppStart.fnCoospo + ": i = " + i + ", Time = " + SpeedControl.Coospoline[SpeedControl.isampleCoospo] + ", Cadence = " + SpeedControl.Coospoline[SpeedControl.isampleCoospo + 1] + " rpm, SMoothed cadence = " + SpeedControl.Coospoline[SpeedControl.isampleCoospo + 2] + " rpm");
            }
            Debug.Log("Cadence data saved in " + AppStart.fnCoospo);

            if (AppStart.PHASE == 2 && AppStart.GROUP > 1) // (treatmemnt phase; groups 2, 3 and 4)
            {

                // Save Pose
                double[] InstantaneousTiming = AugmentedGaze.InstTiming.ToArray(); // Time
                Vector3[] InstantaneousposeCamera = AugmentedGaze.InstposeHeadRot.ToArray(); // Head rotation
                Vector3[] InstantaneousposeRig = AugmentedGaze.InstposeRigRot.ToArray(); // Rig rotation
                Vector3[] InstantaneousposeCamera2 = AugmentedGaze.InstposeHeadTransl.ToArray(); // Head translation 
                StreamWriter foutposeCamera = new StreamWriter(AppStart.fnPoseOriginal);
                for (int i = 0; i < InstantaneousTiming.Length; i++)
                {
                    thispose1 = InstantaneousposeCamera[i];
                    thispose2 = InstantaneousposeRig[i];
                    thispose3 = InstantaneousposeCamera2[i];
                    foutposeCamera.WriteLine(InstantaneousTiming[i] + " " + thispose1.x + " " + thispose1.y + " " + thispose1.z + " " + thispose2.x + " " + thispose2.y + " " + thispose2.z + " " + thispose3.x + " " + thispose3.y + " " + thispose3.z);
                }
                foutposeCamera.Close();
                Debug.Log("Pose data saved in " + AppStart.fnPoseOriginal);


                // Save Eye tracking data
                // *** Emil provide data here from EyeTracking script...
                Debug.Log("Eye tracking data saved in " + AppStart.fnEye);

            }

            if (AppStart.PHASE == 2 && AppStart.GROUP > 2) // (treatment phase; groups 3 and 4)
            {

                // Save Video clip
                // *** Emil provide clip here from WebRTCstreaming script...
                Debug.Log("Video clip saved in " + AppStart.fnVideo);


                // Save Geoloc data
                // *** Sergio-Emil provide data here...
                Debug.Log("Geoloc data saved in " + AppStart.fnGeoloc);


                // Save Connection quality data
                // *** Sergio-Emil provide data here...
                Debug.Log("Connection quality data saved in " + AppStart.fnConn);

            }


            dataSaved = true;

    }

}

}

