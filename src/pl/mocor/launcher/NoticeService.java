package pl.mocor.launcher;

import android.content.Intent;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.RemoteControlClient;
import android.media.RemoteController;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.view.KeyEvent;

// RemoteController only talks to a class that has notification access, so it has to live here too
public class NoticeService extends NotificationListenerService implements RemoteController.OnClientUpdateListener {
    static NoticeService live;
    static Runnable changed;
    private static final Handler ui = new Handler(Looper.getMainLooper());

    private static final Runnable fire = new Runnable() {
        public void run() {
            if (changed != null) changed.run();
        }
    };

    // download progress spams this like crazy, so glue them together
    private static void poke(long ms) {
        ui.removeCallbacks(fire);
        ui.postDelayed(fire, ms);
    }

    static Media media;
    private static RemoteController remote;

    private final Runnable listen = new Runnable() {
        public void run() {
            try {
                if (remote != null) return;
                RemoteController r = new RemoteController(NoticeService.this, NoticeService.this);
                r.setArtworkConfiguration(144, 144);
                if (((AudioManager) getSystemService(AUDIO_SERVICE)).registerRemoteController(r)) remote = r;
            } catch (Exception e) {
                // fine, quick settings will only know our own player
            }
        }
    };

    static void mediaKey(int code) {
        if (remote == null) return;
        try {
            remote.sendMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
            remote.sendMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        } catch (Exception e) {
        }
    }

    public void onClientChange(boolean clearing) {
        if (clearing) media = null;
    }

    public void onClientPlaybackStateUpdate(int state) {
        if (state == RemoteControlClient.PLAYSTATE_STOPPED || state == RemoteControlClient.PLAYSTATE_ERROR) {
            media = null;
            return;
        }
        if (media == null) media = new Media();
        media.playing = state == RemoteControlClient.PLAYSTATE_PLAYING || state == RemoteControlClient.PLAYSTATE_BUFFERING;
    }

    public void onClientPlaybackStateUpdate(int state, long time, long pos, float speed) {
        onClientPlaybackStateUpdate(state);
    }

    public void onClientTransportControlUpdate(int flags) {
    }

    public void onClientMetadataUpdate(RemoteController.MetadataEditor m) {
        if (media == null) media = new Media();
        media.title = m.getString(MediaMetadataRetriever.METADATA_KEY_TITLE, null);
        media.artist = m.getString(MediaMetadataRetriever.METADATA_KEY_ARTIST, null);
        if (media.artist == null) media.artist = m.getString(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST, null);
        media.art = m.getBitmap(RemoteController.MetadataEditor.BITMAP_KEY_ARTWORK, null);
    }

    @Override
    public IBinder onBind(Intent i) {
        live = this;
        // no onListenerConnected on 4.4, the list is empty right after bind
        poke(1000);
        ui.postDelayed(listen, 1000);
        return super.onBind(i);
    }

    @Override
    public void onDestroy() {
        if (live == this) live = null;
        ui.removeCallbacks(listen);
        if (remote != null) ((AudioManager) getSystemService(AUDIO_SERVICE)).unregisterRemoteController(remote);
        remote = null;
        media = null;
        super.onDestroy();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification n) {
        poke(250);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification n) {
        poke(250);
    }

    static StatusBarNotification[] active() {
        try {
            StatusBarNotification[] a = live == null ? null : live.getActiveNotifications();
            return a == null ? new StatusBarNotification[0] : a;
        } catch (Exception e) {
            return new StatusBarNotification[0];
        }
    }

    static void cancel(Notice n) {
        try {
            if (live != null) live.cancelNotification(n.pkg, n.tag, n.id);
        } catch (Exception e) {
        }
    }

    static void cancelAll() {
        try {
            if (live != null) live.cancelAllNotifications();
        } catch (Exception e) {
        }
    }
}
