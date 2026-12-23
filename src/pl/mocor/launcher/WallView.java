package pl.mocor.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;

// built in wallpapers, previewed with the real home screen on top
public class WallView extends ScreenView {
    interface Listener {
        void picked(int res);
        void other();
        void closed();
    }

    static final int[] RES = {R.drawable.w_leather, R.drawable.w_moon, R.drawable.w_leaf,
            R.drawable.w_drops, R.drawable.w_vinyl, R.drawable.w_nebula, R.drawable.w_bokeh};
    private final Listener listener;
    private final ScreenView home;
    int sel;
    private int loaded = -1;
    private Bitmap now, before;
    private float slide;

    WallView(Context c, Host host, ScreenView home, Listener l) {
        super(c, host);
        this.home = home;
        listener = l;
    }

    @Override
    void key(int k) {
        int n = RES.length;
        if (k == K_LEFT || k == K_UP) go((sel + n - 1) % n, -240);
        else if (k == K_RIGHT || k == K_DOWN) go((sel + 1) % n, 240);
        else if (k == K_OK) listener.picked(RES[sel]);
        else if (k == K_SOFT_L) listener.other();
        else if (k == K_BACK || k == K_SOFT_R) listener.closed();
    }

    private void go(int i, float from) {
        sel = i;
        slide = from;
    }

    @Override
    void paintScreen(Canvas c) {
        if (loaded != sel) {
            before = now;
            now = BitmapFactory.decodeResource(getResources(), RES[sel]);
            loaded = sel;
        }
        slide = glide(slide, 0, 12);
        if (slide != 0 && before != null) wall(c, before, slide > 0 ? slide - 240 : slide + 240);
        wall(c, now, slide);
        home.h = h;
        home.paintScreen(c);
        box(c, 0, h - BAR, 240, h, 0, 0xFF0B0C0E);
        for (int i = 0; i < RES.length; i++) {
            paint.setColor(i == sel ? Theme.now.accent : 0x99FFFFFF);
            c.drawCircle(145 + (i - RES.length / 2f + 0.5f) * 9, h - BAR - 10, i == sel ? 3 : 2, paint);
        }
        bar(c, base.str(R.string.other), base.str(R.string.set), base.str(R.string.back), 0, WHITE);
    }

    // pictures are 3:4 for the whole screen, we start below the status bar
    private void wall(Canvas c, Bitmap b, float x) {
        if (b == null) return;
        c.save();
        c.translate(x, h - 320);
        // bitmap() draws squares, so squeeze it back
        c.scale(1, 320f / 240);
        bitmap(c, b, 0, 0, 240);
        c.restore();
    }
}
