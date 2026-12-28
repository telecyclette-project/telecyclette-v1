using UnityEngine;

[ExecuteAlways]
public class RearViewMirror360 : MonoBehaviour
{
    private const float ASPECT = 16f / 9f;
    private const string MIRROR_NAME = "__RearViewMirror_World";
    private const string CAMERA_NAME = "__RearViewCamera_World";

    // ================= FRONTAL WINDOW =================

    [Header("Frontal window")]
    [Range(5f, 3000f)]
    public float windowSizePercent = 1000f;

    [Range(-1000f, 1000f)]
    public float windowHorizontalOffsetPercent = 200f;

    [Range(-1000f, 1000f)]
    public float windowVerticalOffsetPercent = 200f;

    // ================= REAR SPACE =================

    [Header("Rear space")]
    [Range(5f, 300f)]
    public float rearSizePercent = 140f;

    [Range(-100f, 100f)]
    public float rearHorizontalOffsetPercent = 20f;

    [Range(-100f, 100f)]
    public float rearVerticalOffsetPercent = -20f;

    // ================= WORLD PLACEMENT =================

    [Header("World placement")]
    public Vector3 mirrorWorldPosition = new Vector3(0f, 1.6f, 2f);
    public Vector3 mirrorWorldEuler = Vector3.zero;

    // ================= RENDERING =================

    [Header("Rendering")]
    public int textureResolution = 1024;

    // ================= REFERENCES =================

    [Header("Reference (do not animate)")]
    public float referenceWindowHeight = 0.4f; // meters
    public float referenceRearFOV = 60f;        // degrees

    // ================= INTERNAL =================

    private Transform mirrorQuad;
    private Camera rearCamera;
    private RenderTexture rearTexture;
    private int lastResolution = -1;

    // ==================================================

    void OnEnable()
    {
        FindOrCreateObjects();
        ApplyAll();
    }

    void LateUpdate()
    {
        if (!mirrorQuad || !rearCamera) return;

        if (textureResolution != lastResolution)
            RecreateRenderTexture();

        ApplyAll();
    }

    void OnDisable()
    {
        Cleanup();
    }

    void OnDestroy()
    {
        Cleanup();
    }

    // ================= APPLY =================

    void ApplyAll()
    {
        ApplyMirrorTransform();
        ApplyRearCameraProjection();
        ApplyRearCameraTransform();
    }

    void ApplyMirrorTransform()
    {
        float height = referenceWindowHeight * (windowSizePercent / 100f);
        float width = height * ASPECT;

        float xOffset = (windowHorizontalOffsetPercent / 100f) * (width * 0.5f);
        float yOffset = (windowVerticalOffsetPercent / 100f) * (height * 0.5f);

        mirrorQuad.position = mirrorWorldPosition
                              + mirrorQuad.right * xOffset
                              + mirrorQuad.up * yOffset;

        mirrorQuad.rotation = Quaternion.Euler(mirrorWorldEuler);
        mirrorQuad.localScale = new Vector3(width, height, 1f);
    }

    void ApplyRearCameraProjection()
    {
        float fov = referenceRearFOV * (rearSizePercent / 100f);
        rearCamera.aspect = ASPECT;
        rearCamera.fieldOfView = Mathf.Clamp(fov, 5f, 179f);
    }

    void ApplyRearCameraTransform()
    {
        rearCamera.transform.position = mirrorQuad.position;

        Quaternion baseRotation =
            mirrorQuad.rotation * Quaternion.Euler(0f, 180f, 0f);

        float yawOffset =
            (rearHorizontalOffsetPercent / 100f) * (rearCamera.fieldOfView * 0.5f);

        float pitchOffset =
            (rearVerticalOffsetPercent / 100f) * (rearCamera.fieldOfView * 0.5f);

        rearCamera.transform.rotation =
            baseRotation * Quaternion.Euler(pitchOffset, yawOffset, 0f);
    }

    // ================= OBJECT LIFECYCLE =================

    void FindOrCreateObjects()
    {
        // Mirror
        GameObject mirrorGO = GameObject.Find(MIRROR_NAME);
        if (!mirrorGO)
        {
            mirrorGO = GameObject.CreatePrimitive(PrimitiveType.Quad);
            mirrorGO.name = MIRROR_NAME;
            DestroyImmediate(mirrorGO.GetComponent<Collider>());
        }
        mirrorQuad = mirrorGO.transform;

        // Camera
        GameObject camGO = GameObject.Find(CAMERA_NAME);
        if (!camGO)
        {
            camGO = new GameObject(CAMERA_NAME);
            rearCamera = camGO.AddComponent<Camera>();
        }
        else
        {
            rearCamera = camGO.GetComponent<Camera>();
        }

        RecreateRenderTexture();

        var r = mirrorQuad.GetComponent<MeshRenderer>();
        if (!r.sharedMaterial || r.sharedMaterial.shader.name != "Unlit/Texture")
            r.sharedMaterial = new Material(Shader.Find("Unlit/Texture"));

        r.sharedMaterial.mainTexture = rearTexture;
    }

    void Cleanup()
    {
        if (rearTexture)
        {
            rearCamera.targetTexture = null;
            rearTexture.Release();
            DestroyImmediate(rearTexture);
            rearTexture = null;
        }

        if (Application.isPlaying) return;

        // Only destroy objects in Edit Mode
        GameObject mirrorGO = GameObject.Find(MIRROR_NAME);
        if (mirrorGO) DestroyImmediate(mirrorGO);

        GameObject camGO = GameObject.Find(CAMERA_NAME);
        if (camGO) DestroyImmediate(camGO);
    }

    void RecreateRenderTexture()
    {
        lastResolution = textureResolution;

        if (rearTexture)
        {
            rearCamera.targetTexture = null;
            rearTexture.Release();
            DestroyImmediate(rearTexture);
        }

        rearTexture = new RenderTexture(textureResolution, textureResolution, 16);
        rearTexture.Create();
        rearCamera.targetTexture = rearTexture;
    }
}
