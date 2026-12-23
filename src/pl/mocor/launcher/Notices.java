package pl.mocor.launcher;

import android.app.Notification;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Chronometer;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

// turns raw notifications into something the list can draw
public class Notices {
    private final Context ctx;
    List<Notice> list = new ArrayList<Notice>();

    public Notices(Context c) {
        ctx = c;
    }

    public int state() {
        String s = Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
        if (s == null || !s.contains(ctx.getPackageName() + "/")) return Host.OFF;
        return NoticeService.live == null ? Host.BUSY : Host.ON;
    }

    public int fresh() {
        int n = 0;
        for (Notice x : list) if (x.clearable) n++;
        return n;
    }

    public void refresh(List<AppItem> apps, int px) {
        StatusBarNotification[] a = NoticeService.active();
        // newest on top, the undeletable crap at the bottom
        Arrays.sort(a, new Comparator<StatusBarNotification>() {
            public int compare(StatusBarNotification x, StatusBarNotification y) {
                if (x.isClearable() != y.isClearable()) return x.isClearable() ? -1 : 1;
                return Long.valueOf(y.getPostTime()).compareTo(x.getPostTime());
            }
        });
        List<Notice> l = new ArrayList<Notice>();
        for (StatusBarNotification s : a) l.add(convert(s, apps, px));
        list = l;
    }

    private Notice convert(StatusBarNotification s, List<AppItem> apps, int px) {
        Notification n = s.getNotification();
        Notice o = new Notice();
        o.pkg = s.getPackageName();
        o.tag = s.getTag();
        o.id = s.getId();
        o.clearable = s.isClearable();
        o.autoCancel = (n.flags & Notification.FLAG_AUTO_CANCEL) != 0;
        o.intent = n.contentIntent;
        long t = n.when > 0 ? n.when : s.getPostTime();
        o.time = DateUtils.isToday(t) ? DateFormat.getTimeFormat(ctx).format(new Date(t))
                : DateUtils.formatDateTime(ctx, t, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_NUMERIC_DATE | DateUtils.FORMAT_NO_YEAR);

        for (AppItem a : apps) {
            if (!a.pkg.equals(o.pkg)) continue;
            o.app = a.label;
            o.icon = a.icon;
            break;
        }
        if (o.app == null) fromPackage(o, n, px);

        Bundle b = n.extras;
        if (b != null) {
            o.title = str(b.getCharSequence(Notification.EXTRA_TITLE));
            o.text = str(b.getCharSequence("android.bigText"));
            if (o.text.length() == 0) o.text = lines(b.getCharSequenceArray(Notification.EXTRA_TEXT_LINES));
            if (o.text.length() == 0) o.text = str(b.getCharSequence(Notification.EXTRA_TEXT));
        }
        if (empty(o.title) && empty(o.text)) fromViews(o, n);
        if (empty(o.text)) o.text = str(n.tickerText);
        if (empty(o.title)) o.title = o.app;
        if (o.text.equals(o.title)) o.text = "";
        return o;
    }

    private void fromPackage(Notice o, Notification n, int px) {
        PackageManager pm = ctx.getPackageManager();
        o.app = o.pkg;
        Drawable d = null;
        try {
            o.app = pm.getApplicationLabel(pm.getApplicationInfo(o.pkg, 0)).toString();
            d = pm.getResourcesForApplication(o.pkg).getDrawable(n.icon);
        } catch (Exception e) {
        }
        o.icon = Apps.raster(d, px);
    }

    // old players and other custom layouts have no extras, so inflate the thing and steal the texts
    private void fromViews(Notice o, Notification n) {
        if (n.contentView == null) return;
        try {
            List<String> t = new ArrayList<String>();
            walk(n.contentView.apply(ctx, new FrameLayout(ctx)), t);
            if (t.isEmpty()) return;
            o.title = t.remove(0);
            o.text = lines(t.toArray(new CharSequence[t.size()]));
        } catch (Exception e) {
        }
    }

    private static void walk(View v, List<String> out) {
        if (v == null || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), out);
        } else if (v instanceof TextView && !(v instanceof Chronometer)
                && !v.getClass().getName().contains("DateTimeView")) {
            String s = str(((TextView) v).getText());
            if (s.length() > 0) out.add(s);
        }
    }

    private static String lines(CharSequence[] a) {
        StringBuilder b = new StringBuilder();
        if (a != null) for (CharSequence s : a) {
            if (str(s).length() == 0) continue;
            if (b.length() > 0) b.append(", ");
            b.append(str(s));
        }
        return b.toString();
    }

    private static String str(CharSequence s) {
        return s == null ? "" : s.toString().replaceAll("\\s+", " ").trim();
    }

    private static boolean empty(String s) {
        return s == null || s.length() == 0;
    }
}
