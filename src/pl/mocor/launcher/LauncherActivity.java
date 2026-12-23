package pl.mocor.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LauncherActivity extends Activity implements Host {
    private SharedPreferences prefs;
    private Apps apps;
    private Controls controls;
    private Notices notices;
    private boolean front;
    private RootView root;
    private ScreenView screen;
    private HomeView home;
    private DrawerView drawer;

    private final BroadcastReceiver clockTick = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            screen.invalidate();
        }
    };

    private final Runnable noticesChanged = new Runnable() {
        public void run() {
            // nobody looks at it now, onResume will catch up
            if (!front) return;
            notices.refresh(apps.all, iconPx());
            screen.invalidate();
        }
    };

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            loadApps();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        apps = new Apps(this, prefs, new Runnable() {
            public void run() {
                noticesChanged.run();
                screen.invalidate();
            }
        });
        controls = new Controls(this, new Controls.Listener() {
            public void torchFailed() {
                screen.say(str(R.string.torch_fail));
            }

            public void denied(int tile) {
                screen.say(str(R.string.denied));
                open(Controls.settings(0, tile));
            }
        });
        notices = new Notices(this);
        NoticeService.changed = noticesChanged;
        Theme.now = Theme.find(prefs.getString("theme", "holo"));
        ScreenView.anim = prefs.getBoolean("anim", true);
        root = new RootView(this);
        setContentView(root);
        home = new HomeView(this, this);
        drawer = new DrawerView(this, this);
        show(home);
        loadApps();

        DisplayMetrics m = getResources().getDisplayMetrics();
        WallpaperManager.getInstance(this).suggestDesiredDimensions(m.widthPixels, m.heightPixels);

        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(packages, f);
        f = new IntentFilter(Intent.ACTION_EXTERNAL_APPLICATIONS_AVAILABLE);
        f.addAction(Intent.ACTION_EXTERNAL_APPLICATIONS_UNAVAILABLE);
        registerReceiver(packages, f);
    }

    private void loadApps() {
        apps.load(iconPx());
    }

    private int iconPx() {
        return Math.max(48, getResources().getDisplayMetrics().widthPixels / 5);
    }

    @Override
    protected void onDestroy() {
        if (NoticeService.changed == noticesChanged) NoticeService.changed = null;
        unregisterReceiver(packages);
        apps.stop();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(clockTick, f);
        front = true;
        noticesChanged.run();
        screen.invalidate();
        screen.requestFocus();
    }

    @Override
    protected void onPause() {
        front = false;
        unregisterReceiver(clockTick);
        super.onPause();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (Intent.ACTION_MAIN.equals(i.getAction())) goHome();
    }

    @Override
    public void onBackPressed() {
    }

    private void goHome() {
        home.focus = -1;
        show(home);
    }

    private static final int MOVE = 120;

    private void show(ScreenView v) {
        ScreenView old = screen;
        if (old == v) {
            root.colors(v.background(), v.strip(), 0);
        } else {
            screen = v;
            // someone was faster than the animation
            for (int i = root.getChildCount() - 1; i >= 0; i--) {
                still(root.getChildAt(i));
                if (root.getChildAt(i) != old) root.removeViewAt(i);
            }
            still(v);
            root.addView(v, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            // settings lists rebuild themselves, no point in sliding those
            boolean move = ScreenView.anim && old != null && root.getWidth() > 0
                    && !(old instanceof ListScreen && v instanceof ListScreen);
            root.colors(v.background(), v.strip(), move ? MOVE : 0);
            if (move) move(old, v);
            else if (old != null) root.removeView(old);
        }
        v.requestFocus();
        v.invalidate();
    }

    private static void still(View v) {
        v.animate().setListener(null).cancel();
        v.setAlpha(1);
        v.setScaleX(1);
        v.setScaleY(1);
        v.setTranslationX(0);
        v.setTranslationY(0);
        v.setLayerType(View.LAYER_TYPE_NONE, null);
    }

    // quick settings drop from the top, notifications come from the left, lists from the right, apps from below
    private void move(final ScreenView old, ScreenView v) {
        boolean closing = v == home || v == drawer && old instanceof ListScreen;
        ScreenView side = closing ? old : v;
        float w = root.getWidth(), h = root.getHeight(), x = 0, y = 0;
        if (side instanceof QuickView) y = -h * 0.35f;
        else if (side instanceof NoticesView) x = -w * 0.4f;
        else if (side instanceof DrawerView) y = h * 0.2f;
        else if (side instanceof ListScreen && ((ListScreen) side).under != null) y = h * 0.15f;
        else x = w * 0.4f;
        old.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        ViewPropertyAnimator out = old.animate().alpha(0).setDuration(closing ? MOVE : MOVE * 2 / 3);
        if (closing) {
            out.translationX(x).translationY(y).setInterpolator(new AccelerateInterpolator());
            v.setAlpha(0);
            v.setScaleX(1.06f);
            v.setScaleY(1.06f);
        } else {
            out.scaleX(0.94f).scaleY(0.94f).setInterpolator(new DecelerateInterpolator());
            v.setAlpha(0);
            v.setTranslationX(x);
            v.setTranslationY(y);
        }
        out.setListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                still(old);
                if (old != screen) root.removeView(old);
            }
        });
        v.animate().alpha(1).scaleX(1).scaleY(1).translationX(0).translationY(0)
                .setDuration(MOVE).setInterpolator(new DecelerateInterpolator(1.6f)).setListener(null);
    }

    private boolean open(Intent i) {
        return open(i, false);
    }

    private boolean open(Intent i, boolean grow) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            int w = root.getWidth(), h = root.getHeight();
            if (grow && ScreenView.anim && w > 0)
                startActivity(i, ActivityOptions.makeScaleUpAnimation(root, w / 3, h / 3, w / 3, h / 3).toBundle());
            else
                startActivity(i);
            return true;
        } catch (Exception e) {
            screen.say(str(R.string.failed));
            return false;
        }
    }


    public String str(int id) {
        return getString(id);
    }

    public List<AppItem> apps() {
        return apps.shown;
    }

    public List<AppItem> pins() {
        return apps.pins;
    }

    public void launch(AppItem a) {
        if (Apps.SETTINGS.equals(a.cls)) {
            launcherSettings();
            return;
        }
        if (getPackageManager().checkPermission(android.Manifest.permission.CAMERA, a.pkg)
                == PackageManager.PERMISSION_GRANTED) Torch.release();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        i.setComponent(new ComponentName(a.pkg, a.cls));
        i.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        open(i, true);
    }

    public void notifications() {
        noticesChanged.run();
        show(new NoticesView(this, this));
    }

    public int noticeState() {
        return notices.state();
    }

    public void noticeAccess() {
        if (!open(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")))
            screen.say(str(R.string.access_adb));
    }

    public List<Notice> notices() {
        return notices.list;
    }

    public int noticeCount() {
        return notices.fresh();
    }

    public void openNotice(Notice n) {
        if (n.intent == null) return;
        Torch.release();
        try {
            n.intent.send(this, 0, new Intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (n.autoCancel) clearNotice(n);
        } catch (Exception e) {
            screen.say(str(R.string.failed));
        }
    }

    // drop it from our list right away, the system confirms a moment later
    public void clearNotice(Notice n) {
        notices.list.remove(n);
        NoticeService.cancel(n);
    }

    public void clearNotices() {
        for (Notice n : new ArrayList<Notice>(notices.list)) if (n.clearable) notices.list.remove(n);
        NoticeService.cancelAll();
    }

    public void stockNotices() {
        try {
            Object s = getSystemService("statusbar");
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(s);
        } catch (Exception e) {
            screen.say(str(R.string.failed));
        }
    }

    public void home() {
        show(home);
    }

    public void drawer() {
        drawer.open();
        show(drawer);
    }

    public void quick() {
        show(new QuickView(this, this));
    }

    public void call() {
        open(new Intent(Intent.ACTION_CALL_BUTTON));
    }

    public void volumeKey(int d) {
        int was = ring();
        controls.volumeKey(d);
        if (ring() != was) screen.say(str(R.string.bell) + ": " + str(QuickView.RING[ring()]));
    }

    public int ring() {
        return Ringer.mode(this);
    }

    public int softKey(boolean left) {
        return prefs.getInt(left ? "soft_l" : "soft_r", -1);
    }

    public void saveSoftKey(boolean left, int code) {
        prefs.edit().putInt(left ? "soft_l" : "soft_r", code).apply();
    }

    public boolean clockInMiddle() {
        return prefs.getBoolean("clock_mid", false);
    }

    private String time(String f) {
        return new SimpleDateFormat(f, Locale.getDefault()).format(new Date());
    }

    public String clock() {
        return time(DateFormat.is24HourFormat(this) ? "HH:mm" : "h:mm");
    }

    public String amPm() {
        return DateFormat.is24HourFormat(this) ? null : time("a");
    }

    public String day() {
        String s = time("EEEE");
        return s.substring(0, 1).toUpperCase(Locale.getDefault()) + s.substring(1);
    }

    public String date() {
        return time("d MMMM");
    }

    private final Art.Ready artReady = new Art.Ready() {
        public void ready() {
            screen.invalidate();
        }
    };

    private boolean ours() {
        Player p = Player.peek();
        return p != null && p.active && p.current() != null && (p.playing() || NoticeService.media == null || !NoticeService.media.playing);
    }

    public Media media() {
        if (!ours()) return NoticeService.media == null || NoticeService.media.title == null ? null : NoticeService.media;
        Player p = Player.peek();
        Media m = new Media();
        m.title = p.current().title;
        m.artist = p.current().artist;
        m.playing = p.playing();
        Cover c = Art.get(this, p.current(), false, artReady);
        m.art = c == null ? null : c.art;
        return m;
    }

    public void mediaKey(int d) {
        if (ours()) {
            if (d == 0) Player.peek().toggle();
            else Player.peek().skip(d);
        } else {
            NoticeService.mediaKey(d == 0 ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                    : d > 0 ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        }
    }

    public void openMedia() {
        if (!ours()) {
            // the notification knows how to open whatever is playing
            for (Notice n : notices.list)
                if (!n.clearable && n.intent != null && NoticeService.media != null && n.title != null
                        && n.title.equals(NoticeService.media.title)) {
                    openNotice(n);
                    return;
                }
            notifications();
            return;
        }
        open(new Intent(this, PlayerActivity.class).setAction(PlayerActivity.NOW));
    }

    public int tile(int i) {
        return controls.tile(i);
    }

    public void flip(int i) {
        if (i == GEAR) open(new Intent(Settings.ACTION_SETTINGS));
        else if (i == BELL && ringLocked() && ring() == Ringer.SOUND) screen.say(str(R.string.silent_msg));
        else controls.flip(i);
    }

    public void tileSettings(int row, int i) {
        open(Controls.settings(row, i));
    }

    public int level(int row) {
        return controls.level(row);
    }

    public int max(int row) {
        return controls.max(row);
    }

    public void step(int row, int d) {
        controls.step(row, d, 0);
    }

    public boolean ringLocked() {
        return controls.ringLocked();
    }


    private static int[] array(List<Integer> l) {
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return a;
    }

    public void options(final AppItem a) {
        boolean pinned = apps.pinned(a), own = Apps.SETTINGS.equals(a.cls);
        List<Integer> ids = new ArrayList<Integer>();
        ids.add(pinned ? R.string.unpin : R.string.pin);
        if (pinned && apps.pins.size() > 1) {
            ids.add(R.string.up);
            ids.add(R.string.down);
        }
        if (!own) ids.add(a.hidden ? R.string.unhide : R.string.hide);
        if (!own) ids.add(R.string.info);
        if (!a.system) ids.add(R.string.uninstall);
        if (!own) ids.add(R.string.settings);
        ListScreen menu = new ListScreen(this, this, a.label, array(ids), null, new ListScreen.Listener() {
            public void picked(int id) {
                Uri uri = Uri.fromParts("package", a.pkg, null);
                if (id == R.string.up || id == R.string.down) {
                    apps.move(a, id == R.string.up ? -1 : 1);
                    for (int i = 0; i < apps.pins.size(); i++)
                        if (apps.pins.get(i).key().equals(a.key()))
                            screen.say(str(R.string.pinned) + ": " + (i + 1) + "/" + apps.pins.size());
                    return;
                }
                if (id == R.string.settings) {
                    launcherSettings();
                    return;
                }
                show(drawer);
                if (id == R.string.pin || id == R.string.unpin) apps.pin(a, id == R.string.pin);
                else if (id == R.string.hide || id == R.string.unhide) apps.hide(a, id == R.string.hide);
                else if (id == R.string.info) open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri));
                else if (id == R.string.uninstall) open(new Intent(Intent.ACTION_DELETE, uri));
            }

            public void closed() {
                show(drawer);
            }
        });
        if (Theme.now.mocor) menu.under = drawer;
        show(menu);
    }

    private void launcherSettings() {
        settingsAt(0);
    }

    private void walls() {
        show(new WallView(this, this, home, new WallView.Listener() {
            public void picked(final int res) {
                screen.say(str(R.string.loading));
                new Thread("wallpaper") {
                    public void run() {
                        boolean ok;
                        try {
                            WallpaperManager.getInstance(LauncherActivity.this).setResource(res);
                            ok = true;
                        } catch (Exception e) {
                            ok = false;
                        }
                        final boolean done = ok;
                        runOnUiThread(new Runnable() {
                            public void run() {
                                if (done) goHome();
                                screen.say(str(done ? R.string.wall_done : R.string.failed));
                            }
                        });
                    }
                }.start();
            }

            public void other() {
                open(new Intent(Intent.ACTION_SET_WALLPAPER));
            }

            public void closed() {
                settingsAt(4);
            }
        }));
    }

    private void themes() {
        final int[] ids = {R.string.theme_mocor, R.string.theme_dark, R.string.theme_holo};
        ListScreen l = new ListScreen(this, this, str(R.string.themes), ids, null, new ListScreen.Listener() {
            public void picked(int id) {
                for (int i = 0; i < ids.length; i++) if (ids[i] == id) Theme.now = Theme.ALL[i];
                prefs.edit().putString("theme", Theme.now.id).apply();
                loadApps();
                themes();
            }

            public void closed() {
                settingsAt(0);
            }
        });
        for (int i = 0; i < ids.length; i++) if (Theme.ALL[i] == Theme.now) l.sel = l.checked = i;
        show(l);
    }

    private void keyboardAt(int sel) {
        int[] ids = {R.string.kb_enable, R.string.kb_choose, R.string.kb_speed, R.string.kb_back};
        final int speed = prefs.getInt("kb_speed", 1);
        final boolean back = prefs.getBoolean("kb_back", true);
        String[] val = {null, null, str(speed == 0 ? R.string.fast : speed == 1 ? R.string.normal : R.string.slow),
                str(back ? R.string.yes : R.string.no)};
        ListScreen l = new ListScreen(this, this, str(R.string.keyboard), ids, val, new ListScreen.Listener() {
            public void picked(int id) {
                if (id == R.string.kb_enable) {
                    open(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                } else if (id == R.string.kb_choose) {
                    ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker();
                } else if (id == R.string.kb_speed) {
                    prefs.edit().putInt("kb_speed", (speed + 1) % 3).apply();
                    keyboardAt(2);
                } else {
                    prefs.edit().putBoolean("kb_back", !back).apply();
                    keyboardAt(3);
                }
            }

            public void closed() {
                settingsAt(9);
            }
        });
        l.sel = sel;
        show(l);
    }

    private String softName(boolean left) {
        int c = softKey(left);
        return c < 0 ? str(R.string.soft_def) : ScreenView.name(c);
    }

    private void settingsAt(final int sel) {
        int[] ids = {R.string.themes, R.string.anims, R.string.clock, R.string.show_hidden, R.string.wallpaper, R.string.soft_l, R.string.soft_r, R.string.soft_reset,
                R.string.notice_access, R.string.keyboard, R.string.default_home, R.string.sys_settings};
        String[] val = {null, str(ScreenView.anim ? R.string.yes : R.string.no), str(clockInMiddle() ? R.string.clock_mid : R.string.clock_top),
                str(prefs.getBoolean("show_hidden", false) ? R.string.yes : R.string.no), null,
                softName(true), softName(false), null, null, null, null, null};
        final ListScreen l = new ListScreen(this, this, str(R.string.settings), ids, val, new ListScreen.Listener() {
            public void picked(int id) {
                if (id == R.string.themes) {
                    themes();
                } else if (id == R.string.anims) {
                    ScreenView.anim = !ScreenView.anim;
                    prefs.edit().putBoolean("anim", ScreenView.anim).apply();
                    settingsAt(1);
                } else if (id == R.string.clock) {
                    prefs.edit().putBoolean("clock_mid", !clockInMiddle()).apply();
                    settingsAt(2);
                } else if (id == R.string.show_hidden) {
                    prefs.edit().putBoolean("show_hidden", !prefs.getBoolean("show_hidden", false)).apply();
                    apps.resolveShown();
                    settingsAt(3);
                } else if (id == R.string.keyboard) {
                    keyboardAt(0);
                } else if (id == R.string.notice_access) {
                    noticeAccess();
                } else if (id == R.string.wallpaper) {
                    walls();
                } else if (id == R.string.soft_l || id == R.string.soft_r) {
                    final boolean left = id == R.string.soft_l;
                    show(new CaptureView(LauncherActivity.this, LauncherActivity.this, left, new Runnable() {
                        public void run() {
                            settingsAt(left ? 5 : 6);
                        }
                    }));
                } else if (id == R.string.soft_reset) {
                    prefs.edit().remove("soft_l").remove("soft_r").apply();
                    settingsAt(7);
                } else if (id == R.string.default_home) {
                    defaultHome();
                } else {
                    open(new Intent(Settings.ACTION_SETTINGS));
                }
            }

            public void closed() {
                show(home);
            }
        });
        l.sel = sel;
        show(l);
    }

    // 4.4 has a home screen page in settings but not every build kept it
    private void defaultHome() {
        Intent i = new Intent("android.settings.HOME_SETTINGS");
        if (i.resolveActivity(getPackageManager()) == null) {
            i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            i = Intent.createChooser(i, str(R.string.default_home));
        }
        open(i);
    }
}
