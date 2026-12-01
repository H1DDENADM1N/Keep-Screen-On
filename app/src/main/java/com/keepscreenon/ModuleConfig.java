package com.keepscreenon;

import android.content.Context;
import android.content.SharedPreferences;

public final class ModuleConfig {
    public static final String PREFS = "keep_screen_on";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_MODE = "mode";
    public static final String KEY_BRIGHTNESS = "brightness";
    public static final String KEY_IGNORE_KEYS = "ignore_keys";
    public static final String KEY_IGNORE_LOCK = "ignore_lock";

    public static final int MODE_KEEP_AWAKE = 0;
    public static final int MODE_EXTREME = 1;

    public boolean enabled = true;
    public int mode = MODE_KEEP_AWAKE;
    public int brightnessPercent = 100;
    public boolean ignoreKeys = true;
    public boolean ignoreLock = true;

    public static ModuleConfig load(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        ModuleConfig config = new ModuleConfig();
        config.enabled = preferences.getBoolean(KEY_ENABLED, true);
        config.mode = preferences.getInt(KEY_MODE, MODE_KEEP_AWAKE);
        config.brightnessPercent = preferences.getInt(KEY_BRIGHTNESS, 100);
        config.ignoreKeys = preferences.getBoolean(KEY_IGNORE_KEYS, true);
        config.ignoreLock = preferences.getBoolean(KEY_IGNORE_LOCK, true);
        return config;
    }

    public void save(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_MODE, mode)
                .putInt(KEY_BRIGHTNESS, brightnessPercent)
                .putBoolean(KEY_IGNORE_KEYS, ignoreKeys)
                .putBoolean(KEY_IGNORE_LOCK, ignoreLock)
                .apply();
    }
}
