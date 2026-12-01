package com.keepscreenon;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

/**
 * Forces manual screen brightness while the module is enabled and restores the user's original
 * brightness mode/value when it is switched off.
 *
 * <p>Original values are persisted under /data/system so they survive a system_server restart and
 * can still be restored on a later boot even if this process never ran the override itself.
 * Brightness is written through the legacy integer setting plus the gamma-space float setting
 * (kept in sync by BrightnessSynchronizer) so it applies on Android 14+ as well.
 */
final class BrightnessController {
    private static final String TAG = "KSO-Bright";
    private static final File STATE_FILE = new File("/data/system/kso_brightness_original");
    private static final String KEY_FLOAT = "screen_brightness_float";
    private static final int MODE_MANUAL = Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL;

    private final Context context;
    private boolean unavailable;

    BrightnessController(Context context) {
        this.context = context;
    }

    synchronized void apply(int percent) {
        if (unavailable) {
            return;
        }
        try {
            ContentResolver resolver = context.getContentResolver();
            if (readOriginal() == null && captureOriginal(resolver) == null) {
                return;
            }
            int mode = Settings.System.getInt(
                    resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, MODE_MANUAL);
            if (mode != MODE_MANUAL) {
                Settings.System.putInt(
                        resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, MODE_MANUAL);
            }
            writeBrightness(resolver, toBrightness(percent));
        } catch (Throwable error) {
            unavailable = true;
            log("Brightness apply failed: " + error);
        }
    }

    synchronized void restore() {
        if (!STATE_FILE.isFile()) {
            return;
        }
        int[] original = readOriginal();
        if (original == null) {
            return;
        }
        try {
            ContentResolver resolver = context.getContentResolver();
            Settings.System.putInt(
                    resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, original[0]);
            writeBrightness(resolver, original[1]);
            if (STATE_FILE.exists() && !STATE_FILE.delete()) {
                log("Unable to delete " + STATE_FILE);
            }
            log("Brightness restored: mode=" + original[0] + " value=" + original[1]);
        } catch (Throwable error) {
            log("Brightness restore failed: " + error);
        }
    }

    private int[] captureOriginal(ContentResolver resolver) {
        try {
            int mode = Settings.System.getInt(
                    resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, MODE_MANUAL);
            int value = Settings.System.getInt(
                    resolver, Settings.System.SCREEN_BRIGHTNESS, 128);
            writeOriginal(mode, value);
            return new int[]{mode, value};
        } catch (Throwable error) {
            log("Brightness capture failed: " + error);
            return null;
        }
    }

    private void writeBrightness(ContentResolver resolver, int value) {
        int current = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, -1);
        if (current != value) {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, value);
        }
        Float gamma = toGammaFloat(value);
        if (gamma == null) {
            return;
        }
        try {
            float currentFloat = Settings.System.getFloat(resolver, KEY_FLOAT, Float.NaN);
            if (Float.isNaN(currentFloat) || Math.abs(currentFloat - gamma) > 0.001f) {
                Settings.System.putFloat(resolver, KEY_FLOAT, gamma);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Float toGammaFloat(int value) {
        try {
            Class<?> type = Class.forName("com.android.server.display.BrightnessSynchronizer");
            Method method = type.getMethod("brightnessIntToFloat", int.class);
            return (Float) method.invoke(null, value);
        } catch (Throwable error) {
            return null;
        }
    }

    private static int toBrightness(int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        // Keep 1 as the floor so the panel stays powered on (0 would request display off).
        return Math.round(1 + clamped * 254f / 100f);
    }

    private void writeOriginal(int mode, int value) {
        try {
            String text = mode + "\n" + value + "\n";
            File temp = new File(STATE_FILE.getPath() + ".tmp");
            try (FileOutputStream output = new FileOutputStream(temp)) {
                output.write(text.getBytes(StandardCharsets.US_ASCII));
                output.getFD().sync();
            }
            if (STATE_FILE.exists() && !STATE_FILE.delete()) {
                throw new java.io.IOException("Cannot replace " + STATE_FILE);
            }
            if (!temp.renameTo(STATE_FILE)) {
                throw new java.io.IOException("Cannot rename " + temp);
            }
        } catch (Throwable error) {
            log("Brightness state save failed: " + error);
        }
    }

    private int[] readOriginal() {
        if (!STATE_FILE.isFile()) {
            return null;
        }
        try {
            byte[] buffer = new byte[256];
            int count;
            try (FileInputStream input = new FileInputStream(STATE_FILE)) {
                count = input.read(buffer);
            }
            if (count <= 0) {
                return null;
            }
            String[] parts = new String(buffer, 0, count, StandardCharsets.US_ASCII)
                    .trim().split("\\s+");
            if (parts.length < 2) {
                return null;
            }
            return new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
        } catch (Throwable error) {
            log("Brightness state read failed: " + error);
            return null;
        }
    }

    private static void log(String message) {
        Log.i(TAG, message);
    }
}
