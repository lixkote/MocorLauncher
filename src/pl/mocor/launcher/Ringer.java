package pl.mocor.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Vibrator;
import android.provider.Settings;

// quiet ringer without touching the audio profile. volume 0 makes android switch to silent mode,
// and mocordroid then swaps the ringtone and everything. stream mute just mutes
@SuppressWarnings("deprecation")
public class Ringer {
    static final int SOUND = 0, VIBRATE = 1, SILENT = 2;
    // alarm stays out of it
    private static final int[] STREAMS = {AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM};
    private static final String VIB = "vibrate_when_ringing";

    // mutes are counted per process, so do it once and through the same manager
    private static AudioManager audio;
    private static boolean muted;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("launcher", Context.MODE_PRIVATE);
    }

    static int mode(Context c) {
        return prefs(c).getInt("ring_mode", SOUND);
    }

    // system drops our mute when the process dies, so every start puts it back
    static void restore(Context c) {
        int m = mode(c);
        if (m != SOUND) apply(c, m);
    }

    static void set(Context c, int m) {
        SharedPreferences p = prefs(c);
        int old = mode(c);
        if (old == m) return;
        if (audio == null) audio = (AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        if (old == SOUND)
            p.edit().putInt("ring_vib", Settings.System.getInt(c.getContentResolver(), VIB, 0))
                    .putInt("ring_vib_old", audio.getVibrateSetting(AudioManager.VIBRATE_TYPE_RINGER)).apply();
        p.edit().putInt("ring_mode", m).apply();
        apply(c, m);
    }

    static int next(Context c, int d) {
        int m = mode(c) + d;
        Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        if (m == VIBRATE && (v == null || !v.hasVibrator())) m += d;
        return m;
    }

    private static void apply(Context c, int m) {
        if (audio == null) audio = (AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        boolean want = m != SOUND;
        if (want != muted) {
            for (int s : STREAMS) audio.setStreamMute(s, want);
            muted = want;
        }
        // new setting plus the ancient one, sprd still looks at both
        SharedPreferences p = prefs(c);
        int on = m == SOUND ? p.getInt("ring_vib", 0) : m == VIBRATE ? 1 : 0;
        int old = m == SOUND ? p.getInt("ring_vib_old", AudioManager.VIBRATE_SETTING_OFF)
                : m == VIBRATE ? AudioManager.VIBRATE_SETTING_ON : AudioManager.VIBRATE_SETTING_OFF;
        Settings.System.putInt(c.getContentResolver(), VIB, on);
        audio.setVibrateSetting(AudioManager.VIBRATE_TYPE_RINGER, old);
        audio.setVibrateSetting(AudioManager.VIBRATE_TYPE_NOTIFICATION, old);
    }
}
