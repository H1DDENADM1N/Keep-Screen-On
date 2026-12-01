package com.keepscreenon;

import android.content.Context;
import android.content.SharedPreferences;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

public final class ConfigPublisher {
    private static XposedService service;
    private static boolean registered;

    private ConfigPublisher() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
            @Override
            public void onServiceBind(XposedService bound) {
                service = bound;
            }

            @Override
            public void onServiceDied(XposedService dead) {
                if (service == dead) {
                    service = null;
                }
            }
        });
    }

    public static boolean isConnected() {
        return service != null;
    }

    public static void publish(Context context, ModuleConfig config) {
        config.save(context);
        XposedService current = service;
        if (current == null) {
            return;
        }
        SharedPreferences preferences = current.getRemotePreferences(ModuleConfig.PREFS);
        preferences.edit()
                .putBoolean(ModuleConfig.KEY_ENABLED, config.enabled)
                .putInt(ModuleConfig.KEY_MODE, config.mode)
                .putInt(ModuleConfig.KEY_BRIGHTNESS, config.brightnessPercent)
                .putBoolean(ModuleConfig.KEY_IGNORE_KEYS, config.ignoreKeys)
                .putBoolean(ModuleConfig.KEY_IGNORE_LOCK, config.ignoreLock)
                .apply();
        RemoteConfigStore.publish(current, config);
    }
}
