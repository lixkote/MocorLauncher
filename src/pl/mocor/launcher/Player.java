package pl.mocor.launcher;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.RemoteControlClient;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// the actual playback, ui thread only. same idea as MediaPlaybackService in aosp music, minus the 10 year old bits
public class Player {
    static final int REPEAT_OFF = 0, REPEAT_ALL = 1, REPEAT_ONE = 2;

    private static Player one;

    final Context ctx;
    private final SharedPreferences prefs;
    private final AudioManager audio;
    private final Handler ui = new Handler(Looper.getMainLooper());
    final List<Runnable> listeners = new ArrayList<Runnable>();

    private List<Song> queue = new ArrayList<Song>();
    private List<Integer> order = new ArrayList<Integer>();
    private int at;
    private MediaPlayer mp;
    private boolean prepared, want, focus, resumeOnFocus, noisyOn;
    private int startAt, errors;
    boolean shuffle;
    // played something and nobody closed it yet
    boolean active;
    int repeat;
    private RemoteControlClient remote;

    static Player get(Context c) {
        if (one == null) one = new Player(c.getApplicationContext());
        return one;
    }

    // for quick settings, dont wake anything up just to look
    static Player peek() {
        return one;
    }

    private Player(Context c) {
        ctx = c;
        prefs = c.getSharedPreferences("player", Context.MODE_PRIVATE);
        audio = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        shuffle = prefs.getBoolean("shuffle", false);
        repeat = prefs.getInt("repeat", REPEAT_OFF);
        restore();
    }


    Song current() {
        return peek(0);
    }

    Song peek(int d) {
        int n = order.size();
        if (n == 0) return null;
        int i = at + d;
        if (d != 0 && (i < 0 || i >= n)) {
            if (repeat != REPEAT_ALL || n < 2) return null;
            i = (i % n + n) % n;
        }
        return queue.get(order.get(i));
    }

    int index() {
        return at;
    }

    int count() {
        return order.size();
    }

    boolean playing() {
        return want;
    }

    int pos() {
        return prepared ? mp.getCurrentPosition() : startAt;
    }

    int dur() {
        Song s = current();
        return prepared && mp.getDuration() > 0 ? mp.getDuration() : s == null ? 0 : s.dur;
    }


    void play(List<Song> l, int i, boolean mix) {
        if (l.isEmpty()) return;
        queue = new ArrayList<Song>(l);
        if (mix) {
            shuffle = true;
            i = (int) (Math.random() * l.size());
        }
        reorder(i);
        StringBuilder b = new StringBuilder();
        for (Song s : queue) b.append(s.id).append(',');
        prefs.edit().putString("queue", b.toString()).putBoolean("shuffle", shuffle).apply();
        errors = 0;
        open(0, true);
    }

    private void reorder(int first) {
        order = new ArrayList<Integer>();
        for (int i = 0; i < queue.size(); i++) order.add(i);
        at = first;
        if (shuffle) {
            order.remove(first);
            Collections.shuffle(order);
            order.add(0, first);
            at = 0;
        }
    }

    void toggle() {
        if (current() == null) {
            // headset button on a cold start
            Library.whenReady(ctx, new Runnable() {
                public void run() {
                    if (current() == null) play(Library.songs, 0, true);
                    else if (!want) resume();
                }
            });
        } else if (want) {
            pause();
        } else {
            resume();
        }
    }

    void resume() {
        if (current() == null) return;
        errors = 0;
        if (mp == null) {
            open(startAt, true);
            return;
        }
        want = true;
        if (prepared) start();
        tell();
    }

    void pause() {
        want = false;
        resumeOnFocus = false;
        if (prepared && mp.isPlaying()) mp.pause();
        noisy(false);
        save();
        tell();
    }

    // drop everything, called when the notification gets swiped off
    void stop() {
        if (want) return;
        startAt = pos();
        close();
        if (focus) audio.abandonAudioFocus(onFocus);
        focus = false;
        active = false;
        if (remote != null) audio.unregisterRemoteControlClient(remote);
        remote = null;
        tell();
    }

    void skip(int d) {
        if (current() == null) return;
        // ipod style, back restarts the song first
        if (d < 0 && pos() > 3000) {
            seek(0);
            return;
        }
        errors = 0;
        move(d, want);
    }

    private void move(int d, boolean go) {
        int n = order.size(), i = at + d;
        if (i >= n && shuffle && n > 1) {
            int last = order.get(at);
            Collections.shuffle(order);
            if (order.get(0) == last) Collections.swap(order, 0, n - 1);
        }
        at = (i % n + n) % n;
        open(0, go);
    }

    void seek(int ms) {
        ms = Math.max(0, Math.min(ms, Math.max(0, dur() - 500)));
        if (prepared) mp.seekTo(ms);
        else startAt = ms;
        tell();
    }

    void flipShuffle() {
        shuffle = !shuffle;
        if (!order.isEmpty()) reorder(order.get(at));
        save();
        tell();
    }

    void cycleRepeat() {
        repeat = (repeat + 1) % 3;
        save();
        tell();
    }


    private void close() {
        prepared = false;
        if (mp != null) {
            mp.setOnPreparedListener(null);
            mp.setOnCompletionListener(null);
            mp.setOnErrorListener(null);
            mp.release();
            mp = null;
        }
    }

    private void open(int from, boolean go) {
        close();
        startAt = from;
        want = go;
        mp = new MediaPlayer();
        mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
        mp.setWakeMode(ctx, PowerManager.PARTIAL_WAKE_LOCK);
        mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            public void onPrepared(MediaPlayer m) {
                prepared = true;
                errors = 0;
                if (startAt > 0) m.seekTo(startAt);
                if (want) start();
                tell();
            }
        });
        mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            public void onCompletion(MediaPlayer m) {
                ended();
            }
        });
        mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            public boolean onError(MediaPlayer m, int a, int b) {
                broken();
                return true;
            }
        });
        try {
            mp.setDataSource(ctx, Uri.parse(current().uri));
            mp.prepareAsync();
        } catch (Exception e) {
            ui.post(new Runnable() {
                public void run() {
                    broken();
                }
            });
        }
        save();
        tell();
    }

    private void ended() {
        if (repeat == REPEAT_ONE) {
            mp.seekTo(0);
            mp.start();
            tell();
        } else if (at + 1 < order.size() || repeat == REPEAT_ALL) {
            move(1, true);
        } else {
            move(1, false);
            noisy(false);
        }
    }

    // skip a dead file, but dont spin forever if the whole sd is gone
    private void broken() {
        close();
        boolean go = want && ++errors < Math.min(10, order.size());
        startAt = 0;
        if (go) {
            move(1, true);
        } else {
            want = false;
            noisy(false);
            tell();
        }
    }

    private void start() {
        if (!focus && audio.requestAudioFocus(onFocus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            want = false;
            return;
        }
        focus = true;
        active = true;
        grabButtons();
        noisy(true);
        mp.setVolume(1, 1);
        mp.start();
        ctx.startService(new Intent(ctx, MusicService.class));
    }

    private final AudioManager.OnAudioFocusChangeListener onFocus = new AudioManager.OnAudioFocusChangeListener() {
        public void onAudioFocusChange(int f) {
            if (f == AudioManager.AUDIOFOCUS_GAIN) {
                focus = true;
                if (prepared) mp.setVolume(1, 1);
                if (resumeOnFocus) {
                    resumeOnFocus = false;
                    resume();
                }
            } else if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                if (prepared) mp.setVolume(0.2f, 0.2f);
            } else {
                boolean back = f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT && (want || resumeOnFocus);
                if (f == AudioManager.AUDIOFOCUS_LOSS) focus = false;
                if (want) pause();
                resumeOnFocus = back;
            }
        }
    };

    // headphones pulled out
    private final BroadcastReceiver unplugged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            pause();
        }
    };

    private void noisy(boolean on) {
        if (on == noisyOn) return;
        noisyOn = on;
        if (on) ctx.registerReceiver(unplugged, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        else ctx.unregisterReceiver(unplugged);
    }


    private void grabButtons() {
        ComponentName n = new ComponentName(ctx, ButtonReceiver.class);
        audio.registerMediaButtonEventReceiver(n);
        if (remote == null) {
            Intent i = new Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(n);
            remote = new RemoteControlClient(PendingIntent.getBroadcast(ctx, 0, i, 0));
            remote.setTransportControlFlags(RemoteControlClient.FLAG_KEY_MEDIA_PLAY_PAUSE
                    | RemoteControlClient.FLAG_KEY_MEDIA_NEXT | RemoteControlClient.FLAG_KEY_MEDIA_PREVIOUS);
            audio.registerRemoteControlClient(remote);
        }
    }

    private int clicks;
    private final Runnable clicked = new Runnable() {
        public void run() {
            int n = clicks;
            clicks = 0;
            if (n == 1) toggle();
            else skip(n == 2 ? 1 : -1);
        }
    };

    void button(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_HEADSETHOOK:
                // 1 play, 2 next, 3 back
                clicks++;
                ui.removeCallbacks(clicked);
                ui.postDelayed(clicked, 400);
                break;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: toggle(); break;
            case KeyEvent.KEYCODE_MEDIA_PLAY: if (!want) toggle(); break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_STOP: if (want) pause(); break;
            case KeyEvent.KEYCODE_MEDIA_NEXT: skip(1); break;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: skip(-1); break;
        }
    }

    private void tell() {
        if (remote != null) {
            Song s = current();
            remote.setPlaybackState(want ? RemoteControlClient.PLAYSTATE_PLAYING : RemoteControlClient.PLAYSTATE_PAUSED);
            if (s != null) remote.editMetadata(true)
                    .putString(MediaMetadataRetriever.METADATA_KEY_TITLE, s.title)
                    .putString(MediaMetadataRetriever.METADATA_KEY_ARTIST, s.artist)
                    .putString(MediaMetadataRetriever.METADATA_KEY_ALBUM, s.album)
                    .putLong(MediaMetadataRetriever.METADATA_KEY_DURATION, s.dur).apply();
        }
        for (Runnable r : new ArrayList<Runnable>(listeners)) r.run();
    }


    private void save() {
        Song s = current();
        if (s == null) return;
        prefs.edit().putInt("at", order.get(at)).putInt("pos", pos())
                .putBoolean("shuffle", shuffle).putInt("repeat", repeat).apply();
    }

    private void restore() {
        final String[] ids = prefs.getString("queue", "").split(",");
        final int index = prefs.getInt("at", 0), pos = prefs.getInt("pos", 0);
        if (ids.length == 0 || ids[0].length() == 0) return;
        Library.whenReady(ctx, new Runnable() {
            public void run() {
                if (!queue.isEmpty()) return;
                Map<String, Song> m = new HashMap<String, Song>();
                for (Song s : Library.songs) m.put(String.valueOf(s.id), s);
                int first = -1;
                for (int i = 0; i < ids.length; i++) {
                    Song s = m.get(ids[i]);
                    if (s == null) continue;
                    if (i == index) first = queue.size();
                    queue.add(s);
                }
                if (queue.isEmpty()) return;
                startAt = first < 0 ? 0 : pos;
                reorder(Math.max(0, first));
                tell();
            }
        });
    }
}
