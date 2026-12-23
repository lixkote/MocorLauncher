package pl.mocor.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

public class QuickView extends ScreenView {
    private final Host host;
    private static final int[] NAME = {R.string.wifi, R.string.data, R.string.bt, R.string.torch, R.string.plane, R.string.gear, R.string.bell};
    private static final int[] SHORT = {R.string.wifi, R.string.data_short, R.string.bt_short, R.string.torch, R.string.plane_short, R.string.gear_short, 0};
    private static final int[] STATE = {R.string.off, R.string.on, R.string.busy, R.string.none};
    private static final int[] ROW = {0, R.string.media, R.string.ring, R.string.bright, R.string.now_playing};

    // ids in the order you scroll through them
    private static final int[] ORDER = {Host.WIFI, Host.DATA, Host.BT, Host.BELL, Host.TORCH, Host.PLANE, Host.GEAR};
    static final int[] RING = {R.string.ring_sound, R.string.ring_vibrate, R.string.ring_silent};
    private static final int[] PLAIN = {0, Host.MEDIA, Host.RING, Host.BRIGHT};
    private static final int[] MUSIC = {0, Host.PLAYER, Host.MEDIA, Host.RING, Host.BRIGHT};

    // 0 toggles, 1 media, 2 ring, 3 brightness, 4 player
    int row, tile;
    private float scroll;
    private final float[] bars = {-1, -1, -1, -1};
    private final Path path = new Path();

    // stuff changes behind our back (wifi takes ages to come up), so just poll while visible
    private final Runnable poll = new Runnable() {
        public void run() {
            invalidate();
            postDelayed(this, 700);
        }
    };

    public QuickView(Context c, Host host) {
        super(c, host);
        this.host = host;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        postDelayed(poll, 700);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(poll);
        super.onDetachedFromWindow();
    }

    @Override
    void key(int k) {
        switch (k) {
            case K_UP: move(-1); break;
            case K_DOWN: move(1); break;
            case K_LEFT:
            case K_RIGHT:
                int d = k == K_LEFT ? -1 : 1;
                if (row == 0) tile = Math.max(0, Math.min(Host.TILES - 1, tile + d));
                else if (row == Host.PLAYER) host.mediaKey(d);
                else if (row == Host.RING && host.ringLocked() && host.ring() == Ringer.SOUND) say(host.str(R.string.silent_msg));
                else host.step(row, d);
                break;
            case K_OK:
                if (row == 0) host.flip(ORDER[tile]);
                else if (row == Host.RING) host.flip(Host.BELL);
                else if (row == Host.PLAYER) host.mediaKey(0);
                break;
            case K_SOFT_L:
                if (row == Host.PLAYER) host.openMedia();
                else host.tileSettings(row, ORDER[tile]);
                break;
            case K_BACK:
            case K_SOFT_R: host.home(); break;
        }
    }

    private void move(int d) {
        int[] o = host.media() == null ? PLAIN : MUSIC;
        int at = 0;
        for (int i = 0; i < o.length; i++) if (o[i] == row) at = i;
        row = o[(at + d + o.length) % o.length];
    }

    private void player(Canvas c, Media m, float y, float rh) {
        Theme t = Theme.now;
        boolean f = row == Host.PLAYER;
        int ink = f ? t.selText : t.text;
        box(c, 6, y, 234, y + rh, 3, f ? t.row : t.card);
        if (m.art != null) {
            bitmap(c, m.art, 10, y + 4, rh - 8);
        } else {
            box(c, 10, y + 4, 2 + rh, y + rh - 4, 2, t.track);
            glyph(c, 6, rh / 2 - 5, y + rh / 2 - 11, 22, WHITE);
        }
        float x = rh + 9;
        text(c, m.title, x, y + rh / 2 - 2, 13, REGULAR, ink, Paint.Align.LEFT, 152 - x);
        text(c, m.artist, x, y + rh / 2 + 13, 11, REGULAR, f ? t.selSub : t.sub, Paint.Align.LEFT, 152 - x);
        glyph(c, 15, 156, y + rh / 2 - 10, 20, ink);
        glyph(c, m.playing ? 13 : 12, 178, y + rh / 2 - 13, 26, ink);
        glyph(c, 14, 206, y + rh / 2 - 10, 20, ink);
    }

    @Override
    void paintScreen(Canvas c) {
        Theme t = Theme.now;
        int ring = host.ring();
        boolean locked = host.ringLocked() && ring == Ringer.SOUND;
        Media music = host.media();
        if (music == null && row == Host.PLAYER) row = 0;
        if (row == 0) {
            int id = ORDER[tile], s = host.tile(id);
            header(c, host.str(NAME[id]), id == Host.GEAR ? null : host.str(id == Host.BELL && s != Host.NONE ? RING[ring] : STATE[s]), s == Host.ON ? t.accent : t.sub);
        } else {
            header(c, host.str(ROW[row]), null, 0);
        }

        float top = HEAD + 6, th = 54;
        if (t.tiles != 0) box(c, 0, top - 5, 240, top + th + 5, 0, t.tiles);
        // 4 and a bit fit, the cut off one tells you theres more
        float all = 9 + Host.TILES * 55;
        float want = Math.max(0, Math.min(all - 240, tile * 55 + 32 - 120));
        scroll = glide(scroll, want, 18);
        for (int i = 0; i < Host.TILES; i++) {
            float x = 6 + i * 55 - scroll;
            int id = ORDER[i], s = host.tile(id);
            boolean on = s == Host.ON;
            boolean f = row == 0 && i == tile;
            int fill, ink, label;
            if (t.tiles != 0) {
                // like the pills in stock calculator, white one is on
                fill = on ? 0xFFFFFFFF : 0x38FFFFFF;
                ink = label = on ? t.tiles : s == Host.NONE || s == Host.BUSY ? 0x80FFFFFF : WHITE;
            } else {
                fill = on ? t.sel : t.card;
                ink = on ? WHITE : s == Host.BUSY ? t.accent : s == Host.NONE ? 0xFF565B5F : 0xFFC4C9CC;
                label = on ? WHITE : t.sub;
            }
            // gap around the focused one, or you cant see white ring on white tile
            float in = f && t.tiles != 0 ? 4 : 0;
            box(c, x + in, top + in, x + 52 - in, top + th - in, 3, fill);
            glyph(c, id == Host.BELL ? RING_GLYPH[ring] : id, x + 14, top + 6, 24, ink);
            text(c, host.str(id == Host.BELL ? RING[ring] : SHORT[id]), x + 26, top + 45, 10, REGULAR, label, Paint.Align.CENTER, 50 - in * 2);
            if (f) ring(c, x, top, x + 52, top + th, 2, WHITE);
        }

        float y = top + th + (t.tiles != 0 ? 9 : 6);
        if (music != null) {
            player(c, music, y, 46);
            y += 50;
        }
        float rh = Math.min(52, (h - BAR - 5 - y) / 3 - 5);
        for (int r = 1; r <= 3; r++) {
            boolean f = r == row, dead = r == Host.RING && locked;
            int lv = host.level(r), mx = Math.max(1, host.max(r));
            float mid = y + rh * 0.68f;
            box(c, 6, y, 234, y + rh, 3, f ? t.row : t.mocor ? 0 : t.card);
            if (t.mocor && !f && r < 3) box(c, 12, y + rh + 2, 228, y + rh + 3, 0, t.line);
            glyph(c, r == Host.RING ? RING_GLYPH[ring] : 5 + r, 13, y + rh / 2 - 11, 22, dead ? t.track : f ? t.selText : t.mocor ? t.accent : WHITE);
            text(c, host.str(ROW[r]), 44, y + rh * 0.36f, 12, REGULAR, f ? t.selText : t.mocor ? t.text : t.sub, Paint.Align.LEFT, 125);
            text(c, dead ? host.str(R.string.silent) : r == Host.RING && ring != Ringer.SOUND ? host.str(RING[ring]) : r == Host.BRIGHT ? lv * 100 / mx + "%" : lv + "/" + mx,
                    226, y + rh * 0.36f, 12, REGULAR, f ? t.selText : t.sub, Paint.Align.RIGHT, 75);
            box(c, 46, mid - 2, 224, mid + 2, 2, f ? t.trackSel : t.track);
            if (!dead) {
                bars[r] = bars[r] < 0 ? 178f * lv / mx : glide(bars[r], 178f * lv / mx, 22);
                float x = 46 + bars[r];
                box(c, 46, mid - 2, x, mid + 2, 2, f && t.mocor ? WHITE : t.accent);
                paint.setColor(f ? WHITE : t.accent);
                c.drawCircle(x, mid, f ? 6 : 5, paint);
            }
            y += rh + 5;
        }
        bar(c, host.str(row == Host.PLAYER ? R.string.player : R.string.more), host.str(row == Host.PLAYER ? music.playing ? R.string.pause : R.string.play : row > 0 ? R.string.adjust : ORDER[tile] == Host.GEAR ? R.string.open : R.string.toggle),
                host.str(R.string.back));
        if (row > 0) {
            arrow(c, 80, -1);
            arrow(c, 160, 1);
        }
    }

    private void arrow(Canvas c, float x, int d) {
        float y = h - BAR / 2f;
        path.rewind();
        path.moveTo(x - d * 3, y - 5);
        path.lineTo(x + d * 3, y);
        path.lineTo(x - d * 3, y + 5);
        path.close();
        paint.setColor(Theme.now.accent);
        c.drawPath(path, paint);
    }
}
