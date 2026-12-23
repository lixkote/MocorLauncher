package pl.mocor.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.List;

public class HomeView extends ScreenView {
    private final Host host;
    private static final int RAIL = 52;
    // -1 = clock, 0..n-1 = pinned stuff
    int focus = -1;
    private int first;
    // where the highlight is right now, chases focus
    private float mark = -1, slide, pop;

    public HomeView(Context c, Host host) {
        super(c, host);
        this.host = host;
    }

    @Override
    int background() {
        return 0;
    }

    @Override
    int strip() {
        return 0;
    }

    @Override
    void key(int k) {
        List<AppItem> pins = host.pins();
        int n = pins.size();
        if (focus >= n) focus = -1;
        switch (k) {
            case K_UP: focus = focus == -1 ? n - 1 : focus - 1; break;
            case K_DOWN: focus = focus + 1 >= n ? -1 : focus + 1; break;
            case K_LEFT: if (focus == -1 && n > 0) focus = 0; break;
            case K_RIGHT:
            case K_BACK: focus = -1; break;
            case K_OK:
                if (focus == -1) host.drawer();
                else host.launch(pins.get(focus));
                break;
            case K_POUND: host.drawer(); break;
            case K_SOFT_L: host.notifications(); break;
            case K_SOFT_R:
            case K_STAR: host.quick(); break;
            default:
                int d = k - K_DIGIT;
                if (d >= 1 && d <= n) host.launch(pins.get(d - 1));
        }
    }

    @Override
    void paintScreen(Canvas c) {
        Theme t = Theme.now;
        List<AppItem> pins = host.pins();
        int n = pins.size();
        if (focus >= n) focus = -1;
        float room = h - BAR;

        if (n > 0) {
            int shown = Math.min(n, Math.max(1, (int) ((room - 4) / 48)));
            if (focus >= 0) {
                if (focus < first) first = focus;
                if (focus >= first + shown) first = focus - shown + 1;
            }
            first = Math.max(0, Math.min(first, n - shown));
            float pitch = Math.min(56, (room - 4) / shown);
            if (t.mocor) box(c, -4, 3, RAIL, room - 3, 3, t.homeRail);
            else box(c, 0, 0, RAIL, room, 0, t.homeRail);
            slide = glide(slide, first * pitch, 18);
            if (focus >= 0) mark = mark < 0 ? focus * pitch : glide(mark, focus * pitch, 22);
            else mark = -1;
            pop = glide(pop, focus >= 0 ? 4 : 0, 14);
            c.save();
            c.clipRect(0, 0, RAIL, room);
            if (mark >= 0) {
                float y = 2 + mark - slide;
                if (t.mocor) {
                    box(c, 3, y + 3, RAIL - 3, y + pitch - 3, 2, 0x80FFFFFF);
                } else {
                    box(c, 2, y + 1, RAIL - 2, y + pitch - 1, 3, 0x7333B5E5);
                    ring(c, 2, y + 1, RAIL - 2, y + pitch - 1, 2, t.accent);
                }
            }
            for (int i = (int) (slide / pitch); i < n && i * pitch - slide < room; i++) {
                float y = 2 + i * pitch - slide;
                float s = anim && i == focus ? 38 + pop : 38;
                bitmap(c, pins.get(i).icon, (RAIL - s) / 2, y + (pitch - s) / 2, s);
            }
            c.restore();
            if (n > shown) {
                float len = room * shown / n;
                float y = (room - len) * first / (n - shown);
                box(c, 0, y, 2, y + len, 0, t.accent);
            }
        }

        shadow(true);
        float y = host.clockInMiddle() ? h * 0.5f + 12 : 64;
        String ap = host.amPm();
        if (ap != null) text(c, ap, 230, y - 50, 12, BOLD, WHITE, Paint.Align.RIGHT, 60);
        text(c, host.clock(), 231, y, 60, LIGHT, WHITE, Paint.Align.RIGHT, 178);
        text(c, host.day(), 230, y + 24, 17, REGULAR, WHITE, Paint.Align.RIGHT, 170);
        text(c, host.date(), 230, y + 43, 15, REGULAR, 0xFFDDE3E6, Paint.Align.RIGHT, 170);
        // so you dont wonder why nobody calls
        if (host.ring() != Ringer.SOUND) glyph(c, RING_GLYPH[host.ring()], 212, y + 50, 18, WHITE);
        if (focus >= 0) text(c, pins.get(focus).label, 230, room - 10, 15, BOLD, WHITE, Paint.Align.RIGHT, 170);
        // no bar behind the labels in mocor theme, so they need the shadow too
        shadow(t.mocor);
        bar(c, host.str(R.string.notices), null, host.str(R.string.quick), t.homeBar, WHITE);
        shadow(false);
        int count = host.noticeCount();
        if (count > 0) {
            paint.setColor(t.accent);
            c.drawCircle(105, h - BAR / 2f, 6.5f, paint);
            text(c, count > 9 ? "9+" : "" + count, 105, h - BAR / 2f + 3.3f, 9, BOLD, WHITE, Paint.Align.CENTER, 15);
        }
        paint.setColor(focus == -1 ? t.accent : WHITE);
        for (int i = 0; i < 9; i++)
            c.drawCircle(116 + (i % 3) * 6, h - BAR + 7 + (i / 3) * 6, 2, paint);
    }
}
