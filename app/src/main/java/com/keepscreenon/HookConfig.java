package com.keepscreenon;

import android.content.SharedPreferences;

import java.util.Properties;

import io.github.libxposed.api.XposedModule;

public final class HookConfig {
    private volatile boolean enabled;
    private volatile int mode;
    private volatile int brightnessPercent;
    private volatile boolean ignoreKeys;
    private volatile boolean ignoreLock;

    private HookConfig(SharedPreferences preferences) {
        this.enabled = preferences.getBoolean(ModuleConfig.KEY_ENABLED, true);
        this.mode = preferences.getInt(ModuleConfig.KEY_MODE, ModuleConfig.MODE_KEEP_AWAKE);
        this.brightnessPercent = preferences.getInt(ModuleConfig.KEY_BRIGHTNESS, 100);
        this.ignoreKeys = preferences.getBoolean(ModuleConfig.KEY_IGNORE_KEYS, true);
        this.ignoreLock = preferences.getBoolean(ModuleConfig.KEY_IGNORE_LOCK, true);
    }

    public static HookConfig from(SharedPreferences preferences) {
        return new HookConfig(preferences);
    }

    public void refresh(XposedModule module) {
        Properties values = RemoteConfigStore.read(module);
        if (values == null) {
            return;
        }
        try {
            enabled = Boolean.parseBoolean(values.getProperty(
                    ModuleConfig.KEY_ENABLED, Boolean.toString(enabled)));
            mode = Integer.parseInt(values.getProperty(
                    ModuleConfig.KEY_MODE, Integer.toString(mode)));
            brightnessPercent = Integer.parseInt(values.getProperty(
                    ModuleConfig.KEY_BRIGHTNESS, Integer.toString(brightnessPercent)));
            ignoreKeys = Boolean.parseBoolean(values.getProperty(
                    ModuleConfig.KEY_IGNORE_KEYS, Boolean.toString(ignoreKeys)));
            ignoreLock = Boolean.parseBoolean(values.getProperty(
                    ModuleConfig.KEY_IGNORE_LOCK, Boolean.toString(ignoreLock)));
        } catch (RuntimeException ignored) {
        }
    }

    public boolean enabled() {
        return enabled;
    }

    public int mode() {
        return mode;
    }

    public boolean extreme() {
        return mode == ModuleConfig.MODE_EXTREME;
    }

    public int brightnessPercent() {
        return Math.max(0, Math.min(100, brightnessPercent));
    }

    public boolean ignoreKeys() {
        return ignoreKeys;
    }

    public boolean ignoreLock() {
        return ignoreLock;
    }
}
