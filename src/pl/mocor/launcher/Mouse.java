package pl.mocor.launcher;

import android.app.ActivityManager;
import android.content.Context;
import android.hardware.input.InputManager;
import android.os.Handler;

import java.util.List;

// mocordroid fake mouse. the stock keyboard turned it back on every time its bar went away, even mid word.
// here its off as long as there is a text field, and comes back only if it was on before
public class Mouse {
    private final Context ctx;
    private final Handler ui = new Handler();
    private String app;
    private boolean was;

    Mouse(Context c) {
        ctx = c;
    }

    private static Boolean get() {
        try {
            Object m = InputManager.class.getMethod("getInstance").invoke(null);
            return (Boolean) InputManager.class.getMethod("getEnableFor3rdApp").invoke(m);
        } catch (Exception e) {
            // not a mocordroid
            return null;
        }
    }

    private static void put(boolean on) {
        try {
            Object m = InputManager.class.getMethod("getInstance").invoke(null);
            InputManager.class.getMethod("setEnableFor3rdApp", boolean.class).invoke(m, on);
        } catch (Exception e) {
        }
    }

    private final Runnable back = new Runnable() {
        public void run() {
            String a = app;
            app = null;
            // system flips it on its own when apps change, so only bother if were still in the same one
            if (was && a != null && a.equals(top())) put(true);
            was = false;
        }
    };

    void typing(String pkg) {
        ui.removeCallbacks(back);
        if (!pkg.equals(app)) was = false;
        app = pkg;
        off();
    }

    // also on key presses, the system likes to turn it on again after unlocking
    void off() {
        if (app == null || !Boolean.TRUE.equals(get())) return;
        was = true;
        put(false);
    }

    void done() {
        if (app == null) return;
        ui.removeCallbacks(back);
        // jumping between two fields looks like leaving for a moment
        ui.postDelayed(back, 400);
    }

    @SuppressWarnings("deprecation")
    private String top() {
        try {
            List<ActivityManager.RunningTaskInfo> l =
                    ((ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE)).getRunningTasks(1);
            return l.isEmpty() ? "" : l.get(0).topActivity.getPackageName();
        } catch (Exception e) {
            return "";
        }
    }
}
