package pl.mocor.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;

import java.util.List;

public class DrawerView extends ScreenView {
    private final Host host;
    private static final int COLS = 3;
    int sel;
    private int firstRow;
    private float markX = -1, markY, scroll, pop;
    private int popped = -1;
    private long opened;

    // icons fly in one after another
    void open() {
        sel = 0;
        markX = -1;
        opened = SystemClock.uptimeMillis();
    }

    public DrawerView(Context c, Host host) {
        super(c, host);
        this.host = host;
    }

    @Override
    int background() {
        return Theme.now.drawer;
    }

    @Override
    void key(int k) {
        List<AppItem> apps = host.apps();
        int n = apps.size();
        if (k == K_BACK || k == K_SOFT_R) {
            host.home();
            return;
        }
        if (n == 0) return;
        sel = Math.min(sel, n - 1);
        switch (k) {
            case K_LEFT: if (sel % COLS > 0) sel--; break;
            case K_RIGHT: if (sel % COLS < COLS - 1 && sel < n - 1) sel++; break;
            case K_UP: if (sel >= COLS) sel -= COLS; break;
            case K_DOWN:
                // last row can be shorter
                if (sel / COLS < (n - 1) / COLS) sel = Math.min(sel + COLS, n - 1);
                break;
            case K_OK: host.launch(apps.get(sel)); break;
            case K_SOFT_L: host.options(apps.get(sel)); break;
        }
    }

    @Override
    void paintScreen(Canvas c) {
        List<AppItem> apps = host.apps();
        int n = apps.size();
        if (n == 0) {
            header(c, host.str(R.string.loading), null, 0);
            bar(c, null, null, host.str(R.string.back));
            return;
        }
        sel = Math.min(sel, n - 1);
        int rows = (n + COLS - 1) / COLS;
        float top = HEAD + 3, room = h - BAR - top - 3;
        int shown = Math.max(1, (int) (room / 68));
        float rh = room / shown;
        int row = sel / COLS;
        if (row < firstRow) firstRow = row;
        if (row >= firstRow + shown) firstRow = row - shown + 1;
        firstRow = Math.max(0, Math.min(firstRow, rows - shown));

        header(c, apps.get(sel).label, null, 0);
        float wx = 6 + sel % COLS * 76, wy = row * rh;
        if (markX < 0) {
            markX = wx;
            markY = wy;
            scroll = firstRow * rh;
        }
        markX = glide(markX, wx, 24);
        markY = glide(markY, wy, 24);
        scroll = glide(scroll, firstRow * rh, 18);
        if (popped != sel) {
            popped = sel;
            pop = 0;
        }
        pop = glide(pop, 5, 14);
        long age = SystemClock.uptimeMillis() - opened;

        c.save();
        c.clipRect(0, HEAD, 240, h - BAR);
        float y = top + markY - scroll;
        box(c, markX + 2, y + 2, markX + 74, y + rh - 2, 3, Theme.now.cell);
        ring(c, markX + 2, y + 2, markX + 74, y + rh - 2, 2, Theme.now.accent);
        for (int at = (int) (scroll / rh) * COLS; at < n; at++) {
            y = top + at / COLS * rh - scroll;
            if (y > h - BAR) break;
            float in = 1;
            if (anim) {
                in = Math.max(0, Math.min(1, (age - (at - firstRow * COLS) * 11) / 120f));
                in = 1 - (1 - in) * (1 - in);
                if (in < 1) invalidate();
            }
            float s = 48 + (anim && at == sel ? pop : 0);
            int alpha = (int) ((apps.get(at).hidden ? 90 : 255) * in);
            bitmap(c, apps.get(at).icon, 6 + at % COLS * 76 + 38 - s / 2, y + (rh - s) / 2 + (1 - in) * 22, s, alpha);
        }
        c.restore();
        scrollbar(c, firstRow, shown, rows, top, top + room);
        bar(c, host.str(R.string.options), host.str(R.string.open), host.str(R.string.back));
    }
}
