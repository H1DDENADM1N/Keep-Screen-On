package com.keepscreenon;

import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class Reflect {
    private static final String TAG = "KSO";

    private Reflect() {
    }

    public static Class<?> findClass(String name, ClassLoader loader) {
        try {
            return Class.forName(name, false, loader);
        } catch (Throwable error) {
            log("Class not found: " + name);
            return null;
        }
    }

    public static Method findMethod(Class<?> type, String name, int parameterCount) {
        Class<?> current = type;
        while (current != null) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.getName().equals(name)
                        && method.getParameterCount() == parameterCount) {
                    method.setAccessible(true);
                    return method;
                }
            }
            current = current.getSuperclass();
        }
        if (type != null) {
            log("Method not found: " + type.getName() + "#" + name + "/" + parameterCount);
        }
        return null;
    }

    public static Method findMethodAnyCount(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.getName().equals(name)) {
                    method.setAccessible(true);
                    return method;
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    public static Field findField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        log("Field not found: " + (type == null ? "null" : type.getName()) + "#" + name);
        return null;
    }

    public static Object get(Object target, String fieldName) {
        if (target == null) {
            return null;
        }
        Field field = findField(target.getClass(), fieldName);
        return field == null ? null : get(field, target);
    }

    public static Object get(Field field, Object target) {
        try {
            return field.get(target);
        } catch (Throwable error) {
            log("Get failed: " + field.getName() + ": " + error);
            return null;
        }
    }

    public static Object call(Object target, String methodName, int parameterCount,
                              Class<?>[] types, Object... arguments) {
        if (target == null) {
            return null;
        }
        Method method = findMethod(target.getClass(), methodName, parameterCount);
        if (method == null) {
            return null;
        }
        try {
            return method.invoke(target, arguments);
        } catch (Throwable error) {
            log("Call failed: " + target.getClass().getName() + "#" + methodName + ": " + error);
            return null;
        }
    }

    public static Object skipValue(Method method) {
        if (method == null) {
            return null;
        }
        Class<?> type = method.getReturnType();
        if (type == void.class) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        return null;
    }

    public static void log(String message) {
        Log.i(TAG, message);
    }
}
