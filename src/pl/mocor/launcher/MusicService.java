package pl.mocor.launcher;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;

// only here so android doesnt kill us while playing, Player does the work
public class MusicService extends Service implements Runnable {
    private static final int ID = 7;
    private static final String CLOSE = "pl.mocor.launcher.CLOSE";
    private Player player;

    @Override
    public void onCreate() {
        super.onCreate();
        player = Player.get(this);
        player.listeners.add(this);
        run();
    }

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        if (i != null && CLOSE.equals(i.getAction())) {
            player.stop();
            stopSelf();
        } else {
            run();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        player.listeners.remove(this);
        stopForeground(true);
        ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).cancel(ID);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    private final Art.Ready ready = new Art.Ready() {
        public void ready() {
            MusicService.this.run();
        }
    };

    public void run() {
        Song s = player.current();
        if (s == null) return;
        Cover c = Art.get(this, s, false, ready);
        Notification.Builder b = new Notification.Builder(this)
                .setSmallIcon(R.drawable.g_music)
                .setContentTitle(s.title)
                .setContentText(s.artist)
                .setShowWhen(false)
                .setOngoing(player.playing())
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, PlayerActivity.class).setAction(PlayerActivity.NOW), 0))
                .setDeleteIntent(PendingIntent.getService(this, 0, new Intent(this, MusicService.class).setAction(CLOSE), 0));
        if (c != null) b.setLargeIcon(c.art);
        if (player.playing()) {
            startForeground(ID, b.build());
        } else {
            stopForeground(false);
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).notify(ID, b.build());
        }
    }
}
