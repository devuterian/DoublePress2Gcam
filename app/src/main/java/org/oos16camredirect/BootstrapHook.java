package org.oos16camredirect;

import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class BootstrapHook implements IXposedHookLoadPackage {
    private static final String TAG = "OOS16CamRedirect";

    private static final String MODULE_PACKAGE = "org.oos16camredirect.module";

    private static final String SAFE_MODE_FILE = "/data/local/tmp/oos16_gcam_redirect.disable";
    private static final String MARKER_FILE = "/data/local/tmp/oos16_gcam_redirect.marker";

    private static final String OPLUS_CAMERA_ACTIVITY = "com.oplus.camera.Camera";
    private static final String SYSTEMUI_PACKAGE = "com.android.systemui";

    private static final String ACTION_SECURE = "android.media.action.STILL_IMAGE_CAMERA_SECURE";
    private static final String ACTION_NORMAL = "android.media.action.STILL_IMAGE_CAMERA";

    private static final long CAMERA_LAUNCH_WINDOW_MS = 3_000L;
    private static final long SECURE_SESSION_WINDOW_MS = 5 * 60_000L;
    private static final long TARGET_RESOLVE_CACHE_MS = 10 * 60_000L;

    private static final String[] SYSTEMUI_CLASSES = {
            "com.android.systemui.keyguard.domain.interactor.FromDozingTransitionInteractor",
            "com.android.systemui.keyguard.domain.interactor.KeyguardInteractor",
            "com.android.systemui.statusbar.phone.CentralSurfacesImpl",
            "com.android.systemui.statusbar.phone.StatusBarKeyguardViewManager",
            "com.android.systemui.keyguard.KeyguardViewMediator",
            "com.android.systemui.camera.CameraGestureHelper",
            "com.android.systemui.camera.CameraLauncher",
            "com.oplus.systemui.keyguard.OplusKeyguardViewMediator",
            "com.oplus.systemui.statusbar.phone.OplusCentralSurfaces",
    };

    private static volatile long lastCameraLaunchDetectedAt;
    private static volatile long lastSecureGCamSessionAt;
    private static volatile String lastSecureTargetPackage;
    private static volatile String lastSecureTargetActivity;
    private static volatile TargetCamera cachedLockedTarget;
    private static volatile TargetCamera cachedUnlockedTarget;
    private static volatile long cachedLockedTargetAt;
    private static volatile long cachedUnlockedTargetAt;
    private static volatile long cachedConfigUpdatedAt;
    private static volatile XSharedPreferences modulePreferences;
    private static final Object targetResolveLock = new Object();
    private static final Set<String> hookedMethods = new HashSet<>();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!isScopedPackage(lpparam.packageName)) {
            return;
        }

        log("bootstrap loaded package=" + lpparam.packageName + " process=" + lpparam.processName);

        if ("com.android.systemui".equals(lpparam.packageName)) {
            installSystemUiHooks(lpparam.classLoader);
            return;
        }

        if ("system".equals(lpparam.packageName) || "android".equals(lpparam.packageName)) {
            installSystemServerHooks(lpparam.classLoader);
            installContextImplFallback(lpparam.classLoader);
        }
    }

    private static boolean isScopedPackage(String packageName) {
        return "system".equals(packageName)
                || "android".equals(packageName)
                || SYSTEMUI_PACKAGE.equals(packageName);
    }

    private static void installSystemUiHooks(ClassLoader classLoader) {
        for (String className : SYSTEMUI_CLASSES) {
            hookCameraLaunchMarkers(classLoader, className);
        }
    }

    private static void installSystemServerHooks(ClassLoader classLoader) {
        hookActivityStarterExecute(classLoader);
        hookIntentLaunchMethods(classLoader, "com.android.server.wm.ActivityStartController");
        hookIntentLaunchMethods(classLoader, "com.android.server.wm.ActivityTaskManagerService");
        hookActivityRecordKeyguardMethods(classLoader);
    }

    private static void installContextImplFallback(ClassLoader classLoader) {
        try {
            Class<?> contextImpl = XposedHelpers.findClass("android.app.ContextImpl", classLoader);
            for (Method method : contextImpl.getDeclaredMethods()) {
                String name = method.getName();
                if (!"startActivity".equals(name) && !"startActivityAsUser".equals(name)) {
                    continue;
                }
                if (!hasIntentParameter(method)) {
                    continue;
                }
                hookIntentReplacement(method, "ContextImpl." + name, null);
            }
        } catch (Throwable t) {
            log("failed to hook ContextImpl fallback: " + t);
        }
    }

    private static void hookCameraLaunchMarkers(ClassLoader classLoader, String className) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, classLoader);
            log("SystemUI marker class found: " + className);
            for (Method method : clazz.getDeclaredMethods()) {
                String name = method.getName();
                if (!"onCameraLaunchDetected".equals(name)
                        && !"launchCamera".equals(name)
                        && !"onCameraLaunchGestureDetected".equals(name)) {
                    continue;
                }
                if (Modifier.isAbstract(method.getModifiers())) {
                    continue;
                }
                hookUnique(method, className + "#" + name, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        markCameraLaunchDetected(className + "#" + name);
                    }
                });
            }
        } catch (Throwable t) {
            log("SystemUI marker class missing " + className + ": " + t);
        }
    }

    private static void hookActivityStarterExecute(ClassLoader classLoader) {
        try {
            Class<?> clazz = XposedHelpers.findClass(
                    "com.android.server.wm.ActivityStarter", classLoader);
            for (Method method : clazz.getDeclaredMethods()) {
                if (!"execute".equals(method.getName())) {
                    continue;
                }
                hookUnique(method, "ActivityStarter.execute", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        tryReplaceActivityStarterIntent(param.thisObject, "ActivityStarter.execute");
                    }
                });
            }
        } catch (Throwable t) {
            log("failed to hook ActivityStarter.execute: " + t);
        }
    }

    private static void hookIntentLaunchMethods(ClassLoader classLoader, String className) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, classLoader);
            for (Method method : clazz.getDeclaredMethods()) {
                String lowered = method.getName().toLowerCase(Locale.US);
                if (!hasIntentParameter(method)) {
                    continue;
                }
                if (!lowered.contains("start")
                        && !lowered.contains("execute")
                        && !lowered.contains("activity")) {
                    continue;
                }
                hookIntentReplacement(method, className + "." + method.getName(), null);
            }
        } catch (Throwable t) {
            log("failed to hook intent launch methods for " + className + ": " + t);
        }
    }

    private static void hookActivityRecordKeyguardMethods(ClassLoader classLoader) {
        try {
            Class<?> clazz = XposedHelpers.findClass("com.android.server.wm.ActivityRecord", classLoader);
            for (Method method : clazz.getDeclaredMethods()) {
                String name = method.getName();
                if (!"canShowWhenLocked".equals(name)
                        && !"containsShowWhenLockedWindow".equals(name)) {
                    continue;
                }
                if (method.getParameterTypes().length != 0
                        || method.getReturnType() != Boolean.TYPE) {
                    continue;
                }
                hookUnique(method, "ActivityRecord." + name, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            if (Boolean.TRUE.equals(param.getResult())) {
                                return;
                            }
                            if (!shouldForceShowWhenLocked(param.thisObject)) {
                                return;
                            }
                            param.setResult(true);
                            log("force " + method.getName()
                                    + " for target camera activity="
                                    + targetActivityClassName(param.thisObject));
                        } catch (Throwable t) {
                            log("failed in ActivityRecord." + method.getName() + ": " + t);
                        }
                    }
                });
            }
        } catch (Throwable t) {
            log("failed to hook ActivityRecord keyguard methods: " + t);
        }
    }

    private static void hookIntentReplacement(Method method, String label, Object requestHint) {
        hookUnique(method, label, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object request = requestHint != null ? requestHint : findRequestObject(param.thisObject, param.args);
                replaceIntentArgs(param.args, request, label, findContext(param.thisObject, param.args));
            }
        });
    }

    private static void tryReplaceActivityStarterIntent(Object starter, String reason) {
        Object request = readField(starter, "mRequest");
        if (request == null) {
            request = readField(starter, "request");
        }
        Intent intent = findRequestIntent(starter, request);
        if (intent == null) {
            return;
        }

        Context context = findContext(starter, null);
        RedirectDecision decision = evaluateRedirect(intent, request, context, reason);
        if (!decision.shouldRedirect) {
            return;
        }

        Intent target = decision.targetIntent;
        if (replaceRequestIntent(starter, request, target)) {
            log("redirected via request intent replacement reason=" + reason
                    + " original=" + summarize(intent)
                    + " target=" + summarize(target)
                    + " locked=" + decision.locked);
        } else if (copyIntoIntent(intent, target)) {
            log("redirected via in-place intent mutation reason=" + reason
                    + " target=" + summarize(target)
                    + " locked=" + decision.locked);
        }
    }

    private static void replaceIntentArgs(
            Object[] args,
            Object request,
            String reason,
            Context context) {
        if (args == null) {
            return;
        }
        for (int i = 0; i < args.length; i++) {
            if (!(args[i] instanceof Intent)) {
                continue;
            }
            Intent original = (Intent) args[i];
            RedirectDecision decision = evaluateRedirect(original, request, context, reason);
            if (!decision.shouldRedirect) {
                continue;
            }
            args[i] = decision.targetIntent;
            log("redirected via arg replacement reason=" + reason
                    + " original=" + summarize(original)
                    + " target=" + summarize(decision.targetIntent)
                    + " locked=" + decision.locked);
        }
    }

    private static RedirectDecision evaluateRedirect(
            Intent original,
            Object request,
            Context context,
            String reason) {
        RedirectDecision decision = new RedirectDecision();
        decision.shouldRedirect = false;

        try {
            if (new File(SAFE_MODE_FILE).exists()) {
                return decision;
            }

            boolean originalOplusCamera = isStrictOplusCameraIntent(original);
            boolean targetPackageLaunch = isTargetPackageIntent(original);
            if (!originalOplusCamera && !targetPackageLaunch) {
                return decision;
            }

            Context resolvedContext = context != null ? context : findContext(request, null);
            if (resolvedContext == null) {
                log("skip redirect: context unavailable reason=" + reason);
                return decision;
            }

            if (originalOplusCamera) {
                if (!isTrustedDoublePowerLaunch(request)) {
                    log("skip redirect: untrusted launch source reason=" + reason
                            + " intent=" + summarize(original));
                    return decision;
                }
                decision.locked = isKeyguardLocked(resolvedContext);
                TargetCamera targetCamera = resolveTargetCamera(resolvedContext, decision.locked);
                if (targetCamera == null) {
                    log("skip redirect: no supported GCam target installed reason=" + reason);
                    return decision;
                }

                decision.targetIntent = buildTargetIntent(targetCamera, decision.locked);
                decision.shouldRedirect = true;
                if (decision.locked) {
                    markSecureGCamSession("initial redirect " + reason, targetCamera);
                }
                return decision;
            }

            if (targetPackageLaunch) {
                boolean locked = isKeyguardLocked(resolvedContext);
                log("observed target camera launch reason=" + reason
                        + " locked=" + locked
                        + " intent=" + summarize(original));
                return decision;
            }
        } catch (Throwable t) {
            log("redirect evaluation failed reason=" + reason + ": " + t);
        }
        return decision;
    }

    private static boolean isStrictOplusCameraIntent(Intent intent) {
        if (intent == null) {
            return false;
        }

        String action = intent.getAction();
        if (!ACTION_SECURE.equals(action) && !ACTION_NORMAL.equals(action)) {
            return false;
        }

        ComponentName component = intent.getComponent();
        String componentPackage = component != null ? component.getPackageName() : null;
        String explicitPackage = intent.getPackage();
        boolean oplusPackage = GCamTargetRegistry.OPLUS_CAMERA_PACKAGE.equals(componentPackage)
                || GCamTargetRegistry.OPLUS_CAMERA_PACKAGE.equals(explicitPackage);
        if (!oplusPackage) {
            return false;
        }

        if (ACTION_SECURE.equals(action) && component != null) {
            String className = component.getClassName();
            if (!OPLUS_CAMERA_ACTIVITY.equals(className)
                    && !className.endsWith(".Camera")) {
                log("secure intent component not primary camera: " + className);
            }
        }
        return true;
    }

    private static boolean isTargetPackageIntent(Intent intent) {
        if (intent == null) {
            return false;
        }
        String action = intent.getAction();
        if (!ACTION_SECURE.equals(action) && !ACTION_NORMAL.equals(action)) {
            return false;
        }
        ComponentName component = intent.getComponent();
        String componentPackage = component != null ? component.getPackageName() : null;
        String explicitPackage = intent.getPackage();
        return GCamTargetRegistry.isKnownTargetPackage(componentPackage)
                || GCamTargetRegistry.isKnownTargetPackage(explicitPackage);
    }

    private static boolean shouldForceShowWhenLocked(Object activityRecord) {
        if (activityRecord == null || !isRecentSecureGCamSession()) {
            return false;
        }
        String packageName = targetActivityPackageName(activityRecord);
        String className = targetActivityClassName(activityRecord);
        if (packageName == null || className == null) {
            return false;
        }
        return packageName.equals(lastSecureTargetPackage)
                && className.equals(lastSecureTargetActivity);
    }

    private static String targetActivityPackageName(Object activityRecord) {
        ComponentName componentName = readActivityComponent(activityRecord);
        if (componentName != null) {
            return componentName.getPackageName();
        }
        Object packageName = readField(activityRecord, "packageName");
        if (packageName instanceof String) {
            return (String) packageName;
        }
        ActivityInfo info = readActivityInfo(activityRecord);
        return info != null ? info.packageName : null;
    }

    private static String targetActivityClassName(Object activityRecord) {
        ComponentName componentName = readActivityComponent(activityRecord);
        if (componentName != null) {
            return componentName.getClassName();
        }
        ActivityInfo info = readActivityInfo(activityRecord);
        return info != null ? info.name : null;
    }

    private static ComponentName readActivityComponent(Object activityRecord) {
        Object component = readField(activityRecord, "mActivityComponent");
        if (component instanceof ComponentName) {
            return (ComponentName) component;
        }
        component = readField(activityRecord, "component");
        if (component instanceof ComponentName) {
            return (ComponentName) component;
        }
        Object intent = readField(activityRecord, "intent");
        if (intent instanceof Intent) {
            return ((Intent) intent).getComponent();
        }
        intent = readField(activityRecord, "mIntent");
        if (intent instanceof Intent) {
            return ((Intent) intent).getComponent();
        }
        return null;
    }

    private static ActivityInfo readActivityInfo(Object activityRecord) {
        Object info = readField(activityRecord, "info");
        if (info instanceof ActivityInfo) {
            return (ActivityInfo) info;
        }
        info = readField(activityRecord, "activityInfo");
        return info instanceof ActivityInfo ? (ActivityInfo) info : null;
    }

    private static boolean isTrustedDoublePowerLaunch(Object request) {
        String callingPackage = firstNonEmpty(
                readStringField(request, "callingPackage"),
                readStringField(request, "mCallingPackage"));
        String realCallingPackage = firstNonEmpty(
                readStringField(request, "realCallingPackage"),
                readStringField(request, "mRealCallingPackage"));

        if (SYSTEMUI_PACKAGE.equals(callingPackage)
                || SYSTEMUI_PACKAGE.equals(realCallingPackage)) {
            return true;
        }

        long markerAge = SystemClock.elapsedRealtime() - readSharedCameraLaunchMarker();
        return markerAge >= 0L && markerAge <= CAMERA_LAUNCH_WINDOW_MS;
    }

    private static void markCameraLaunchDetected(String source) {
        long marker = SystemClock.elapsedRealtime();
        lastCameraLaunchDetectedAt = marker;
        writeSharedCameraLaunchMarker(marker);
        log("camera launch marker set source=" + source
                + " ageMs=0 windowMs=" + CAMERA_LAUNCH_WINDOW_MS);
    }

    private static void writeSharedCameraLaunchMarker(long elapsedRealtime) {
        writeMarkerFile(MARKER_FILE, elapsedRealtime, "shared camera marker");
    }

    private static void markSecureGCamSession(String source, TargetCamera targetCamera) {
        lastSecureGCamSessionAt = SystemClock.elapsedRealtime();
        lastSecureTargetPackage = targetCamera.packageName;
        lastSecureTargetActivity = targetCamera.activityName;
        log("secure GCam session marker set source=" + source
                + " target=" + targetCamera.componentName()
                + " windowMs=" + SECURE_SESSION_WINDOW_MS);
    }

    private static boolean isRecentSecureGCamSession() {
        long markerAge = SystemClock.elapsedRealtime() - lastSecureGCamSessionAt;
        return markerAge >= 0L && markerAge <= SECURE_SESSION_WINDOW_MS;
    }

    private static void writeMarkerFile(String path, long elapsedRealtime, String label) {
        try (FileOutputStream outputStream = new FileOutputStream(path, false)) {
            outputStream.write(Long.toString(elapsedRealtime).getBytes(StandardCharsets.UTF_8));
            outputStream.flush();
        } catch (Throwable t) {
            log("failed to write " + label + ": " + t);
        }
    }

    private static long readSharedCameraLaunchMarker() {
        return readMarkerFile(MARKER_FILE, lastCameraLaunchDetectedAt);
    }

    private static long readMarkerFile(String path, long fallback) {
        try {
            File markerFile = new File(path);
            if (!markerFile.exists()) {
                return fallback;
            }
            try (FileInputStream inputStream = new FileInputStream(markerFile)) {
                byte[] buffer = new byte[32];
                int read = inputStream.read(buffer);
                if (read <= 0) {
                    return fallback;
                }
                String value = new String(buffer, 0, read, StandardCharsets.UTF_8).trim();
                long sharedMarker = Long.parseLong(value);
                return Math.max(fallback, sharedMarker);
            }
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static Intent buildTargetIntent(TargetCamera targetCamera, boolean locked) {
        Intent intent = new Intent(targetCamera.action);
        intent.setComponent(new ComponentName(targetCamera.packageName, targetCamera.activityName));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        if (locked) {
            intent.addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        }
        return intent;
    }

    private static TargetCamera resolveTargetCamera(Context context, boolean locked) {
        long now = SystemClock.elapsedRealtime();
        long configUpdatedAt = readConfigUpdatedAt();
        TargetCamera cachedTarget = locked ? cachedLockedTarget : cachedUnlockedTarget;
        long cachedAt = locked ? cachedLockedTargetAt : cachedUnlockedTargetAt;
        if (cachedTarget != null
                && cachedConfigUpdatedAt == configUpdatedAt
                && now - cachedAt <= TARGET_RESOLVE_CACHE_MS) {
            if (cachedTarget == TargetCamera.MISSING) {
                return null;
            }
            return cachedTarget;
        }

        synchronized (targetResolveLock) {
            cachedTarget = locked ? cachedLockedTarget : cachedUnlockedTarget;
            cachedAt = locked ? cachedLockedTargetAt : cachedUnlockedTargetAt;
            now = SystemClock.elapsedRealtime();
            configUpdatedAt = readConfigUpdatedAt();
            if (cachedTarget != null
                    && cachedConfigUpdatedAt == configUpdatedAt
                    && now - cachedAt <= TARGET_RESOLVE_CACHE_MS) {
                if (cachedTarget == TargetCamera.MISSING) {
                    return null;
                }
                return cachedTarget;
            }

            TargetCamera resolvedTarget = resolveTargetCameraUncached(context, locked);
            cacheTargetCamera(locked, resolvedTarget, now, configUpdatedAt);
            return resolvedTarget;
        }
    }

    private static void cacheTargetCamera(
            boolean locked,
            TargetCamera targetCamera,
            long cachedAt,
            long configUpdatedAt) {
        TargetCamera cacheValue = targetCamera != null ? targetCamera : TargetCamera.MISSING;
        if (locked) {
            cachedLockedTarget = cacheValue;
            cachedLockedTargetAt = cachedAt;
        } else {
            cachedUnlockedTarget = cacheValue;
            cachedUnlockedTargetAt = cachedAt;
        }
        cachedConfigUpdatedAt = configUpdatedAt;
        log("cached GCam target locked=" + locked
                + " target=" + (targetCamera != null ? targetCamera.componentName() : "missing")
                + " ttlMs=" + TARGET_RESOLVE_CACHE_MS);
    }

    private static TargetCamera resolveTargetCameraUncached(Context context, boolean locked) {
        PackageManager packageManager = context.getPackageManager();
        String preferredAction = locked ? ACTION_SECURE : ACTION_NORMAL;
        String fallbackAction = locked ? ACTION_NORMAL : ACTION_SECURE;

        TargetCamera configuredTarget = resolveConfiguredTargetCamera(packageManager, locked);
        if (configuredTarget != null) {
            return configuredTarget;
        }

        TargetCamera targetCamera = resolveCandidateTargetCamera(packageManager, preferredAction);
        if (targetCamera != null) {
            return targetCamera;
        }
        targetCamera = resolveCandidateTargetCamera(packageManager, fallbackAction);
        if (targetCamera != null) {
            return targetCamera;
        }

        targetCamera = resolveInstalledGCamHandler(packageManager, preferredAction);
        if (targetCamera != null) {
            return targetCamera;
        }
        return resolveInstalledGCamHandler(packageManager, fallbackAction);
    }

    private static TargetCamera resolveCandidateTargetCamera(
            PackageManager packageManager,
            String action) {
        for (String packageName : GCamTargetRegistry.TARGET_PACKAGE_CANDIDATES) {
            TargetCamera targetCamera = resolveActivityForPackage(packageManager, packageName, action);
            if (targetCamera != null) {
                return targetCamera;
            }
        }
        return null;
    }

    private static TargetCamera resolveConfiguredTargetCamera(
            PackageManager packageManager,
            boolean locked) {
        XSharedPreferences preferences = getModulePreferences();
        if (preferences == null) {
            return null;
        }

        String packageName =
                preferences.getString(GCamTargetRegistry.PREF_TARGET_PACKAGE, null);
        if (packageName == null || packageName.isEmpty()) {
            return null;
        }

        String preferredAction = locked ? ACTION_SECURE : ACTION_NORMAL;
        String fallbackAction = locked ? ACTION_NORMAL : ACTION_SECURE;

        TargetCamera targetCamera = resolveActivityForPackage(
                packageManager, packageName, preferredAction);
        if (targetCamera != null) {
            return targetCamera;
        }

        targetCamera = resolveActivityForPackage(
                packageManager, packageName, fallbackAction);
        if (targetCamera != null) {
            return targetCamera;
        }

        log("configured GCam target unavailable package=" + packageName);
        return null;
    }

    private static long readConfigUpdatedAt() {
        XSharedPreferences preferences = getModulePreferences();
        if (preferences == null) {
            return 0L;
        }
        try {
            return preferences.getLong(GCamTargetRegistry.PREF_UPDATED_AT, 0L);
        } catch (Throwable t) {
            log("failed to read module preferences timestamp: " + t);
            return 0L;
        }
    }

    private static XSharedPreferences getModulePreferences() {
        try {
            XSharedPreferences preferences = modulePreferences;
            if (preferences == null) {
                preferences = new XSharedPreferences(
                        MODULE_PACKAGE, GCamTargetRegistry.PREFS_NAME);
                modulePreferences = preferences;
            } else if (preferences.hasFileChanged()) {
                preferences.reload();
                log("reloaded module preferences");
            }
            return preferences;
        } catch (Throwable t) {
            log("failed to open module preferences: " + t);
            return null;
        }
    }

    private static TargetCamera resolveActivityForPackage(
            PackageManager packageManager,
            String packageName,
            String action) {
        try {
            Intent intent = new Intent(action);
            intent.setPackage(packageName);
            List<ResolveInfo> activities = packageManager.queryIntentActivities(intent, 0);
            if (activities == null) {
                return null;
            }
            for (ResolveInfo resolveInfo : activities) {
                ActivityInfo activityInfo = resolveInfo != null ? resolveInfo.activityInfo : null;
                if (activityInfo == null || activityInfo.name == null) {
                    continue;
                }
                if (!packageName.equals(activityInfo.packageName)) {
                    continue;
                }
                TargetCamera targetCamera =
                        new TargetCamera(packageName, activityInfo.name, action);
                log("resolved GCam target via intent action=" + action
                        + " target=" + targetCamera.componentName());
                return targetCamera;
            }
        } catch (Throwable t) {
            log("target resolve failed package=" + packageName
                    + " action=" + action + ": " + t);
        }
        return null;
    }

    private static TargetCamera resolveInstalledGCamHandler(
            PackageManager packageManager,
            String action) {
        try {
            List<ResolveInfo> activities =
                    packageManager.queryIntentActivities(new Intent(action), 0);
            if (activities == null) {
                return null;
            }
            for (ResolveInfo resolveInfo : activities) {
                ActivityInfo activityInfo = resolveInfo != null ? resolveInfo.activityInfo : null;
                if (activityInfo == null
                        || activityInfo.packageName == null
                        || activityInfo.name == null) {
                    continue;
                }
                if (GCamTargetRegistry.OPLUS_CAMERA_PACKAGE.equals(activityInfo.packageName)) {
                    continue;
                }
                String label = loadActivityLabel(packageManager, activityInfo);
                if (!GCamTargetRegistry.looksLikeGCamTarget(activityInfo.packageName, label)) {
                    continue;
                }
                TargetCamera targetCamera =
                        new TargetCamera(activityInfo.packageName, activityInfo.name, action);
                log("resolved GCam target via installed handler action=" + action
                        + " label=" + label
                        + " target=" + targetCamera.componentName());
                return targetCamera;
            }
        } catch (Throwable t) {
            log("installed GCam handler resolve failed action=" + action + ": " + t);
        }
        return null;
    }

    private static String loadActivityLabel(
            PackageManager packageManager,
            ActivityInfo activityInfo) {
        try {
            CharSequence label = activityInfo.loadLabel(packageManager);
            if (label != null) {
                return label.toString();
            }
        } catch (Throwable ignored) {
        }
        try {
            CharSequence label = activityInfo.applicationInfo.loadLabel(packageManager);
            if (label != null) {
                return label.toString();
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static boolean isKeyguardLocked(Context context) {
        try {
            KeyguardManager keyguardManager =
                    (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            return keyguardManager != null
                    && (keyguardManager.isKeyguardLocked() || keyguardManager.isDeviceLocked());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean replaceRequestIntent(Object starter, Object request, Intent target) {
        if (request != null) {
            if (writeField(request, "intent", target)) {
                return true;
            }
            if (writeField(request, "mIntent", target)) {
                return true;
            }
        }
        if (starter != null) {
            if (writeField(starter, "mIntent", target)) {
                return true;
            }
            if (writeField(starter, "intent", target)) {
                return true;
            }
        }
        return false;
    }

    private static boolean copyIntoIntent(Intent original, Intent target) {
        if (original == null || target == null) {
            return false;
        }
        original.setAction(target.getAction());
        original.setComponent(target.getComponent());
        original.setPackage(target.getPackage());
        original.setFlags(target.getFlags());
        original.replaceExtras(target.getExtras());
        return true;
    }

    private static Intent findRequestIntent(Object starter, Object request) {
        Object intent = readField(request, "intent");
        if (intent == null) {
            intent = readField(request, "mIntent");
        }
        if (intent == null && starter != null) {
            intent = readField(starter, "mIntent");
        }
        if (intent == null && starter != null) {
            intent = readField(starter, "intent");
        }
        return intent instanceof Intent ? (Intent) intent : null;
    }

    private static Object findRequestObject(Object receiver, Object[] args) {
        if (receiver != null) {
            Object request = readField(receiver, "mRequest");
            if (request != null) {
                return request;
            }
            request = readField(receiver, "request");
            if (request != null) {
                return request;
            }
        }
        if (args != null) {
            for (Object arg : args) {
                if (arg == null) {
                    continue;
                }
                String name = arg.getClass().getName();
                if (name.contains("ActivityStarter$Request")
                        || name.endsWith("$Request")
                        || name.contains("ActivityStartController$")) {
                    return arg;
                }
            }
        }
        return receiver;
    }

    private static Context findContext(Object receiver, Object[] args) {
        if (receiver instanceof Context) {
            return (Context) receiver;
        }
        Object context = readField(receiver, "mContext");
        if (context instanceof Context) {
            return (Context) context;
        }
        Object service = readField(receiver, "mService");
        context = readField(service, "mContext");
        if (context instanceof Context) {
            return (Context) context;
        }
        Object supervisor = readField(receiver, "mSupervisor");
        service = readField(supervisor, "mService");
        context = readField(service, "mContext");
        if (context instanceof Context) {
            return (Context) context;
        }
        if (args != null) {
            for (Object arg : args) {
                if (arg instanceof Context) {
                    return (Context) arg;
                }
            }
        }
        return null;
    }

    private static void hookUnique(Method method, String label, XC_MethodHook hook) {
        String signature = method.getDeclaringClass().getName() + "#" + method.getName()
                + Arrays.toString(method.getParameterTypes());
        if (!hookedMethods.add(signature)) {
            return;
        }
        try {
            method.setAccessible(true);
            XposedBridge.hookMethod(method, hook);
            log("hooked " + label + " -> " + method);
        } catch (Throwable t) {
            hookedMethods.remove(signature);
            log("failed to hook " + label + ": " + t);
        }
    }

    private static boolean hasIntentParameter(Method method) {
        for (Class<?> type : method.getParameterTypes()) {
            if (Intent.class.isAssignableFrom(type)) {
                return true;
            }
        }
        return false;
    }

    private static Object readField(Object receiver, String name) {
        if (receiver == null || name == null) {
            return null;
        }
        Class<?> clazz = receiver.getClass();
        while (clazz != null) {
            try {
                Field field = clazz.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(receiver);
            } catch (Throwable ignored) {
                clazz = clazz.getSuperclass();
            }
        }
        return null;
    }

    private static String readStringField(Object receiver, String name) {
        Object value = readField(receiver, name);
        return value instanceof String ? (String) value : null;
    }

    private static boolean writeField(Object receiver, String name, Object value) {
        if (receiver == null || name == null) {
            return false;
        }
        Class<?> clazz = receiver.getClass();
        while (clazz != null) {
            try {
                Field field = clazz.getDeclaredField(name);
                field.setAccessible(true);
                field.set(receiver, value);
                return true;
            } catch (Throwable ignored) {
                clazz = clazz.getSuperclass();
            }
        }
        return false;
    }

    private static String firstNonEmpty(String first, String second) {
        if (first != null && !first.isEmpty()) {
            return first;
        }
        if (second != null && !second.isEmpty()) {
            return second;
        }
        return null;
    }

    private static String summarize(Intent intent) {
        if (intent == null) {
            return "null";
        }
        return "Intent{action=" + intent.getAction()
                + ", component=" + intent.getComponent()
                + ", package=" + intent.getPackage()
                + ", flags=0x" + Integer.toHexString(intent.getFlags()) + "}";
    }

    private static void log(String message) {
        XposedBridge.log(TAG + ": " + message);
    }

    private static final class RedirectDecision {
        boolean shouldRedirect;
        boolean locked;
        Intent targetIntent;
    }

    private static final class TargetCamera {
        static final TargetCamera MISSING = new TargetCamera("", "", "");

        final String packageName;
        final String activityName;
        final String action;

        TargetCamera(String packageName, String activityName, String action) {
            this.packageName = packageName;
            this.activityName = activityName;
            this.action = action;
        }

        String componentName() {
            return packageName + "/" + activityName;
        }
    }
}
