package org.oos16camredirect;

import java.util.Locale;

final class GCamTargetRegistry {
    static final String PREFS_NAME = "gcam_power_tap";
    static final String PREF_TARGET_PACKAGE = "target_package";
    static final String PREF_UPDATED_AT = "updated_at";

    static final String OPLUS_CAMERA_PACKAGE = "com.oplus.camera";

    static final String[] TARGET_PACKAGE_CANDIDATES = {
            "org.codeaurora.snapcam",
            "com.ss.android.ugc.aweme",
            "com.google.android.GoogleCameraEng",
            "com.google.android.GoogleCamera",
            "com.google.android.GoogleCameraCameight",
            "com.google.android.GoogleCameraUrnyx",
            "com.google.android.GoogleCameraWichaya",
            "com.google.android.GoogleCameraMGC",
            "com.google.android.GoogleCameraLMC",
            "com.google.android.apps.camera",
            "com.agc.gcam89",
            "com.agc.gcam88",
            "com.agc.gcam87",
            "com.shamim.cam",
            "com.shamimgcam88.cam",
            "com.samsung.sgc88",
            "com.samsung.agc.gcam87",
            "com.samsung.android.scan3d",
            "com.samsung.android.ruler",
            "com.meitu.meiyancamera",
    };

    private GCamTargetRegistry() {
    }

    static boolean isKnownTargetPackage(String packageName) {
        return contains(TARGET_PACKAGE_CANDIDATES, packageName)
                || looksLikeGCamPackage(packageName);
    }

    private static boolean contains(String[] values, String value) {
        if (value == null) {
            return false;
        }
        for (String candidate : values) {
            if (value.equals(candidate)) {
                return true;
            }
        }
        return false;
    }

    static boolean looksLikeGCamTarget(String packageName, String label) {
        return looksLikeGCamPackage(packageName) || looksLikeGCamLabel(label);
    }

    private static boolean looksLikeGCamPackage(String packageName) {
        if (packageName == null) {
            return false;
        }
        String normalized = packageName.toLowerCase(Locale.US);
        return normalized.startsWith("com.google.android.googlecamera")
                || normalized.startsWith("com.agc.")
                || normalized.startsWith("com.shamim.")
                || normalized.startsWith("com.samsung.agc.")
                || normalized.startsWith("com.samsung.sgc")
                || normalized.contains("gcam")
                || normalized.contains("googlecamera")
                || normalized.contains("pixelcamera");
    }

    private static boolean looksLikeGCamLabel(String label) {
        if (label == null) {
            return false;
        }
        String normalized = label.toLowerCase(Locale.US);
        return normalized.contains("gcam")
                || normalized.contains("google camera")
                || normalized.contains("pixel camera")
                || normalized.contains("sgcam")
                || normalized.contains("agc")
                || normalized.contains("mgc")
                || normalized.contains("lmc")
                || normalized.contains("camstellar");
    }
}
