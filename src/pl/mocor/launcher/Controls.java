package pl.mocor.launcher;

import android.bluetooth.BluetoothAdapter;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.io.File;

public class Controls {
    interface Listener {
        void torchFailed();
        void denied(int tile);
    }

    // the ringer bar drives all of these
    private static final int[] RINGERS = {AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION,
            AudioManager.STREAM_SYSTEM, AudioManager.STREAM_ALARM};
    private static final int STEPS = 20;

    private final Context ctx;
    private final Listener listener;
    private final AudioManager audio;
    private final WifiManager wifi;
    private final ConnectivityManager net;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean planeBusy;

    public Controls(Context c, Listener l) {
        ctx = c.getApplicationContext();
        listener = l;
        audio = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        wifi = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
        net = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
    }


    public int tile(int i) {
        switch (i) {
            case Host.WIFI:
                if (wifi == null) return Host.NONE;
                switch (wifi.getWifiState()) {
                    case WifiManager.WIFI_STATE_ENABLED: return Host.ON;
                    case WifiManager.WIFI_STATE_ENABLING:
                    case WifiManager.WIFI_STATE_DISABLING: return Host.BUSY;
                }
                return Host.OFF;
            case Host.DATA:
                return dataOn() ? Host.ON : Host.OFF;
            case Host.BT:
                BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
                if (bt == null) return Host.NONE;
                switch (bt.getState()) {
                    case BluetoothAdapter.STATE_ON: return Host.ON;
                    case BluetoothAdapter.STATE_TURNING_ON:
                    case BluetoothAdapter.STATE_TURNING_OFF: return Host.BUSY;
                }
                return Host.OFF;
            case Host.TORCH:
                return Torch.state;
            case Host.GEAR:
                return Host.OFF;
            case Host.BELL:
                return Ringer.mode(ctx) != Ringer.SOUND ? Host.OFF : ringLocked() ? Host.NONE : Host.ON;
            default:
                return planeBusy ? Host.BUSY : planeOn() ? Host.ON : Host.OFF;
        }
    }

    public void flip(int i) {
        if (i == Host.BELL) {
            Ringer.set(ctx, Ringer.next(ctx, 1) % 3);
            return;
        }
        int s = tile(i);
        if (s == Host.BUSY || s == Host.NONE) return;
        boolean on = s == Host.OFF;
        try {
            switch (i) {
                case Host.WIFI:
                    if (!wifi.setWifiEnabled(on)) listener.denied(i);
                    break;
                case Host.DATA:
                    // hidden but works for normal apps on kitkat, google killed it in 5.0
                    ConnectivityManager.class.getMethod("setMobileDataEnabled", boolean.class).invoke(net, on);
                    break;
                case Host.BT:
                    BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
                    if (!(on ? bt.enable() : bt.disable())) listener.denied(i);
                    break;
                case Host.TORCH:
                    Torch.set(on, new Torch.Fail() {
                        public void failed() {
                            listener.torchFailed();
                        }
                    });
                    break;
                case Host.PLANE:
                    plane(on);
                    break;
            }
        } catch (Exception e) {
            listener.denied(i);
        }
    }

    private boolean dataOn() {
        try {
            return (Boolean) ConnectivityManager.class.getMethod("getMobileDataEnabled").invoke(net);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean planeOn() {
        return Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
    }

    // since 4.2 only system or root can do this one. no root = settings screen
    private void plane(final boolean on) {
        if (!hasSu()) {
            listener.denied(Host.PLANE);
            return;
        }
        planeBusy = true;
        new Thread() {
            public void run() {
                try {
                    Runtime.getRuntime().exec(new String[]{"su", "-c",
                            "settings put global airplane_mode_on " + (on ? 1 : 0)
                                    + "; am broadcast -a android.intent.action.AIRPLANE_MODE --ez state " + on}).waitFor();
                } catch (Exception e) {
                }
                planeBusy = false;
                if (planeOn() != on) ui.post(new Runnable() {
                    public void run() {
                        listener.denied(Host.PLANE);
                    }
                });
            }
        }.start();
    }

    private static boolean hasSu() {
        return new File("/system/xbin/su").exists() || new File("/system/bin/su").exists()
                || new File("/sbin/su").exists();
    }

    public static Intent settings(int row, int tile) {
        String a = Settings.ACTION_SETTINGS;
        if (row == Host.MEDIA || row == Host.RING) a = Settings.ACTION_SOUND_SETTINGS;
        else if (row == Host.BRIGHT) a = Settings.ACTION_DISPLAY_SETTINGS;
        else if (tile == Host.WIFI) a = Settings.ACTION_WIFI_SETTINGS;
        else if (tile == Host.DATA) a = Settings.ACTION_DATA_ROAMING_SETTINGS;
        else if (tile == Host.BT) a = Settings.ACTION_BLUETOOTH_SETTINGS;
        else if (tile == Host.BELL) a = Settings.ACTION_SOUND_SETTINGS;
        else if (tile == Host.PLANE) a = Settings.ACTION_AIRPLANE_MODE_SETTINGS;
        return new Intent(a);
    }


    public boolean ringLocked() {
        return audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL;
    }

    public int level(int row) {
        if (row == Host.MEDIA) return audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (row == Host.RING) return Ringer.mode(ctx) != Ringer.SOUND ? 0 : audio.getStreamVolume(AudioManager.STREAM_RING);
        int v = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        return Math.max(1, Math.min(STEPS, Math.round(v * STEPS / 255f)));
    }

    public int max(int row) {
        if (row == Host.MEDIA) return audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (row == Host.RING) return audio.getStreamMaxVolume(AudioManager.STREAM_RING);
        return STEPS;
    }

    public void step(int row, int d, int flags) {
        int old = level(row), v = Math.max(0, Math.min(max(row), old + d));
        if (row == Host.MEDIA) {
            Volume.media(audio, v, flags);
        } else if (row == Host.RING) {
            // below 1 comes vibrate and then silence, done by hand cause android would switch the profile
            int m = Ringer.mode(ctx);
            if (m != Ringer.SOUND || v < 1) {
                int to = Ringer.next(ctx, d > 0 ? -1 : 1);
                if (to <= Ringer.SILENT && (m != Ringer.SOUND || !ringLocked())) Ringer.set(ctx, to);
                return;
            }
            if (ringLocked()) return;
            int max = max(row);
            for (int s : RINGERS) {
                int x = Math.max(1, Math.round((float) v * audio.getStreamMaxVolume(s) / max));
                audio.setStreamVolume(s, x, s == AudioManager.STREAM_RING ? flags : 0);
            }
        } else {
            ContentResolver r = ctx.getContentResolver();
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, Math.max(1, v) * 255 / STEPS);
        }
    }

    public void volumeKey(int d) {
        step(audio.isMusicActive() || ringLocked() && Ringer.mode(ctx) == Ringer.SOUND ? Host.MEDIA : Host.RING, d, AudioManager.FLAG_SHOW_UI);
    }
}
