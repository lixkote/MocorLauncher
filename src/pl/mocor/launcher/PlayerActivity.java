package pl.mocor.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.ViewGroup;

import java.util.Collections;
import java.util.List;

public class PlayerActivity extends Activity implements PlayerHost, Art.Ready {
    static final String NOW = "pl.mocor.launcher.NOW";

    private Player player;
    private PlayerView view;
    private RootView root;
    private AudioManager audio;
    private SharedPreferences launcher, prefs;

    private final Runnable redraw = new Runnable() {
        public void run() {
            view.invalidate();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        launcher = getSharedPreferences("launcher", MODE_PRIVATE);
        prefs = getSharedPreferences("player", MODE_PRIVATE);
        Theme.now = Theme.find(launcher.getString("theme", "holo"));
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        player = Player.get(this);
        root = new RootView(this);
        view = new PlayerView(this, this);
        root.addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        setContentView(root);
        if (!Library.loaded) Library.load(this);
        intent(b == null ? getIntent() : null);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        intent(i);
    }

    private void intent(Intent i) {
        if (i == null) return;
        if (Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null) {
            player.play(Collections.singletonList(Library.fromUri(this, i.getData())), 0, false);
            view.showNow();
        } else if (NOW.equals(i.getAction())) {
            view.showNow();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        player.listeners.add(redraw);
        Library.changed = redraw;
        view.live = true;
        root.colors(view.background(), Theme.now.strip);
        view.requestFocus();
        view.invalidate();
    }

    @Override
    protected void onPause() {
        // no animating behind the screen
        view.live = false;
        player.listeners.remove(redraw);
        Library.changed = null;
        super.onPause();
    }

    @Override
    public void onBackPressed() {
    }

    public void ready() {
        view.invalidate();
    }

    public String str(int id) {
        return getString(id);
    }

    public int softKey(boolean left) {
        return launcher.getInt(left ? "soft_l" : "soft_r", -1);
    }

    public void call() {
        try {
            startActivity(new Intent(Intent.ACTION_CALL_BUTTON).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
        }
    }

    public void volumeKey(int d) {
        Volume.media(audio, volume() + d, 0);
    }

    public int volume() {
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC);
    }

    public int maxVolume() {
        return audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
    }

    public boolean loading() {
        return !Library.loaded;
    }

    public List<Song> songs() {
        return Library.songs;
    }

    public List<Group> albums() {
        return Library.albums;
    }

    public List<Group> artists() {
        return Library.artists;
    }

    public void rescan() {
        Library.rescan(this);
    }

    public Song peek(int d) {
        return player.peek(d);
    }

    public int index() {
        return player.index();
    }

    public int count() {
        return player.count();
    }

    public boolean playing() {
        return player.playing();
    }

    public int pos() {
        return player.pos();
    }

    public int dur() {
        return player.dur();
    }

    public boolean shuffle() {
        return player.shuffle;
    }

    public int repeat() {
        return player.repeat;
    }

    public void play(List<Song> l, int i, boolean mix) {
        player.play(l, i, mix);
    }

    public void toggle() {
        player.toggle();
    }

    public void skip(int d) {
        player.skip(d);
    }

    public void seek(int ms) {
        player.seek(ms);
    }

    public void flipShuffle() {
        player.flipShuffle();
    }

    public void cycleRepeat() {
        player.cycleRepeat();
    }

    public Cover cover(Song s, boolean album) {
        return Art.get(this, s, album, this);
    }

    public boolean effects() {
        return prefs.getBoolean("effects", true);
    }

    public void flipEffects() {
        prefs.edit().putBoolean("effects", !effects()).apply();
    }

    public void exit() {
        moveTaskToBack(true);
    }
}
