package com.keepscreenon;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * SystemUI hooks: in extreme mode, suppress the lock screen so it never appears
 * after an (already ignored) sleep signal.
 */
public final class KeyguardHooks {
    private static final String TAG = "KSO-Keyguard";

    private final XposedModule module;
    private final SharedPreferences preferences;
    private final HookConfig config;
    private final Handler handler;

    private KeyguardHooks(XposedModule module, SharedPreferences preferences) {
        this.module = module;
        this.preferences = preferences;
        this.config = HookConfig.from(preferences);
        HandlerThread thread = new HandlerThread("KSO-Keyguard");
        thread.start();
        this.handler = new Handler(thread.getLooper());
    }

    public static void install(XposedModule module, ClassLoader loader,
                               Context context, SharedPreferences preferences) {
        KeyguardHooks hooks = new KeyguardHooks(module, preferences);
        hooks.installInternal(loader);
    }

    private void installInternal(ClassLoader loader) {
        Class<?> mediator = Reflect.findClass(
                "com.android.systemui.keyguard.KeyguardViewMediator", loader);
        if (mediator == null) {
            log("KeyguardViewMediator unavailable");
        } else {
            int installed = 0;
            if (hookLock(mediator, "doKeyguardLocked")) {
                installed++;
            }
            if (hookLock(mediator, "showLocked")) {
                installed++;
            }
            log("Installed " + installed + " keyguard hooks");
        }
        preferences.registerOnSharedPreferenceChangeListener(
                (changed, key) -> handler.post(this::refresh));
        handler.post(this::refresh);
    }

    private boolean hookLock(Class<?> type, String name) {
        Method method = Reflect.findMethodAnyCount(type, name);
        if (method == null) {
            return false;
        }
        module.hook(method)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    config.refresh(module);
                    if (config.enabled() && config.extreme() && config.ignoreLock()) {
                        return Reflect.skipValue(method);
                    }
                    return chain.proceed();
                });
        return true;
    }

    private void refresh() {
        try {
            config.refresh(module);
        } catch (Throwable error) {
            log("Config refresh failed: " + error);
        }
    }

    private void log(String message) {
        Log.i(TAG, message);
        try {
            module.log(Log.INFO, TAG, message);
        } catch (Throwable ignored) {
        }
    }
}
