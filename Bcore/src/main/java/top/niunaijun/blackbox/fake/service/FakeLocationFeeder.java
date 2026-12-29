package top.niunaijun.blackbox.fake.service;

import android.location.Location;
import android.os.Handler;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Looper;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.entity.location.BLocation;
import top.niunaijun.blackbox.fake.frameworks.BLocationManager;
import top.niunaijun.blackbox.utils.Slog;

/** Consegna la posizione fittizia agli ascoltatori dell'app, dentro il suo stesso processo. */
final class FakeLocationFeeder {
    private static final String TAG = "FakeLocationFeeder";
    private static final long INTERVAL_MS = 1000;

    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final Map<IBinder, Runnable> LISTENERS = new HashMap<>();

    private FakeLocationFeeder() {
    }

    /** Null se per questa app la posizione fittizia è spenta. */
    static Location current() {
        if (!BLocationManager.isFakeLocationEnable()) return null;
        BLocation location = BLocationManager.get()
                .getLocation(BActivityThread.getUserId(), BActivityThread.getAppPackageName());
        return location == null ? null : location.convert2SystemLocation();
    }

    /** Il primo argomento che riceve posizioni, cioè quello col metodo indicato. */
    static IInterface findListener(Object[] args, String callback) {
        for (Object arg : args) {
            if (arg instanceof IInterface && findMethod(arg, callback) != null) return (IInterface) arg;
        }
        return null;
    }

    private static Method findMethod(Object target, String name) {
        for (Method method : target.getClass().getMethods()) {
            if (method.getName().equals(name)) return method;
        }
        return null;
    }

    static synchronized void start(IInterface listener) {
        stop(listener);
        Runnable task = new Runnable() {
            @Override
            public void run() {
                Location location = current();
                if (location != null) deliver(listener, "onLocationChanged", location);
                HANDLER.postDelayed(this, INTERVAL_MS);
            }
        };
        LISTENERS.put(listener.asBinder(), task);
        HANDLER.post(task);
    }

    static synchronized boolean stop(IInterface listener) {
        Runnable task = LISTENERS.remove(listener.asBinder());
        if (task != null) HANDLER.removeCallbacks(task);
        return task != null;
    }

    /** Le firme cambiano tra versioni: (Location), (Location, ...) oppure (List, IRemoteCallback). */
    static void deliver(IInterface listener, String callback, Location location) {
        try {
            Method method = findMethod(listener, callback);
            if (method == null) return;
            method.setAccessible(true);
            Object[] params = new Object[method.getParameterTypes().length];
            params[0] = method.getParameterTypes()[0].isInstance(location)
                    ? location : Collections.singletonList(location);
            method.invoke(listener, params);
        } catch (Exception e) {
            Slog.w(TAG, "Cannot deliver fake location: " + e);
        }
    }
}
