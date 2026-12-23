package pl.mocor.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Telephony;

import java.io.FileOutputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Apps {
    static final String SETTINGS = "launcher.settings";
    static final String PLAYER = "pl.mocor.launcher/pl.mocor.launcher.PlayerActivity";

    private static class Skin {
        final String key, icon;
        final int label;

        Skin(String key, String icon, int label) {
            this.key = key;
            this.icon = icon;
            this.label = label;
        }
    }

    // first match wins, gallery and dialer apks have more than one app inside
    private static final Skin[] SKINS = {
            new Skin("com.android.browser/", "browser", 0),
            new Skin("com.sprd.sprdcalculator/", "calculator", 0),
            new Skin("com.android.calendar/", "calendar", 0),
            new Skin("com.android.camera2/", "camera", 0),
            new Skin("com.android.deskclock/", "clock", 0),
            new Skin("com.android.contacts/", "contacts", 0),
            new Skin("com.android.providers.downloads.ui/", "downloads", 0),
            new Skin("com.sprd.fileexplorer/", "files", 0),
            new Skin("com.thunderst.radio/", "radio", 0),
            new Skin("com.android.gallery3d/com.sprd.gallery3d.app.VideoActivity", "video", 0),
            new Skin("com.android.gallery3d/", "gallery", 0),
            new Skin("com.android.dialer/com.android.dialer.calllog.CallLogActivity", "history", R.string.app_history),
            // holo only, stock one is already fine on mocor
            new Skin("com.android.dialer/", "phone", 0),
            new Skin("ru.playsoftware.j2meloader/", "j2me", 0),
            new Skin("com.android.mms/", "sms", R.string.app_sms),
            new Skin("com.android.music/", "music", 0),
            new Skin(PLAYER, "music", R.string.media_player),
            new Skin("com.sprd.note/", "note", 0),
            new Skin("com.android.settings/", "settings", 0),
            new Skin("com.android.soundrecorder/", "recorder", 0),
    };

    private static final String STOCK_MUSIC = "com.android.music/com.android.music.WelcomeActivity";

    // hidden once by default, unhiding sticks
    private static final String[] JUNK = {
            STOCK_MUSIC,
            "com.sprd.firewall/com.sprd.firewall.ui.CallFireWallActivity",
            "uk.co.sliderhome.keydebounce/uk.co.sliderhome.keydebounce.MainActivity"
    };

    private final Context ctx;
    private final SharedPreferences prefs;
    private final Runnable changed;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    List<AppItem> all = new ArrayList<AppItem>();
    // whats in the drawer, without the hidden ones
    List<AppItem> shown = new ArrayList<AppItem>();
    List<AppItem> pins = new ArrayList<AppItem>();

    public Apps(Context c, SharedPreferences p, Runnable changed) {
        ctx = c;
        prefs = p;
        this.changed = changed;
        if (!p.contains("junk2")) {
            String h = p.getString("hidden", "");
            boolean first = !p.contains("junk_done");
            for (String k : JUNK) if (!h.contains(k) && (first || k == STOCK_MUSIC)) h += k + "\n";
            p.edit().putString("hidden", h).putBoolean("junk2", true).apply();
            String pins = p.getString("pins", "");
            if (pins.contains(STOCK_MUSIC) && !pins.contains(PLAYER))
                p.edit().putString("pins", pins.replace(STOCK_MUSIC, PLAYER)).apply();
        }
    }

    public void load(final int iconPx) {
        worker.execute(new Runnable() {
            public void run() {
                final List<AppItem> list = query(iconPx);
                dump(list);
                final String first = prefs.contains("pins") ? null : defaults(list);
                ui.post(new Runnable() {
                    public void run() {
                        all = list;
                        if (first != null) prefs.edit().putString("pins", first).apply();
                        resolvePins();
                        resolveShown();
                        changed.run();
                    }
                });
            }
        });
    }

    // adb pull /data/data/pl.mocor.launcher/files/apki.txt
    // world readable so it works with no root and no sd
    @SuppressWarnings("deprecation")
    private void dump(List<AppItem> list) {
        StringBuilder b = new StringBuilder();
        for (AppItem a : list) b.append(a.label).append(" | ").append(a.key()).append(a.system ? " | system" : "").append("\r\n");
        try {
            FileOutputStream f = ctx.openFileOutput("apki.txt", Context.MODE_WORLD_READABLE);
            f.write(b.toString().getBytes("UTF-8"));
            f.close();
        } catch (Exception e) {
        }
    }

    public void stop() {
        worker.shutdown();
    }

    private List<AppItem> query(int px) {
        PackageManager pm = ctx.getPackageManager();
        List<AppItem> out = new ArrayList<AppItem>();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            AppItem a = new AppItem();
            a.pkg = r.activityInfo.packageName;
            a.cls = r.activityInfo.name;
            CharSequence l = r.loadLabel(pm);
            a.label = l == null ? a.pkg : l.toString().trim();
            Skin skin = skin(a.key());
            if (skin != null && skin.label != 0) a.label = ctx.getString(skin.label);
            a.system = (r.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    // uninstalling the player would take the whole launcher with it
                    || a.pkg.equals(ctx.getPackageName());
            a.icon = raster(icon(pm, r), px);
            out.add(a);
        }
        final Collator col = Collator.getInstance();
        Collections.sort(out, new Comparator<AppItem>() {
            public int compare(AppItem x, AppItem y) {
                return col.compare(x.label, y.label);
            }
        });
        AppItem s = new AppItem();
        s.pkg = ctx.getPackageName();
        s.cls = SETTINGS;
        s.label = ctx.getString(R.string.settings);
        s.system = true;
        s.icon = raster(own("launcher"), px);
        out.add(s);
        return out;
    }

    // ldpi icons are 36px and look like crap, take the bigger ones and scale down
    private Drawable icon(PackageManager pm, ResolveInfo r) {
        ActivityInfo ai = r.activityInfo;
        Skin skin = skin(ai.packageName + "/" + ai.name);
        Drawable own = skin == null ? null : own(skin.icon);
        if (own != null) return own;
        try {
            Resources res = pm.getResourcesForApplication(ai.applicationInfo);
            Drawable d = res.getDrawableForDensity(ai.getIconResource(), 240);
            if (d != null) return d;
        } catch (Exception e) {
        }
        return r.loadIcon(pm);
    }

    // our icon and label for this one, null if we leave it alone
    private static Skin skin(String key) {
        for (Skin s : SKINS) if (key.startsWith(s.key)) return s;
        return null;
    }

    private Drawable own(String name) {
        Resources res = ctx.getResources();
        int id = res.getIdentifier(Theme.now.icons + name, "drawable", ctx.getPackageName());
        return id == 0 ? null : res.getDrawable(id);
    }

    static Bitmap raster(Drawable d, int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        if (d == null) return b;
        int w = d.getIntrinsicWidth(), h = d.getIntrinsicHeight();
        int max = Math.max(w, h);
        if (w <= 0 || h <= 0) w = h = max = 1;
        w = w * px / max;
        h = h * px / max;
        d.setFilterBitmap(true);
        d.setBounds((px - w) / 2, (px - h) / 2, (px + w) / 2, (px + h) / 2);
        d.draw(new Canvas(b));
        return b;
    }


    private List<String> hidden() {
        return new ArrayList<String>(Arrays.asList(prefs.getString("hidden", "").split("\n")));
    }

    public void hide(AppItem a, boolean on) {
        List<String> l = hidden();
        l.remove(a.key());
        l.remove("");
        if (on) l.add(a.key());
        StringBuilder b = new StringBuilder();
        for (String k : l) b.append(k).append('\n');
        prefs.edit().putString("hidden", b.toString()).apply();
        resolveShown();
    }

    void resolveShown() {
        List<String> h = hidden();
        boolean peek = prefs.getBoolean("show_hidden", false);
        List<AppItem> l = new ArrayList<AppItem>();
        for (AppItem a : all) {
            a.hidden = h.contains(a.key());
            if (!a.hidden || peek) l.add(a);
        }
        shown = l;
    }


    private List<String> keys() {
        String s = prefs.getString("pins", "");
        List<String> l = new ArrayList<String>();
        for (String k : s.split("\n")) if (k.length() > 0) l.add(k);
        return l;
    }

    private void save(List<String> l) {
        StringBuilder b = new StringBuilder();
        for (String k : l) b.append(k).append('\n');
        prefs.edit().putString("pins", b.toString()).apply();
        resolvePins();
    }

    private void resolvePins() {
        List<AppItem> l = new ArrayList<AppItem>();
        for (String k : keys())
            for (AppItem a : all)
                if (a.key().equals(k)) l.add(a);
        pins = l;
    }

    public boolean pinned(AppItem a) {
        return keys().contains(a.key());
    }

    public void pin(AppItem a, boolean on) {
        List<String> l = keys();
        l.remove(a.key());
        if (on) l.add(a.key());
        save(l);
    }

    public void move(AppItem a, int d) {
        int at = -1;
        for (int i = 0; i < pins.size(); i++) if (pins.get(i).key().equals(a.key())) at = i;
        if (at < 0 || at + d < 0 || at + d >= pins.size()) return;
        // swap by key, some pins may be gone from the list when the sd is out
        List<String> l = keys();
        Collections.swap(l, l.indexOf(a.key()), l.indexOf(pins.get(at + d).key()));
        save(l);
    }

    private String defaults(List<AppItem> list) {
        List<AppItem> got = new ArrayList<AppItem>();
        add(got, list, resolve(new Intent(Intent.ACTION_DIAL)));
        String sms = Telephony.Sms.getDefaultSmsPackage(ctx);
        add(got, list, sms == null ? null : new ComponentName(sms, ""));
        add(got, list, new ComponentName(ctx, PlayerActivity.class));
        add(got, list, resolve(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)));
        for (String s : Arrays.asList("notpipe", "newpipe", "youtube")) {
            if (got.size() >= 5) break;
            for (AppItem a : list)
                if (got.size() < 5 && !got.contains(a) && a.pkg.toLowerCase().contains(s)) got.add(a);
        }
        if (got.size() < 5) add(got, list, resolve(new Intent(android.provider.Settings.ACTION_SETTINGS)));
        StringBuilder b = new StringBuilder();
        for (AppItem a : got) b.append(a.key()).append('\n');
        return b.toString();
    }

    private ComponentName resolve(Intent i) {
        List<ResolveInfo> l = ctx.getPackageManager().queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY);
        if (l.isEmpty()) l = ctx.getPackageManager().queryIntentActivities(i, 0);
        return l.isEmpty() ? null : new ComponentName(l.get(0).activityInfo.packageName, l.get(0).activityInfo.name);
    }

    // dialer and contacts often live in the same apk, so exact class goes first
    private static void add(List<AppItem> got, List<AppItem> list, ComponentName c) {
        if (c == null) return;
        AppItem hit = null;
        for (AppItem a : list) {
            if (!a.pkg.equals(c.getPackageName()) || got.contains(a)) continue;
            if (a.cls.equals(c.getClassName())) {
                hit = a;
                break;
            }
            if (hit == null) hit = a;
        }
        if (hit != null) got.add(hit);
    }
}
