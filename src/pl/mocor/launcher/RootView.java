package pl.mocor.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.widget.FrameLayout;

public class RootView extends FrameLayout {
    private final Paint paint = new Paint();
    private int bg, strip;

    public RootView(Context c) {
        super(c);
        setWillNotDraw(false);
        // pads us below the stock status bar, home still shows the wallpaper under it
        setFitsSystemWindows(true);
    }

    private ValueAnimator fade;

    void colors(final int bg, final int strip, int ms) {
        if (fade != null) fade.cancel();
        fade = null;
        if (ms == 0) {
            colors(bg, strip);
            return;
        }
        final int fromBg = this.bg, fromStrip = this.strip;
        final ArgbEvaluator mix = new ArgbEvaluator();
        fade = ValueAnimator.ofFloat(0, 1).setDuration(ms);
        fade.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                float f = a.getAnimatedFraction();
                colors((Integer) mix.evaluate(f, fromBg, bg), (Integer) mix.evaluate(f, fromStrip, strip));
            }
        });
        fade.start();
    }

    void colors(int bg, int strip) {
        this.bg = bg;
        this.strip = strip;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        paint.setColor(bg);
        c.drawRect(0, 0, getWidth(), getHeight(), paint);
        // white status icons on a light theme need something dark behind
        paint.setColor(strip);
        c.drawRect(0, 0, getWidth(), getPaddingTop(), paint);
    }
}
