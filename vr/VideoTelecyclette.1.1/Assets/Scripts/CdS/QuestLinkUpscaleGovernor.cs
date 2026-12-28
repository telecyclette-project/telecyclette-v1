using System;
using System.Reflection;
using UnityEngine;
using UnityEngine.XR;

public static class QuestLinkUpscaleGovernor
{
    [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
    public static void InstallQuestLinkUpscaleGovernor()
    {
        // -------- Tunables --------
        const int preferredUpscale = 2;
        const int maxUpscale = 4;
        const float downshiftMs = 12.5f;
        const float upshiftMs = 9.0f;
        const int checkEveryNFrames = 20;
        const int coolDownFrames = 240;
        const int stableFramesToUpshift = 240;

        QualitySettings.vSyncCount = 0;
        Application.targetFrameRate = 72;

        // -------- Reflection helpers --------
        static int GetUpscale(Component c)
        {
            var t = c.GetType();
            foreach (var f in t.GetFields(BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic))
            {
                if ((f.FieldType == typeof(int) || f.FieldType.IsEnum) &&
                    f.Name.IndexOf("upscale", StringComparison.OrdinalIgnoreCase) >= 0)
                {
                    var v = f.GetValue(c);
                    return v is int i ? i : Convert.ToInt32(v);
                }
            }
            foreach (var p in t.GetProperties(BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic))
            {
                if (!p.CanRead) continue;
                if ((p.PropertyType == typeof(int) || p.PropertyType.IsEnum) &&
                    p.Name.IndexOf("upscale", StringComparison.OrdinalIgnoreCase) >= 0)
                {
                    var v = p.GetValue(c, null);
                    return v is int i ? i : Convert.ToInt32(v);
                }
            }
            return -1;
        }

        static bool SetUpscale(Component c, int value)
        {
            var t = c.GetType();
            foreach (var f in t.GetFields(BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic))
            {
                if ((f.FieldType == typeof(int) || f.FieldType.IsEnum) &&
                    f.Name.IndexOf("upscale", StringComparison.OrdinalIgnoreCase) >= 0)
                {
                    try
                    {
                        f.SetValue(c, f.FieldType == typeof(int)
                            ? (object)value
                            : Enum.ToObject(f.FieldType, value));
                        return true;
                    }
                    catch { }
                }
            }
            foreach (var p in t.GetProperties(BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic))
            {
                if (!p.CanWrite) continue;
                if ((p.PropertyType == typeof(int) || p.PropertyType.IsEnum) &&
                    p.Name.IndexOf("upscale", StringComparison.OrdinalIgnoreCase) >= 0)
                {
                    try
                    {
                        p.SetValue(c, p.PropertyType == typeof(int)
                            ? (object)value
                            : Enum.ToObject(p.PropertyType, value), null);
                        return true;
                    }
                    catch { }
                }
            }
            return false;
        }

        // -------- Governor state --------
        int lastChangeFrame = -999999;
        int stableGoodFrames = 0;
        int cachedUpscale = -1;

        FrameTiming[] timings = new FrameTiming[1];

        Application.onBeforeRender += () =>
        {
            if (Time.frameCount % checkEveryNFrames != 0)
                return;

            float gpuMs = -1f;

            FrameTimingManager.CaptureFrameTimings();
            if (FrameTimingManager.GetLatestTimings(1, timings) > 0)
            {
                gpuMs = (float)(timings[0].gpuFrameTime / 1_000_000.0);
            }

            if (gpuMs <= 0f)
                return; // no timing info → do nothing safely

            bool inCooldown = (Time.frameCount - lastChangeFrame) < coolDownFrames;
            int desired = cachedUpscale > 0 ? cachedUpscale : preferredUpscale;

            if (!inCooldown)
            {
                if (gpuMs > downshiftMs)
                {
                    desired = 2;
                    stableGoodFrames = 0;
                }
                else if (gpuMs < upshiftMs)
                {
                    stableGoodFrames += checkEveryNFrames;
                    if (stableGoodFrames >= stableFramesToUpshift)
                        desired = maxUpscale;
                }
                else
                {
                    stableGoodFrames = 0;
                    desired = preferredUpscale;
                }
            }

            foreach (var mb in Resources.FindObjectsOfTypeAll<MonoBehaviour>())
            {
                if (mb == null) continue;

                var name = mb.GetType().Name;
                if (!name.Contains("Upscaler", StringComparison.OrdinalIgnoreCase) &&
                    !name.Contains("AVPro", StringComparison.OrdinalIgnoreCase))
                    continue;

                int current = GetUpscale(mb);
                if (current <= 0) continue;

                if (Time.frameCount == 60) { SetUpscale(mb, 2); Debug.Log("[QuestLinkUpscaleGovernor] Forced upscale x2 at frame 60 (test)."); }

                cachedUpscale = current;

                int clamped = Mathf.Clamp(desired, 1, maxUpscale);
                if (clamped != current && !inCooldown)
                {
                    if (SetUpscale(mb, clamped))
                    {
                        lastChangeFrame = Time.frameCount;
                        cachedUpscale = clamped;
                        stableGoodFrames = 0;
                        Debug.Log($"[QuestLinkUpscaleGovernor] GPU {gpuMs:F1} ms → upscale x{clamped}");
                    }
                }
            }
        };

        Debug.Log("[QuestLinkUpscaleGovernor] Installed (FrameTimingManager-based).");
    }
}

