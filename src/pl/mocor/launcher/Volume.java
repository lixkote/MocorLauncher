package pl.mocor.launcher;

import android.media.AudioManager;

public class Volume {
    // past the safe level on headphones android just ignores us, and the warning only pops up with SHOW_UI.
    // so do it quietly first and ask again loudly when it didnt go through
    static void media(AudioManager a, int v, int flags) {
        int s = AudioManager.STREAM_MUSIC;
        v = Math.max(0, Math.min(a.getStreamMaxVolume(s), v));
        boolean up = v > a.getStreamVolume(s);
        a.setStreamVolume(s, v, flags);
        if (up && a.getStreamVolume(s) < v && (flags & AudioManager.FLAG_SHOW_UI) == 0)
            a.setStreamVolume(s, v, flags | AudioManager.FLAG_SHOW_UI);
    }
}
