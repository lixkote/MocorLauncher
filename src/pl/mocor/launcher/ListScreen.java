package pl.mocor.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;

// kaios style options list, used for app options and launcher settings
public class ListScreen extends ScreenView {
    private final Host host;
    public interface Listener {
        void picked(int id);
        void closed();
    }

    private final String title;
    private final int[] ids;
    private final String[] values;
    private final Listener listener;
    int sel;
    // radio dots when >= 0
    int checked = -1;
    // mocordroid opens options as a sheet over the old screen
    ScreenView under;
    private int first;
    private float mark = -1;

    // ids are string ids too, saves a lookup table
    public ListScreen(Context c, Host host, String title, int[] ids, String[] values, Listener l) {
        super(c, host);
        this.host = host;
        this.title = title;
        this.ids = ids;
        this.values = values;
        listener = l;
    }

    @Override
    void key(int k) {
        int n = ids.length;
        switch (k) {
            case K_UP: sel = (sel + n - 1) % n; break;
            case K_DOWN: sel = (sel + 1) % n; break;
            case K_OK: listener.picked(ids[sel]); break;
            case K_BACK:
            case K_SOFT_R: listener.closed(); break;
        }
    }

    @Override
    void paintScreen(Canvas c) {
        Theme t = Theme.now;
        int n = ids.length;
        float top = HEAD;
        if (under != null) {
            under.h = h;
            under.paintScreen(c);
            box(c, 0, 0, 240, h, 0, 0x8C000000);
            top = Math.max(HEAD, h - BAR - n * 38);
            box(c, 0, top, 240, h, 0, t.panel);
        } else {
            header(c, title, null, 0);
        }
        float room = h - BAR - top;
        int shown = Math.min(n, (int) (room / 38));
        float rh = room / (int) (room / 38);
        if (sel < first) first = sel;
        if (sel >= first + shown) first = sel - shown + 1;
        mark = mark < 0 ? (sel - first) * rh : glide(mark, (sel - first) * rh, 24);
        box(c, 0, top + mark, 240, top + mark + rh, 0, t.sel);
        for (int i = 0; i < shown; i++) {
            int at = first + i;
            float y = top + i * rh;
            boolean f = at == sel;
            if (!f && under == null && Math.abs(y - top - mark) > rh * 0.9f) box(c, 10, y + rh - 1, 230, y + rh, 0, t.line);
            boolean v = values != null && values[at] != null;
            text(c, host.str(ids[at]), 12, y + rh / 2 + 5, 15, REGULAR, f ? t.selText : t.text, Paint.Align.LEFT, v ? 134 : 214);
            if (v) text(c, values[at], 230, y + rh / 2 + 5, 12, REGULAR, f ? t.selText : t.accent, Paint.Align.RIGHT, 80);
            if (checked >= 0) {
                paint.setColor(f ? t.selText : t.accent);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f);
                c.drawCircle(220, y + rh / 2, 7, paint);
                paint.setStyle(Paint.Style.FILL);
                if (at == checked) c.drawCircle(220, y + rh / 2, 4, paint);
            }
        }
        scrollbar(c, first, shown, n, top + 2, h - BAR - 2);
        bar(c, null, host.str(R.string.select), host.str(R.string.back));
    }
}
