using System.Collections;
using System.Collections.Generic;
using UnityEngine;
using TMPro;
using UnityEngine.UI;

public class SceneController : MonoBehaviour
{
    public KeyCode hideGUI = KeyCode.Space;
    public Canvas gui;
    public TextMeshProUGUI version;
    // Start is called before the first frame update
    void Start()
    {
        version.text = string.Format("Telecyclette version {0} (beta)", Application.version);
    }

    // Update is called once per frame
    void Update()
    {
        if (Input.GetKeyDown(hideGUI))
        {
            if(gui.enabled)
                gui.enabled = false;
            else
            {
                gui.enabled = true;
            }
        }
    }
}
