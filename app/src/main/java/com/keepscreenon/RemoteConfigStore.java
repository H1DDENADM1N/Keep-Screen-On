package com.keepscreenon;

import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.util.Properties;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.service.XposedService;

final class RemoteConfigStore {
    private static final String FILE_NAME = "keep_screen_on.properties";

    private RemoteConfigStore() {
    }

    static void publish(XposedService service, ModuleConfig config) {
        if (service == null) {
            return;
        }
        Properties properties = new Properties();
        properties.setProperty(ModuleConfig.KEY_ENABLED, Boolean.toString(config.enabled));
        properties.setProperty(ModuleConfig.KEY_MODE, Integer.toString(config.mode));
        properties.setProperty(ModuleConfig.KEY_BRIGHTNESS, Integer.toString(config.brightnessPercent));
        properties.setProperty(ModuleConfig.KEY_IGNORE_KEYS, Boolean.toString(config.ignoreKeys));
        properties.setProperty(ModuleConfig.KEY_IGNORE_LOCK, Boolean.toString(config.ignoreLock));

        try (ParcelFileDescriptor descriptor = service.openRemoteFile(FILE_NAME);
             FileOutputStream output = new FileOutputStream(descriptor.getFileDescriptor())) {
            FileChannel channel = output.getChannel();
            channel.position(0);
            channel.truncate(0);
            properties.store(output, null);
            channel.force(true);
        } catch (IOException | RuntimeException error) {
            android.util.Log.w("KSO-Config", "Unable to publish remote config", error);
        }
    }

    static Properties read(XposedModule module) {
        try (ParcelFileDescriptor descriptor = module.openRemoteFile(FILE_NAME);
             FileInputStream input = new FileInputStream(descriptor.getFileDescriptor())) {
            Properties properties = new Properties();
            properties.load(input);
            return properties;
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }
}
