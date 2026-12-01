package com.keepscreenon;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

public final class ModuleMain extends XposedModule {
    private static final String TAG = "KSO";
    private static final String SYSTEM_UI = "com.android.systemui";

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        log("Loaded in " + param.getProcessName()
                + ", system_server=" + param.isSystemServer());
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (!param.isFirstPackage()) {
            return;
        }
        String packageName = param.getPackageName();
        if (!SYSTEM_UI.equals(packageName)) {
            return;
        }
        SharedPreferences preferences = remotePreferences();
        if (preferences == null) {
            return;
        }
        Context context = currentContext(packageName);
        if (context == null) {
            log("Application context unavailable for " + packageName);
            return;
        }
        KeyguardHooks.install(this, param.getClassLoader(), context, preferences);
    }

    @Override
    public void onSystemServerStarting(SystemServerStartingParam param) {
        SharedPreferences preferences = remotePreferences();
        if (preferences == null) {
            return;
        }
        Context context = currentContext(null);
        if (context == null) {
            log("System context unavailable");
            return;
        }
        SystemHooks.install(this, param.getClassLoader(), context, preferences);
    }

    private SharedPreferences remotePreferences() {
        try {
            return getRemotePreferences(ModuleConfig.PREFS);
        } catch (Throwable error) {
            log("Remote preferences unavailable: " + error);
            return null;
        }
    }

    private static Context currentContext(String packageName) {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object thread = activityThread.getMethod("currentActivityThread").invoke(null);
            Object application = activityThread.getMethod("getApplication").invoke(thread);
            if (application instanceof Context) {
                return (Context) application;
            }
            Context systemContext = (Context) activityThread.getMethod("getSystemContext")
                    .invoke(thread);
            if (packageName == null || systemContext == null) {
                return systemContext;
            }
            return systemContext.createPackageContext(packageName, 0);
        } catch (Throwable error) {
            return null;
        }
    }

    private void log(String message) {
        Log.i(TAG, message);
        try {
            log(Log.INFO, TAG, message);
        } catch (Throwable ignored) {
        }
    }
}
