package pl.mocor.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.ArrayList;
import java.util.List;

public class NoticesView extends ScreenView {
    private final Host host;
    int sel;
    private String selKey;
    private int first;

    public NoticesView(Context c, Host host) {
        super(c, host);
        this.host = host;
    }

    // list changes on its own, keep the cursor on the same thing or OK opens the wrong one
    private List<Notice> sync() {
        List<Notice> l = host.notices();
        if (selKey != null)
            for (int i = 0; i < l.size(); i++)
                if (l.get(i).key().equals(selKey)) sel = i;
        select(l, sel);
        return l;
    }

    private void select(List<Notice> l, int i) {
        sel = Math.max(0, Math.min(i, l.size() - 1));
        selKey = l.isEmpty() ? null : l.get(sel).key();
    }

    @Override
    void key(int k) {
        if (k == K_BACK || k == K_SOFT_R) {
            host.home();
            return;
        }
        if (host.noticeState() != Host.ON) {
            if (k == K_OK) host.noticeAccess();
            else if (k == K_SOFT_L) host.stockNotices();
            return;
        }
        List<Notice> l = sync();
        if (l.isEmpty()) return;
        Notice n = l.get(sel);
        switch (k) {
            case K_UP: select(l, sel - 1); break;
            case K_DOWN: select(l, sel + 1); break;
            case K_OK: host.openNotice(n); break;
            case K_SOFT_L: host.clearNotices(); break;
            case K_RIGHT:
                if (n.clearable) {
                    selKey = null;
                    host.clearNotice(n);
                } else {
                    say(host.str(R.string.not_clearable));
                }
                break;
        }
    }

    List<String> wrap(String s, float size, float width, int max) {
        List<String> out = new ArrayList<String>();
        type(size, REGULAR);
        while (s.length() > 0 && out.size() < max - 1) {
            int n = paint.breakText(s, true, width, null);
            if (n >= s.length()) break;
            int cut = s.lastIndexOf(' ', n);
            if (cut <= 0) cut = Math.max(1, n);
            out.add(s.substring(0, cut));
            s = s.substring(cut).trim();
        }
        // text() cuts the last one if its still too long
        if (s.length() > 0) out.add(s);
        return out;
    }

    private float rowHeight(Notice n, boolean f) {
        return 48 + (f ? 15 * Math.max(0, wrap(n.text, 12, 178, 4).size() - 1) : 0);
    }

    @Override
    void paintScreen(Canvas c) {
        Theme t = Theme.now;
        int state = host.noticeState();
        List<Notice> l = sync();
        header(c, host.str(R.string.notices), state == Host.ON && l.size() > 0 ? (sel + 1) + "/" + l.size() : null, t.sub);
        if (state != Host.ON) {
            info(c, host.str(state == Host.OFF ? R.string.access_off : R.string.access_wait));
            bar(c, host.str(R.string.stock), host.str(R.string.enable), host.str(R.string.back));
            return;
        }
        if (l.isEmpty()) {
            info(c, host.str(R.string.no_notices));
            bar(c, null, null, host.str(R.string.back));
            return;
        }

        float bottom = h - BAR;
        if (sel < first) first = sel;
        while (first < sel) {
            float sum = HEAD;
            for (int i = first; i <= sel; i++) sum += rowHeight(l.get(i), i == sel);
            if (sum <= bottom) break;
            first++;
        }
        first = Math.min(first, l.size() - 1);

        float y = HEAD;
        int shown = 0;
        for (int i = first; i < l.size() && y < bottom; i++) {
            Notice n = l.get(i);
            boolean f = i == sel;
            float rh = rowHeight(n, f);
            if (f) box(c, 0, y, 240, y + rh, 0, t.row);
            else box(c, 10, y + rh - 1, 230, y + rh, 0, t.line);
            bitmap(c, n.icon, 8, y + 8, 32);
            type(11, REGULAR);
            float tw = paint.measureText(n.time);
            text(c, n.title, 47, y + 19, 14, f ? BOLD : REGULAR, f ? t.selText : t.text, Paint.Align.LEFT, 172 - tw);
            text(c, n.time, 230, y + 18, 11, REGULAR, f ? t.selText : t.sub, Paint.Align.RIGHT, 60);
            float ty = y + 36;
            for (String s : wrap(n.text.length() > 0 ? n.text : n.app, 12, 178, f ? 4 : 1)) {
                text(c, s, 47, ty, 12, REGULAR, f ? t.selSub : t.sub, Paint.Align.LEFT, 178);
                ty += 15;
            }
            y += rh;
            if (y <= bottom) shown++;
        }
        scrollbar(c, Math.min(first, l.size() - shown), shown, l.size(), HEAD + 2, bottom - 2);
        bar(c, fresh(l) ? host.str(R.string.clear) : null, host.str(R.string.open), host.str(R.string.back));
    }

    private static boolean fresh(List<Notice> l) {
        for (Notice n : l) if (n.clearable) return true;
        return false;
    }

    private void info(Canvas c, String s) {
        List<String> w = wrap(s, 14, 208, 8);
        float y = HEAD + (h - BAR - HEAD) / 2 - w.size() * 9 + 12;
        for (String x : w) {
            text(c, x, 120, y, 14, REGULAR, Theme.now.text, Paint.Align.CENTER, 220);
            y += 19;
        }
    }
}
