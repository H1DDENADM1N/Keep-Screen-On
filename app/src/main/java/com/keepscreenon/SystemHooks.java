package com.keepscreenon;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * system_server hooks.
 *
 * <p>Keeping the panel lit relies primarily on a display wake lock: in
 * PowerManagerService a {@code WAKE_LOCK_SCREEN_BRIGHT} lock implies
 * {@code WAKE_LOCK_STAY_AWAKE}, which makes "bed time" return false and blocks the inactivity
 * timeout on every supported Android release.
 *
 * <p>The brightness slider drives the real system brightness through {@link BrightnessController}
 * (manual mode), overriding auto brightness while enabled.
 *
 * <p>{@code goToSleepInternal} only carries explicit sleep requests (power button, device admin,
 * applications). Its signature changed shape across releases ({@code (long,int,int)} on older
 * versions, {@code (IntArray,long,int,int)} on Android 16), so the reason argument position is
 * derived from the method's parameter types instead of being hard coded.
 */
public final class SystemHooks {
    private static final String TAG = "KSO-System";
    private static final int GO_TO_SLEEP_REASON_TIMEOUT = 2;
    // PowerManager.SCREEN_BRIGHT_WAKE_LOCK (deprecated but still honored for the system).
    private static final int SCREEN_BRIGHT_WAKE_LOCK = 0x0000000a;
    private static final long TICK_MS = 1500;
    private static final long BLOCK_LOG_INTERVAL_MS = 2000;

    private final XposedModule module;
    private final Context context;
    private final SharedPreferences preferences;
    private final HookConfig config;
    private final BrightnessController brightnessController;
    private final Handler handler;
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener;
    private PowerManager powerManager;
    private PowerManager.WakeLock wakeLock;
    private volatile boolean wakeLockHeld;
    private volatile boolean ticking;
    private volatile long lastBlockedLog;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            try {
                config.refresh(module);
                applyDisplay();
                maybeWake();
            } catch (Throwable error) {
                log("Tick failed: " + error);
            }
            if (ticking) {
                handler.postDelayed(this, TICK_MS);
            }
        }
    };

    private SystemHooks(XposedModule module, Context context, SharedPreferences preferences) {
        this.module = module;
        this.context = context;
        this.preferences = preferences;
        this.config = HookConfig.from(preferences);
        this.brightnessController = new BrightnessController(context);
        HandlerThread thread = new HandlerThread("KSO-System");
        thread.start();
        this.handler = new Handler(thread.getLooper());
        this.preferenceListener = (changed, key) -> this.handler.post(this::applyConfig);
    }

    public static void install(XposedModule module, ClassLoader loader,
                               Context context, SharedPreferences preferences) {
        SystemHooks hooks = new SystemHooks(module, context, preferences);
        hooks.installInternal(loader);
    }

    private void installInternal(ClassLoader loader) {
        hookSleep(loader);
        hookPowerKey(loader);
        powerManager();
        preferences.registerOnSharedPreferenceChangeListener(preferenceListener);
        handler.post(this::applyConfig);
        ticking = true;
        handler.postDelayed(ticker, TICK_MS);
        log("Installed system hooks");
    }

    private void hookSleep(ClassLoader loader) {
        Class<?> service = Reflect.findClass("com.android.server.power.PowerManagerService", loader);
        if (service == null) {
            log("PowerManagerService unavailable");
            return;
        }
        int installed = 0;
        Method internal = Reflect.findMethodAnyCount(service, "goToSleepInternal");
        if (internal != null) {
            hookSleepMethod(internal);
            installed++;
        }
        Method noUpdate = Reflect.findMethodAnyCount(service, "goToSleepNoUpdateLocked");
        if (noUpdate != null && noUpdate != internal) {
            hookSleepMethod(noUpdate);
            installed++;
        }
        // Legacy releases expose goToSleep(long,int,int) on the service itself.
        Method outer = Reflect.findMethodAnyCount(service, "goToSleep");
        if (outer != null) {
            hookSleepMethod(outer);
            installed++;
        }
        log(installed > 0
                ? "Sleep hooks installed: " + installed
                : "No sleep methods found");
    }

    private void hookSleepMethod(Method method) {
        final int reasonIndex = reasonIndex(method);
        module.hook(method)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    if (shouldBlockSleep(chain, reasonIndex)) {
                        logBlocked(reason(chain, reasonIndex));
                        return Reflect.skipValue(method);
                    }
                    return chain.proceed();
                });
    }

    /**
     * The reason argument always follows the {@code long eventTime} argument. This covers both
     * {@code goToSleep(long, int, int)} (reason at index 1) and
     * {@code goToSleepInternal(IntArray, long, int, int)} (reason at index 2).
     */
    private static int reasonIndex(Method method) {
        Class<?>[] types = method.getParameterTypes();
        for (int i = 0; i < types.length; i++) {
            if (types[i] == long.class) {
                return i + 1;
            }
        }
        return Math.max(0, types.length - 2);
    }

    private boolean shouldBlockSleep(XposedInterface.Chain chain, int reasonIndex) {
        if (!config.enabled()) {
            return false;
        }
        if (config.extreme()) {
            return true;
        }
        return reason(chain, reasonIndex) == GO_TO_SLEEP_REASON_TIMEOUT;
    }

    private int reason(XposedInterface.Chain chain, int index) {
        try {
            if (index >= 0 && chain.getArgs().size() > index) {
                Object value = chain.getArg(index);
                if (value instanceof Integer) {
                    return (Integer) value;
                }
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private void hookPowerKey(ClassLoader loader) {
        Class<?> policy = Reflect.findClass("com.android.server.policy.PhoneWindowManager", loader);
        if (policy == null) {
            log("PhoneWindowManager unavailable");
            return;
        }
        Method intercept = Reflect.findMethod(policy, "interceptKeyBeforeQueueing", 2);
        if (intercept == null) {
            log("interceptKeyBeforeQueueing not found");
            return;
        }
        module.hook(intercept)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    if (shouldConsumeKey(chain)) {
                        return 0;
                    }
                    return chain.proceed();
                });
        log("Power key hook installed");
    }

    private boolean shouldConsumeKey(XposedInterface.Chain chain) {
        if (!config.enabled() || !config.extreme() || !config.ignoreKeys()) {
            return false;
        }
        Object argument;
        try {
            argument = chain.getArg(0);
        } catch (Throwable error) {
            return false;
        }
        if (!(argument instanceof KeyEvent)) {
            return false;
        }
        int code = ((KeyEvent) argument).getKeyCode();
        if (code != KeyEvent.KEYCODE_POWER && code != KeyEvent.KEYCODE_SLEEP) {
            return false;
        }
        PowerManager manager = powerManager();
        // Keep an escape hatch: never trap the user on a dark screen.
        return manager == null || manager.isInteractive();
    }

    private void applyConfig() {
        try {
            config.refresh(module);
        } catch (Throwable error) {
            log("Config refresh failed: " + error);
        }
        applyDisplay();
    }

    private void applyDisplay() {
        boolean want = config.enabled();
        PowerManager manager = powerManager();
        if (manager != null) {
            try {
                if (want && !wakeLockHeld) {
                    if (wakeLock == null) {
                        wakeLock = manager.newWakeLock(
                                SCREEN_BRIGHT_WAKE_LOCK, "KeepScreenOn:Display");
                        wakeLock.setReferenceCounted(false);
                    }
                    wakeLock.acquire();
                    wakeLockHeld = true;
                    log("Display wake lock acquired");
                } else if (!want && wakeLockHeld) {
                    releaseWakeLock();
                    log("Display wake lock released");
                }
            } catch (Throwable error) {
                log("Wake lock update failed: " + error);
            }
        }
        if (want) {
            brightnessController.apply(config.brightnessPercent());
        } else {
            brightnessController.restore();
        }
    }

    private void releaseWakeLock() {
        if (wakeLockHeld && wakeLock != null) {
            try {
                wakeLock.release();
            } catch (Throwable error) {
                log("Wake lock release failed: " + error);
            }
        }
        wakeLockHeld = false;
    }

    private void maybeWake() {
        if (!config.enabled() || !config.extreme()) {
            return;
        }
        PowerManager manager = powerManager();
        if (manager == null) {
            return;
        }
        try {
            if (!manager.isInteractive()) {
                wakeUpNow();
            }
        } catch (Throwable error) {
            log("Interactive check failed: " + error);
        }
    }

    private void wakeUpNow() {
        PowerManager manager = powerManager();
        if (manager == null) {
            return;
        }
        try {
            Method withReason = null;
            try {
                withReason = PowerManager.class.getMethod("wakeUp", long.class, String.class);
            } catch (NoSuchMethodException ignored) {
            }
            long now = SystemClock.uptimeMillis();
            if (withReason != null) {
                withReason.invoke(manager, now, "Keep-Screen-On");
            } else {
                PowerManager.class.getMethod("wakeUp", long.class).invoke(manager, now);
            }
            log("Watchdog woke the display");
        } catch (Throwable error) {
            log("wakeUp failed: " + error);
        }
    }

    private PowerManager powerManager() {
        if (powerManager == null) {
            try {
                powerManager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            } catch (Throwable error) {
                log("PowerManager unavailable: " + error);
            }
        }
        return powerManager;
    }

    private void logBlocked(int reason) {
        long now = SystemClock.uptimeMillis();
        if (now - lastBlockedLog >= BLOCK_LOG_INTERVAL_MS) {
            lastBlockedLog = now;
            log("Blocked sleep request: reason=" + reason);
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
