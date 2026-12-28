using System.Collections;
using System.Collections.Generic;
using System.Net.Sockets;
using Telecylette.WebRTC;
using TMPro;
using UnityEngine;
using UnityEngine.UI;
using UnityEngine.Video;

public class SceneController : MonoBehaviour
{
    public KeyCode hideGUI = KeyCode.Space;
    public KeyCode flipView = KeyCode.F;
    public Canvas gui;
    public TextMeshProUGUI version;
    public GameObject sphere;
    private Vector3 scaleChange;

    //public GameObject videoTC;
    //public GameObject streamingTC;
    private bool TelecycletteSwitch = true;
    //public AudioSource source;

    // Start is called before the first frame update
    void Start()
    {
        /*
        // VideoTelecyclette GameObject
        videoTC = GameObject.Find("VideoTelecyclette");
        videoTC.SetActive(false); // otherwise login button does not work

        // --360-- GameObject
        streamingTC = GameObject.Find("-- 360 --");

        version.text = string.Format("Telecyclette version {0} (beta)", Application.version);
        scaleChange = new Vector3(sphere.transform.localScale.x*-1, sphere.transform.localScale.y, sphere.transform.localScale.z);
        */
    }

    // Update is called once per frame
    void Update()
    {
        /*
        // Toggle for VideoTelecyclette
        if (Input.GetKeyDown(KeyCode.V))
            TelecycletteSwitch = !TelecycletteSwitch;
 
        if (TelecycletteSwitch == true)
        {
            //if (DataLogging.isLogging) videoTC.SetActive(true);
            //streamingTC.SetActive(false);
            TelecycletteSwitch = !TelecycletteSwitch;
            //source = GetComponent<AudioSource>();
            //source.volume = 0.1f; // 0.0-1.0, you can change this at runtime
            //SetDirectAudioVolume(trackIndex,volume)

        }
        else
        {
            streamingTC.SetActive(true); // simply overlaid because otherwise video starts from scratch every time
        }

        if (Input.GetKeyDown(hideGUI))
        {
            if (gui.enabled)
                gui.enabled = false;
            else
                gui.enabled = true;
        }
        */

        if (Input.GetKeyDown(flipView))
        {
            if (sphere.transform.localScale.x > 0)
                sphere.transform.localScale = new Vector3(-sphere.transform.localScale.x, sphere.transform.localScale.y, sphere.transform.localScale.z) ;
            else
                sphere.transform.localScale = new Vector3(-sphere.transform.localScale.x, sphere.transform.localScale.y, sphere.transform.localScale.z);
        }
    }
}
