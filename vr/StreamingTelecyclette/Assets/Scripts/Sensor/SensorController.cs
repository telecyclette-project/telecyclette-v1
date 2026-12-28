using UnityEngine;
using System.Collections;
using System.Collections.Generic;

public class SensorController : MonoBehaviour
{    
    [SerializeField] private float currentSpeed = 0;
    [Header("Sensor Settings")]
    [SerializeField] public float speedMultiplier = 1f;
    [SerializeField] private bool useAccelerationAndDeceleration = true;    
    [SerializeField] private float accelerationConstant = 3f;
    [SerializeField] private float decelerationConstant = 3f;
    [SerializeField] private bool bothDirectionsGoForward = false;
    private float sensorInput;
    private float currentSpeedTarget;

    public const float kMetersPerRev = 3 * 2.154f;
    
    [Header("Sensor Specs")]
    private CadenceDisplay cadenceDisplay;
    private SpeedDisplay speedDisplay;
    public bool cadenceSensorConnected = false;
    public bool speedSensorConnected = false;
    public int sensorID;
    private float cadenceToSpeed;
    public bool autopilot = false;


    [Header("Moving Average")]
    [Tooltip("Use smooth if the signal is poor (as a moving average)")]
    public bool smoothSensorSignal = true;
    public MovingAverage movingAverage;


    private void Start()
    {
        cadenceDisplay = GetComponent<CadenceDisplay>();
        speedDisplay = GetComponent<SpeedDisplay>();
    }

    private void Awake()
    {
        DontDestroyOnLoad(gameObject);
    }

    private void FixedUpdate()
    {
        GetSensorSpeed();
        CalculateCurrentVelocity();
    }
    
    private void GetSensorSpeed()
    {
        if (cadenceDisplay.connected)
        {
            cadenceSensorConnected = true;

            if (smoothSensorSignal)
                sensorInput = ((2 * Mathf.PI * 0.6f) / 60) * movingAverage.movingAverage * speedMultiplier * Time.deltaTime;
            else
                sensorInput = ((2 * Mathf.PI * 0.6f) / 60) * cadenceDisplay.cadence * speedMultiplier * Time.deltaTime;
        } 
        else if (speedDisplay.connected)
        {
            speedSensorConnected = true;

            if(smoothSensorSignal)
                sensorInput = movingAverage.movingAverage * speedMultiplier * Time.deltaTime;
            else
                sensorInput = speedDisplay.speed * speedMultiplier * Time.deltaTime;
        }
        else
        {
            cadenceSensorConnected = false;
            speedSensorConnected = false;
        }
    }

    private void CalculateCurrentVelocity()
    {
        if (useAccelerationAndDeceleration)
        {
            if (bothDirectionsGoForward) 
                currentSpeedTarget = Mathf.Abs(sensorInput); 
            else 
                currentSpeedTarget = sensorInput;

            currentSpeed = currentSpeed + Mathf.Max((currentSpeedTarget - currentSpeed) * accelerationConstant, -decelerationConstant) * Time.fixedDeltaTime;
        }
        else
        {
            if (bothDirectionsGoForward) 
                currentSpeed = Mathf.Abs(sensorInput);       
            else 
                currentSpeed = sensorInput;
        }
    }

    public float GetCurrentSpeed()
    {
        if (!autopilot)
            return currentSpeed;
        else
            return 0.05f * speedMultiplier; // auto speed
    }

    public void AutopilotOff()
    {
        autopilot = false;
    }
}
