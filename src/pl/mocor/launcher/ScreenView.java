package pl.mocor.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;

public abstract class ScreenView extends View {
    static final int WHITE = 0xFFFFFFFF;

    static final int K_NONE = 0, K_OK = 1, K_UP = 2, K_DOWN = 3, K_LEFT = 4, K_RIGHT = 5;
    static final int K_BACK = 6, K_SOFT_L = 7, K_SOFT_R = 8, K_STAR = 9, K_POUND = 10;
    static final int K_DIGIT = 20;

    static final int BAR = 26;
    static final int HEAD = 32;

    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);

    private static String message;
    // launcher eye candy switch, player has its own
    static boolean anim = true;
    private long lastDraw;
    private float step;
    private static long messageEnd;

    final Base base;
    // how long the current arrow is held
    int repeats;
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rectF = new RectF();
    private final Rect rect = new Rect();

    // all drawing is in 240 wide units, so 1:1 on qvga
    float h;

    public ScreenView(Context c, Base base) {
        super(c);
        this.base = base;
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    abstract void paintScreen(Canvas c);
    abstract void key(int k);

    int background() {
        return Theme.now.panel;
    }

    int strip() {
        return Theme.now.strip;
    }

    void say(String s) {
        message = s;
        messageEnd = SystemClock.uptimeMillis() + 3000;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float u = getWidth() / 240f;
        if (u <= 0) return;
        h = getHeight() / u;
        long now = SystemClock.uptimeMillis();
        // first frame after a pause counts as a normal one, or everything would jump
        step = now - lastDraw > 100 ? 0.016f : (now - lastDraw) / 1000f;
        lastDraw = now;
        c.save();
        c.scale(u, u);
        paintScreen(c);
        long left = messageEnd - SystemClock.uptimeMillis();
        if (message != null && left > 0) {
            paintMessage(c);
            postInvalidateDelayed(left + 20);
        }
        c.restore();
    }

    // moves v towards want, keeps redrawing till it gets there
    float glide(float v, float want, float speed) {
        if (!anim || Math.abs(want - v) < 0.3f) return want;
        invalidate();
        return v + (want - v) * (1 - (float) Math.exp(-step * speed * 1.6f));
    }

    private void paintMessage(Canvas c) {
        String[] w = message.split(" ");
        String a = "", b = "";
        type(12, REGULAR);
        for (String s : w) {
            if (b.length() == 0 && paint.measureText(a + s) < 208) a += s + " ";
            else b += s + " ";
        }
        float top = h - BAR - (b.length() > 0 ? 42 : 28);
        box(c, 8, top, 232, h - BAR - 4, 3, 0xF2323639);
        text(c, a.trim(), 120, top + 16, 12, REGULAR, WHITE, Paint.Align.CENTER, 212);
        if (b.length() > 0) text(c, b.trim(), 120, top + 31, 12, REGULAR, WHITE, Paint.Align.CENTER, 212);
    }


    int translate(int code) {
        if (code == base.softKey(true)) return K_SOFT_L;
        if (code == base.softKey(false)) return K_SOFT_R;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                return K_OK;
            case KeyEvent.KEYCODE_DPAD_UP: return K_UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return K_DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return K_LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return K_RIGHT;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_DEL:
            case KeyEvent.KEYCODE_CLEAR:
            case KeyEvent.KEYCODE_ESCAPE:
                return K_BACK;
            case KeyEvent.KEYCODE_SOFT_LEFT:
            case KeyEvent.KEYCODE_MENU:
                return K_SOFT_L;
            case KeyEvent.KEYCODE_SOFT_RIGHT: return K_SOFT_R;
            case KeyEvent.KEYCODE_STAR: return K_STAR;
            case KeyEvent.KEYCODE_POUND: return K_POUND;
        }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9)
            return K_DIGIT + code - KeyEvent.KEYCODE_0;
        return K_NONE;
    }

    // headset buttons have to reach the player, eating those kills mp3 control
    static boolean isMedia(int code) {
        return code == KeyEvent.KEYCODE_HEADSETHOOK || code == KeyEvent.KEYCODE_MUTE
                || (code >= KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && code <= KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
                || code == KeyEvent.KEYCODE_MEDIA_PLAY || code == KeyEvent.KEYCODE_MEDIA_PAUSE;
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (isMedia(code)) return super.onKeyDown(code, e);
        boolean held = e.getRepeatCount() > 0;
        if (raw(code, held)) return true;
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            base.volumeKey(code == KeyEvent.KEYCODE_VOLUME_UP ? 1 : -1);
            invalidate();
            return true;
        }
        int k = translate(code);
        // only arrows repeat, held OK would open the drawer and launch something right away
        if (held && !(k >= K_UP && k <= K_RIGHT)) return true;
        if (code == KeyEvent.KEYCODE_CALL && k == K_NONE) {
            base.call();
            return true;
        }
        if (k == K_NONE) {
            say(String.format(base.str(R.string.unknown_key), name(code), e.getScanCode()));
            return true;
        }
        repeats = e.getRepeatCount();
        key(k);
        invalidate();
        return true;
    }

    @Override
    public boolean onKeyUp(int code, KeyEvent e) {
        if (isMedia(code)) return super.onKeyUp(code, e);
        up(translate(code));
        invalidate();
        return true;
    }

    void up(int k) {
    }

    // for the key mapping screen
    boolean raw(int code, boolean held) {
        return false;
    }

    static String name(int code) {
        String s = KeyEvent.keyCodeToString(code).replace("KEYCODE_", "");
        return s.equals(String.valueOf(code)) ? s : s + " (" + code + ")";
    }


    void type(float size, Typeface f) {
        paint.setTypeface(f);
        paint.setTextSize(size);
    }

    void text(Canvas c, String s, float x, float y, float size, Typeface f, int color, Paint.Align a, float max) {
        type(size, f);
        paint.setColor(color);
        paint.setTextAlign(a);
        if (paint.measureText(s) > max) {
            int n = paint.breakText(s, true, max - paint.measureText("…"), null);
            s = s.substring(0, n).trim() + "…";
        }
        c.drawText(s, x, y, paint);
    }

    void shadow(boolean on) {
        if (on) paint.setShadowLayer(2, 0, 1, 0x99000000);
        else paint.clearShadowLayer();
    }

    void box(Canvas c, float l, float t, float r, float b, float rad, int color) {
        paint.setColor(color);
        rectF.set(l, t, r, b);
        if (rad > 0) c.drawRoundRect(rectF, rad, rad, paint);
        else c.drawRect(rectF, paint);
    }

    void ring(Canvas c, float l, float t, float r, float b, float rad, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        box(c, l + 1, t + 1, r - 1, b - 1, rad, color);
        paint.setStyle(Paint.Style.FILL);
    }

    void bitmap(Canvas c, Bitmap b, float x, float y, float size) {
        bitmap(c, b, x, y, size, 255);
    }

    void bitmap(Canvas c, Bitmap b, float x, float y, float size, int alpha) {
        if (b == null) return;
        paint.setColor(alpha << 24 | 0xFFFFFF);
        rect.set(0, 0, b.getWidth(), b.getHeight());
        rectF.set(x, y, x + size, y + size);
        c.drawBitmap(b, rect, rectF, paint);
    }

    // bell, shaking phone, crossed bell
    static final int[] RING_GLYPH = {7, 17, 18};
    private static final int[] GLYPH_ID = {R.drawable.g_wifi, R.drawable.g_data, R.drawable.g_bt,
            R.drawable.g_torch, R.drawable.g_plane, R.drawable.g_gear, R.drawable.g_music, R.drawable.g_ring, R.drawable.g_sun,
            R.drawable.g_shuffle, R.drawable.g_repeat, R.drawable.g_one, R.drawable.g_play, R.drawable.g_pause,
            R.drawable.g_next, R.drawable.g_prev, R.drawable.g_vol, R.drawable.g_vibrate, R.drawable.g_mute};
    private static final Bitmap[] glyphs = new Bitmap[GLYPH_ID.length];

    void glyph(Canvas c, int i, float x, float y, float size, int color) {
        if (glyphs[i] == null) glyphs[i] = BitmapFactory.decodeResource(getResources(), GLYPH_ID[i]);
        paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        bitmap(c, glyphs[i], x, y, size);
        paint.setColorFilter(null);
    }

    void header(Canvas c, String title, String sub, int subColor) {
        Theme t = Theme.now;
        text(c, title, 10, 22, t.mocor ? 16 : 17, REGULAR, t.mocor ? t.sub : t.text, Paint.Align.LEFT, sub == null ? 220 : 145);
        if (sub != null) text(c, sub, 230, 21, 12, REGULAR, subColor, Paint.Align.RIGHT, 78);
        if (!t.mocor) box(c, 0, HEAD - 1, 240, HEAD, 0, t.accent);
    }

    void bar(Canvas c, String left, String mid, String right) {
        bar(c, left, mid, right, Theme.now.bar, Theme.now.barText);
    }

    void bar(Canvas c, String left, String mid, String right, int bg, int color) {
        boolean m = Theme.now.mocor;
        float y = h - BAR;
        box(c, 0, y, 240, h, 0, bg);
        y += 18;
        // stock one writes Select, not SELECT
        if (m && mid != null) mid = mid.substring(0, 1) + mid.substring(1).toLowerCase();
        if (left != null) text(c, left, 7, y, 13, REGULAR, color, Paint.Align.LEFT, 90);
        if (mid != null) text(c, mid, 120, y, 13, m ? REGULAR : BOLD, color, Paint.Align.CENTER, 116);
        if (right != null) text(c, right, 233, y, 13, REGULAR, color, Paint.Align.RIGHT, 90);
    }

    void scrollbar(Canvas c, int first, int shown, int total, float t, float b) {
        if (total <= shown) return;
        float len = Math.max(16, (b - t) * shown / total);
        float y = t + (b - t - len) * first / (total - shown);
        box(c, 236, y, 238, y + len, 1, Theme.now.sub & 0xFFFFFF | 0xA0000000);
    }
}
